@echo off
setlocal EnableExtensions
REM Ejecutor portatil de migraciones. No imprime variables de entorno.
REM Colocar junto a ce-db-migrate.jar. La configuracion privada esta en
REM ..\backend\application-local.properties salvo que CE_CONFIG_FILE ya exista.
REM Requiere Java 21 en PATH. No usa Maven ni rutas fijas de una maquina.

set "SCRIPT_DIR=%~dp0"
set "JAR=%SCRIPT_DIR%ce-db-migrate.jar"

if not exist "%JAR%" (
  echo No se encontro ce-db-migrate.jar junto al script.
  exit /b 70
)

where java >nul 2>&1
if errorlevel 1 (
  echo No se encontro Java 21 en PATH.
  exit /b 70
)

if not defined CE_CONFIG_FILE set "CE_CONFIG_FILE=%SCRIPT_DIR%..\backend\application-local.properties"
if not defined CE_DB_MIGRATE_LOG set "CE_DB_MIGRATE_LOG=%SCRIPT_DIR%..\logs\db-migrate.log"

java -Dfile.encoding=UTF-8 -jar "%JAR%" %*
set "CODE=%ERRORLEVEL%"
endlocal & exit /b %CODE%
