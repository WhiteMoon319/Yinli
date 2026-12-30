#!/usr/bin/env bash
# 本机默认只预演，发布需显式传入 --publish。
set -euo pipefail
cd "$(dirname "$0")/.."
case "${1:---preview}" in
    --preview|--publish|--resume) ;;
    *) echo 'usage: bash tools/release.sh [--preview|--publish|--resume]' >&2;exit 2 ;;
esac
[[ $# -le 1 ]] || exit 2
if [[ -f /opt/android-sdk/env.sh ]]; then source /opt/android-sdk/env.sh; fi
export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"
export PATH="$PATH:$ANDROID_HOME/build-tools/36.0.0"
export PYTHONDONTWRITEBYTECODE=1
python3 -B -m unittest discover -s tools/release -p 'test_*.py'
python3 tools/release/prepare.py --check
if [[ -n $(git status --porcelain) ]]; then echo '请先提交改动再构建' >&2; exit 1; fi
if [[ ${1:-} != --resume ]]; then
    YINLI_UNSIGNED_ONLY=0 YINLI_RUN_TESTS=1 bash build.sh
    python3 tools/release/prepare.py --signed
fi
if [[ ${1:-} == --publish || ${1:-} == --resume ]]; then
    python3 tools/release/publish.py --both
else
    echo '预演完成，未发布。附件位于 build/distribution/'
fi
