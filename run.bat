@echo off
REM Build and start PINPOINT (Windows). Needs Java 17 or newer (JDK).
REM lib\ holds MySQL Connector/J, used when db.type=mysql in config\pinpoint.properties.
cd /d "%~dp0"
echo Compiling...
if exist out rmdir /s /q out
dir /s /b src\main\java\*.java > sources.txt
javac -encoding UTF-8 -d out @sources.txt
if errorlevel 1 (
  echo.
  echo Compile failed. Make sure the JDK 17+ is installed and javac is on your PATH.
  del sources.txt
  pause
  exit /b 1
)
del sources.txt
echo Starting PINPOINT on http://localhost:8080
java -cp "out;lib\*" com.pinpoint.PinpointApp .
pause
