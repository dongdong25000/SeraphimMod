@echo off
setlocal
cd /d "%~dp0"
set "GRADLE_VERSION=8.12"
set "GRADLE_HOME=%CD%\.tools\gradle-%GRADLE_VERSION%"
set "GRADLE_BAT=%GRADLE_HOME%\bin\gradle.bat"
if not exist "%GRADLE_BAT%" (
  echo First run build_windows.bat to download Gradle and resolve project dependencies.
  pause
  exit /b 1
)
call "%GRADLE_BAT%" --no-daemon runClient
pause
