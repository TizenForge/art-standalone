#!/usr/bin/env bash
# Starts ART without its cache folder: cache-folder.sh <prefix>
# ART must create the folder. It must also start when it cannot create the folder. The variables are the same as for run.sh.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
export WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
failed=0
for cache in new missing/parent; do
  XDG_CACHE_HOME=$WORK/$cache "$here/run.sh" "$1" CharsetTest > "$WORK/run.log" 2>&1 || { echo "$cache: exit $?"; failed=1; }
done
[ -n "$(find "$WORK/new" -name '*.odex' -o -name '*.oat' -o -name '*.dex' 2> /dev/null)" ] || { echo "new: no compiled files"; failed=1; }
[ "$failed" = 0 ] && echo PASS
