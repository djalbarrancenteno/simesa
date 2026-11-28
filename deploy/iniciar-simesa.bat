@echo off
rem =====================================================================
rem SIMESA - Inicio del servidor LAN offline (perfil prod).
rem Ejecutar desde el directorio deploy/ (donde vive este archivo).
rem Requisito: Java 21 (JDK o JRE) en el PATH.
rem =====================================================================
setlocal

rem --- Secreto JWT (hallazgo C-1 de la auditoria de seguridad): se genera
rem --- UNA sola vez con PowerShell (32 bytes aleatorios con RNG criptografico,
rem --- en Base64) y se persiste en data\.jwt-secret. Si se pierde o borra,
rem --- se regenera al reiniciar (las sesiones emitidas quedan invalidadas).
rem --- El secreto NUNCA se imprime en pantalla: via solo como variable de
rem --- entorno JWT_SECRET del proceso java.
set "JWT_SECRET_FILE=%~dp0data\.jwt-secret"
if not exist "%JWT_SECRET_FILE%" (
    if not exist "%~dp0data" mkdir "%~dp0data" >nul 2>&1
    powershell -NoProfile -Command "$b = New-Object byte[] 32; (New-Object System.Security.Cryptography.RNGCryptoServiceProvider).GetBytes($b); [System.IO.File]::WriteAllText('%JWT_SECRET_FILE%', [System.Convert]::ToBase64String($b))"
)

rem --- Leer el secreto persistido y exportarlo al proceso java (sin mostrarlo).
if exist "%JWT_SECRET_FILE%" (
    for /f "usebackq delims=" %%S in (`type "%JWT_SECRET_FILE%"`) do set "JWT_SECRET=%%S"
)

java -jar simesa.jar --spring.profiles.active=prod

endlocal
pause
