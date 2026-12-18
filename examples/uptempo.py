#!/usr/bin/env python3
"""Rebuild Redline Signal's score and original synth one-shots."""

import json
import math
from pathlib import Path

from genre_kits import RES, ROOT, SR, TEST_RES, hit, pattern, project, slot, write_wav


def kick(seconds, body_hz, zap):
    """Pitch-diving attack into a short, saturated tonal tail."""
    phase = 0.0
    for frame in range(round(SR * seconds)):
        t = frame / SR
        hz = body_hz + 285 * math.exp(-t / 0.012) + zap * math.exp(-t / 0.0028)
        phase += math.tau * hz / SR
        body = math.sin(phase) + 0.20 * math.sin(3 * phase)
        edge = 0.44 * math.sin(phase * 2.45) * math.exp(-t / 0.027)
        drive = 2.0 + 1.8 * math.exp(-t / 0.035)
        fade = min(1.0, t / 0.0007, (seconds - t) / 0.018)
        yield math.tanh((body + edge) * drive) * math.exp(-t / 0.085) * fade


def rave_stab():
    seconds = 0.31
    for frame in range(round(SR * seconds)):
        t = frame / SR
        sound = 0.0
        for hz in (261.626, 311.127, 391.995):
            for cents in (-9, 0, 9):
                phase = math.tau * hz * 2 ** (cents / 1200) * t
                for partial in range(1, 10):
                    sound += math.sin(phase * partial) * math.exp(-t * partial * 1.4) / partial
        fade = min(1.0, t / 0.003, (seconds - t) / 0.025)
        yield math.tanh(sound * 0.23) * math.exp(-t / 0.082) * fade


def lane(channel, steps, pitch=48, volume=100):
    return [hit(channel, step, pitch, volume) for step in steps]


def pitched(channel, notes):
    return [hit(channel, step, pitch, volume) for step, pitch, volume in notes]


def sample(index, name, filename, cutoff, root, level, decay=127):
    return {**slot(index, name, f"bundled:{filename}", cutoff, root, level), "decay": decay}


def build():
    folder = Path(RES) / "redline"
    write_wav(str(folder / "punch.wav"), list(kick(0.228, 65.406, 480)))
    write_wav(str(folder / "piep.wav"), list(kick(0.212, 130.813, 1420)))
    write_wav(str(folder / "rave-stab.wav"), list(rave_stab()))

    samples = [
        sample(0, "redline punch", "redline/punch.wav", 123, 48, 122),
        sample(1, "piep kick", "redline/piep.wav", 127, 48, 104),
        sample(2, "dist hat", "hat.wav", 124, 48, 54, 35),
        sample(3, "dist clap", "clap.wav", 114, 48, 76, 80),
        sample(4, "minor rave stab", "redline/rave-stab.wav", 111, 48, 68),
        sample(5, "open hat", "open.wav", 116, 48, 66, 75),
        sample(6, "Houston transmission", "redline/houston.wav", 122, 48, 91),
        sample(7, "Eagle has landed", "redline/eagle.wav", 122, 48, 94),
    ]

    offbeats = lane(2, (2, 6, 10, 14), volume=79)
    backbeat = lane(3, (4, 12), volume=89)
    motifs = pitched(4, [(2, 48, 100), (7, 51, 79), (10, 46, 90), (14, 43, 82)])
    patterns = [
        pattern("SIGNAL", lane(6, (0,), volume=115)),
        pattern("BUILD", [
            *lane(0, (0, 8), volume=80), *offbeats, *backbeat,
            *pitched(4, [(3, 48, 85), (11, 51, 80)]),
        ]),
        pattern("REDLINE", [
            *pitched(0, [(0, 48, 127), (4, 48, 122), (8, 46, 124), (12, 43, 124)]),
            *offbeats, *backbeat, *motifs, *lane(5, (6, 14), volume=73),
        ]),
        pattern("PIEP", [
            *pitched(1, [(0, 48, 124), (4, 51, 112), (8, 46, 121), (12, 43, 117)]),
            *offbeats, *backbeat, *lane(5, (2, 6, 10, 14), volume=69),
            *pitched(4, [(2, 48, 85), (10, 46, 80)]),
        ]),
        pattern("FILL", [
            *lane(0, (0, 4), volume=118), *lane(1, (8, 10, 12, 13, 14, 15), volume=106),
            *lane(3, (4, 11, 13, 15), volume=78), *lane(4, (2,), volume=84),
        ]),
        pattern("BLACKOUT", lane(7, (0,), volume=115)),
        pattern("SWITCH", [
            *pitched(0, [(0, 48, 127), (8, 46, 124)]),
            *pitched(1, [(4, 48, 120), (12, 43, 121), (15, 55, 96)]),
            *offbeats, *backbeat, *motifs, *lane(5, (2, 10), volume=73),
        ]),
        pattern("TAIL", [
            *pitched(4, [(0, 48, 71), (6, 48, 43), (12, 48, 22)]),
        ]),
    ]
    bars = [
        0, 7, 7, 1, 1, 1, 4, 7,                         # intro
        2, 2, 2, 6, 2, 2, 6, 4,                         # first drop
        2, 6, 2, 6, 2, 2, 6, 4,
        5, 7, 7, 7, 7, 1, 1, 4,                         # radio break and build
        3, 3, 6, 3, 3, 6, 3, 4,                         # piep drop
        3, 6, 3, 3, 2, 6, 3, 4,
        6, 2, 6, 2, 1, 1, 7, 7,                         # outro
    ]
    kit = ["KICK", "SNARE", "HAT", "CLAP", "TOM", "RIM", "COWBELL", "CYMBAL"]
    song = project("Redline Signal", 228, patterns, kit, samples, bars)
    # Omit trailing rests; Tracksmith pads each channel to the pattern length.
    for item in song["patterns"]:
        for channel in item["channels"]:
            cells = channel["cells"]
            while cells and not cells[-1]:
                cells.pop()
    text = json.dumps(song, indent=2) + "\n"
    for folder in (Path(ROOT) / "examples", Path(TEST_RES)):
        (folder / "redline-signal.tsm").write_text(text, encoding="utf-8")


if __name__ == "__main__":
    build()
