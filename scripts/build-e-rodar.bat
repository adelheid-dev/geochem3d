@echo off
REM Fases 2-5 em sequencia: testes, stress, console, servidor.
cd /d "%~dp0..\backend" || exit /b 1
call mvn -B package || exit /b 1
call mvn -B test -Pstress || exit /b 1
java -jar target\geochem3d.jar --console 365 || exit /b 1
echo Abrindo servidor em http://localhost:7070 (Ctrl+C para sair)
java -jar target\geochem3d.jar --autostart --frontend ..\frontend
