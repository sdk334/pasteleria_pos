@echo off
setlocal
if not defined ANDROID_HOME if not defined ANDROID_SDK_ROOT if exist "%LOCALAPPDATA%\Android\Sdk" set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"

if "%~1"=="" (
    call "%~dp0gradlew.bat" -p "%~dp0." :app:assembleDebug
) else (
    call "%~dp0gradlew.bat" -p "%~dp0." %*
)
exit /b %errorlevel%
