#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 ]]; then
  printf 'Usage: %s path/to/paper-1.21.4-232.jar\n' "$0" >&2
  exit 2
fi

paper_jar=$(realpath "$1")
expected=5ee4f542f628a14c644410b08c94ea42e772ef4d29fe92973636b6813d4eaffc
actual=$(sha256sum "$paper_jar")
if [[ ${actual%% *} != "$expected" ]]; then
  printf 'Expected the Paper 1.21.4 build 232 launcher.\n' >&2
  exit 2
fi

test_dir=$(cd -- "$(dirname -- "$0")" && pwd)
java_dir=$(cd -- "$test_dir/../.." && pwd)
(
  cd "$java_dir"
  ./gradlew :app:jar --no-daemon
)

fixture_dir=$(mktemp -d "${TMPDIR:-/tmp}/dynamic-biomes-dense-return.XXXXXXXX")
printf 'Paper test log at %s/server.log\n' "$fixture_dir"
cd "$fixture_dir"
mkdir -p classes config plugins/dynamic-biomes
printf 'eula=true\n' > eula.txt
printf 'settings:\n  allow-end: false\n' > bukkit.yml
printf 'spark:\n  enabled: false\n' > config/paper-global.yml
cat > server.properties <<'PROPERTIES'
server-ip=127.0.0.1
server-port=0
online-mode=false
level-type=minecraft:flat
generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}
generate-structures=false
allow-nether=false
view-distance=4
simulation-distance=4
pause-when-empty-seconds=-1
PROPERTIES
cat > plugins/dynamic-biomes/config.yml <<'CONFIG'
crop-catch-up:
  enabled: true
CONFIG
cat > classes/plugin.yml <<'PLUGIN'
name: DenseCropReturnTest
main: DenseCropReturnTest
version: '1'
api-version: '1.21'
depend: [dynamic-biomes]
PLUGIN

java -Dpaperclip.patchonly=true -jar "$paper_jar"
paper_libraries=$(find libraries -name '*.jar' -printf '%p:')
javac -proc:none -cp "$paper_libraries" -d classes "$test_dir/DenseCropReturnTest.java"
jar --create --file plugins/DenseCropReturnTest.jar -C classes .
cp "$java_dir/app/build/libs/dynamic-biomes-1.0.0.jar" plugins/dynamic-biomes.jar
timeout 180 java -Dterminal.jline=false -Dterminal.ansi=false -Xms1G -Xmx2G \
  -XX:ActiveProcessorCount=4 -jar "$paper_jar" --nogui > server.log 2>&1 </dev/null
rg 'Dense crop return PASSED' server.log
