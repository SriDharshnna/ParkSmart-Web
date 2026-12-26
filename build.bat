@echo off
setlocal
cd /d "%~dp0"
if not exist build mkdir build
type nul > sources.txt
for /r "src" %%F in (*.java) do echo "%%F">>sources.txt
javac -d build @sources.txt
if errorlevel 1 exit /b 1
del sources.txt
jar --create --file ParkSmart.jar --main-class smartparking.Main -C build smartparking
