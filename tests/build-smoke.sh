#!/usr/bin/env bash
# Run after compileReleaseKotlin and compileReleaseJavaWithJavac. No app data is required.
set -eu
cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:-/opt/android-sdk}
ANDROID_JAR=${ANDROID_JAR:-$SDK/platforms/android-37.0/android.jar}
CACHE=${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1
KOTLIN_JAR=${KOTLIN_JAR:-$(find "$CACHE/org.jetbrains.kotlin/kotlin-stdlib/2.4.21" -name 'kotlin-stdlib-2.4.21.jar' | head -1)}
# Use the same D8 as assembleRelease. Build Tools 36.0.0 only understands Kotlin metadata through 2.2.
AGP=$(sed -n 's/.*id("com.android.application") version "\([^"]*\)".*/\1/p' build.gradle.kts)
if [ -z "${D8_JAR:-}" ]; then
    builders=("$CACHE/com.android.tools.build/builder/$AGP/"*/"builder-$AGP.jar")
    D8_JAR=${builders[0]}
fi
if [ ! -f "$D8_JAR" ]; then
    echo 'Run assembleRelease first or set D8_JAR to a Kotlin 2.4 compatible D8 distribution.' >&2
    exit 1
fi
PKG=io/github/whitemoon319/yinli
K=build/intermediates/built_in_kotlinc/release/compileReleaseKotlin/classes
J=build/intermediates/javac/release/compileReleaseJavaWithJavac/classes
OUT=$(mktemp -d build/lyrics-test-XXXXXX)
trap 'rm -rf "$OUT"' EXIT
mkdir -p "$OUT/$PKG"
cp "$K/$PKG/"{HostShell,ArtworkRing,Backup,FloatingTransport,Glyph,FoliaInput,FoliaPane,FoliaStill,StageClient,FoliaPackSpec,StageArchive,StagePack,PlayerLayout,HostUiKt,HostViewsKt,PlayerControls,HostTransport,Track,LibraryKt,LyricFocus,LyricScene,LyricStyle,LyricsCanvas,Playback,RecordsKt,SongOverrides,Timing,WordTimeline}*.class "$OUT/$PKG/"
mkdir -p "$OUT/$PKG/glass"
cp "$K/$PKG/glass/"{MinibarInk,HostNavigation}*.class "$OUT/$PKG/glass/"
cp "$J/$PKG/"{FakeQrc,NeteaseClient,SuperLyricBridge,Targets,Songs}*.class "$OUT/$PKG/"
javac --release 17 -proc:none -classpath "$ANDROID_JAR:$OUT:$KOTLIN_JAR:libs/SuperLyricApi-4.0.jar" -d "$OUT" tests/LyricsSmoke.java tests/TransportSmoke.java tests/MinibarRender.java tests/HostUiSmoke.java tests/WindowSmoke.java tests/StageDownloadSmoke.java
java -Xmx384m -XX:ActiveProcessorCount=2 -cp "$D8_JAR" com.android.tools.r8.D8 --min-api 33 --lib "$ANDROID_JAR" --output "$OUT/smoke.jar" "$OUT/$PKG/"*.class "$OUT/$PKG/glass/"*.class "$KOTLIN_JAR" libs/SuperLyricApi-4.0.jar
mv "$OUT/smoke.jar" build/lyrics-smoke.jar
