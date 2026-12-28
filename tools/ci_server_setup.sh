#!/usr/bin/env bash
# Готовит сервер Fabric 1.20.1 с модом Solyanka для прогона smoke-теста в CI.
set -euo pipefail
cd "$(dirname "$0")/.."

mkdir -p server/mods

echo "==> Определяю актуальную версию Fabric Loader для 1.20.1"
LOADER=$(curl -fsSL -H "User-Agent: solyanka-ci" \
  https://meta.fabricmc.net/v2/versions/loader/1.20.1 \
  | python3 -c 'import sys,json;print(json.load(sys.stdin)[0]["loader"]["version"])')
echo "    loader=$LOADER"

echo "==> Скачиваю fabric-server"
curl -fsSL -H "User-Agent: solyanka-ci" \
  -o server/server.jar \
  "https://meta.fabricmc.net/v2/versions/loader/1.20.1/${LOADER}/1.0.1/server/jar"
ls -l server/server.jar

echo "==> Скачиваю Fabric API для 1.20.1 с Modrinth"
FAPI=$(curl -fsSL -H "User-Agent: solyanka-ci" \
  'https://api.modrinth.com/v2/project/fabric-api/version?game_versions=%5B%221.20.1%22%5D&loaders=%5B%22fabric%22%5D' \
  | python3 -c 'import sys,json;d=json.load(sys.stdin);print(d[0]["files"][0]["url"])')
echo "    $FAPI"
curl -fsSL -H "User-Agent: solyanka-ci" -o server/mods/fabric-api.jar "$FAPI"

echo "==> Скачиваю Carpet (фейковый игрок для проверки команд, привязанных к игроку)"
CARPET=$(curl -fsSL -H "User-Agent: solyanka-ci" \
  'https://api.modrinth.com/v2/project/carpet/version?game_versions=%5B%221.20.1%22%5D&loaders=%5B%22fabric%22%5D' \
  | python3 -c 'import sys,json;print(json.load(sys.stdin)[0]["files"][0]["url"])')
echo "    $CARPET"
curl -fsSL -H "User-Agent: solyanka-ci" -o server/mods/carpet.jar "$CARPET"

# SOLYANKA_MODULES — какие модули ставить (через запятую). По умолчанию все.
# Проверка независимости: сервер должен подниматься с любым набором.
MODULES="${SOLYANKA_MODULES-all}"
echo "==> Копирую собранные моды (набор: ${MODULES})"
cp build/jars/solyanka-core-*.jar server/mods/
if [ "${MODULES}" = "all" ]; then
  cp build/jars/solyanka-*.jar server/mods/
elif [ "${MODULES}" != "core" ]; then
  IFS=',' read -ra LIST <<< "${MODULES}"
  for module in "${LIST[@]}"; do
    module="$(echo "$module" | tr -d ' ')"
    [ -z "$module" ] && continue
    cp build/jars/solyanka-"${module}"-*.jar server/mods/ 2>/dev/null \
      || { echo "НЕ НАЙДЕН jar модуля ${module}"; exit 1; }
  done
fi
ls -l server/mods

echo "eula=true" > server/eula.txt
cat > server/server.properties <<'EOF'
enable-rcon=true
rcon.port=25575
rcon.password=solyanka
online-mode=false
level-type=flat
level-name=world
gamemode=creative
difficulty=peaceful
spawn-protection=0
max-tick-time=-1
view-distance=4
simulation-distance=4
sync-chunk-writes=false
enable-command-block=true
EOF

echo "==> Готово: server/ с модом и Fabric API"
