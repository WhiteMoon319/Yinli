#!/usr/bin/env bash
# Run after compileReleaseKotlin and compileReleaseJavaWithJavac. No app data is required.
set -eu
cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:-/opt/android-sdk}
ANDROID_JAR=${ANDROID_JAR:-$SDK/platforms/android-37.0/android.jar}
KOTLIN_JAR=${KOTLIN_JAR:-$(find "${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.4.21" -name 'kotlin-stdlib-2.4.21.jar' | head -1)}
PKG=io/github/whitemoon319/yinli
K=build/intermediates/built_in_kotlinc/release/compileReleaseKotlin/classes
J=build/intermediates/javac/release/compileReleaseJavaWithJavac/classes
OUT=$(mktemp -d build/lyrics-test-XXXXXX)
trap 'rm -rf "$OUT"' EXIT
mkdir -p "$OUT/$PKG"
cp "$K/$PKG/"{Backup,FoliaInput,FoliaPaneKt,StageAssets,HostUiKt,LibraryKt,LyricFocus,LyricScene,LyricStyle,LyricsCanvas,PlaybackMode,RecordsKt,Timing,WordTimeline}*.class "$OUT/$PKG/"
cp "$J/$PKG/"{FakeQrc,NeteaseClient,SuperLyricBridge}*.class "$OUT/$PKG/"
javac --release 17 -proc:none -classpath "$ANDROID_JAR:$OUT:$KOTLIN_JAR:libs/SuperLyricApi-4.0.jar" -d "$OUT" tests/LyricsSmoke.java
java -Xmx384m -XX:ActiveProcessorCount=2 -cp "$SDK/build-tools/36.0.0/lib/d8.jar" com.android.tools.r8.D8 --min-api 33 --lib "$ANDROID_JAR" --output build/lyrics-smoke.jar "$OUT/$PKG/"*.class "$KOTLIN_JAR" libs/SuperLyricApi-4.0.jar
