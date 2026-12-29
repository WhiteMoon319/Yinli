#!/system/bin/sh
# Android shell. The installed playback engine always runs as shell, never root or the QQ UID.
set -eu
cd "$(dirname "$0")"
sha256sum -c inputs.sha256
base=$(pm path com.tencent.qqmusic | sed -n '1s/^package://p')
case "$base" in /data/app/*/com.tencent.qqmusic-*/base.apk) ;; *) exit 2;; esac
expected=65885a1184d894255da3a5dc150d2b8764dbcf3197f4c6521f9175b890733e23
[ "$(sha256sum "$base" | cut -d' ' -f1)" = "$expected" ] || { echo 'Unsupported host build'; exit 3; }
lib=${base%/*}/lib/arm64
[ -r "$lib/libqqmusic_decoder_jni.so" ] || exit 4
umask 077
tmp=$(mktemp -d /data/local/tmp/yinli-probe.XXXXXX)
case "$tmp" in /data/local/tmp/yinli-probe.??????) trap 'rm -r -- "$tmp"' EXIT;; *) exit 20;; esac
cp probe.jar mock.jar fixture/silent.wav fixture/silent.mp3 fixture/silent.flac fixture/marker.mp3 fixture/marker.flac fixture/silent-long.mp3 "$tmp/"
if [ "${1:-}" = cloud-player ] || [ "${1:-}" = cloud-model ] || [ "${1:-}" = catalog-model ] || [ "${1:-}" = service-model ] || [ "${1:-}" = service-alias ]; then
    [ "$#" = 1 ] || exit 8
    cp ../lyrics-smoke.jar "$tmp/service-model.jar"
fi
chmod 444 "$tmp/"*
data="$tmp/data"
if [ "${1:-}" = service-alias ]; then
    data="$tmp/actual"
    ln -s actual "$tmp/data"
fi
mkdir "$data"
unset LD_LIBRARY_PATH
if [ "$(id -u)" = 0 ]; then
    chown 2000:2000 "$data"
    chmod 711 "$tmp"
    z=$(pidof zygote64 | cut -d' ' -f1)
    for var in $(cat /proc/$z/environ | tr '\0' '\n' | grep -E '^(ANDROID_(ROOT|ASSETS|DATA|STORAGE|ART_ROOT|I18N_ROOT|TZDATA_ROOT)=|BOOTCLASSPATH=|DEX2OATBOOTCLASSPATH=|SYSTEMSERVERCLASSPATH=|STANDALONE_SYSTEMSERVER_JARS=)'); do export "$var"; done
else
    [ "$(id -u)" = 2000 ] || exit 5
fi
if [ "$#" = 0 ]; then
    set -- decode.flac bytes.flac decode.mp3 bytes.mp3 write chain feed.mp3 feed.flac http.mp3 http.flac http.long.mp3 feed.long.mp3 fallback
fi
for what in "$@"; do
    classpath="$tmp/probe.jar"
    entry=Probe
    case "$what" in
        cloud-model|cloud-player) classpath="$tmp/service-model.jar:$classpath:$tmp/mock.jar"; entry=io.github.whitemoon319.yinli.CloudSmoke;;
        catalog-model) classpath="$tmp/service-model.jar"; entry=io.github.whitemoon319.yinli.CatalogHostSmoke;;
        service-model|service-alias) classpath="$tmp/service-model.jar:$classpath:$tmp/mock.jar"; entry=io.github.whitemoon319.yinli.QueueHostSmoke;;
        write|read|chain|fallback) classpath="$classpath:$tmp/mock.jar";;
        decode.flac|bytes.flac|decode.mp3|bytes.mp3|play.mp3|play.flac|slow.mp3|feed.mp3|feed.flac|http.mp3|http.flac|http.long.mp3|feed.long.mp3) ;;
        *) exit 8;;
    esac
    echo "CASE $what"
    if [ "$(id -u)" = 0 ]; then
        su 2000 -c "cd '$tmp' && CLASSPATH='$classpath' timeout 90 /system/bin/app_process /system/bin $entry '$base' '$lib' '$tmp' '$what'"
    else
        (cd "$tmp" && CLASSPATH="$classpath" timeout 90 /system/bin/app_process /system/bin "$entry" "$base" "$lib" "$tmp" "$what")
    fi
done
