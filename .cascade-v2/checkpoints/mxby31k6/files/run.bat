@echo off
rem Compila (se necessario) e abre o Bloco de notas.
rem Uso: run.bat [caminho\do\arquivo.md]
setlocal
cd /d "%~dp0"

if not exist build\mk\note\NotepadApp.class (
    call build.bat
    if errorlevel 1 exit /b 1
)

start "" javaw -cp build mk.note.NotepadApp %*
endlocal
