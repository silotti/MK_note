@echo off
rem Compila o Bloco de notas e gera o arquivo executavel unico.
rem   build\classes            classes compiladas
rem   BlocoDeNotas.jar         arquivo unico: java -jar BlocoDeNotas.jar
setlocal
cd /d "%~dp0"

rem A ferramenta "jar" nem sempre esta no PATH; procura no JAVA_HOME e em Program Files.
set "JAR_TOOL="
where jar >nul 2>&1 && set "JAR_TOOL=jar"
if not defined JAR_TOOL if exist "%JAVA_HOME%\bin\jar.exe" set "JAR_TOOL=%JAVA_HOME%\bin\jar.exe"
if not defined JAR_TOOL for /d %%D in ("C:\Program Files\Java\jdk-*") do if exist "%%~fD\bin\jar.exe" set "JAR_TOOL=%%~fD\bin\jar.exe"
if not defined JAR_TOOL (
    echo Nao encontrei a ferramenta "jar" do JDK. Defina JAVA_HOME ou adicione o bin do JDK ao PATH.
    exit /b 1
)

if not exist build\classes mkdir build\classes

echo Compilando...
javac --release 17 -encoding UTF-8 -d build\classes src\mk\note\*.java
if errorlevel 1 goto :erro

echo Montando BlocoDeNotas.jar...
"%JAR_TOOL%" --create --file BlocoDeNotas.jar --main-class mk.note.NotepadApp -C build\classes mk
if errorlevel 1 goto :erro
echo.
echo Compilado com sucesso:
echo   classes:    build\classes
echo   executavel: BlocoDeNotas.jar  (java -jar BlocoDeNotas.jar arquivo.md)
exit /b 0

:erro
echo.
echo Falha na compilacao.
exit /b 1
