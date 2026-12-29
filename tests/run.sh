#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
D=$(mktemp -d)
trap 'rm -rf "$D"' EXIT
javac -encoding UTF-8 -d "$D" app/src/main/java/com/infend/gtamodmanager/ModEngine.java tests/EngineTest.java
java -cp "$D" com.infend.gtamodmanager.EngineTest
