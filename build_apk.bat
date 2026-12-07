@echo off
chcp 65001 >nul
cd /d "%~dp0"

for /f "delims=" %%i in ('where java') do (
    set "JAVA_EXE=%%i"
    goto :found_java
)
:found_java
for %%i in ("%JAVA_EXE%") do set "JAVA_BIN=%%~dpi"
for %%i in ("%JAVA_BIN%..") do set "JAVA_HOME=%%~fi"

set "GRADLE_BAT=%LOCALAPPDATA%\Android\gradle-8.11.1\bin\gradle.bat"
if not exist "%GRADLE_BAT%" (
    echo [错误] 未找到 Gradle 8.11.1：%GRADLE_BAT%
    pause
    exit /b 1
)

echo 使用 JDK：%JAVA_HOME%
call "%GRADLE_BAT%" testDebugUnitTest assembleRelease --no-daemon
if %errorlevel% neq 0 (
    echo [错误] 编译失败！
    pause
    exit /b 1
)

if not exist dist mkdir dist
copy /Y "app\build\outputs\apk\release\app-release.apk" "dist\GalaxyPortal-v1.1.0.apk" >nul
echo.
echo ==================================================
echo   编译成功！APK 位于：dist\GalaxyPortal-v1.1.0.apk
echo ==================================================
pause
