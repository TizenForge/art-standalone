"""Print the GC, CPU, memory and frame data of gc.sh runs as JSON, one line for each folder."""

import json
import re
import statistics
import sys
from pathlib import Path

TICKS = 250
UNITS = {"ns": 1e-6, "us": 1e-3, "ms": 1.0, "s": 1e3}
SECTIONS = ["Kids", "Sports", "LIVE", "Gaming", "News", "Music"]
SIZES = {"B": 1 / 1024, "KB": 1.0, "MB": 1024.0, "GB": 1024.0 * 1024}


def ms(text):
    if text == "0":
        return 0.0
    value, unit = re.fullmatch(r"([0-9.]+)(ns|us|ms|s)", text).groups()
    return float(value) * UNITS[unit]


def percentile(values, share):
    values = sorted(values)
    return round(values[min(len(values) - 1, int(share * len(values)))], 3) if values else None


def read(root):
    art = (root / "art.log").read_bytes().replace(b"\0", b"").decode(errors="replace")
    host = (root / "app.log").read_text(errors="replace").replace("\0", "")
    host_start = (root / "host.log").read_text(errors="replace")
    host = host.replace("\r", "")
    conditions = (root / "conditions").read_text().splitlines()
    route, options, build = conditions[:3]
    gcs = []
    for line in re.findall(r"^.* GC freed .* paused .* total .*$", art, re.M):
        m = re.search(
            r"(Background|Alloc|Explicit|NativeAlloc|Trim|CollectorTransition|\w+) (.*?) GC freed .*?, "
            r"\d+% free, ([0-9.]+)(B|KB|MB|GB)/([0-9.]+)(B|KB|MB|GB), paused (\S*) total (\S+)",
            line,
        )
        if not m:
            sys.exit(f"{root}: unknown GC line format")
        cause, name, live, live_unit, total, total_unit, pauses, duration = m.groups()
        gcs.append(
            {
                "kind": f"{cause} {name}",
                "live": float(live) * SIZES[live_unit] / 1024,
                "total": float(total) * SIZES[total_unit] / 1024,
                "pauses": [ms(p) for p in pauses.split(",") if p],
                "ms": ms(duration),
            }
        )
    raw = (root / "raw").read_text()
    blocks = re.findall(r"^THREADS\n(.*?)^MEMORY\n(.*?)^END$", raw, re.M | re.S)
    samples = re.sub(r"^THREADS\n.*?^END$", "", raw, flags=re.M | re.S)
    stats = [s.rsplit(") ", 1)[1].split() for s in samples.splitlines() if ") " in s]
    threads = {}
    for line in blocks[-1][0].splitlines():
        comm, fields = line.split(" (", 1)[1].rsplit(") ", 1)
        fields = fields.split()
        threads[comm] = threads.get(comm, 0) + int(fields[11]) + int(fields[12])
    memory = [{k: int(v) / 1024 for k, v in re.findall(r"^(\w+):\s+(\d+) kB", b[1], re.M)} for b in blocks]

    def since_launch(log, pattern):
        launch = float((root / "launch").read_text().split()[0])
        main = re.search(r"^([0-9.]+) .*app_main: .*?([0-9.]+)\s*$", host, re.M)
        event = re.search(rf"^([0-9.]+) .*{pattern}", log, re.M)
        if not main or not event:
            return None
        return round(float(event[1]) - float(main[1]) + float(main[2]) - launch, 2)

    pauses = [p for g in gcs for p in g["pauses"]]
    kinds = {}
    for g in gcs:
        kinds[g["kind"]] = kinds.get(g["kind"], 0) + 1
    start = art.find("Start loading section: Kids") if route == "browse" else 0
    slow = [float(v) for v in re.findall(r"slow frame: ([0-9.]+) ms", art[max(start, 0):])]
    busy = [int(v) for v in re.findall(r"main thread: busy for (\d+) ms", art)]
    tail = art[max(start, 0):]
    sections = re.findall(r"updateRowsHeader: Start loading section: (\w+)", tail)
    focus = len(re.findall(r"I AtlFocus: key \d+ focus (?!.*#browse_headers )", tail))
    route_ok = sections == SECTIONS if route == "browse" else "media: started" in art
    cpu = [[int(v) for v in line.split()[1:]] for line in conditions if line.startswith("cpu ")]
    system = [b - a for a, b in zip(*cpu)]
    return {
        "run": root.name,
        "route": route,
        "options": options,
        "build": build,
        "valid": route_ok
        and all(f"art: option {o}\n" in host for o in options.split())
        and "the odex files are for ATL package" not in host + host_start,
        "row_focus": focus,
        "gcs": len(gcs),
        "kinds": kinds,
        "gc_ms": round(sum(g["ms"] for g in gcs), 1),
        "pause_ms": round(sum(pauses), 1),
        "pause_p50": percentile(pauses, 0.5),
        "pause_p90": percentile(pauses, 0.9),
        "pause_p99": percentile(pauses, 0.99),
        "pause_max": round(max(pauses, default=0), 2),
        "live_max": round(max((g["live"] for g in gcs), default=0), 1),
        "limit_max": round(max((g["total"] for g in gcs), default=0), 1),
        "cpu_s": round((int(stats[-1][11]) + int(stats[-1][12])) / TICKS, 2),
        "gc_cpu_s": round(sum(v for k, v in threads.items() if k.startswith(("HeapTask", "Heap thread"))) / TICKS, 2),
        "jit_cpu_s": round(sum(v for k, v in threads.items() if k.startswith("Jit")) / TICKS, 2),
        "gc_threads": sum(" (Heap thread" in line for line in blocks[-1][0].splitlines()),
        "pss_median": round(statistics.median(m["Pss"] for m in memory), 1),
        "pss_max": round(max(m["Pss"] for m in memory), 1),
        "anon_max": round(max(m["Pss_Anon"] for m in memory), 1) if "Pss_Anon" in memory[0] else None,
        "first_frame_s": since_launch(host, "frames: first frame"),
        "first_app_frame_s": since_launch(art, "first app frame"),
        "playback_s": since_launch(art, "media: started"),
        "slow_frames": len(slow),
        "slow_frames_100": sum(v > 100 for v in slow),
        "slow_frame_max": max(slow, default=0),
        "busy": len(busy),
        "busy_max": max(busy, default=0),
        "system_busy": round(1 - (system[3] + system[4]) / sum(system), 3),
        "crash": bool(re.search(r"Fatal signal|SIGSEGV|OutOfMemoryError|Runtime aborting", art)),
    }


for folder in sys.argv[1:]:
    print(json.dumps(read(Path(folder).resolve())))
