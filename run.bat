@echo off
rem Abre o Bloco de notas (arquivo executavel unico BlocoDeNotas.jar).
rem Uso: run.bat [caminho\do\arquivo.md]
setlocal
cd /d "%~dp0"

if not exist BlocoDeNotas.jar (
    call "%~dp0build.bat"
    if errorlevel 1 exit /b 1
)

start "" javaw -jar BlocoDeNotas.jar %*
endlocal
