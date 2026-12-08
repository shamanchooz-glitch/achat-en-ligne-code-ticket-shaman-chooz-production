@echo off
setlocal EnableExtensions
chcp 65001 >nul
cd /d "%~dp0"
title Serveur Shaman - telechargement audio / video
set "MODE=%~1"
if "%PORT%"=="" set "PORT=8787"
rem Sur Windows on ecoute seulement sur cet ordinateur (pas de fenetre "Pare-feu" a valider)
if "%HOST%"=="" set "HOST=127.0.0.1"

rem --- 1. Deja demarre ? On ne le lance pas deux fois.
curl -s -m 3 "http://127.0.0.1:%PORT%/api/health" >nul 2>nul
if not errorlevel 1 goto :dejalance

rem --- 2. Outils manquants : installation automatique avec winget (inclus dans Windows 10/11)
call :refreshpath
python --version >nul 2>nul
if errorlevel 1 call :install Python.Python.3.12 "Python 3"
python --version >nul 2>nul
if errorlevel 1 goto :nopython
where ffmpeg >nul 2>nul
if errorlevel 1 call :install Gyan.FFmpeg "ffmpeg"
where deno >nul 2>nul
if errorlevel 1 call :install DenoLand.Deno "Deno pour YouTube"

rem --- 3. Environnement Python + modules (yt-dlp est mis a jour a chaque demarrage)
if not exist ".venv\Scripts\python.exe" python -m venv .venv
if not exist ".venv\Scripts\python.exe" goto :novenv
call ".venv\Scripts\activate.bat"
if /i "%SKIP_PIP%"=="1" goto :startup
python -m pip install -q -U pip
pip install -q -U -r requirements.txt
if errorlevel 1 echo [!] Installation des modules impossible (pas d'internet ?) : on essaie avec ce qui est deja installe.
pip install -q -U -r requirements-optional.txt 2>nul

rem --- 4. Demarrage automatique avec Windows (une seule question, la premiere fois)
:startup
if /i "%MODE%"=="auto" goto :run
set "STARTUPDIR=%APPDATA%\Microsoft\Windows\Start Menu\Programs\Startup"
if exist "%STARTUPDIR%\Shaman-serveur.cmd" goto :run
echo.
echo Lancer ce serveur automatiquement a chaque ouverture de Windows ?
choice /c ON /t 15 /d O /m "O = Oui (recommande) / N = Non"
if errorlevel 2 goto :run
> "%STARTUPDIR%\Shaman-serveur.cmd" echo @echo off
>> "%STARTUPDIR%\Shaman-serveur.cmd" echo start "Serveur Shaman" /min cmd /c ""%~f0" auto"
echo Demarrage automatique active : le serveur se lancera tout seul avec Windows.

rem --- 5. Serveur (se relance tout seul s'il s'arrete)
:run
echo ----------------------------------------------
echo  Serveur pret : http://127.0.0.1:%PORT%
echo  Dans l'application : Admin puis Telechargement audio / video
echo  Laissez cette fenetre ouverte (vous pouvez la reduire).
echo ----------------------------------------------
:loop
python app.py
echo.
echo Le serveur s'est arrete. Redemarrage automatique dans 5 secondes...
timeout /t 5 /nobreak >nul
goto :loop

:dejalance
echo Le serveur tourne deja : http://127.0.0.1:%PORT%
if /i not "%MODE%"=="auto" pause
exit /b 0

:nopython
echo.
echo [!] Python 3 n'est pas utilisable. Si l'installation automatique vient d'avoir lieu,
echo     fermez cette fenetre puis double-cliquez de nouveau sur start.bat.
echo     Sinon installez Python 3 depuis python.org (cochez "Add python.exe to PATH").
if /i not "%MODE%"=="auto" pause
exit /b 1

:novenv
echo [!] Impossible de creer l'environnement Python (.venv).
if /i not "%MODE%"=="auto" pause
exit /b 1

:install
rem %1 = identifiant winget, %2 = nom affiche
where winget >nul 2>nul
if errorlevel 1 goto :nowinget
echo Installation automatique de %~2 ...
winget install -e --id %1 --silent --accept-package-agreements --accept-source-agreements
call :refreshpath
exit /b 0
:nowinget
echo [!] %~2 est manquant et winget est introuvable : installez-le a la main.
exit /b 1

:refreshpath
rem Relit le PATH de Windows (utile juste apres une installation, sans rouvrir la fenetre)
for /f "usebackq delims=" %%P in (`powershell -NoProfile -Command "[Environment]::GetEnvironmentVariable('Path','Machine') + ';' + [Environment]::GetEnvironmentVariable('Path','User')"`) do set "PATH=%%P;%PATH%"
exit /b 0
