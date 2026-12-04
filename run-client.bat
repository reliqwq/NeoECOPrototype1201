@echo off
setlocal

rem Launch the Forge 1.20.1 development client for this repository.
rem Double-click this file, or run it from cmd in any directory.

cd /d "%~dp0"
title Neo ECO Prototype 1.20.1 - Dev Client

if not exist "F:\jdk17\bin\java.exe" (
    echo JDK 17 not found at F:\jdk17
    echo Update JAVA_HOME in this script if your JDK 17 lives elsewhere.
    pause
    exit /b 1
)

set "JAVA_HOME=F:\jdk17"
set "PATH=%JAVA_HOME%\bin;%PATH%"
if "%GRADLE_USER_HOME%"=="" set "GRADLE_USER_HOME=F:\gradle-cache"

echo Starting the development client. Log in with your Microsoft account when the launcher asks.

"%JAVA_HOME%\bin\java.exe" -Dorg.gradle.appname=gradlew -classpath "gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain runClient --offline --no-daemon

if errorlevel 1 (
    echo.
    echo The development client failed to start. See the output above.
)

pause
endlocal
