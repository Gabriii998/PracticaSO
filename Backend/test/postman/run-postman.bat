@echo off
setlocal EnableExtensions

rem Complete Postman batch (test/TEST.md):
rem   1. redeploys the backend; drop-and-create recreates an empty schema,
rem   2. the collection's first request loads install.jsp once,
rem   3. runs every request in order and exits non-zero if any assertion fails.
rem Usage: test\postman\run-postman.bat [--no-deploy]
rem   --no-deploy only works right after a fresh deployment (install.jsp not loaded yet).

set "HERE=%~dp0"
set "BACKEND=%HERE%..\.."
set "SOB_NO_BROWSER=1"

if /i not "%~1"=="--no-deploy" (
    call "%BACKEND%\run-backend.bat"
    if errorlevel 1 (
        echo ERROR: deployment failed, the collection was not run.
        exit /b 1
    )
)

where postman >nul 2>nul
if errorlevel 1 (
    echo ERROR: Postman CLI not found. Install it with: npm install -g postman-cli
    exit /b 1
)

set "REPORT_DIR=%BACKEND%\build\test\results\postman"
if not exist "%REPORT_DIR%" mkdir "%REPORT_DIR%"

rem --no-report-events keeps the run local: no results are sent to Postman's cloud.
call postman collection run "%HERE%Homework1.postman_collection.json" ^
    -e "%HERE%Homework1.local.postman_environment.json" ^
    --no-report-events ^
    --output "%REPORT_DIR%"
set "RESULT=%ERRORLEVEL%"
if not "%RESULT%"=="0" echo Postman collection FAILED (exit code %RESULT%).
exit /b %RESULT%
