@echo off
cd /d "%~dp0"
git add -A
set /p MSG=En une phrase, qu est-ce qui change pour le joueur ? 
git commit -m "%MSG%"
git pull --rebase
if errorlevel 1 (echo. & echo PROBLEME : demande a ton Claude de regler le conflit. & pause & exit /b)
git push
if errorlevel 1 (echo. & echo PROBLEME pour envoyer : demande a ton Claude.) else (echo. & echo Envoye ! L autre peut le recuperer.)
pause
