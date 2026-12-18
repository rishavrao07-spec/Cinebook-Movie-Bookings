@echo off
setlocal
cd /d "%~dp0"
where java >nul 2>&1
if errorlevel 1 (
  echo Java JDK 17 or newer is required. Install the JDK and reopen this window.
  pause
  exit /b 1
)
where javac >nul 2>&1
if errorlevel 1 (
  echo The Java compiler javac is missing. Install a JDK, not just a JRE.
  pause
  exit /b 1
)
where npm.cmd >nul 2>&1
if errorlevel 1 (
  echo Node.js and npm are required. Install Node.js LTS and reopen this window.
  pause
  exit /b 1
)
if not exist "backend\catalog\movies.tsv" (
  echo Please extract the whole ZIP before running this file.
  pause
  exit /b 1
)
start "CineBook Java backend" cmd /k ""%~dp0backend\start.bat""
start "CineBook React frontend" cmd /k ""%~dp0frontend\start-frontend.bat""
echo.
echo Two separate windows will open. Keep both running.
echo After Vite reports Ready, open http://localhost:5173 in your browser.
echo If a different port appears, open the Local URL printed by Vite.
pause
