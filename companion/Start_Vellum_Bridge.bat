@echo off
title Vellum Bridge — Archicad & Watch-Folder Sync
echo ====================================================
echo   Vellum Bridge Companion (Live Archicad + Sync)
echo ====================================================
where py >nul 2>nul
if %errorlevel%==0 (
    py -3 "%~dp0vellum_bridge.py" %*
    goto :end
)
where python >nul 2>nul
if %errorlevel%==0 (
    python "%~dp0vellum_bridge.py" %*
    goto :end
)
for /d %%P in ("%LOCALAPPDATA%\Programs\Python\Python3*") do (
    if exist "%%~fP\python.exe" (
        "%%~fP\python.exe" "%~dp0vellum_bridge.py" %*
        goto :end
    )
)
echo [!] Python 3 was not found. Install Python 3 from python.org or Microsoft Store,
echo     or run build_windows_exe.bat on a build PC to share a standalone .exe.
pause
:end
