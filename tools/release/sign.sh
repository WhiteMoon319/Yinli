#!/usr/bin/env bash
# Runs only in the signing job. Do not expose signing material to Gradle or the upload step.
set -euo pipefail
: "${KEYSTORE_BASE64:?缺少签名证书}" "${KEYSTORE_PASSWORD:?缺少密钥库密码}" "${KEY_ALIAS:?缺少签名别名}" "${KEY_PASSWORD:?缺少签名密码}"
umask 077
tmp=$(mktemp -d "${RUNNER_TEMP:-/tmp}/yinli-sign.XXXXXXXX")
trap 'rm -f "$tmp/key" "$tmp/aligned.apk"; rmdir "$tmp"' EXIT
tools="$ANDROID_HOME/build-tools/36.0.0"
if [[ ! -x "$tools/apksigner" ]]; then
    "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" 'build-tools;36.0.0'
fi
export PATH="$tools:$PATH"
source_dir=build/distribution
[[ $(cat "$source_dir/commit.txt") == "$(git rev-parse HEAD)" ]]
(cd "$source_dir" && sha256sum -c SHA256SUMS.txt)
input=("$source_dir"/Yinli-*-unsigned.apk)
[[ ${#input[@]} == 1 && -s ${input[0]} ]]
"$tools/zipalign" -f -P 16 4 "${input[0]}" "$tmp/aligned.apk"
printf '%s' "$KEYSTORE_BASE64" | base64 --decode > "$tmp/key"
unset KEYSTORE_BASE64
"$tools/apksigner" sign --ks "$tmp/key" --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEY_PASSWORD \
    --ks-key-alias "$KEY_ALIAS" --out build/Yinli.apk "$tmp/aligned.apk"
unset KEYSTORE_PASSWORD KEY_PASSWORD KEY_ALIAS
rm -f "$tmp/key"
python3 tools/release/prepare.py --finalize
