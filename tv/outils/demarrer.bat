@echo off
cd /d "%~dp0"
where node >nul 2>nul || (echo Installez Node.js depuis https://nodejs.org puis recommencez. & pause & exit /b)
start "" http://localhost:8080
node serveur.mjs
pause
