@echo off
setlocal
cd /d "%~dp0"
set "GRADLE_VERSION=8.12"
set "GRADLE_HOME=%CD%\.tools\gradle-%GRADLE_VERSION%"
set "GRADLE_BAT=%GRADLE_HOME%\bin\gradle.bat"

where java >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Java 21 was not found. Install JDK 21 first.
  pause
  exit /b 1
)

if not exist "%GRADLE_BAT%" (
  echo Downloading Gradle %GRADLE_VERSION% from the official Gradle distribution service...
  if not exist .tools mkdir .tools
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; Invoke-WebRequest 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile '.tools\gradle.zip'; Expand-Archive -Path '.tools\gradle.zip' -DestinationPath '.tools' -Force; Remove-Item '.tools\gradle.zip' -Force"
  if errorlevel 1 (
    echo [ERROR] Gradle download failed. Check your network and retry.
    pause
    exit /b 1
  )
)

call "%GRADLE_BAT%" --no-daemon build
if errorlevel 1 (
  echo.
  echo [BUILD FAILED] Copy the last 40 lines above and send them to ChatGPT.
) else (
  echo.
  echo [BUILD OK] Output: build\libs\seraphim-0.1.0.jar
)
pause
