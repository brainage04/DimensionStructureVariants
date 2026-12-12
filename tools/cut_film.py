#!/usr/bin/env python3
import json
import math
import re
import subprocess
import sys
from pathlib import Path

from step_check import ratios, repeated

log_path, video_path, meta_path, out_path, sidecar_path = map(Path, sys.argv[1:6])
log = log_path.read_text(errors="replace")
meta = json.loads(meta_path.read_text())
RATE = float(meta.get("fps", 30))
SCREEN = meta.get("xvfbScreen", "1920x1080x24").split("x")
HEIGHT = int(SCREEN[1])
edges = [int(m.group(1)) for m in re.finditer(r"caption panel left edge (\d+) px", log)]
if not edges:
    raise SystemExit("the log has no caption panel left edge")
WORLD_END = min(edges)
WORLD = f"crop={WORLD_END}:{HEIGHT}:0:0,scale=275:270,format=gray"
CFR = f"fps={RATE:.0f},setpts=PTS-STARTPTS"
LEAD = 0.10
TRAIL = 0.25
CHANGED_BY = 5
CHANGED = f"lut=y=if(gt(val\\,{CHANGED_BY})\\,255\\,0)"
STILL_LEVEL = 0.25
STEP_LEVELS = []
CLOSEST = []
REPEAT_LEVELS = []
LAGS = []
PALETTE_HALF = "/on"
DRAWS = {}
for m in re.finditer(r"\[DSV\] FRAME (\S+) (\d+) (\d+) ", log):
    DRAWS.setdefault(m.group(1), []).append(int(m.group(3)))
PATHS = {m.group(1): (int(m.group(2)), int(m.group(3)))
         for m in re.finditer(r"\[DSV\] (\S+) path: (\d+) frames,.*palette on from frame (\d+)", log)}

starts = [(int(m.group(1)), m.group(2)) for m in re.finditer(r"STAGE_START (\d+) (\S+)", log)]
ends = [(int(m.group(1)), m.group(2)) for m in re.finditer(r"STAGE_END (\d+) (\S+)", log)]
if not starts or len(starts) != len(ends) or len(starts) % 2:
    raise SystemExit(f"markers: {len(starts)} starts, {len(ends)} ends")
stages = []
for i in range(0, len(starts), 2):
    (s1, id1), (e1, end1), (s2, id2), (e2, end2) = starts[i], ends[i], starts[i + 1], ends[i + 1]
    if not (id1 == end1 and id2 == end2 == id1 + PALETTE_HALF and s1 < e1 < s2 < e2):
        raise SystemExit(f"marker mismatch near {id1}: {id1} {end1} {id2} {end2}")
    stages.append((id1, s1, e1, s2, e2))

summary = {}
for m in re.finditer(r"\[DSV\] SUMMARY (.*)", log):
    fields = [f.strip() for f in m.group(1).split(" | ")]
    summary[fields[0]] = fields

epoch = float(meta["boundaries"]["selectedStartEpochSeconds"])
DROPS = {(m.group(1), m.group(2)): int(m.group(3))
         for m in re.finditer(r"CAPTURE_DROPS (\S+) (start|end) (\d+)", log)}
dropped = int(meta["boundaries"].get("gameCaptureDroppedFrames", 0))
print(f"the recorder dropped {dropped} frames in the whole recording", flush=True)


def at(ms):
    return max(0.0, ms / 1000.0 - epoch)


def frame_at(seconds):
    return int(round(seconds * RATE))


def still_frames():
    out = subprocess.run(
        ["ffmpeg", "-v", "error", "-i", str(video_path),
         "-vf", f"{CFR},{WORLD},tblend=all_mode=difference,{CHANGED},signalstats,metadata=print:file=-",
         "-f", "null", "-"], check=True, capture_output=True, text=True).stdout
    values = {}
    current = 0
    for line in out.splitlines():
        m = re.match(r"frame:(\d+)\s", line)
        if m:
            current = int(m.group(1))
        elif "YAVG=" in line:
            values[current] = float(line.split("=")[1])
    return values


STEPS = still_frames()


def still(frame, limit):
    return STEPS.get(frame - 1, 0.0) < limit


graph = [f"[0:v]{CFR}[cfr]"]
parts = []
position = 0.0


def moving(frame, limit):
    return not still(frame, limit)


def runs(frames):
    out = []
    for f in frames:
        if out and out[-1][1] == f - 1:
            out[-1][1] = f
        else:
            out.append([f, f])
    return out


def select(frames):
    return "+".join(f"between(n,{lo},{hi})" for lo, hi in runs(frames))


def take_half(stage, label, start_frame, stop_frame, draws, with_start_pose):
    count = len(draws)
    from_slot = draws[1] if with_start_pose else draws[0]
    search = max(start_frame, int(math.floor(from_slot - 0.5)))
    moves = [f for f in range(search, stop_frame) if moving(f, STILL_LEVEL)]
    needed = count - 1 if with_start_pose else count
    if len(moves) < needed:
        raise SystemExit(
            f"{stage} {label}: only {len(moves)} of the {needed} frames the camera drew after its"
            f" first step are in the capture (slots {search}-{stop_frame})")
    kept = ([moves[0] - 1] if with_start_pose else []) + moves[:needed]
    lags = [kept[i] - draws[i] for i in range(1 if with_start_pose else 0, count)]
    LAGS.append((max(lags) - min(lags), stage, label))
    taken = set(kept)
    STEP_LEVELS.append((min(STEPS[f - 1] for f in kept[1:]), stage, label))
    steps = [STEPS[f - 1] for f in kept[1:]]
    again = repeated(steps)
    if again:
        at_slot = kept[1:][again[0]]
        raise SystemExit(
            f"{stage} {label}: the picture at capture slot {at_slot} is the one before it again (step"
            f" {steps[again[0]]:.2f} against {steps[max(0, again[0] - 1)]:.2f} before it): a planned"
            " pose is missing from the capture; record the stage again")
    CLOSEST.append((min(ratios(steps)), stage, label))
    REPEAT_LEVELS.append(
        (max((STEPS.get(f - 1, 0.0) for f in range(kept[0], kept[-1]) if f not in taken), default=0.0),
         stage, label))
    return kept


for index, (stage, s1, e1, s2, e2) in enumerate(stages):
    if stage not in PATHS:
        raise SystemExit(f"{stage}: the log has no path check line for it")
    shot_frames, palette_frame = PATHS[stage]
    drawn = DRAWS.get(stage, [])
    if len(drawn) != shot_frames:
        raise SystemExit(f"{stage}: the log has {len(drawn)} FRAME lines, the path check {shot_frames}")
    for half in (stage, stage + PALETTE_HALF):
        begin, end = DROPS.get((half, "start")), DROPS.get((half, "end"))
        if begin is None or end is None:
            raise SystemExit(f"{half}: the log has no CAPTURE_DROPS line for its start and end")
        if end != begin:
            raise SystemExit(f"{half}: the recorder dropped {end - begin} frames while the half ran:"
                             " a dropped frame is a pose the film cannot show; record it again")
    slots = [at(ms) * RATE for ms in drawn]
    floor = 0 if index == 0 else frame_at(at(stages[index - 1][4]))
    off = take_half(stage, "vanilla half", max(floor, frame_at(at(s1) - LEAD)),
                    frame_at(at(e1) + TRAIL), slots[:palette_frame], True)
    on = take_half(stage, "palette half", frame_at(at(s2) - LEAD),
                   frame_at(at(e2) + TRAIL), slots[palette_frame:], False)
    off_frames = len(off)
    on_frames = len(on)
    off_len = off_frames / RATE
    on_len = on_frames / RATE
    length = off_len + on_len
    graph.append(
        f"[cfr]select='{select(off)}',setpts=N/({RATE:.0f}*TB)[v{index}a];"
        f"[cfr]select='{select(on)}',setpts=N/({RATE:.0f}*TB)[v{index}b];"
        f"[v{index}a][v{index}b]concat=n=2:v=1:a=0[v{index}]")
    parts.append((stage, length, off_len))
    position += length
    print(f"{stage}: {off_frames}+{on_frames} frames, vanilla {off[0]}-{off[-1]}, palette {on[0]}-{on[-1]}"
          f" of the capture ({off[-1] - off[0] + 1 - off_frames} + {on[-1] - on[0] + 1 - on_frames}"
          " repeated slots dropped)", flush=True)

graph.append("".join(f"[v{i}]" for i in range(len(parts))) + f"concat=n={len(parts)}:v=1:a=0[vout]")

print(f"largest spread of a half's frame lags (capture slot minus draw slot): {max(LAGS)[0]:.1f} slots"
      f" ({max(LAGS)[1:]})", flush=True)
print(f"smallest camera step {min(STEP_LEVELS)[0]:.2f} ({min(STEP_LEVELS)[1:]}), largest repeated"
      f" slot {max(REPEAT_LEVELS)[0]:.3f} ({max(REPEAT_LEVELS)[1:]}), level {STILL_LEVEL}", flush=True)
print(f"smallest step against its neighbours' median {min(CLOSEST)[0]:.2f} ({min(CLOSEST)[1:]})", flush=True)
print("encoding...", flush=True)
subprocess.run([
    "ffmpeg", "-v", "error", "-y", "-i", str(video_path),
    "-filter_complex", ";".join(graph), "-map", "[vout]", "-an",
    "-c:v", "libx264", "-preset", "medium", "-crf", "18", "-pix_fmt", "yuv420p",
    "-r", f"{RATE:.0f}", str(out_path),
], check=True)

entries = []
position = 0.0
for stage, length, off_len in parts:
    fields = summary.get(stage, [])
    shot = {
        "stage": stage,
        "video_start_s": round(position, 3),
        "video_end_s": round(position + length, 3),
        "palette_at_s": round(position + off_len, 3),
    }
    if fields:
        shot.update({
            "title": fields[1],
            "subtitle": fields[2],
            "camera": " | ".join(fields[4:8]),
            "final_pitch_deg": float(fields[7].removeprefix("final pitch ")),
            "mobs_at_start": fields[8].removeprefix("mobs at start "),
            "mobs_at_end": fields[9].removeprefix("mobs at end "),
        })
    entries.append(shot)
    print(f"{len(entries):2d} {position:7.2f}s {length:5.2f}s {stage}")
    position += length

sidecar_path.write_text(json.dumps({
    "video": str(out_path),
    "source_recording": str(video_path),
    "audio": "none",
    "shots": entries,
}, indent=2) + "\n")
print("wrote", out_path, "and", sidecar_path)
