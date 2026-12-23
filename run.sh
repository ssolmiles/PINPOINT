#!/usr/bin/env sh
# Build and start PINPOINT (macOS / Linux). Needs Java 17 or newer (JDK).
# lib/ holds MySQL Connector/J, used when db.type=mysql in config/pinpoint.properties.
set -e
cd "$(dirname "$0")"
echo "Compiling..."
rm -rf out
javac -encoding UTF-8 -d out $(find src/main/java -name "*.java")
echo "Starting PINPOINT on http://localhost:8080"
java -cp "out:lib/*" com.pinpoint.PinpointApp .
