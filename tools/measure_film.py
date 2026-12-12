#!/usr/bin/env python3
import json
import re
import statistics
import subprocess
import sys
from pathlib import Path

from step_check import repeated

film, sidecar_path = Path(sys.argv[1]), Path(sys.argv[2])
out_json = None
if "--json" in sys.argv:
    out_json = Path(sys.argv[sys.argv.index("--json") + 1])
sidecar = json.loads(sidecar_path.read_text())
shots = sidecar["shots"]
RATE = 30.0
probe = subprocess.run(
    ["ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries", "stream=width,height",
     "-of", "csv=p=0", str(film)], check=True, capture_output=True, text=True).stdout.strip()
width, height = (int(x) for x in probe.split(",")[:2])
if width >= 900 and height >= 900:
    WORLD = "crop=900:700:0:200,format=gray"
else:
    WORLD = "format=gray"


def differences():
    out = subprocess.run(
        ["ffmpeg", "-v", "error", "-i", str(film),
         "-vf", f"{WORLD},tblend=all_mode=difference,signalstats,metadata=print:file=-",
         "-f", "null", "-"], check=True, capture_output=True, text=True).stdout
    values, current = {}, 0
    for line in out.splitlines():
        m = re.match(r"frame:(\d+)\s", line)
        if m:
            current = int(m.group(1))
        elif "YAVG=" in line:
            values[current] = float(line.split("=")[1])
    return values


steps = differences()
# tblend outputs one difference per adjacent pair, so frame count is len(steps) + 1.
frames = len(steps) + 1
medians = []
for shot in shots:
    a = int(round(shot["video_start_s"] * RATE))
    b = int(round(shot["video_end_s"] * RATE))
    inner = [steps[f] for f in range(a + 6, b - 6) if f in steps]
    medians.append(statistics.median(inner) if inner else 0.0)

cuts = []
for i in range(len(shots) - 1):
    cut = int(round(shots[i]["video_end_s"] * RATE))
    left = 0.05 * medians[i]
    right = 0.05 * medians[i + 1]
    before = 0
    while cut - 1 - before in steps and steps[cut - 1 - before] < left:
        before += 1
    after = 0
    while cut + after in steps and steps[cut + after] < right:
        after += 1
    cuts.append({
        "cut_s": shots[i]["video_end_s"],
        "still_ms": round((before + after) * 1000.0 / RATE),
        "stage_median": round(min(medians[i], medians[i + 1]), 1),
        "frames": [cut - before, cut + after],
    })

def run_at(frame, limit):
    lo = frame
    while lo - 1 in steps and steps[lo - 1] < limit:
        lo -= 1
    hi = frame
    while hi in steps and steps[hi] < limit:
        hi += 1
    return round((hi - lo) * 1000.0 / RATE)


start_still = run_at(0, 0.05 * medians[0])
end_still = run_at(frames - 1, 0.05 * medians[-1])

repeats = []
for shot in shots:
    first = int(round(shot["video_start_s"] * RATE))
    join = int(round(shot["palette_at_s"] * RATE))
    last = int(round(shot["video_end_s"] * RATE))
    for lo, hi in ((first, join - 1), (join, last - 1)):
        pairs = [k for k in range(lo, hi) if k in steps]
        for i in repeated([steps[k] for k in pairs]):
            repeats.append(pairs[i] + 1)

FLAT_WIDTH, FLAT_HEIGHT = 128, 72
FLAT_TOLERANCE = 3
FLAT_LIMIT = 0.25


def flat_shares():
    proc = subprocess.Popen(
        ["ffmpeg", "-v", "error", "-i", str(film), "-vf",
         f"{WORLD},scale={FLAT_WIDTH}:{FLAT_HEIGHT},format=gray", "-f", "rawvideo", "-"],
        stdout=subprocess.PIPE)
    size = FLAT_WIDTH * FLAT_HEIGHT
    shares = []
    while True:
        data = proc.stdout.read(size)
        if len(data) < size:
            break
        flat = bytearray(size)
        for y in range(FLAT_HEIGHT - 1):
            row = y * FLAT_WIDTH
            for x in range(FLAT_WIDTH - 1):
                i = row + x
                if abs(data[i] - data[i + 1]) <= FLAT_TOLERANCE \
                        and abs(data[i] - data[i + FLAT_WIDTH]) <= FLAT_TOLERANCE:
                    flat[i] = 1
        best = 0
        for start in range(size):
            if flat[start] != 1:
                continue
            flat[start] = 2
            stack = [start]
            area = 0
            while stack:
                i = stack.pop()
                area += 1
                x = i % FLAT_WIDTH
                for j in (i - 1 if x else -1, i + 1 if x < FLAT_WIDTH - 1 else -1,
                          i - FLAT_WIDTH, i + FLAT_WIDTH):
                    if 0 <= j < size and flat[j] == 1:
                        flat[j] = 2
                        stack.append(j)
            best = max(best, area)
        shares.append(best / size)
    proc.wait()
    return shares


shares = flat_shares()
flat_per_stage = []
for shot in shots:
    a = int(round(shot["video_start_s"] * RATE))
    b = int(round(shot["video_end_s"] * RATE))
    window = shares[a:b]
    over = [a + i for i, v in enumerate(window) if v > FLAT_LIMIT]
    flat_per_stage.append({
        "stage": shot["stage"],
        "max_flat_share": round(max(window), 3) if window else None,
        "frames_over_limit": over,
    })

longest_still = 0
run = 0
for f in range(len(steps)):
    stage_median = None
    for i, shot in enumerate(shots):
        if int(round(shot["video_start_s"] * RATE)) <= f < int(round(shot["video_end_s"] * RATE)):
            stage_median = medians[i]
            break
    if stage_median is not None and steps[f] < 0.05 * stage_median:
        run += 1
        longest_still = max(longest_still, run)
    else:
        run = 0

join_stills = []
for i, shot in enumerate(shots):
    at = int(round(shot["palette_at_s"] * RATE))
    limit = 0.05 * medians[i]
    lo = at
    while lo - 1 in steps and steps[lo - 1] < limit:
        lo -= 1
    hi = at
    while hi in steps and steps[hi] < limit:
        hi += 1
    join_stills.append({
        "join_s": shot["palette_at_s"],
        "still_ms": round((hi - lo) * 1000.0 / RATE),
        "frames": [lo, hi],
    })

result = {
    "film": str(film),
    "frames": frames,
    "stage_cuts": cuts,
    "palette_joins": join_stills,
    "film_start_still_ms": start_still,
    "film_end_still_ms": end_still,
    "longest_still_ms": round(longest_still * 1000.0 / RATE),
    "flat_region": flat_per_stage,
    "repeated_frame_pairs": len(repeats),
    "repeated_frames": repeats,
    "final_pitch_deg": [shot.get("final_pitch_deg") for shot in shots],
}
print(json.dumps(result, indent=2))
if out_json:
    out_json.write_text(json.dumps(result, indent=2) + "\n")
