#!/usr/bin/env bash
set -eu
root=$(cd "$(dirname "$0")/.." && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac --release 17 -d "$out" "$root"/java/io/github/whitemoon319/yinli/{DexScan,Targets,TargetDiscovery,CatalogDiscovery}.java "$root/tests/PlaybackDiscovery.java"
java -Xmx640m -cp "$out" io.github.whitemoon319.yinli.PlaybackDiscovery "$@"
