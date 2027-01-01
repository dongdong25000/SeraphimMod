@echo off
setlocal EnableExtensions
cd /d "%~dp0"
set "GRADLE_VERSION=8.12"
set "GRADLE_BAT=%~dp0.tools\gradle-%GRADLE_VERSION%\bin\gradle.bat"
set "LOG=%~dp0gradle-diagnose.log"

if not exist "%GRADLE_BAT%" (
  echo [ERROR] Cannot find the project's Gradle %GRADLE_VERSION% at:
  echo %GRADLE_BAT%
  echo Please run this file from the SeraphimMod project folder after the original build script downloaded Gradle.
  pause
  exit /b 1
)

> "%LOG%" echo ===== SeraphimMod Gradle diagnostic =====
>> "%LOG%" echo Date: %DATE% %TIME%
>> "%LOG%" echo Project: %CD%
>> "%LOG%" echo JAVA_HOME=%JAVA_HOME%
>> "%LOG%" echo.
>> "%LOG%" echo ===== Java on PATH =====
where java >> "%LOG%" 2>&1
java -version >> "%LOG%" 2>&1
>> "%LOG%" echo.
>> "%LOG%" echo ===== Gradle version =====
call "%GRADLE_BAT%" --version >> "%LOG%" 2>&1
>> "%LOG%" echo.
>> "%LOG%" echo ===== Stop old Gradle daemons =====
call "%GRADLE_BAT%" --stop >> "%LOG%" 2>&1
>> "%LOG%" echo.
>> "%LOG%" echo ===== Resolve build plugins only (help task) =====
call "%GRADLE_BAT%" --no-daemon --refresh-dependencies help --info --stacktrace >> "%LOG%" 2>&1
set "RESULT=%ERRORLEVEL%"
>> "%LOG%" echo.
>> "%LOG%" echo ===== Exit code: %RESULT% =====

echo.
echo Diagnostic finished. Full log saved to:
echo %LOG%
echo.
if "%RESULT%"=="0" (
  echo [SUCCESS] Gradle resolved the build configuration. Next we can try the full build.
) else (
  echo [FAILED] Please send gradle-diagnose.log to ChatGPT.
)
echo.
pause
exit /b %RESULT%
