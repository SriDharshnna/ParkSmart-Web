@echo off
cd /d "%~dp0"
java -jar ParkSmart.jar
if errorlevel 1 pause
