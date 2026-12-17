import copy
import math
import unittest

from check_film_continuity import (
    FPS,
    FRAME_STEP_DEGREES,
    STATE_END_MARKER_FRAME,
    STATE_FRAMES,
    structure_of,
    validate,
)


def make_film():
    groups = [
        ("bastion", 2),
        ("end_city", 6),
        ("fortress", 9),
        ("village", 6),
    ]
    stages = []
    for structure, count in groups:
        for i in range(count):
            variant = (
                f"{structure}_nether"
                if structure in ("end_city", "village") and i >= 2
                else (
                    f"{structure}_end"
                    if structure in ("bastion", "fortress") and i >= count - 1
                    else f"{structure}_overworld"
                )
            )
            stages.append(f"{variant}/b{i}")
    stage_map = []
    lines = [f"[DSV] {len(stages)} stages:"]
    for stage in stages:
        lines.append(f"[DSV]   {stage} []")
    markers = []
    frames = []
    clip_frame = 0
    for turn, stage in enumerate(stages):
        stage_id = stage
        for half in (0, 1):
            key = stage_id if half == 0 else stage_id + "/on"
            start = int(round((clip_frame + 20) * 1000 / FPS))
            finish = int(round((clip_frame + 20 + STATE_END_MARKER_FRAME) * 1000 / FPS))
            stage_map.append(
                {
                    "stage": key,
                    "startFrame": clip_frame,
                    "endFrameExclusive": clip_frame + STATE_FRAMES,
                    "sourceStartMillis": start,
                }
            )
            markers += [
                f"STAGE_START {start} {key}",
                f"STAGE_END {finish} {key}",
            ]
            clip_frame += STATE_FRAMES
        lines.append(f"[DSV] {stage} camera: centre=(0.0, 0.0, 0.0) radius 10.0")
        for index in range(120):
            angle = math.radians(turn * 90.0 + index * FRAME_STEP_DEGREES)
            x = math.cos(angle) * 10.0
            z = math.sin(angle) * 10.0
            lines.append(
                f"[DSV] FRAME {stage} {index} 0 {x:.6f} 0.0 {z:.6f} 0.0 0.0 "
                + ("on" if index >= 60 else "off")
            )
    log = "\n".join(markers + lines) + "\n"
    size = 59 * 37
    raw = b"".join(
        bytes([(frame * 7) % 251]) * size
        for frame in range(len(stage_map) * STATE_FRAMES)
    )
    return stage_map, log, raw


class CheckFilmContinuityTest(unittest.TestCase):
    def setUp(self):
        self.stage_map, self.log, self.raw = make_film()

    def problems(self, stage_map=None, log=None, raw="default"):
        return validate(
            self.stage_map if stage_map is None else stage_map,
            self.log if log is None else log,
            self.raw if raw == "default" else raw,
        )

    def test_a_continuous_quarter_turn_film_passes(self):
        self.assertEqual(self.problems(), [])

    def test_same_structures_must_stay_grouped(self):
        stages = [entry["stage"].split("/")[0] for entry in self.stage_map[::2]]
        self.assertEqual([structure_of(s + "/x") for s in stages[:2]], ["bastion", "bastion"])
        lines = self.log.splitlines()
        # Move one fortress biome ahead of the end_city block in both the log list and frame order.
        log = self.log.replace("[DSV]   fortress_overworld/b0 []\n", "")
        log = log.replace(
            "[DSV]   end_city_overworld/b0 []\n",
            "[DSV]   fortress_overworld/b0 []\n[DSV]   end_city_overworld/b0 []\n",
        )
        self.assertIsNotNone(lines)
        problems = self.problems(log=log)
        self.assertTrue(any("differs" in problem or "returns" in problem for problem in problems))

    def test_each_cut_has_the_exact_marker_span(self):
        log = self.log.replace(
            "STAGE_END", "STAGE_END", 1
        )
        # Add one frame (16.7 ms) to the first end marker.
        lines = log.splitlines()
        for i, line in enumerate(lines):
            if line.startswith("STAGE_END "):
                parts = line.split()
                parts[1] = str(int(parts[1]) + 17)
                lines[i] = " ".join(parts)
                break
        problems = self.problems(log="\n".join(lines) + "\n")
        self.assertTrue(any("end marker is" in problem for problem in problems))

    def test_phase_must_continue_across_palette_and_biome_cuts(self):
        log = self.log.replace(
            "[DSV] FRAME bastion_overworld/b0 60 0 ",
            "[DSV] FRAME bastion_overworld/b0 60 0 ",
        )
        # Rotate frame 60 of the first stage by an extra 2 degrees around its centre.
        target = "[DSV] FRAME bastion_overworld/b0 60 0 "
        lines = self.log.splitlines()
        for i, line in enumerate(lines):
            if line.startswith(target):
                parts = line.split()
                angle = math.radians(60 * FRAME_STEP_DEGREES + 2.0)
                parts[5] = f"{math.cos(angle) * 10.0:.6f}"
                parts[7] = f"{math.sin(angle) * 10.0:.6f}"
                lines[i] = " ".join(parts)
                break
        problems = self.problems(log="\n".join(lines) + "\n")
        self.assertTrue(
            any("palette boundary" in problem for problem in problems), problems
        )

    def test_a_held_frame_on_a_cut_is_caught_in_the_decoded_frames(self):
        size = 59 * 37
        data = bytearray(self.raw)
        boundary = self.stage_map[1]["startFrame"]
        data[boundary * size:(boundary + 1) * size] = data[(boundary - 1) * size:boundary * size]
        problems = self.problems(raw=bytes(data))
        self.assertTrue(any("camera is holding" in problem for problem in problems), problems)

    def test_a_short_half_is_caught(self):
        stage_map = copy.deepcopy(self.stage_map)
        stage_map[0]["endFrameExclusive"] -= 1
        problems = self.problems(stage_map=stage_map, raw=None)
        self.assertTrue(any("holds 59 frames" in problem for problem in problems), problems)


if __name__ == "__main__":
    unittest.main()
