@echo off
set SDK_DIR=C:\Users\yuryp\AppData\Local\Android\Sdk
set EMU_DIR=%SDK_DIR%\emulator
set AVDMAN=%SDK_DIR%\cmdline-tools\latest\bin\avdmanager.bat

echo [create_avd] Текущие AVD:
%EMU_DIR%\emulator.exe -list-avds
echo.

echo [create_avd] Пробую создать AVD ScreenshotEmulator (API 34, google_apis, x86_64)…
%AVDMAN% create avd -n ScreenshotEmulator -k "system-images;android-34;google_apis;x86_64" -d pixel_6

echo.
echo [create_avd] Результат:
%EMU_DIR%\emulator.exe -list-avds
