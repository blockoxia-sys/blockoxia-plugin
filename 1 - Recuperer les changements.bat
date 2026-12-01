@echo off
cd /d "%~dp0"
echo Je recupere les changements de l autre...
git pull --rebase
if errorlevel 1 (echo. & echo PROBLEME : demande a ton Claude de regler le conflit.) else (echo. & echo C est a jour.)
pause
