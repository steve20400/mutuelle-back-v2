@echo off
rem Lance installer.ps1 sans modifier la politique d'execution de PowerShell
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0installer.ps1" %*
if errorlevel 1 pause
