#!/usr/bin/env bash
# Runs the installed SmartTube wrapper of ATL once with extra ART options and records the GC data.
#   tizenforge lock -- tests/tv/gc.sh browse|play <new out dir> [ART option]...
# "browse" opens six public sections and moves in two rows of each one. "play" plays a fixed video without sound.
# The app does not need an account. No file of the installed packages changes. Keep the output private, because the logs can contain account data.
set -euo pipefail
umask 077
here=$(dirname "$(realpath "$0")")
route=$1 out=$2
shift 2
[[ $route == browse || $route == play ]]
mkdir "$out"
cd "$out"
# The package ID of the wrapper is the Android package name of SmartTube.
pkg=org.smarttube.stable
# The process has the name of the Tizen launcher until ATL sets the name of the app.
name="DN_${pkg: -12}|${pkg: -15}"
data=/home/owner/apps_rw/$pkg/data
base=/opt/usr/apps/io.github.tizenforge.atl/shared/res
# One SSH connection for each command does not use the SDB link. The caller still holds the TV lock.
tv() { timeout 110 ssh -o BatchMode=yes -o ConnectTimeout=10 "root@${TV_HOST:?set TV_HOST}" "$1"; }
[[ $(tv "test ! -e $data/session.json && ! pgrep -x '$name' >/dev/null && echo ready") == ready ]]
python3 -I - "$route" "$@" <<'PY'
import json
import sys

route, options = sys.argv[1], sys.argv[2:]
# ATL appends this list to the options of the wrapper, and the last value of an option wins.
# A threshold of 0 makes ART log each GC while the app is in the foreground.
options += ["-XX:LongGCLogThreshold=0", "-XX:LongPauseLogThreshold=0", "-Datltv.mute=true"]
steps = []
if route == "browse":
    # Left opens the menu at Home. Two Down keys go to Kids, and Music is the last section.
    steps = [(6000, 21), (7000, 20)]
    at = 8000
    for _ in range(6):
        steps.append((at, 20))
        at += 3500
        for code in [22, *([22] * 4 + [21] * 4 + [20]) * 2, 19, 21]:
            steps.append((at, code))
            at += 450
        at += 550
else:
    options.append("-Datltv.uri=https://www.youtube.com/watch?v=aqz-KE-bpKQ&t=30s")
keys = [[t + dt, code, dt == 0] for t, code in steps for dt in (0, 80)]
seconds = at // 1000 + 3 if route == "browse" else 50
with open("session.json", "w") as out:
    json.dump({"seconds": seconds, "keys": keys, "options": options}, out)
PY
cleanup() {
    tv "app_launcher -t $pkg >/dev/null; rm -f $data/session.json; app_launcher -s io.github.tizenforge.launcher" > cleanup.log
}
trap cleanup EXIT
trap 'exit 1' INT TERM
tv "cat > $data/session.json" < session.json
{ printf '%s\n' "$route" "$*"; tv "cat $base/build-id; echo; cat $base/art/lib/art/libart.so | sha256sum; cat /proc/loadavg; head -n 1 /proc/stat"; } > conditions
tv "chown owner:users $data/session.json; cut -d' ' -f1 /proc/uptime; app_launcher -s $pkg" > launch
# A read of smaps_rollup holds the mmap lock, so there are only a few of them, at the same times in each run.
# shellcheck disable=SC2016
tv 'i=0
    sleep 1
    while p=$(pgrep -ox '"'$name'"'); do
        i=$((i+1))
        echo "T $(cut -d" " -f1 /proc/uptime)"
        cat /proc/$p/stat || break
        case $((i%24)) in
        12)
            echo THREADS
            cat /proc/$p/task/*/stat 2>/dev/null
            echo MEMORY
            cat /proc/$p/smaps_rollup
            echo END ;;
        esac
        sleep 0.5
    done; true' > raw
tv "cat /proc/loadavg; head -n 1 /proc/stat" >> conditions
for file in art.log host.log "$pkg.log"; do tv "cat $data/$file" > "${file/$pkg/app}"; done
python3 -I "$here/gc.py" .
