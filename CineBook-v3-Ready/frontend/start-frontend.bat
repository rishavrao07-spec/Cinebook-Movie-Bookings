@echo off
setlocal
cd /d "%~dp0"
if not exist "node_modules\vite\bin\vite.js" (
  echo Installing React and Vite dependencies...
  call npm.cmd ci
  if errorlevel 1 (
    echo Dependency install failed. Check your internet connection and try again.
    exit /b 1
  )
)
call npm.cmd run dev
