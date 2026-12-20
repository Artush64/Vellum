@echo off
title Build VellumBridge.exe
where pyinstaller >nul 2>nul
if %errorlevel% neq 0 (
    echo Installing PyInstaller...
    pip install pyinstaller
)
pyinstaller --onefile --name VellumBridge "%~dp0vellum_bridge.py"
echo Built dist\VellumBridge.exe
pause