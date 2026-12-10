@echo off
cd /d "%~dp0"
java -jar target\casmec-1.0.0.jar
if errorlevel 1 (
  echo.
  echo CASMEC could not start. Confirm Java 17 is installed and MySQL is running.
  pause
)
