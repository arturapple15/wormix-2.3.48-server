@echo off
chcp 65001 >nul
setlocal EnableExtensions
cd /d "%~dp0"
title Wormix Offline Server - LAN тест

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
echo   Wormix Offline Server - LAN тест
echo ============================================
echo Режим --lan-test: уровень 30, все одиночные боссы пройдены и доступны для повтора,
echo кооп-боссы 101..105 доступны, супербоссы доступны, ожидания до следующего дня нет.
echo Адрес:   0.0.0.0:18080 — HTTP + PvP, 60502 — PvP, 5190 — Flash policy
echo Профили: "%~dp0lan-test\profile.properties" и "%~dp0lan-test\profiles\..." — создаются автоматически
echo Лог:     "%~dp0lan-test\server.log"
echo Остановка: закройте это окно или нажмите Ctrl+C
echo.
if not exist "%~dp0lan-test" mkdir "%~dp0lan-test"
"%JAVA_EXE%" -jar "%~dp0wormix-server.jar" --host 0.0.0.0 --port 18080 --log "%~dp0lan-test\server.log" --profile "%~dp0lan-test\profile.properties" --lan-test
set "RC=%ERRORLEVEL%"
if not "%RC%"=="0" (
    echo.
    echo Сервер завершился с кодом %RC%. Смотрите сообщения выше и lan-test\server.log.
    pause
)
endlocal
