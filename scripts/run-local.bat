@echo off
rem Usage : scripts\run-local.bat <mode>      (5 philosophes)
setlocal enabledelayedexpansion
set MODE=%1
if "%MODE%"=="" set MODE=spoiled
cd /d "%~dp0.."
call mvn -q -DskipTests package
start "monitor" java -jar monitor-service\target\monitor-service.jar --server.port=8090 --monitor.philosophers=5
start "supervisor" java -jar supervisor-service\target\supervisor-service.jar --supervisor.forks=5
for /L %%i in (0,1,4) do (
  set /a PORT=8100+%%i
  start "philosopher-%%i" java -jar philosopher-service\target\philosopher-service.jar --server.port=!PORT! --philosopher.id=%%i --philosopher.count=5 --philosopher.mode=%MODE%
)
echo Tableau de bord : http://localhost:8090
