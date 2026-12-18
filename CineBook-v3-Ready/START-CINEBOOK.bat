@echo off
setlocal
cd /d "%~dp0"
where javac >nul 2>&1
if errorlevel 1 (
  echo Java JDK 17 or newer is required. Please install the JDK and reopen this window.
  pause
  exit /b 1
)
where java >nul 2>&1
if errorlevel 1 (
  echo Java was not found. Please install Java JDK 17 or newer.
  pause
  exit /b 1
)
if not exist "frontend\dist\index.html" (
  echo Please extract the entire ZIP before running CineBook.
  pause
  exit /b 1
)
set "PORT=8090"
echo CineBook is starting on http://localhost:8090
echo No npm installation is needed. Keep this window open while using the website.
echo Open http://localhost:8090 after the API running message appears.
call "%~dp0backend\start.bat"
echo.
echo CineBook has stopped. If there is an error, send a screenshot of the top of the message.
pause
