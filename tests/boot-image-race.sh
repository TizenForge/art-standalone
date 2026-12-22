#!/usr/bin/env bash
# Starts six processes with an empty cache: boot-image-race.sh <prefix>
# Each process must load the boot image, and only one process must generate it. The variables are the same as for run.sh.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
export WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
export XDG_CACHE_HOME=$WORK/cache
mkdir -p "$XDG_CACHE_HOME"
# This run builds the jar. Without dex2oat, it leaves the cache empty.
DALVIK_FLAGS="-Xnoimage-dex2oat -Xnodex2oat" "$here/run.sh" "$1" CharsetTest > "$WORK/build.log" 2>&1
[ -z "$(find "$XDG_CACHE_HOME" "$WORK/data" -name '*.art')" ]
pids=()
for i in 1 2 3 4 5 6; do "$here/run.sh" "$1" CharsetTest > "$WORK/$i.log" 2>&1 & pids+=($!); done
failed=0
for pid in "${pids[@]}"; do wait "$pid" || failed=1; done
generated=$(cat "$WORK"/[1-6].log | grep -ac 'GenerateImage:' || true)
missing=$(cat "$WORK"/[1-6].log | grep -ac 'Could not create image space' || true)
echo "failed=$failed generated=$generated missing=$missing"
[ "$failed $generated $missing" = "0 1 0" ] && echo PASS
