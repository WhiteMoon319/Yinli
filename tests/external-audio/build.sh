#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
src=tests/external-audio
out=build/external-audio
sdk=${ANDROID_HOME:-/opt/android-sdk}
android=${ANDROID_JAR:-$sdk/platforms/android-37.0/android.jar}
cache=${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1
agp=$(sed -n 's/.*id("com.android.application") version "\([^"]*\)".*/\1/p' build.gradle.kts)
libs=("$cache/com.android.tools.build/builder/$agp/"*/"builder-$agp.jar")
compiler=${D8_JAR:-${libs[0]}}
mkdir -p "$out"
work=$(mktemp -d "$out/compile.XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT
compile_probe() {
    local label=$1
    shift
    mkdir -p "$work/$label"
    javac --release 17 -proc:none -classpath "$android" -d "$work/$label" "$@"
    find "$work/$label" -name '*.class' -print0 | xargs -0 java -Xmx240m -XX:ActiveProcessorCount=2 -cp "$compiler" com.android.tools.r8.D8 --min-api 33 --lib "$android" --output "$out/$label.jar"
}
compile_probe probe "$src"/Probe*.java
compile_probe mock "$src"/stubs/e.java
python3 "$src/fixtures.py" "$out/fixture"
cp "$src/device.sh" "$out/"
(cd "$out" && sha256sum probe.jar mock.jar fixture/silent.wav fixture/{silent,marker}.{mp3,flac} fixture/silent-long.mp3 > inputs.sha256)
