@echo off
setlocal

cd /d "%~dp0"
call "%~dp0gradlew.bat" :app:assembleRelease --no-configuration-cache %*
set "EXIT_CODE=%ERRORLEVEL%"

if "%EXIT_CODE%"=="0" (
    echo.
    echo Release APK hazir: %~dp0app\build\outputs\apk\release\app-release.apk
) else (
    echo.
    echo Derleme basarisiz oldu. Hata kodu: %EXIT_CODE%
)

pause
endlocal & exit /b %EXIT_CODE%
