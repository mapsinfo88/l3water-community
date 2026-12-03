









param(
    [ValidateSet("backend", "full")]
    [string]$Tier = "backend",
    [switch]$Stop,
    
    [string]$EnvFile = "",
    
    [switch]$NoBuild,
    
    [switch]$ShowProfile,
    
    [string]$JavaHome = "",
    
    [string]$MavenHome = "",
    
    
    
    [string]$BindAddress = "127.0.0.1"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
Set-Location $root
$logDir = Join-Path $root "logs"
$pidFile = Join-Path $logDir "pids.txt"


if ($Stop) {
    if (-not (Test-Path $pidFile)) { Write-Host "没有找到 logs\pids.txt，可能没有用本脚本启动过。" -ForegroundColor Yellow; exit 0 }
    foreach ($line in Get-Content $pidFile) {
        if ($line -match '^(\d+)\|(.+)$') {
            $procId = [int]$Matches[1]; $name = $Matches[2]
            $p = Get-Process -Id $procId -ErrorAction SilentlyContinue
            if ($p) {
                Write-Host "停止 $name (PID $procId)" -ForegroundColor Yellow
                Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
            }
        }
    }
    Remove-Item $pidFile -Force -ErrorAction SilentlyContinue
    Write-Host "已停止全部由本脚本启动的进程。" -ForegroundColor Green
    exit 0
}


$buildProfile = "community"
if ($ShowProfile) {
    Write-Host "构建 profile：$buildProfile"
    exit 0
}


if ($EnvFile) {
    if (-not (Test-Path $EnvFile)) { Write-Host "找不到 $EnvFile" -ForegroundColor Red; exit 1 }
    foreach ($line in Get-Content $EnvFile) {
        $t = $line.Trim()
        if ($t -eq "" -or $t.StartsWith("#")) { continue }
        $i = $t.IndexOf("=")
        if ($i -le 0) { continue }
        $k = $t.Substring(0, $i).Trim(); $v = $t.Substring($i + 1).Trim()
        if ([string]::IsNullOrEmpty([Environment]::GetEnvironmentVariable($k))) {
            [Environment]::SetEnvironmentVariable($k, $v, "Process")
        }
    }
    Write-Host "已从 $EnvFile 注入环境变量（不覆盖已有值）" -ForegroundColor Cyan
}

function Resolve-ToolHome([string[]]$Candidates, [string]$Leaf) {
    foreach ($candidate in $Candidates) {
        if ($candidate -and (Test-Path (Join-Path $candidate $Leaf))) { return $candidate }
    }
    return $null
}

$resolvedJavaHome = Resolve-ToolHome @(
    $JavaHome,
    $env:JAVA_HOME17,
    $env:JAVA_HOME
) 'bin\java.exe'
if (-not $resolvedJavaHome) {
    $javaCommand = Get-Command java -ErrorAction SilentlyContinue
    if ($javaCommand) { $resolvedJavaHome = Split-Path (Split-Path $javaCommand.Source) }
}
if (-not $resolvedJavaHome) {
    Write-Host "未找到 JDK 17。请安装或指定 -JavaHome。" -ForegroundColor Red
    exit 1
}
$env:JAVA_HOME = $resolvedJavaHome
$env:JAVA_HOME17 = $resolvedJavaHome
$env:Path = "$resolvedJavaHome\bin;$env:Path"

$resolvedMavenHome = Resolve-ToolHome @(
    $MavenHome,
    $env:MAVEN_HOME
) 'bin\mvn.cmd'
$mvn = if ($resolvedMavenHome) { Join-Path $resolvedMavenHome 'bin\mvn.cmd' } else { $null }
if (-not $mvn) {
    $mavenCommand = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if ($mavenCommand) { $mvn = $mavenCommand.Source }
}
if (-not $mvn) {
    Write-Host "未找到 Maven 3.9+。请安装或指定 -MavenHome。" -ForegroundColor Red
    exit 1
}
$env:MAVEN_HOME = Split-Path (Split-Path $mvn)
$env:Path = "$env:MAVEN_HOME\bin;$env:Path"
$resolvedRepo = $env:L3_M2_REPO
if (-not $resolvedRepo) { $resolvedRepo = Join-Path $env:USERPROFILE '.m2\repository' }
$env:L3_M2_REPO = $resolvedRepo
$env:MAVEN_ARGS = "-Dmaven.repo.local=$resolvedRepo"
Write-Host "工具链：JDK $resolvedJavaHome；Maven $mvn；仓库 $resolvedRepo" -ForegroundColor Cyan

if ([string]::IsNullOrWhiteSpace($env:L3_JWT_SECRET)) {
    Write-Host "L3_JWT_SECRET 未设置。先跑 preflight 或指定 -EnvFile。" -ForegroundColor Red
    exit 1
}


if ($Tier -eq "full") {
    $services = @(
        "auth-portal-service", "system-service", "monitor-service", "alarm-service",
        "leak-service", "routing-service", "bpm-adapter-service", "dispatch-service",
        "equip-service", "kpi-service", "gis-service", "file-service", "mobile-service"
    )
    $services += "api-gateway"
} else {
    
    $services = @("auth-portal-service", "dispatch-service", "api-gateway")
}


if (-not $NoBuild) {
    $missing = @()
    foreach ($s in $services) {
        $jar = Get-ChildItem (Join-Path $s "target") -Filter "*.jar" -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -notlike "*sources*" -and $_.Name -notlike "*javadoc*" }
        if (-not $jar) { $missing += $s }
    }
    if ($missing.Count -gt 0) {
        Write-Host "构建缺失的服务（首次会下载依赖，可能几分钟）：$($missing -join ', ')" -ForegroundColor Cyan
        $pl = ($missing -join ",")
        & $mvn "-P$buildProfile" -DskipTests -pl $pl -am package
        if ($LASTEXITCODE -ne 0) { Write-Host "构建失败，先解决编译错误。" -ForegroundColor Red; exit 1 }
    } else {
        Write-Host "所有服务已有 jar，跳过构建（要强制重建用 -NoBuild:`$false）" -ForegroundColor DarkGray
    }
}





foreach ($n in "HTTP_PROXY", "HTTPS_PROXY", "NO_PROXY", "http_proxy", "https_proxy", "no_proxy") {
    [Environment]::SetEnvironmentVariable($n, $null, "Process")
}



$verLine = (cmd /c "java -version 2>&1" | Select-Object -First 1) -join ""
if ($verLine -match '"(\d+)\.(\d+)') {
    $major = [int]$Matches[1]
    if ($major -lt 17) {
        Write-Host "[启动中止] PATH 上的 java 是 $major.$($Matches[2])，jar 需要 17+。" -ForegroundColor Red
        Write-Host "  修复（任选其一）：" -ForegroundColor Yellow
        Write-Host '  1) 把 JDK17 的 bin 放进 PATH 最前' -ForegroundColor Yellow
        Write-Host '  2) -JavaHome "<JDK17安装目录>"（本脚本会优先使用）' -ForegroundColor Yellow
        exit 1
    }
}

New-Item -ItemType Directory -Force -Path $logDir | Out-Null
Remove-Item $pidFile -Force -ErrorAction SilentlyContinue

Write-Host ""
Write-Host "启动顺序：认证 → 业务 → 网关（网关最后，避免上游未就绪时 503）" -ForegroundColor Cyan


$prefix = @(if ($Tier -eq "full") { "auth-portal-service", "system-service" } else { "auth-portal-service" })
$ordered = @() + $prefix + @($services | Where-Object { $_ -notin @("auth-portal-service", "system-service", "api-gateway") }) + @("api-gateway")

$started = 0
foreach ($s in $ordered) {
    $jar = Get-ChildItem (Join-Path $s "target") -Filter "*.jar" -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notlike "*sources*" -and $_.Name -notlike "*javadoc*" } |
        Select-Object -First 1
    if (-not $jar) { Write-Host "跳过 $s（无 jar）" -ForegroundColor Yellow; continue }

    $log = Join-Path $logDir "$s.log"
    $p = Start-Process -FilePath "java" -ArgumentList @("-jar", $jar.FullName, "--server.address=$BindAddress") `
        -RedirectStandardOutput $log -RedirectStandardError "$log.err" `
        -PassThru -WindowStyle Hidden
    Add-Content -Path $pidFile -Value "$($p.Id)|$s"
    $started++
    Write-Host ("  启动 {0,-24} PID {1}" -f $s, $p.Id) -ForegroundColor Green
    Start-Sleep -Milliseconds 1500
}

if ($started -eq 0) {
    Write-Host "[启动失败] 一个服务都没起来：$($ordered -join ', ') 都没有可用的 jar。" -ForegroundColor Red
    Write-Host "  先确认在仓库根目录运行，且构建产物存在（去掉 -NoBuild 或单独跑 mvn package）。" -ForegroundColor Yellow
    exit 1
}

Write-Host ""
Write-Host "全部已启动（监听 $BindAddress）。等 20~40 秒让它们完成初始化，然后：" -ForegroundColor Cyan
Write-Host "  认证健康： curl http://127.0.0.1:8181/vdms/actuator/health" -ForegroundColor Gray
Write-Host "  网关链路： 见 DEPLOY.md §7.2 登录命令（8180 本身不提供 /actuator/health）" -ForegroundColor Gray
Write-Host "  看日志：   Get-Content logs\auth-portal-service.log -Tail 30 -Wait" -ForegroundColor Gray
Write-Host "  停止全部： powershell -ExecutionPolicy Bypass -File scripts\run-local.ps1 -Stop" -ForegroundColor Gray
if ($Tier -eq "backend") {
    Write-Host ""
    Write-Host "说明：最小 demo 后端只起认证、派单、网关 3 个服务，前端需另起（l3-web 仓：pnpm i && pnpm dev）。" -ForegroundColor DarkGray
    Write-Host "      界面依赖的其它域接口会 404，这是预期的——最小集只保证登录 + 工单查询链路。" -ForegroundColor DarkGray
}
