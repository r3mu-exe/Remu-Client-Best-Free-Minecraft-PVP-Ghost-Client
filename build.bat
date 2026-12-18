@echo off
cd /d "%~dp0"
call gradlew.bat clean build
exit /b %errorlevel%
