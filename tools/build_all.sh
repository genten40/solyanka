#!/usr/bin/env bash
# Сборка ядра и четырёх модулей: пять jar в */build/libs/.
set -euo pipefail
cd "$(dirname "$0")/.."
GRADLE=${GRADLE:-./gradlew}
$GRADLE build "$@"
ls -1 */build/libs/*.jar
