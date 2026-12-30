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
cp "$K/$PKG/"{EnhancedLrc,ExtPaths,ExtQuality,ExtKeys,ExtCandidate,ExtKind,ExtTicket,ExtModelKt,ExtResolved,ExtProbe,CloudEapi,CloudApi,CloudStream,CloudLogin,CloudSession,CatalogFavorite,HostSettings,HostScreen,HostOptions,CatalogSearch,CatalogSong,CatalogQueue,CatalogPlayer,SearchAccess,SearchModel,SearchSlot,SearchLane,SearchRows,PlayerSheet,ServiceProbe,SettingsPage,YinliUi,HomeUpdates,ListeningSlot,HomeSource,HomePanel,HomeFeed,HomeRendering,PlayerBars,Frost,HostShell,ArtworkRing,PlayerArtworkKt,ArtworkSource,FavoriteState,ArtworkRetry,PlayerCoverFrame,Backup,FloatingTransport,Glyph,FoliaInput,FoliaPane,FoliaStill,StageClient,FoliaPackSpec,StageArchive,StagePack,PlayerLayout,HostUiKt,HostViewsKt,PlayerControls,HostTransport,Track,LibraryKt,LyricFocus,LyricScene,LyricStyle,LyricsCanvas,Playback,RecordsKt,SongOverrides,Timing,LyricProjection,WordTimeline}*.class "$OUT/$PKG/"
mkdir -p "$OUT/$PKG/glass"
cp "$K/$PKG/glass/"{MinibarInk,HostNavigation,MinibarAlignment}*.class "$OUT/$PKG/glass/"
cp "$J/$PKG/"{EmbeddedLyrics,LyricInjector,Utils,FakeQrc,NeteaseClient,SuperLyricBridge,DexScan,TargetDiscovery,CatalogDiscovery,Targets,Songs}*.class "$OUT/$PKG/"
RESOLVER=io/github/huleixin/tingyu/resolver
mkdir -p "$OUT/$RESOLVER"
cp -r "$J/io/github/huleixin/tingyu" "$OUT/io/github/huleixin/"
cp -r "$J/io/nayuki" "$OUT/io/"
HTTP=$(find "$CACHE/com.squareup.okhttp3/okhttp/4.12.0" -name okhttp-4.12.0.jar |head -1)
OKIO=$(find "$CACHE/com.squareup.okio/okio-jvm/3.6.0" -name okio-jvm-3.6.0.jar |head -1)
javac --release 17 -proc:none -classpath "$ANDROID_JAR:$OUT:$KOTLIN_JAR:$HTTP:$OKIO:libs/SuperLyricApi-4.0.jar" -d "$OUT" tests/Yinli.java tests/GlassLog.java tests/QueueProbeSmoke.java tests/QueueHostSmoke.java tests/CloudSmoke.java tests/CatalogSmoke.java tests/CatalogHostSmoke.java tests/LyricsSmoke.java tests/TransportSmoke.java tests/MinibarRender.java tests/HostUiSmoke.java tests/HostScreenSmoke.java tests/HomeSmoke.java tests/WindowSmoke.java tests/MinibarSmoke.java tests/StageDownloadSmoke.java
java -Xmx384m -XX:ActiveProcessorCount=1 -cp "$D8_JAR" com.android.tools.r8.D8 --min-api 33 --lib "$ANDROID_JAR" --output "$OUT/smoke.jar" "$OUT/$PKG/"*.class "$OUT/$PKG/glass/"*.class "$OUT/$RESOLVER/"*.class "$OUT/io/github/huleixin/tingyu/playback/"*.class "$OUT/io/nayuki/qrcodegen/"*.class "$HTTP" "$OKIO" "$KOTLIN_JAR" libs/SuperLyricApi-4.0.jar
mv "$OUT/smoke.jar" build/lyrics-smoke.jar

# Optional isolated RecyclerView fixture. Keep AndroidX and generated test resource IDs out of the APK.
if [[ ${1:-} == --recycler ]]; then
    RV=$OUT/recycler
    mkdir -p "$RV/classes/$PKG/glass" "$RV/libs"
    cp "$K/$PKG/glass/"PageSampler*.class "$RV/classes/$PKG/glass/"
    python3 - "$CACHE" "$RV" <<'PY'
from pathlib import Path
import shutil, sys, zipfile
cache, dest = map(Path,sys.argv[1:])
# Only the state holder is a stand-in. Exercise PageSampler and its draw call without a Compose window.
for name,body in {
    'State':'interface State<T> { T getValue(); }',
    'MutableState':'interface MutableState<T> extends State<T> { void setValue(T t); }',
    'SnapshotMutationPolicy':'interface SnapshotMutationPolicy<T> {}',
    'SnapshotStateKt':'''final class SnapshotStateKt {
        public static <T> MutableState<T> mutableStateOf$default(T value, SnapshotMutationPolicy<T> policy, int mask, Object marker){
            return new MutableState<T>() {
                private T current=value;
                public T getValue(){return current;}
                public void setValue(T v){current=v;}
            };
        }
    }'''
}.items():
    (dest/(name+'.java')).write_text('package androidx.compose.runtime; public '+body+'\n')
for idx, (module, version) in enumerate([('recyclerview','1.1.0'), ('core','1.16.0'), ('customview','1.1.0'),
                        ('annotation-jvm','1.9.1'), ('collection-jvm','1.5.0')]):
    package = 'androidx.' + module.removesuffix('-jvm')
    ext = 'jar' if module.endswith('-jvm') else 'aar'
    matches = list((cache/package/module/version).glob(f'*/{module}-{version}.{ext}'))
    if len(matches)!=1:
        raise SystemExit(f'Expected one cached {package}:{module}:{version} ({ext}), found {len(matches)}')
    target=dest/'libs'/f'{module}.jar'
    if ext=='jar':
        shutil.copyfile(matches[0],target)
        continue
    # No XML inflation or resource lookup. RecyclerView needs the styleable arrays and distinct tag IDs.
    with zipfile.ZipFile(matches[0]) as aar:
        target.write_bytes(aar.read('classes.jar'))
        fields={}
        for i,line in enumerate(aar.read('R.txt').decode().splitlines()):
            typ,kind,name,value=line.split(maxsplit=3)
            if typ=='int[]': value='new int[] '+value
            elif kind!='styleable': value=hex(0x7f010000+idx*0x10000+i)
            fields.setdefault(kind,[]).append(f'public static final {typ} {name}={value};')
        out=dest/package/'R.java'
        out.parent.mkdir()
        body=''.join('public static final class '+k+' {\n'+'\n'.join(v)+'\n}\n' for k,v in fields.items())
        out.write_text('package '+package+'; public final class R {\n'+body+'}\n')
PY
    javac --release 17 -proc:none -cp "$ANDROID_JAR:$OUT:$KOTLIN_JAR:libs/SuperLyricApi-4.0.jar:$RV/classes:$RV/libs/*" -d "$RV/classes" \
        "$RV"/*.java "$RV"/androidx.*/R.java tests/RecyclerHome.java
    jar cf "$RV/fixture.jar" -C "$RV/classes" .
    java -Xmx320m -XX:ActiveProcessorCount=1 -cp "$D8_JAR" com.android.tools.r8.D8 --min-api 33 \
        --lib "$ANDROID_JAR" --classpath "$KOTLIN_JAR" --classpath libs/SuperLyricApi-4.0.jar --classpath "$OUT" --output "$RV/recycler-home.jar" \
        "$RV/fixture.jar" "$RV"/libs/*.jar
    mv "$RV/recycler-home.jar" build/recycler-home.jar
fi
