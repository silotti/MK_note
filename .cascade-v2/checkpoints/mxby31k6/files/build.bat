@echo off
rem Compila o Bloco de notas em Java para a pasta .\build
setlocal
cd /d "%~dp0"

if not exist build mkdir build

javac -encoding UTF-8 -d build src\mk\note\*.java
if errorlevel 1 (
    echo.
    echo Falha na compilacao.
    exit /b 1
)

echo Compilado com sucesso em .\build
endlocal
