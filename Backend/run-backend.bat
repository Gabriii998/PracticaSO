@echo off
setlocal EnableExtensions

rem Starts Derby and GlassFish, creates the database if needed, and deploys this project.
set "PROJECT_DIR=%~dp0"
if not defined DERBY_HOME set "DERBY_HOME=%USERPROFILE%\AppData\Roaming\NetBeans\Derby"
set "DB_NAME=sob_grup_65"
set "DB_USER=root"
set "DB_PASSWORD=root"
set "DOMAIN_NAME=glassfish6"

if not defined JAVA_HOME (
    for /f "delims=" %%J in ('where java 2^>nul') do if not defined JAVA_EXE set "JAVA_EXE=%%J"
) else (
    set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
)
if not defined JAVA_EXE (
    echo ERROR: No se ha encontrado Java. Configura JAVA_HOME o anadelo al PATH.
    exit /b 1
)
for %%J in ("%JAVA_EXE%") do set "JAVA_BIN=%%~dpJ"

if not defined GLASSFISH_HOME (
    for /f "delims=" %%G in ('where asadmin.bat 2^>nul') do call :try-glassfish "%%G"
)
if not defined GLASSFISH_HOME for %%G in (
    "%USERPROFILE%\glassfish6"
    "%USERPROFILE%\glassfish-6.2.1\glassfish6"
    "%USERPROFILE%\Desktop\glassfish6"
    "%USERPROFILE%\Desktop\glassfish-6.2.1\glassfish6"
    "%ProgramFiles%\glassfish6"
    "%ProgramFiles%\glassfish-6.2.1\glassfish6"
    "%ProgramFiles%\Eclipse GlassFish\glassfish6"
) do call :try-glassfish "%%~fG"
if not defined GLASSFISH_HOME (
    echo Buscando GlassFish dentro de %USERPROFILE%...
    for /f "delims=" %%G in ('where /r "%USERPROFILE%" asadmin.bat 2^>nul') do call :try-glassfish "%%G"
)
if not defined GLASSFISH_HOME (
    echo ERROR: No se ha encontrado GlassFish.
    echo Puedes definir GLASSFISH_HOME antes de ejecutar este archivo.
    exit /b 1
)
for %%G in ("%GLASSFISH_HOME%") do set "GLASSFISH_HOME=%%~fG"
set "ASADMIN=%GLASSFISH_HOME%\glassfish\bin\asadmin.bat"
set "DERBY_BIN=%GLASSFISH_HOME%\javadb\bin"

if not exist "%ASADMIN%" (
    echo ERROR: No existe "%ASADMIN%".
    exit /b 1
)
if not exist "%DERBY_BIN%\NetworkServerControl.bat" (
    echo ERROR: No se han encontrado las herramientas Derby en "%DERBY_BIN%".
    exit /b 1
)

set "ANT_CMD="
if exist "%ANT_HOME%\bin\ant.bat" set "ANT_CMD=%ANT_HOME%\bin\ant.bat"
if not defined ANT_CMD if exist "%ProgramFiles%\NetBeans-18\netbeans\extide\ant\bin\ant.bat" set "ANT_CMD=%ProgramFiles%\NetBeans-18\netbeans\extide\ant\bin\ant.bat"
if not defined ANT_CMD if exist "%ProgramFiles%\NetBeans-19\netbeans\extide\ant\bin\ant.bat" set "ANT_CMD=%ProgramFiles%\NetBeans-19\netbeans\extide\ant\bin\ant.bat"
if not defined ANT_CMD for /f "delims=" %%A in ('where ant.bat 2^>nul') do if not defined ANT_CMD set "ANT_CMD=%%A"
if not defined ANT_CMD (
    echo ERROR: No se ha encontrado Ant. Instala NetBeans o configura ANT_HOME.
    exit /b 1
)

echo.
echo === Rutas detectadas ===
echo Proyecto:   %PROJECT_DIR%
echo Java:       %JAVA_EXE%
echo GlassFish:  %GLASSFISH_HOME%
echo Derby:      %DERBY_BIN%
echo Ant:        %ANT_CMD%
echo Base datos: %DERBY_HOME%\%DB_NAME%
echo.

if not exist "%DERBY_HOME%" mkdir "%DERBY_HOME%"
echo === Comprobando Derby en el puerto 1527 ===
netstat -ano | findstr /R /C:":1527 .*LISTENING" >nul
if errorlevel 1 (
    echo Arrancando Derby...
    rem Java is launched directly: nested quotes in "cmd /c" broke this line, and
    rem "timeout" fails without an interactive console (automated test runs).
    start "Derby" /b "%JAVA_EXE%" -Dderby.system.home="%DERBY_HOME%" -cp "%DERBY_BIN%\..\lib\*" org.apache.derby.drda.NetworkServerControl start -h localhost -p 1527
    ping -n 6 127.0.0.1 >nul
) else (
    echo Derby ya estaba iniciado.
)

echo === Creando la base de datos si no existe ===
set "IJ_FILE=%TEMP%\sob-create-sob_grup_65-%RANDOM%.sql"
> "%IJ_FILE%" echo connect 'jdbc:derby://localhost:1527/%DB_NAME%;create=true;user=%DB_USER%;password=%DB_PASSWORD%';
>>"%IJ_FILE%" echo exit;
set "DERBY_CP=%DERBY_BIN%\..\lib\*"
"%JAVA_EXE%" -Dderby.system.home="%DERBY_HOME%" -cp "%DERBY_CP%" org.apache.derby.tools.ij "%IJ_FILE%"
set "IJ_ERROR=%ERRORLEVEL%"
del /q "%IJ_FILE%" >nul 2>nul
if not "%IJ_ERROR%"=="0" (
    echo ERROR: No se pudo crear o comprobar la base de datos.
    exit /b %IJ_ERROR%
)

echo === Arrancando GlassFish ===
call "%ASADMIN%" start-domain "%DOMAIN_NAME%" >nul 2>&1
if errorlevel 1 echo GlassFish ya estaba iniciado o requiere una revision manual.

echo === Compilando y desplegando ===
pushd "%PROJECT_DIR%"
rem NetBeans "run" opens a browser on the app; automated runs must not.
set "ANT_BROWSER="
if defined SOB_NO_BROWSER set "ANT_BROWSER=-Ddisplay.browser=false"
call "%ANT_CMD%" -f "%PROJECT_DIR%build.xml" %ANT_BROWSER% clean run
set "BUILD_ERROR=%ERRORLEVEL%"
popd
if not "%BUILD_ERROR%"=="0" (
    echo ERROR: El despliegue ha fallado.
    exit /b %BUILD_ERROR%
)

echo.
echo Despliegue correcto.
echo Abre install.jsp una sola vez para cargar los datos iniciales:
echo http://localhost:8080/Homework1/install.jsp
rem SOB_NO_BROWSER=1 is set by the automated test runner.
if not defined SOB_NO_BROWSER start "" "http://localhost:8080/Homework1/"
endlocal
exit /b 0

:try-glassfish
if defined GLASSFISH_HOME exit /b 0
for %%H in ("%~dp1..\..") do if exist "%%~fH\glassfish\bin\asadmin.bat" set "GLASSFISH_HOME=%%~fH"
exit /b 0
