










param(
  [string]$JavaHome17 = $env:JAVA_HOME17,
  [string]$MavenHome  = $env:MAVEN_HOME,
  [switch]$Offline
)
$ErrorActionPreference = 'Stop'

function Resolve-ToolHome([string[]]$Candidates, [string]$Leaf) {
  foreach ($candidate in $Candidates) {
    if ($candidate -and (Test-Path (Join-Path $candidate $Leaf))) { return $candidate }
  }
  return $null
}


if (-not $JavaHome17) {
  $JavaHome17 = Resolve-ToolHome @(
    $env:JAVA_HOME
  ) 'bin\java.exe'
}
if (-not $JavaHome17) {
  Write-Host "[CI-RED] JDK17+ not found. Install it or pass -JavaHome17."
  exit 3
}
$javaExe = Join-Path $JavaHome17 'bin\java.exe'
if (-not (Test-Path $javaExe)) {
  Write-Host "[CI-RED] $javaExe does not exist; JAVA_HOME17 invalid."
  exit 3
}


$mvn = $null
if ($MavenHome -and (Test-Path (Join-Path $MavenHome 'bin\mvn.cmd'))) {
  $mvn = Join-Path $MavenHome 'bin\mvn.cmd'
} else {
  $found = Get-Command mvn.cmd -ErrorAction SilentlyContinue
  if ($found) { $mvn = $found.Source }
}
if (-not $mvn) {
  Write-Host "[CI-RED] Maven (mvn.cmd) not found. Install Maven 3.9+ or set MAVEN_HOME."
  exit 2
}
$resolvedRepo = $env:L3_M2_REPO
if (-not $resolvedRepo) { $resolvedRepo = Join-Path $env:USERPROFILE '.m2\repository' }
$env:L3_M2_REPO = $resolvedRepo
$env:MAVEN_ARGS = "-Dmaven.repo.local=$resolvedRepo"






$repoRoot = Split-Path -Parent $PSScriptRoot
$nodeExe = Get-Command node -ErrorAction SilentlyContinue
if ($nodeExe) {
  $nodePath = if ($nodeExe.Source) { $nodeExe.Source } else { $nodeExe.FullName }
  $rulesScript = Join-Path $PSScriptRoot 'check-arch-rules.mjs'
  if (Test-Path $rulesScript) {
    Write-Host '--- arch red lines (R1/R2/R3) ---'
    & $nodePath $rulesScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] architecture red line broken: new code regressed to the old pattern.'
      Write-Host '         R1: return a record/DTO instead of Map<String,Object>.'
      Write-Host '         R2: extend l3-core-starter instead of copying boilerplate.'
      Write-Host '         R3: move SQL out of Controller into Jdbc*Query / connector.'
      exit 1
    }
  } else {
    Write-Host '[SKIP] scripts\check-arch-rules.mjs not found.'
  }
  $schemaGateScript = Join-Path $PSScriptRoot 'check-no-real-schema.mjs'
  if (Test-Path $schemaGateScript) {
    Write-Host '--- open-source scale gate (no real customer schema) ---'
    & $nodePath $schemaGateScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] real customer schema leaked back into the public repo.'
      Write-Host '         Keep private mappings and equivalence baselines outside the public repository.'
      exit 1
    }
  } else {
    Write-Host '[SKIP] scripts\check-no-real-schema.mjs not found.'
  }
  $releaseHistoryTestScript = Join-Path $PSScriptRoot 'test-release-history.mjs'
  if (Test-Path $releaseHistoryTestScript) {
    Write-Host '--- release history and attachment scanner tests ---'
    & $nodePath $releaseHistoryTestScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] release history or attachment scanner negative test failed.'
      exit 1
    }
  } else {
    Write-Host '[SKIP] private release-history scanner tests are not part of the public package.'
  }
  $publicAllowlistTestScript = Join-Path $PSScriptRoot 'test-public-allowlist.mjs'
  if (Test-Path $publicAllowlistTestScript) {
    Write-Host '--- public allowlist selection tests ---'
    & $nodePath $publicAllowlistTestScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] public allowlist selection or Git pathspec test failed.'
      exit 1
    }
  } else {
    Write-Host '[CI-RED] scripts\test-public-allowlist.mjs not found.'
    exit 1
  }
  $publicAllowlistGateScript = Join-Path $PSScriptRoot 'check-public-allowlist.mjs'
  if (Test-Path $publicAllowlistGateScript) {
    Write-Host '--- public allowlist repository gate ---'
    & $nodePath $publicAllowlistGateScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] public allowlist is missing, invalid, or selects no files.'
      exit 1
    }
  } else {
    Write-Host '[CI-RED] scripts\check-public-allowlist.mjs not found.'
    exit 1
  }
  $frontendClosureTestScript = Join-Path $PSScriptRoot 'test-public-frontend-closure.mjs'
  if (Test-Path $frontendClosureTestScript) {
    Write-Host '--- public frontend closure tests ---'
    & $nodePath $frontendClosureTestScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] public frontend dependency closure test failed.'
      exit 1
    }
  } else {
    Write-Host '[CI-RED] scripts\test-public-frontend-closure.mjs not found.'
    exit 1
  }
  $frontendClosureGateScript = Join-Path $PSScriptRoot 'check-public-frontend-closure.mjs'
  if (Test-Path $frontendClosureGateScript) {
    Write-Host '--- public frontend dependency closure ---'
    & $nodePath $frontendClosureGateScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] public frontend source references a file excluded from the package.'
      exit 1
    }
  } else {
    Write-Host '[CI-RED] scripts\check-public-frontend-closure.mjs not found.'
    exit 1
  }
  $referenceMappingScript = Join-Path $PSScriptRoot 'reference-mapping.mjs'
  if (Test-Path $referenceMappingScript) {
    Write-Host '--- reference mapping fixture ---'
    & $nodePath $referenceMappingScript check
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] reference mapping fixture is missing or inconsistent.'
      exit 1
    }
  } else {
    Write-Host '[SKIP] scripts\reference-mapping.mjs not found.'
  }
  $referenceMappingTestScript = Join-Path $PSScriptRoot 'test-reference-mapping.mjs'
  if (Test-Path $referenceMappingTestScript) {
    Write-Host '--- reference mapping CLI tests ---'
    & $nodePath $referenceMappingTestScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] reference mapping publish/rollback CLI test failed.'
      exit 1
    }
  } else {
    Write-Host '[SKIP] scripts\test-reference-mapping.mjs not found.'
  }
  $versionTestScript = Join-Path $PSScriptRoot 'test-version-consistency.mjs'
  if (Test-Path $versionTestScript) {
    Write-Host '--- version and migration gate tests ---'
    & $nodePath $versionTestScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] version compatibility or migration structure negative test failed.'
      exit 1
    }
  } else {
    Write-Host '[CI-RED] scripts\test-version-consistency.mjs not found.'
    exit 1
  }
  $versionGateScript = Join-Path $PSScriptRoot 'check-version-consistency.mjs'
  if (Test-Path $versionGateScript) {
    Write-Host '--- platform, contract, backup and migration consistency ---'
    & $nodePath $versionGateScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] platform versions, contract stamp, demo backup or migrations are inconsistent.'
      exit 1
    }
  } else {
    Write-Host '[CI-RED] scripts\check-version-consistency.mjs not found.'
    exit 1
  }
  $migrationTestScript = Join-Path $PSScriptRoot 'test-migrations.mjs'
  if (Test-Path $migrationTestScript) {
    Write-Host '--- migration executor and ledger tests ---'
    & $nodePath $migrationTestScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] migration executor ordering, idempotence, or checksum conflict test failed.'
      exit 1
    }
  } else {
    Write-Host '[CI-RED] scripts\test-migrations.mjs not found.'
    exit 1
  }
  $publicDocsScript = Join-Path $PSScriptRoot 'check-public-docs.mjs'
  if (Test-Path $publicDocsScript) {
    Write-Host '--- public documentation consistency ---'
    & $nodePath $publicDocsScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] public docs contain stale versions, private paths, or conflicting boundaries.'
      exit 1
    }
  } else {
    Write-Host '[CI-RED] scripts\check-public-docs.mjs not found.'
    exit 1
  }
  $releaseTestScript = Join-Path $PSScriptRoot 'test-pack-release.mjs'
  if (Test-Path $releaseTestScript) {
    Write-Host '--- release scope and negative tests ---'
    & $nodePath $releaseTestScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] release packaging scope or negative gate failed.'
      exit 1
    }
  } else {
    Write-Host '[CI-RED] scripts\test-pack-release.mjs not found.'
    exit 1
  }
  $deployScript = Join-Path $repoRoot 'deploy\check-deploy.mjs'
  if (Test-Path $deployScript) {
    Write-Host '--- deploy assets (container ports + required env) ---'
    & $nodePath $deployScript
    if ($LASTEXITCODE -ne 0) {
      Write-Host '[CI-RED] deploy assets inconsistent: at least one service would fail to start.'
      Write-Host '         Fix: add the missing env var in deploy/docker-compose.yml, or align the port'
      Write-Host '         in deploy/nginx + compose with each module application.yml server.port.'
      exit 1
    }
  }
  $debtScript = Join-Path $PSScriptRoot 'check-arch-debt.mjs'
  if (Test-Path $debtScript) {
    Write-Host '--- arch debt dashboard (informational) ---'
    & $nodePath $debtScript
    Write-Host ('[INFO] arch debt exit=' + $LASTEXITCODE + ' (informational; never fails CI)')
  }
} else {
  Write-Host '[CI-RED] Node.js 22 is required for architecture, privacy, version, documentation and release gates.'
  exit 1
}





Push-Location $repoRoot
try {
  $env:JAVA_HOME = $JavaHome17
  $env:Path = "$JavaHome17\bin;$env:Path"
  $logPath = Join-Path $repoRoot '.tools\ci-offline-mvn.log'
  New-Item -ItemType Directory -Force -Path (Split-Path -Parent $logPath) | Out-Null
  $mvnArgs = @('verify', '-B', '-fae')
  if ($Offline) { $mvnArgs += '-o' }
  
  
  
  
  
  $ErrorActionPreference = 'Continue'
  & $mvn @mvnArgs 2>&1 | ForEach-Object { [string]$_ } | Out-File -FilePath $logPath -Encoding utf8
  $mvnExit = $LASTEXITCODE
  $ErrorActionPreference = 'Stop'
  $log = @(Get-Content -Path $logPath)

  $summary = @($log | Select-String -Pattern '^\[INFO\] (.+?) \.{3,} (SUCCESS|FAILURE|SKIPPED)')
  foreach ($s in $summary) {
    $name = $s.Matches[0].Groups[1].Value.Trim()
    $st = $s.Matches[0].Groups[2].Value
    if ($st -eq 'SUCCESS') { $mark = 'GREEN' } else { $mark = 'RED  ' }
    Write-Host ("  [{0}] {1}" -f $mark, $name)
  }
  $red = @($summary | Where-Object { $_.Matches[0].Groups[2].Value -ne 'SUCCESS' })

  Write-Host '--- failing tests ---'
  foreach ($f in @($log | Select-String -Pattern 'Tests run:.*(Failures: [1-9]|Errors: [1-9])')) {
    Write-Host ('  ' + $f.Line.Trim())
  }
  Write-Host ("  full log: " + $logPath)

  if ($mvnExit -ne 0 -or $red.Count -gt 0 -or $summary.Count -eq 0) {
    Write-Host ("[CI-RED] mvn exit=" + $mvnExit + " red modules=" + $red.Count + " modules reported=" + $summary.Count)
    exit 1
  }
  Write-Host ("[CI-GREEN] l3water verify PASS - " + $summary.Count + " modules (JDK17 + tests)")
  exit 0
} finally {
  Pop-Location
}
