#!/usr/bin/env bash
# 构建 音璃 · QQ音乐增强 LSPosed 模块（Gradle + Kotlin Compose/Miuix）
#
# 可选环境变量：
#   ANDROID_HOME / ANDROID_SDK_ROOT  Android SDK 路径（默认 /opt/android-sdk）
#   JAVA_HOME                        JDK 17
#   GRADLE_BIN                       指定 Gradle 可执行文件（默认使用 ./gradlew）
#   KS_FILE / KS_PASS / KS_ALIAS / KEY_PASS  签名密钥（默认本机 /opt/android-sdk/keystore/debug.keystore）
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
OUT_DIR="$ROOT/build"
OUT="$OUT_DIR/Yinli.apk"
mkdir -p "$OUT_DIR"

# 本机 Ubuntu 环境脚本；普通开发机上不存在则直接使用已有环境。
if [ -f /opt/android-sdk/env.sh ]; then
    # shellcheck disable=SC1091
    source /opt/android-sdk/env.sh
fi
export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
if [ -d /usr/lib/jvm/java-17-openjdk-arm64 ]; then
    export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk-arm64}"
    export PATH="$JAVA_HOME/bin:$PATH"
fi

cd "$ROOT"
GRADLE_ARGS=(--no-daemon)
if [[ ${YINLI_RUN_TESTS:-0} == 1 ]]; then GRADLE_ARGS+=(testDebugUnitTest); fi
[ "${GRADLE_OFFLINE:-0}" = 1 ] && GRADLE_ARGS+=(--offline)
if [ -n "${GRADLE_BIN:-}" ]; then
    "$GRADLE_BIN" "${GRADLE_ARGS[@]}" assembleRelease
elif [ -x ./gradlew ]; then
    ./gradlew "${GRADLE_ARGS[@]}" assembleRelease
else
    gradle "${GRADLE_ARGS[@]}" assembleRelease
fi

unsigned=("$ROOT"/build/outputs/apk/release/*-unsigned.apk)
[[ ${#unsigned[@]} == 1 && -s "${unsigned[0]}" ]] || { echo 'Expected exactly one unsigned release APK' >&2; exit 1; }
UNSIGNED=${unsigned[0]}
cp "$UNSIGNED" "$OUT_DIR/work.apk"
( cd "$ROOT/meta" && zip -q -X "$OUT_DIR/work.apk" \
    META-INF/xposed/module.prop \
    META-INF/xposed/java_init.list \
    META-INF/xposed/scope.list )

# The Actions build job has no signing secrets. Sign its output in a separate job.
if [[ ${YINLI_UNSIGNED_ONLY:-0} == 1 ]]; then exit 0; fi

# Stage on the same filesystem. Hard links become per-session symlinks under PRoot.
STAGE="$(mktemp -d "$OUT_DIR/.signed-XXXXXXXX")"
trap 'rm -f "$STAGE/Yinli.apk"; rmdir "$STAGE" 2>/dev/null || true' EXIT

KS_FILE="${KS_FILE:-/opt/android-sdk/keystore/debug.keystore}"
KS_PASS="${KS_PASS:-android}"
KS_ALIAS="${KS_ALIAS:-qqmlrc}"
KEY_PASS="${KEY_PASS:-$KS_PASS}"

if command -v apksign >/dev/null 2>&1 && [[ -z ${YINLI_EXTERNAL_SIGNER:-} ]]; then
    apksign -o "$STAGE/Yinli.apk" "$OUT_DIR/work.apk"
else
    ZIPALIGN="${ANDROID_HOME}/build-tools/36.0.0/zipalign"
    [ -x "$ZIPALIGN" ] || ZIPALIGN="$(command -v zipalign)"
    APKSIGNER="${ANDROID_HOME}/build-tools/36.0.0/apksigner"
    [ -x "$APKSIGNER" ] || APKSIGNER="$(command -v apksigner)"
    "$ZIPALIGN" -f -P 16 4 "$OUT_DIR/work.apk" "$STAGE/aligned.apk"
    export KS_PASS KEY_PASS
    "$APKSIGNER" sign --in "$STAGE/aligned.apk" --out "$STAGE/Yinli.apk" \
        --ks "$KS_FILE" --ks-pass env:KS_PASS --ks-key-alias "$KS_ALIAS" --key-pass env:KEY_PASS
    rm -f "$STAGE/aligned.apk"
fi
python3 - "$STAGE/Yinli.apk" "$OUT_DIR/Yinli.apk" <<'PYTHON'
import os, sys
os.replace(sys.argv[1], sys.argv[2])
PYTHON
ls -la "$OUT"
unzip -l "$OUT" | grep -E 'META-INF/xposed|classes.*dex' || true
