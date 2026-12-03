@echo off
setlocal enabledelayedexpansion
set "PORT=%~1"
if "%PORT%"=="" set /p PORT=port to stop:
if "%PORT%"=="" (
  echo [FAIL] no port given.  usage: stop-port.bat ^<port^>
  exit /b 1
)

set "N=0"
set "LAST="
for /f "tokens=5" %%I in ('netstat -ano ^| findstr ":%PORT% " ^| findstr "LISTENING"') do (
  if not "%%I"=="!LAST!" (
    echo   [KILL] port %PORT%   pid %%I
    taskkill /PID %%I /F >nul 2>&1
    set /a N+=1
    set "LAST=%%I"
  )
)
if "!N!"=="0" (
  echo [SKIP] nothing is listening on port %PORT%
  exit /b 0
)
echo [DONE] stopped %N% listener^(s^) on port %PORT%
exit /b 0
