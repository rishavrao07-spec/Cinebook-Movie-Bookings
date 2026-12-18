@echo off
cd /d "%~dp0"
if not exist out mkdir out
javac -encoding UTF-8 -d out src\CineBookServer.java
if errorlevel 1 exit /b 1
java -cp out CineBookServer
