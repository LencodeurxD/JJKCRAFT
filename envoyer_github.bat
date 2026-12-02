@echo off
chcp 65001 >nul
title Envoyer JJKCRAFT sur GitHub
cd /d "%~dp0"

where git >nul 2>nul
if errorlevel 1 (
    echo Git n'est pas installe ou introuvable.
    pause
    exit /b 1
)

if not exist ".git" (
    echo Ce dossier n'est pas un depot Git. Place ce fichier a la racine du projet, a cote de "src".
    pause
    exit /b 1
)

echo.
echo === Fichiers modifies ===
git status --short
echo.

git add -A
git diff --cached --quiet
if not errorlevel 1 (
    echo Rien de nouveau a envoyer.
    pause
    exit /b 0
)

set "MSG="
set /p MSG=Message du commit (Entree = date et heure) : 
if "%MSG%"=="" set "MSG=Mise a jour %date% %time:~0,5%"

git commit -m "%MSG%"
if errorlevel 1 (
    echo.
    echo Le commit a echoue. Lis le message ci-dessus.
    pause
    exit /b 1
)

git push origin main
if errorlevel 1 (
    echo.
    echo L'envoi a echoue. Copie le message ci-dessus et envoie-le moi.
    pause
    exit /b 1
)

echo.
echo === Termine : tout est sur GitHub ===
pause
