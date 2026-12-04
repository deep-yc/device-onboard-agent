@echo off
setlocal
if exist out rmdir /s /q out
mkdir out
if exist sources.txt del sources.txt
dir /s /b src\*.java > sources.txt
javac --release 21 -encoding UTF-8 -d out @sources.txt
if errorlevel 1 goto fail
del sources.txt
echo Build OK -^> out\
exit /b 0
:fail
del sources.txt
echo Build FAILED
exit /b 1