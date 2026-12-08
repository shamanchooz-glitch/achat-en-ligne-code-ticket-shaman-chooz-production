@echo off
chcp 65001 >nul
cd /d "%~dp0"
where python >nul 2>nul || (echo Installez Python 3 depuis python.org ^(cochez "Add to PATH"^) puis relancez. & pause & exit /b 1)
where ffmpeg >nul 2>nul || echo ATTENTION : ffmpeg manquant. Ouvrez un terminal et tapez : winget install ffmpeg
where deno >nul 2>nul || echo ATTENTION : Deno manquant, YouTube peut ne pas marcher. Tapez : winget install DenoLand.Deno
if not exist .venv python -m venv .venv
call .venv\Scripts\activate
python -m pip install -q -U pip
pip install -q -U -r requirements.txt
pip install -q -U -r requirements-optional.txt 2>nul
if "%PORT%"=="" set PORT=8787
echo ----------------------------------------------
echo  Serveur pret : http://127.0.0.1:%PORT%
echo  Dans l'application : Admin ^> Telechargement audio / video
echo ----------------------------------------------
python app.py
pause
