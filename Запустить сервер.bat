@echo off
chcp 65001 >nul
setlocal EnableExtensions
cd /d "%~dp0"
title Wormix Offline Server

set "JAVA_EXE=%~dp0tools\jdk\bin\java.exe"
if exist "%JAVA_EXE%" goto :java_found
where java >nul 2>nul
if errorlevel 1 (
    echo [ОШИБКА] Java не найдена.
    echo Установите Java 8 или новее: https://adoptium.net/
    echo Или восстановите папку tools\jdk рядом со скриптом.
    echo.
    pause
    exit /b 1
)
set "JAVA_EXE=java"
:java_found

if not exist "%~dp0wormix-server.jar" (
    echo [ОШИБКА] Не найден файл wormix-server.jar рядом со скриптом.
    echo Скопируйте папку "Вормикс сервер" целиком.
    echo.
    pause
    exit /b 1
)

netstat -ano | findstr /C:"0.0.0.0:18080" >nul 2>nul
if not errorlevel 1 (
    echo [ВНИМАНИЕ] Порт 18080 уже занят — возможно, сервер уже запущен.
    echo Закройте старое окно сервера или завершите процесс java и повторите запуск.
    echo.
    pause
    exit /b 1
)

echo ============================================
echo   Wormix Offline Server - запуск
echo ============================================
echo Адрес:   0.0.0.0:18080 — HTTP + PvP, 60502 — PvP, 5190 — Flash policy
echo Лог:     "%~dp0server.log"
echo Профиль: "%~dp0profile.properties" — создастся при первом сохранении
echo Другие устройства LAN получают свои профили в "%~dp0profiles\"
echo Остановка: закройте это окно или нажмите Ctrl+C
echo.
"%JAVA_EXE%" -jar "%~dp0wormix-server.jar" --host 0.0.0.0 --port 18080 --log "%~dp0server.log" --profile "%~dp0profile.properties"
set "RC=%ERRORLEVEL%"
if not "%RC%"=="0" (
    echo.
    echo Сервер завершился с кодом %RC%. Смотрите сообщения выше и server.log.
    pause
)
endlocal
