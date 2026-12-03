








param(
    
    [ValidateSet("frontend", "backend", "full")]
    [string]$Tier = "backend"
)

$ErrorActionPreference = "Stop"
$fail = 0
$warn = 0

function Ok($msg) { Write-Host ("  [OK]   " + $msg) -ForegroundColor Green }
function Bad($msg, $fix) {
    Write-Host ("  [FAIL] " + $msg) -ForegroundColor Red
    if ($fix) { Write-Host ("         修复：" + $fix) -ForegroundColor Yellow }
    $script:fail++
}
function Warn($msg, $fix) {
    Write-Host ("  [WARN] " + $msg) -ForegroundColor Yellow
    if ($fix) { Write-Host ("         建议：" + $fix) -ForegroundColor Yellow }
    $script:warn++
}

Write-Host ""
Write-Host "L3 本地环境自检（层级：$Tier）" -ForegroundColor Cyan
Write-Host ("=" * 62)

function Find-ToolHome([string[]]$Candidates, [string]$Leaf) {
    foreach ($candidate in $Candidates) {
        if ($candidate -and (Test-Path (Join-Path $candidate $Leaf))) { return $candidate }
    }
    return $null
}


if ($Tier -ne "frontend") {
    Write-Host "`nJava"
    $javaHome = Find-ToolHome @(
        $env:JAVA_HOME17,
        $env:JAVA_HOME
    ) 'bin\java.exe'
    if (-not $javaHome) {
        $javaCommand = Get-Command java -ErrorAction SilentlyContinue
        if ($javaCommand) { $javaHome = Split-Path (Split-Path $javaCommand.Source) }
    }
    if (-not $javaHome) {
        Bad "未找到 java" "安装 JDK 17（如 https://adoptium.net/temurin/releases/?version=17），并把 bin 加入 PATH"
    } else {
        $env:JAVA_HOME = $javaHome
        $env:JAVA_HOME17 = $javaHome
        $env:Path = "$javaHome\bin;$env:Path"
        
        
        $verLine = (cmd /c "java -version 2>&1" | Select-Object -First 1) -join ""
        if ($verLine -match '"(\d+)(\.(\d+))?') {
            $major = [int]$Matches[1]
            $minor = if ($Matches[3]) { $Matches[3] } else { "0" }
            if ($major -ge 17) {
                Ok "JDK $major（$javaHome；$verLine）"
            } else {
                Bad "JDK $major.$minor 过旧（需要 17+，1.x 系列不受支持）" "装 JDK 17 并让 PATH 指向它；本仓库默认用 JDK17 编译"
            }
        } else {
            Warn "无法解析 java 版本：$verLine" "手动确认 java -version 输出 17+"
        }
    }
}


if ($Tier -ne "frontend") {
    Write-Host "`n构建工具"
    $mavenHome = Find-ToolHome @(
        $env:MAVEN_HOME
    ) 'bin\mvn.cmd'
    $mvn = if ($mavenHome) { Join-Path $mavenHome 'bin\mvn.cmd' } else { $null }
    if (-not $mvn) {
        $mavenCommand = Get-Command mvn.cmd -ErrorAction SilentlyContinue
        if ($mavenCommand) { $mvn = $mavenCommand.Source }
    }
    if ($mvn) {
        $env:MAVEN_HOME = Split-Path (Split-Path $mvn)
        $env:Path = "$env:MAVEN_HOME\bin;$env:Path"
        Ok "mvn 可用（$mvn）"
    } else {
        $jars = @()
        if (Test-Path "api-gateway/target") {
            $jars = Get-ChildItem "api-gateway/target" -Filter "*.jar" -ErrorAction SilentlyContinue |
                Where-Object { $_.Name -notlike "*sources*" }
        }
        if ($jars.Count -gt 0) {
            Ok "无 mvn，但已存在构建产物（使用现成 jar）"
        } else {
            Bad "既没有 mvn，也没有构建产物" "装 Maven 3.9+，或用发布包里预编译的 jar"
        }
    }
}


if ($Tier -ne "frontend") {
    Write-Host "`n数据库（最小后端必须有 MySQL）"
    $conn = $null
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $conn = $client.BeginConnect("127.0.0.1", 3306, $null, $null)
        if ($conn.AsyncWaitHandle.WaitOne(800) -and $client.Connected) {
            Ok "127.0.0.1:3306 可连接"
            $client.Close()
            $conn = $null
        } else {
            $client.Close()
            $conn = $null
            Bad "127.0.0.1:3306 连不上" "启动 MySQL 8（或用远程库，改 L3_*_URL）；建库脚本见 deploy\db\example\"
        }
    } catch {
        if ($conn) { try { $conn.AsyncWaitHandle.Close() } catch {} }
        Bad "127.0.0.1:3306 连不上" "启动 MySQL 8；建库脚本见 deploy\db\example\"
    }
}


if ($Tier -ne "frontend") {
    Write-Host "`n环境变量"
    if ([string]::IsNullOrWhiteSpace($env:L3_JWT_SECRET)) {
        Bad "L3_JWT_SECRET 未设置" '用 RandomNumberGenerator.GetBytes(48) 生成随机串后设置 $env:L3_JWT_SECRET'
    } elseif ($env:L3_JWT_SECRET.Length -lt 32) {
        Bad "L3_JWT_SECRET 太短（$($env:L3_JWT_SECRET.Length) 字节）" "至少 32 字节；短密钥可被暴力破解"
    } elseif ($env:L3_JWT_SECRET -like 'change-me*' -or
               $env:L3_JWT_SECRET -like 'l3water-local-dev-secret*' -or
               $env:L3_JWT_SECRET -like 'dev-only-please-change*') {
        Bad "L3_JWT_SECRET 仍是已知样例值" "请生成新的随机密钥；样例值不允许用于联调或生产"
    } else {
        Ok "L3_JWT_SECRET 已设置（$($env:L3_JWT_SECRET.Length) 字节）"
    }

    if ($Tier -eq "full") {
        $requiredVars = @("L3_DB_URL", "L3_DB_USER", "L3_DB_PWD", "L3_PRODUCTDATA_DB_URL", "L3_PRODUCTDATA_DB_USER", "L3_PRODUCTDATA_PWD", "L3_GIS_DB_URL", "L3_GIS_DB_USER", "L3_SDE_PWD")
    } else {
        $requiredVars = @("L3_AUTH_DB_URL", "L3_AUTH_DB_USER", "L3_AUTH_DB_PWD", "L3_DISPATCH_DB_URL", "L3_DISPATCH_DB_USER", "L3_DISPATCH_DB_PWD", "L3_WORK_QUERY_ENGINE", "L3_WORK_QUERY_MAPPING", "L3_WORK_WRITE_MAPPING")
    }
    foreach ($k in $requiredVars) {
        if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($k))) {
            Bad "$k 未设置" "本地启动器要求通过受控环境提供；demo 配置见 DEPLOY.md §5"
        }
    }
    if ($Tier -eq "backend" -and $env:L3_WORK_QUERY_ENGINE -ne "connector") {
        Bad "L3_WORK_QUERY_ENGINE 必须为 connector" "公开 demo 使用已验收的 connector 映射链，见 DEPLOY.md §5"
    }
}


if ($Tier -ne "frontend") {
    Write-Host "`n端口占用"
    $ports = @{ 8180 = "网关"; 8181 = "认证"; 8187 = "派单" }
    if ($Tier -eq "full") { $ports = @{8180="网关";8181="认证";8182="监控";8183="报警";8184="测漏";8185="巡检";8186="流程";8187="派单";8188="设施";8189="考核";8190="GIS";8191="文件";8192="系统";8193="移动";8194="映射台"} }
    $busy = @()
    foreach ($p in $ports.Keys) {
        $used = Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue
        if ($used) { $busy += "$p($($ports[$p]))" }
    }
    if ($busy.Count -eq 0) {
        Ok ("所需端口空闲：" + (($ports.Keys | Sort-Object) -join ", "))
    } else {
        Bad ("端口被占用：" + ($busy -join ", ")) "停掉占用进程，或改对应服务的 server.port"
    }
}


if ($Tier -eq "frontend") {
    Write-Host "`nNode（前端预览需要）"
    $node = Get-Command node -ErrorAction SilentlyContinue
    if (-not $node) {
        Bad "未找到 node" "安装 Node.js 22 LTS 或更高版本"
    } else {
        $nodePath = if ($node.Source) { $node.Source } else { $node.FullName }
        $nv = (& $nodePath -v) -replace "^v", ""
        $major = [int]($nv.Split(".")[0])
        if ($major -ge 22) { Ok "Node $nv（$nodePath）" } else { Bad "Node $nv 过旧（需要 22+）" "安装 Node.js 22 LTS 或更高版本" }
    }
    if (Get-Command pnpm -ErrorAction SilentlyContinue) {
        Ok "pnpm 可用"
    } else {
        Warn "未找到 pnpm" "npm i -g pnpm（或 npm install 后改脚本）"
    }
}


Write-Host ""
Write-Host ("=" * 62)
if ($fail -eq 0) {
    if ($Tier -eq "frontend") {
        Write-Host "自检通过。体验路径：cd l3-web && pnpm install && pnpm mock:prism && pnpm dev" -ForegroundColor Green
    } else {
        Write-Host "自检通过（$warn 条建议）。接下来：scripts\run-local.ps1 -Tier $Tier" -ForegroundColor Green
    }
    exit 0
} else {
    Write-Host "自检未通过：$fail 项必须先解决，$warn 项建议处理。" -ForegroundColor Red
    Write-Host "处理完重跑本脚本。" -ForegroundColor Red
    exit 1
}
