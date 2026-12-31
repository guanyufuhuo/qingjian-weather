@echo off
chcp 65001 >nul
cd /d "%~dp0.."
python scripts\update_github.py %*
if errorlevel 1 (
  echo.
  echo Update failed. Check git authentication and remote settings.
  pause
)
