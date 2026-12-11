@echo off
rem Lance install.ps1 sans modifier la politique d'execution de PowerShell
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0install.ps1" %*
if errorlevel 1 pause
