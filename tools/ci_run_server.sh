#!/usr/bin/env bash
# Запускает dev-сервер Fabric с модом и ждёт полной загрузки (или падения).
set -uo pipefail
cd "$(dirname "$0")/../server"

java -Xms512M -Xmx1400M -XX:+UseSerialGC -jar server.jar nogui > console.log 2>&1 &
PID=$!
echo "server pid=$PID"

for _ in $(seq 1 180); do
  if grep -q 'Done (' console.log 2>/dev/null; then
    echo "SERVER READY"
    exit 0
  fi
  if ! kill -0 "$PID" 2>/dev/null; then
    echo "SERVER DIED"
    tail -60 console.log
    exit 1
  fi
  sleep 2
done

echo "SERVER TIMEOUT"
tail -80 console.log
kill -9 "$PID" 2>/dev/null || true
exit 1
