#!/usr/bin/env python3
"""Checks a trimmed DimensionStructureVariants film for continuous quarter-turn motion.

usage: check_film_continuity.py LOG VIDEO OUT.stages.json

The film must contain 23 biome stages, each with a vanilla and a palette half of
exactly 60 frames at 60 fps. Stage order groups the same structure across its
biomes, every palette and biome cut advances the orbit by the same 0.75 degree
frame step, the stage end markers leave the trim's seven whole trail frames, and
the actual trimmed frames exist at 60 fps with different pictures on both sides
of every cut.
"""
import json
import math
import re
import statistics
import subprocess
import sys
from pathlib import Path

FPS = 60
SHOT_FRAMES = 120
STATE_FRAMES = 60
PALETTE_FRAME = 60
STATE_TRAIL_FRAMES = 7
STATE_END_MARKER_FRAME = STATE_FRAMES - 1 - STATE_TRAIL_FRAMES
REVOLUTIONS = 0.25
FRAME_STEP_DEGREES = 360.0 * REVOLUTIONS / SHOT_FRAMES
ANGLE_TOLERANCE_DEGREES = 0.03
MARKER_FRAME_TOLERANCE = 0.25
MIN_BOUNDARY_DIFF = 0.05
RULE_FAILURE_STATUS = 3
EXPECTED_BIOMES = 23

START = re.compile(r"STAGE_START (\d+) (\S+)")
END = re.compile(r"STAGE_END (\d+) (\S+)")
FRAME = re.compile(
    r"\[DSV\] FRAME (\S+) (\d+) (\d+) "
    r"([-0-9.]+) ([-0-9.]+) ([-0-9.]+) ([-0-9.]+) ([-0-9.]+) (on|off)"
)
CENTER = re.compile(
    r"\[DSV\] (\S+) camera: centre=\(([-0-9.]+), ([-0-9.]+), ([-0-9.]+)\)"
)
LISTED = re.compile(r"\[DSV\]   (\S+)")


def structure_of(stage: str) -> str:
    variant = stage.split("/", 1)[0]
    return variant.rsplit("_", 1)[0]


def parse_markers(log: str) -> dict:
    starts = {}
    ends = {}
    for timestamp, stage in START.findall(log):
        starts[stage] = int(timestamp)
    for timestamp, stage in END.findall(log):
        ends[stage] = int(timestamp)
    return {"start": starts, "end": ends}


def parse_frames(log: str) -> tuple:
    frames = {}
    centers = {}
    for match in CENTER.finditer(log):
        centers[match.group(1)] = tuple(float(match.group(i)) for i in (2, 3, 4))
    for match in FRAME.finditer(log):
        stage = match.group(1)
        frames.setdefault(stage, []).append(
            {
                "index": int(match.group(2)),
                "x": float(match.group(4)),
                "y": float(match.group(5)),
                "z": float(match.group(6)),
                "yaw": float(match.group(7)),
                "pitch": float(match.group(8)),
                "palette": match.group(9) == "on",
            }
        )
    return frames, centers


def parse_stage_list(log: str) -> list:
    listed = []
    active = False
    for line in log.splitlines():
        if "[DSV] " in line and " stages:" in line:
            active = True
            continue
        if active:
            match = LISTED.search(line)
            if match:
                listed.append(match.group(1))
            else:
                active = False
    return listed


def wrap_degrees(value: float) -> float:
    value = (value + 180.0) % 360.0 - 180.0
    return value


def frame_angle(frame: dict, center: tuple) -> float:
    return math.degrees(
        math.atan2(frame["z"] - center[2], frame["x"] - center[0])
    )


def boundary_diff(frames: list, boundary: int, width: int = 59, height: int = 37) -> float:
    size = width * height
    a = frames[(boundary - 1) * size:boundary * size]
    b = frames[boundary * size:(boundary + 1) * size]
    if len(a) != size or len(b) != size:
        raise ValueError(f"no frames around boundary {boundary}")
    return sum(abs(x - y) for x, y in zip(a, b)) / size


def validate(stage_map: list, log: str, raw_frames: bytes = None) -> list:
    problems = []
    if not stage_map:
        return ["no clips in the stage map"]
    markers = parse_markers(log)
    logged_frames, centers = parse_frames(log)
    listed = parse_stage_list(log)

    entries = []
    cursor = 0
    for clip in stage_map:
        if clip.get("startFrame") != cursor:
            problems.append(
                f"clip {clip.get('stage')} starts at {clip.get('startFrame')}, expected {cursor}"
            )
        held = clip.get("endFrameExclusive", 0) - clip.get("startFrame", 0)
        if held != STATE_FRAMES:
            problems.append(
                f"clip {clip.get('stage')} holds {held} frames, expected {STATE_FRAMES}"
            )
        cursor = clip.get("startFrame", 0) + held
        entries.append(clip)
    if entries and cursor != len(entries) * STATE_FRAMES:
        problems.append(f"the film has {cursor} frames, expected {len(entries) * STATE_FRAMES}")

    stages = []
    for index in range(0, len(entries), 2):
        if index + 1 >= len(entries):
            problems.append(f"stage {entries[index].get('stage')} has no palette half")
            break
        first = entries[index]["stage"]
        second = entries[index + 1]["stage"]
        if second != first + "/on":
            problems.append(
                f"stage {first} is followed by {second}, not its /on half"
            )
        stages.append(first)
    if len(stages) != EXPECTED_BIOMES:
        problems.append(f"the film has {len(stages)} biome stages, expected {EXPECTED_BIOMES}")
    seen_structures = set()
    previous_structure = None
    for stage in stages:
        structure = structure_of(stage)
        if structure != previous_structure:
            if structure in seen_structures:
                problems.append(
                    f"stage {stage} returns to structure {structure} after another structure"
                )
            seen_structures.add(structure)
            previous_structure = structure
    if listed and listed != stages:
        problems.append(
            "logged stage order differs from the trimmed stage map: "
            + ", ".join(f"{a}!={b}" for a, b in zip(listed, stages) if a != b)
        )

    for clip in entries:
        stage = clip["stage"]
        if stage not in markers["start"] or stage not in markers["end"]:
            problems.append(f"stage {stage} is missing a STAGE_START or STAGE_END marker")
            continue
        start_ms = markers["start"][stage]
        end_ms = markers["end"][stage]
        marker_frames = (end_ms - start_ms) * FPS / 1000.0
        if abs(marker_frames - STATE_END_MARKER_FRAME) > MARKER_FRAME_TOLERANCE:
            problems.append(
                f"stage {stage} end marker is {marker_frames:.2f} frames after its start,"
                f" expected {STATE_END_MARKER_FRAME}"
            )
        source_start = clip.get("sourceStartMillis")
        if not isinstance(source_start, (int, float)):
            problems.append(f"clip {stage} has no numeric sourceStartMillis")
        elif abs(source_start - start_ms) > 1.5:
            problems.append(
                f"clip {stage} starts {source_start - start_ms:.1f} ms from its start marker"
            )

    global_frames = []
    for stage in stages:
        frames = logged_frames.get(stage, [])
        if len(frames) != SHOT_FRAMES:
            problems.append(
                f"stage {stage} logged {len(frames)} camera frames, expected {SHOT_FRAMES}"
            )
            continue
        indexes = [frame["index"] for frame in frames]
        if indexes != list(range(SHOT_FRAMES)):
            problems.append(f"stage {stage} logged camera frames out of order")
        for index, frame in enumerate(frames):
            if frame["palette"] != (index >= PALETTE_FRAME):
                problems.append(
                    f"stage {stage} frame {index} has palette {frame['palette']}"
                )
        center = centers.get(stage)
        if center is None:
            problems.append(f"stage {stage} has no camera centre log line")
            continue
        for frame in frames:
            global_frames.append((stage, frame, frame_angle(frame, center)))

    for i in range(1, len(global_frames)):
        prev_stage, prev_frame, prev_angle = global_frames[i - 1]
        stage, frame, angle = global_frames[i]
        delta = wrap_degrees(angle - prev_angle)
        if abs(delta - FRAME_STEP_DEGREES) > ANGLE_TOLERANCE_DEGREES:
            where = (
                f"{prev_stage}[{prev_frame['index']}] -> {stage}[{frame['index']}]"
            )
            if prev_stage == stage and frame["index"] == PALETTE_FRAME:
                where += " palette boundary"
            elif prev_stage != stage:
                where += " biome boundary"
            problems.append(
                f"camera angle step {delta:.4f} degrees at {where},"
                f" expected {FRAME_STEP_DEGREES:.4f}"
            )

    if raw_frames is not None:
        if len(raw_frames) % (59 * 37) != 0:
            problems.append("the decoded low-resolution frame stream is not whole frames")
        else:
            frames_held = len(raw_frames) // (59 * 37)
            if frames_held != len(entries) * STATE_FRAMES:
                problems.append(
                    f"the video has {frames_held} decoded frames,"
                    f" expected {len(entries) * STATE_FRAMES}"
                )
            for entry in entries:
                start = entry.get("startFrame", 0)
                end = min(entry.get("endFrameExclusive", 0), frames_held)
                for frame in range(start + 1, end):
                    difference = boundary_diff(raw_frames, frame)
                    if difference < MIN_BOUNDARY_DIFF:
                        problems.append(
                            f"frames {frame - 1}/{frame} inside clip {entry['stage']} differ by"
                            f" only {difference:.4f}; the camera is holding inside the clip"
                        )
            for entry in entries[1:]:
                boundary = entry["startFrame"]
                if not 1 <= boundary < frames_held:
                    problems.append(
                        f"clip {entry['stage']} boundary {boundary} is outside the video"
                    )
                    continue
                difference = boundary_diff(raw_frames, boundary)
                if difference < MIN_BOUNDARY_DIFF:
                    problems.append(
                        f"frames around cut {entry['stage']} at frame {boundary} differ by"
                        f" only {difference:.4f}; the camera is holding across the cut"
                    )
    return problems


def validate_times(times: list, expected_frames: int) -> list:
    problems = []
    if len(times) != expected_frames:
        problems.append(f"ffprobe found {len(times)} video frames, expected {expected_frames}")
    elif times:
        gaps = [b - a for a, b in zip(times, times[1:])]
        interval = 1.0 / FPS
        if gaps:
            median = statistics.median(gaps)
            if abs(median - interval) > 1.0E-4:
                problems.append(
                    f"video frame interval is {median:.6f} s, expected {interval:.6f}"
                )
            if any(abs(gap - interval) > 1.0E-4 for gap in gaps):
                problems.append("video frame timestamps are not an even 60 fps grid")
    return problems


def frame_times(video: Path) -> list:
    probe = subprocess.run(
        [
            "ffprobe", "-v", "error", "-select_streams", "v:0",
            "-show_entries", "packet=pts_time", "-of", "csv=p=0", str(video),
        ],
        check=True, capture_output=True, text=True,
    )
    return sorted(
        float(line.strip().strip(","))
        for line in probe.stdout.splitlines()
        if line.strip().strip(",") not in ("", "N/A")
    )


def decode_lowres(video: Path) -> bytes:
    result = subprocess.run(
        [
            "ffmpeg", "-v", "error", "-i", str(video), "-an",
            "-vf", "crop=1180:750:370:165,scale=59:37,format=gray",
            "-f", "rawvideo", "pipe:1",
        ],
        check=True, capture_output=True,
    )
    return result.stdout


def main(argv) -> int:
    if len(argv) != 4:
        print(__doc__.strip(), file=sys.stderr)
        return 2
    log_path, video_path, stages_path = (Path(value) for value in argv[1:])
    stage_map = json.loads(stages_path.read_text())
    log = log_path.read_text(errors="replace")
    video = Path(video_path)
    times = frame_times(video)
    expected = len(stage_map) * STATE_FRAMES
    problems = validate_times(times, expected)
    raw = decode_lowres(video)
    problems += validate(stage_map, log, raw)
    for problem in problems:
        print("FAIL", problem)
    if problems:
        return RULE_FAILURE_STATUS
    print(
        f"OK: {len(stage_map)} clips, {expected} frames at {FPS} fps, "
        f"{len(stage_map) // 2} grouped biome stages, seamless 0.75 degree steps"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
