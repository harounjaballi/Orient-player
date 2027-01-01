@echo off
cd /d "%~dp0"
where node >nul 2>nul || (echo Installez Node.js depuis https://nodejs.org puis recommencez. & pause & exit /b)
node serveur.mjs 8080 ouvrir
pause
