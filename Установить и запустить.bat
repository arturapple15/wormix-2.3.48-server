@echo off
chcp 65001 >nul
setlocal EnableExtensions
cd /d "%~dp0"
title Wormix Offline Server - установка и запуск

echo ============================================
echo   Wormix Offline Server - установка и запуск
echo ============================================
echo.

set "JAVA_EXE=%~dp0tools\jdk\bin\java.exe"
if exist "%JAVA_EXE%" goto :java_found
where java >nul 2>nul
if errorlevel 1 (
    echo [1/2] Java не найдена.
    echo       Открываю страницу загрузки Java 8+ — Eclipse Temurin.
    echo       Скачайте и установите Java, затем снова запустите этот файл.
    start "" "https://adoptium.net/temurin/releases/?os=windows&arch=x64&package=jdk&version=8"
    echo.
    pause
    exit /b 1
)
set "JAVA_EXE=java"
:java_found
echo [1/2] Java найдена:
"%JAVA_EXE%" -version 2>&1 | findstr /R /C:"version" /C:"openjdk" /C:"runtime"
echo.

if not exist "%~dp0wormix-server.jar" (
    echo [ОШИБКА] Не найден wormix-server.jar рядом со скриптом.
    echo Скопируйте папку "Вормикс сервер" целиком.
    echo.
    pause
    exit /b 1
)

echo [2/2] Запуск сервера...
echo.
call "%~dp0Запустить сервер.bat"
endlocal
