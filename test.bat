@echo off
setlocal
cd /d "%~dp0"
if not exist test-build mkdir test-build
type nul > sources.txt
for /r "src" %%F in (*.java) do echo "%%F">>sources.txt
for /r "tests" %%F in (*.java) do echo "%%F">>sources.txt
javac -d test-build @sources.txt
if errorlevel 1 exit /b 1
del sources.txt
java -Djava.awt.headless=true -cp test-build smartparking.ParkingTest
