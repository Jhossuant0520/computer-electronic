@echo off
setlocal
REM Ejecuta el asistente desde su carpeta de instalación.
REM Estructura esperada:
REM   computer-electronic-bootstrap-desktop.jar
REM   backend\computer-electronic-0.0.1-SNAPSHOT.jar
REM   backend\application-local.properties
REM   logs\

cd /d "%~dp0.."
if exist "computer-electronic-bootstrap-desktop.jar" (
  set "DESKTOP_JAR=computer-electronic-bootstrap-desktop.jar"
) else if exist "target\computer-electronic-bootstrap-desktop.jar" (
  set "DESKTOP_JAR=target\computer-electronic-bootstrap-desktop.jar"
) else (
  echo No se encontro computer-electronic-bootstrap-desktop.jar
  exit /b 1
)

set "CE_BOOTSTRAP_HOME=%CD%"
java -Dce.bootstrap.home="%CE_BOOTSTRAP_HOME%" -jar "%DESKTOP_JAR%"
endlocal
