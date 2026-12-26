#!/usr/bin/env bash
# Сборка: общий compile+remap, затем нарезка на 5 модов в build/jars/.
set -euo pipefail
cd "$(dirname "$0")/.."
GRADLE=${GRADLE:-./gradlew}
$GRADLE build "$@"
ls -1 build/jars/*.jar
