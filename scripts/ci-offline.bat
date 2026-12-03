@echo off
set "L3_ENV_BAT=%~dp0env.bat"
if exist "%L3_ENV_BAT%" (call "%L3_ENV_BAT%") else (echo [warn] scripts\env.bat not found - relying on the caller's environment.)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0ci-offline.ps1" %*
exit /b %ERRORLEVEL%
