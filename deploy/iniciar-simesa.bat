@echo off
rem =====================================================================
rem SIMESA - Inicio del servidor LAN offline (perfil prod).
rem Ejecutar desde el directorio deploy/ (donde vive este archivo).
rem Requisito: Java 21 (JDK o JRE) en el PATH.
rem =====================================================================
java -jar simesa.jar --spring.profiles.active=prod
pause
