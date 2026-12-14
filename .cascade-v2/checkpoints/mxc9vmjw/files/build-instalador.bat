@echo off
rem Gera o instalador do MK_note em um unico arquivo executavel:
rem   dist-instalador\Instalador-MK_note.exe
rem Requer o compilador C# do .NET Framework (csc.exe), presente no Windows.
setlocal
cd /d "%~dp0"

set "CSC=%WINDIR%\Microsoft.NET\Framework64\v4.0.30319\csc.exe"
if not exist "%CSC%" set "CSC=%WINDIR%\Microsoft.NET\Framework\v4.0.30319\csc.exe"
if not exist "%CSC%" (
    echo Nao encontrei o compilador C# do .NET Framework ^(csc.exe^).
    exit /b 1
)

rem sempre recompila MK_note.java para o instalador embutir o jar atual
echo Compilando o aplicativo antes de embutir no instalador...
call "%~dp0build.bat"
if errorlevel 1 exit /b 1

if not exist dist-instalador\build mkdir dist-instalador\build

echo [1/3] Gerando icone...
powershell -NoProfile -ExecutionPolicy Bypass -File installer\gerar-icone.ps1 dist-instalador\build\mk_note.ico
if errorlevel 1 goto :erro

echo [2/3] Compilando o iniciador MK_note.exe...
"%CSC%" /nologo /target:winexe /platform:anycpu /optimize+ /win32icon:dist-instalador\build\mk_note.ico /out:dist-instalador\build\MK_note.exe /r:System.dll /r:System.Windows.Forms.dll installer\MK_note.cs
if errorlevel 1 goto :erro

echo [3/3] Compilando o Instalador-MK_note.exe (com recursos embutidos)...
"%CSC%" /nologo /target:exe /platform:anycpu /optimize+ /win32icon:dist-instalador\build\mk_note.ico /out:dist-instalador\Instalador-MK_note.exe /resource:dist-instalador\build\MK_note.exe,MK_note.exe /resource:BlocoDeNotas.jar,BlocoDeNotas.jar /resource:dist-instalador\build\mk_note.ico,mk_note.ico installer\Instalador.cs
if errorlevel 1 goto :erro

echo.
echo Pronto:
echo   dist-instalador\Instalador-MK_note.exe   (arquivo unico: instalador + app embutidos)
echo.
echo Execute para instalar:  dist-instalador\Instalador-MK_note.exe
echo Simular sem alterar:    dist-instalador\Instalador-MK_note.exe /dry-run
exit /b 0

:erro
echo.
echo Falha ao gerar o instalador.
exit /b 1
