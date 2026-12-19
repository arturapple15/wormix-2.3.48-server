@echo off
chcp 65001 >nul
setlocal EnableExtensions
cd /d "%~dp0"
title Wormix Offline Server - сброс прогресса

if not exist "%~dp0profile.properties" if not exist "%~dp0profiles" if not exist "%~dp0lan-test" (
    echo Сохранений нет — профиль ещё не создан.
    echo.
    pause
    exit /b 0
)

echo Внимание: будут удалены все сохранения — profile.properties, папка profiles
echo с профилями других устройств LAN, тестовый профиль lan-test и лог server.log.
echo Сервер перед сбросом должен быть остановлен.
echo.
set "ANS="
set /p "ANS=Сбросить прогресс? Введите Y для подтверждения: "
if /I not "%ANS%"=="Y" (
    echo Отменено.
    echo.
    pause
    exit /b 0
)
del /Q "%~dp0profile.properties" 2>nul
del /Q "%~dp0server.log" 2>nul
if exist "%~dp0profiles" rmdir /S /Q "%~dp0profiles"
if exist "%~dp0lan-test" rmdir /S /Q "%~dp0lan-test"
echo Готово. При следующем запуске игра начнётся с чистого профиля.
echo.
pause
endlocal
