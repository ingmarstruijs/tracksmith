#!/usr/bin/env python3
"""Original Tracksmith example songs. Synthesizes short 48 kHz one-shots and writes .tsm projects.

Nothing here is sliced from a record. Each kit is a few oscillators and noise bursts.
"""

import json
import math
import os
import random
import struct
import wave

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "composeApp", "src", "commonMain", "resources")
TEST_RES = os.path.join(ROOT, "composeApp", "src", "commonTest", "resources")
SR = 48_000


def write_wav(path, samples):
    peak = max(abs(sample) for sample in samples) or 1.0
    scale = 0.86 / peak
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with wave.open(path, "wb") as handle:
        handle.setnchannels(1)
        handle.setsampwidth(2)
        handle.setframerate(SR)
        frames = bytearray()
        for sample in samples:
            value = int(max(-1.0, min(1.0, sample * scale)) * 32767)
            frames += struct.pack("<h", value)
        handle.writeframes(frames)


def noise(rng, count):
    return [rng.uniform(-1.0, 1.0) for _ in range(count)]


def sine_sweep(start_hz, end_hz, seconds, decay, click=0.0):
    count = int(SR * seconds)
    phase = 0.0
    out = []
    for index in range(count):
        t = index / count
        hz = end_hz + (start_hz - end_hz) * math.exp(-t * 7.0)
        phase += 2.0 * math.pi * hz / SR
        env = math.exp(-index / (SR * decay))
        click_env = math.exp(-index / (SR * 0.003)) if index < int(SR * 0.012) else 0.0
        out.append(math.sin(phase) * env + click * click_env * math.sin(phase * 2.7))
    return out


def noise_hit(rng, seconds, decay, hp=0.0):
    count = int(SR * seconds)
    raw = noise(rng, count)
    out = []
    low = 0.0
    for index, sample in enumerate(raw):
        low += hp * (sample - low)
        shaped = sample - low if hp else sample
        out.append(shaped * math.exp(-index / (SR * decay)))
    return out


def tone(hz, seconds, decay, harmonics=1):
    count = int(SR * seconds)
    out = []
    for index in range(count):
        t = index / SR
        env = math.exp(-index / (SR * decay))
        sample = 0.0
        for partial in range(1, harmonics + 1):
            sample += math.sin(2.0 * math.pi * hz * partial * t) / partial
        out.append(sample * env)
    return out


def chord(hertz, seconds, decay):
    layers = [tone(hz, seconds, decay, harmonics=2) for hz in hertz]
    count = max(len(layer) for layer in layers)
    mixed = []
    for index in range(count):
        mixed.append(sum(layer[index] if index < len(layer) else 0.0 for layer in layers))
    return mixed


def mix(*layers):
    count = max(len(layer) for layer in layers)
    out = []
    for index in range(count):
        out.append(sum(layer[index] if index < len(layer) else 0.0 for layer in layers))
    return out


def pad(samples, seconds):
    count = int(SR * seconds)
    if len(samples) >= count:
        return samples[:count]
    return samples + [0.0] * (count - len(samples))


def kit_house(folder):
    rng = random.Random(124)
    write_wav(os.path.join(folder, "kick.wav"), sine_sweep(150, 49, 0.28, 0.09, click=0.55))
    write_wav(os.path.join(folder, "clap.wav"), mix(
        noise_hit(rng, 0.18, 0.045, hp=0.35),
        [0.0] * int(SR * 0.012) + noise_hit(rng, 0.16, 0.05, hp=0.35),
    ))
    write_wav(os.path.join(folder, "hat.wav"), noise_hit(rng, 0.045, 0.012, hp=0.72))
    write_wav(os.path.join(folder, "open.wav"), noise_hit(rng, 0.28, 0.09, hp=0.62))
    write_wav(os.path.join(folder, "bass.wav"), sine_sweep(70, 55, 0.32, 0.16))
    write_wav(os.path.join(folder, "rim.wav"), tone(980, 0.06, 0.012, harmonics=3))
    write_wav(os.path.join(folder, "stab.wav"), chord([196.0, 233.0, 294.0], 0.22, 0.07))
    write_wav(os.path.join(folder, "shaker.wav"), noise_hit(rng, 0.07, 0.02, hp=0.8))


def kit_boom(folder):
    rng = random.Random(92)
    write_wav(os.path.join(folder, "kick.wav"), sine_sweep(90, 42, 0.55, 0.22, click=0.15))
    write_wav(os.path.join(folder, "snare.wav"), mix(
        tone(180, 0.28, 0.08, harmonics=2),
        noise_hit(rng, 0.22, 0.06, hp=0.25),
    ))
    write_wav(os.path.join(folder, "hat.wav"), noise_hit(rng, 0.06, 0.018, hp=0.55))
    write_wav(os.path.join(folder, "open.wav"), noise_hit(rng, 0.2, 0.07, hp=0.5))
    write_wav(os.path.join(folder, "bass.wav"), sine_sweep(62, 41, 0.48, 0.24))
    write_wav(os.path.join(folder, "perc.wav"), tone(640, 0.05, 0.01, harmonics=4))
    write_wav(os.path.join(folder, "keys.wav"), chord([164.8, 196.0, 246.9], 0.4, 0.16))
    write_wav(os.path.join(folder, "crackle.wav"), noise_hit(rng, 0.03, 0.008, hp=0.2))


def kit_razor(folder):
    rng = random.Random(174)
    write_wav(os.path.join(folder, "kick.wav"), sine_sweep(180, 58, 0.12, 0.035, click=0.7))
    write_wav(os.path.join(folder, "snare.wav"), mix(
        tone(220, 0.12, 0.03, harmonics=3),
        noise_hit(rng, 0.1, 0.025, hp=0.4),
    ))
    write_wav(os.path.join(folder, "hat.wav"), noise_hit(rng, 0.03, 0.008, hp=0.78))
    write_wav(os.path.join(folder, "open.wav"), noise_hit(rng, 0.12, 0.035, hp=0.7))
    reese = mix(tone(55, 0.2, 0.08, harmonics=4), tone(56.4, 0.2, 0.08, harmonics=4))
    write_wav(os.path.join(folder, "bass.wav"), reese)
    write_wav(os.path.join(folder, "rim.wav"), tone(1400, 0.04, 0.008, harmonics=2))
    write_wav(os.path.join(folder, "stab.wav"), chord([311.1, 369.9, 466.2], 0.1, 0.03))
    write_wav(os.path.join(folder, "ride.wav"), noise_hit(rng, 0.16, 0.05, hp=0.66))


def kit_dub(folder):
    rng = random.Random(72)
    write_wav(os.path.join(folder, "kick.wav"), sine_sweep(70, 46, 0.4, 0.18, click=0.08))
    write_wav(os.path.join(folder, "rim.wav"), mix(
        tone(420, 0.08, 0.02, harmonics=3),
        noise_hit(rng, 0.05, 0.012, hp=0.15),
    ))
    write_wav(os.path.join(folder, "hat.wav"), noise_hit(rng, 0.05, 0.016, hp=0.4))
    write_wav(os.path.join(folder, "skank.wav"), chord([146.8, 174.6, 220.0], 0.12, 0.035))
    write_wav(os.path.join(folder, "bass.wav"), sine_sweep(50, 41, 0.7, 0.32))
    write_wav(os.path.join(folder, "perc.wav"), tone(880, 0.07, 0.016, harmonics=2))
    write_wav(os.path.join(folder, "organ.wav"), chord([130.8, 164.8, 196.0], 0.5, 0.2))
    write_wav(os.path.join(folder, "shaker.wav"), noise_hit(rng, 0.08, 0.025, hp=0.6))


def hit(channel, row, pitch, volume):
    return (channel, row, pitch, channel + 1, volume)


def pattern(name, hits, rows=16):
    grid = [[{} for _ in range(rows)] for _ in range(8)]
    for channel, row, pitch, instrument, volume in hits:
        grid[channel][row] = {
            "pitch": pitch,
            "instrument": instrument,
            "volume": volume,
            "effect": 0,
        }
    return {
        "name": name,
        "channels": [{"cells": grid[channel]} for channel in range(8)],
    }


def empty_pattern(index, rows=16):
    return pattern("%02d" % (index + 1), [], rows)


def slot(index, name, path, cutoff, root, level):
    return {
        "slot": index,
        "name": name,
        "path": path,
        "cutoff": cutoff,
        "root": root,
        "level": level,
        "decay": 110,
    }


def project(name, bpm, patterns, kit, samples, bars):
    while len(patterns) < 8:
        patterns.append(empty_pattern(len(patterns)))
    return {
        "name": name,
        "bpm": bpm,
        "patternLength": 16,
        "patterns": patterns,
        "kit": kit,
        "slotSamples": samples,
        "activePattern": 0,
        "chain": bars,
        "arrangements": [{"name": "Main", "bars": bars}],
        "arrangement": 0,
    }


def dump(document, filename):
    text = json.dumps(document, indent=2) + "\n"
    for folder in (os.path.join(ROOT, "examples"), TEST_RES):
        os.makedirs(folder, exist_ok=True)
        with open(os.path.join(folder, filename), "w", encoding="utf-8") as handle:
            handle.write(text)


def hats(channel, loud, quiet):
    hits = []
    for row in range(16):
        hits.append(hit(channel, row, 48, loud if row % 2 == 0 else quiet))
    return hits


def build():
    house = os.path.join(RES, "house")
    boom = os.path.join(RES, "boom")
    razor = os.path.join(RES, "razor")
    dub = os.path.join(RES, "dub")
    kit_house(house)
    kit_boom(boom)
    kit_razor(razor)
    kit_dub(dub)

    groove = pattern("GROOVE", [
        hit(0, 0, 48, 124), hit(0, 4, 48, 124), hit(0, 8, 48, 124), hit(0, 12, 48, 120),
        hit(1, 4, 48, 108), hit(1, 12, 48, 108),
        *hats(2, 64, 42),
        hit(3, 14, 48, 88),
        hit(4, 0, 36, 100), hit(4, 7, 36, 78), hit(4, 8, 34, 96), hit(4, 12, 39, 86),
        hit(6, 0, 55, 70), hit(6, 8, 55, 64),
        *hats(7, 34, 28),
    ])
    lift = pattern("LIFT", [
        hit(0, 0, 48, 124), hit(0, 4, 48, 124), hit(0, 8, 48, 124), hit(0, 12, 48, 120),
        *hats(2, 72, 50),
        hit(3, 2, 48, 80), hit(3, 6, 48, 80), hit(3, 10, 48, 86), hit(3, 14, 48, 96),
        hit(4, 0, 36, 100), hit(4, 3, 39, 84), hit(4, 8, 34, 96), hit(4, 11, 36, 80),
        hit(5, 6, 48, 60), hit(5, 14, 48, 60),
        hit(6, 4, 55, 78), hit(6, 12, 55, 78),
    ])
    house_break = pattern("BREAK", [
        *hats(2, 58, 36),
        hit(3, 6, 48, 70), hit(3, 14, 48, 90),
        hit(5, 4, 48, 72), hit(5, 12, 48, 72),
        hit(6, 0, 55, 84), hit(6, 8, 58, 76),
        *hats(7, 40, 30),
    ])
    peak = pattern("PEAK", [
        hit(0, 0, 48, 127), hit(0, 4, 48, 127), hit(0, 8, 48, 127), hit(0, 12, 48, 124),
        hit(1, 4, 48, 116), hit(1, 12, 48, 116),
        *hats(2, 70, 48),
        hit(3, 2, 48, 84), hit(3, 6, 48, 84), hit(3, 10, 48, 90), hit(3, 14, 48, 100),
        hit(4, 0, 36, 108), hit(4, 3, 36, 80), hit(4, 6, 34, 90), hit(4, 8, 39, 100),
        hit(4, 11, 36, 78), hit(4, 14, 34, 84),
        hit(6, 0, 55, 90), hit(6, 4, 55, 70), hit(6, 8, 55, 90), hit(6, 12, 58, 74),
    ])
    dump(project(
        "Night Floor", 124, [groove, lift, house_break, peak],
        ["KICK", "SNARE", "HAT", "CLAP", "TOM", "RIM", "COWBELL", "CYMBAL"],
        [
            slot(0, "house kick", "bundled:house/kick.wav", 112, 48, 124),
            slot(1, "house clap", "bundled:house/clap.wav", 120, 48, 108),
            slot(2, "closed hat", "bundled:house/hat.wav", 127, 48, 86),
            slot(3, "open hat", "bundled:house/open.wav", 118, 48, 96),
            slot(4, "house bass", "bundled:house/bass.wav", 64, 36, 100),
            slot(5, "rim shot", "bundled:house/rim.wav", 122, 48, 72),
            slot(6, "minor stab", "bundled:house/stab.wav", 96, 55, 84),
            slot(7, "shaker", "bundled:house/shaker.wav", 124, 48, 64),
        ],
        [0, 0, 1, 2, 3, 1, 0],
    ), "night-floor.tsm")

    boom_a = pattern("BOOM", [
        hit(0, 0, 48, 124), hit(0, 10, 48, 108),
        hit(1, 4, 48, 116), hit(1, 12, 48, 120),
        hit(2, 2, 48, 58), hit(2, 6, 48, 64), hit(2, 8, 48, 40), hit(2, 10, 48, 52),
        hit(2, 14, 48, 60),
        hit(4, 0, 36, 110), hit(4, 7, 34, 86), hit(4, 10, 36, 96),
        hit(5, 6, 48, 54), hit(5, 14, 48, 48),
        hit(7, 3, 48, 30), hit(7, 11, 48, 28),
    ])
    hook = pattern("HOOK", [
        hit(0, 0, 48, 124), hit(0, 8, 48, 90), hit(0, 10, 48, 108),
        hit(1, 4, 48, 116), hit(1, 12, 48, 120),
        hit(2, 2, 48, 60), hit(2, 6, 48, 66), hit(2, 10, 48, 54), hit(2, 14, 48, 62),
        hit(3, 14, 48, 70),
        hit(4, 0, 36, 110), hit(4, 6, 31, 84), hit(4, 10, 36, 96),
        hit(6, 0, 52, 78), hit(6, 8, 55, 72),
    ])
    switch = pattern("SWITCH", [
        hit(0, 0, 48, 120), hit(0, 6, 48, 100), hit(0, 12, 48, 90),
        hit(1, 4, 48, 112), hit(1, 12, 48, 118),
        hit(2, 0, 48, 40), hit(2, 4, 48, 48), hit(2, 8, 48, 40), hit(2, 12, 48, 48),
        hit(4, 0, 34, 104), hit(4, 8, 36, 96), hit(4, 14, 39, 80),
        hit(5, 7, 48, 64),
        hit(6, 4, 52, 70), hit(6, 12, 55, 74),
    ])
    space = pattern("SPACE", [
        hit(1, 4, 48, 100), hit(1, 12, 48, 108),
        hit(2, 6, 48, 50), hit(2, 14, 48, 46),
        hit(4, 0, 36, 100), hit(4, 12, 34, 80),
        hit(6, 0, 52, 84),
        hit(7, 2, 48, 34), hit(7, 10, 48, 30),
    ])
    dump(project(
        "Block Step", 92, [boom_a, hook, switch, space],
        ["KICK", "SNARE", "HAT", "CLAP", "TOM", "RIM", "COWBELL", "CYMBAL"],
        [
            slot(0, "boom kick", "bundled:boom/kick.wav", 78, 48, 122),
            slot(1, "dust snare", "bundled:boom/snare.wav", 108, 48, 112),
            slot(2, "dust hat", "bundled:boom/hat.wav", 116, 48, 78),
            slot(3, "open hat", "bundled:boom/open.wav", 110, 48, 84),
            slot(4, "round bass", "bundled:boom/bass.wav", 52, 36, 104),
            slot(5, "wood perc", "bundled:boom/perc.wav", 118, 48, 70),
            slot(6, "keys stab", "bundled:boom/keys.wav", 90, 52, 88),
            slot(7, "crackle", "bundled:boom/crackle.wav", 100, 48, 48),
        ],
        [0, 0, 1, 2, 0, 3, 1],
    ), "block-step.tsm")

    razor_a = pattern("RAZOR", [
        hit(0, 0, 48, 124), hit(0, 6, 48, 64), hit(0, 10, 48, 110),
        hit(1, 4, 48, 120), hit(1, 12, 48, 122),
        hit(2, 2, 48, 70), hit(2, 6, 48, 60), hit(2, 8, 48, 74), hit(2, 11, 48, 58),
        hit(2, 14, 48, 66),
        hit(3, 14, 48, 72),
        hit(4, 0, 36, 100), hit(4, 3, 36, 78), hit(4, 8, 34, 96), hit(4, 11, 39, 84),
        hit(5, 7, 48, 50), hit(5, 15, 48, 46),
        hit(6, 0, 60, 64), hit(6, 8, 63, 58),
    ])
    roll = pattern("ROLL", [
        hit(0, 0, 48, 120), hit(0, 10, 48, 108),
        hit(1, 4, 48, 118), hit(1, 12, 48, 120),
        *hats(2, 78, 62),
        hit(3, 6, 48, 70), hit(3, 14, 48, 80),
        hit(4, 0, 36, 104), hit(4, 4, 34, 80), hit(4, 8, 39, 96), hit(4, 12, 36, 84),
        hit(7, 0, 48, 48), hit(7, 4, 48, 44), hit(7, 8, 48, 50), hit(7, 12, 48, 46),
    ])
    halve = pattern("HALVE", [
        hit(0, 0, 48, 124),
        hit(1, 8, 48, 122),
        hit(2, 4, 48, 60), hit(2, 12, 48, 66),
        hit(4, 0, 36, 108), hit(4, 8, 31, 96),
        hit(6, 0, 60, 80), hit(6, 8, 58, 70),
        hit(7, 2, 48, 40), hit(7, 6, 48, 36), hit(7, 10, 48, 42), hit(7, 14, 48, 38),
    ])
    chop = pattern("CHOP", [
        hit(0, 0, 48, 124), hit(0, 6, 48, 100), hit(0, 10, 48, 112), hit(0, 14, 48, 80),
        hit(1, 4, 48, 120), hit(1, 12, 48, 122),
        hit(2, 1, 48, 50), hit(2, 3, 48, 56), hit(2, 5, 48, 64), hit(2, 7, 48, 70),
        hit(2, 9, 48, 60), hit(2, 11, 48, 68), hit(2, 13, 48, 74), hit(2, 15, 48, 80),
        hit(4, 0, 39, 100), hit(4, 6, 36, 88), hit(4, 10, 34, 94),
        hit(5, 3, 48, 58), hit(5, 11, 48, 54),
        hit(6, 4, 63, 72), hit(6, 12, 60, 68),
    ])
    dump(project(
        "Razor Break", 174, [razor_a, roll, halve, chop],
        ["KICK", "SNARE", "HAT", "CLAP", "TOM", "RIM", "COWBELL", "CYMBAL"],
        [
            slot(0, "tight kick", "bundled:razor/kick.wav", 120, 48, 124),
            slot(1, "snap snare", "bundled:razor/snare.wav", 124, 48, 116),
            slot(2, "tick hat", "bundled:razor/hat.wav", 127, 48, 90),
            slot(3, "open tick", "bundled:razor/open.wav", 122, 48, 86),
            slot(4, "reese bass", "bundled:razor/bass.wav", 72, 36, 96),
            slot(5, "rim", "bundled:razor/rim.wav", 126, 48, 64),
            slot(6, "minor chop", "bundled:razor/stab.wav", 108, 60, 80),
            slot(7, "ride", "bundled:razor/ride.wav", 114, 48, 70),
        ],
        [0, 0, 1, 2, 3, 0],
    ), "razor-break.tsm")

    one = pattern("DROP", [
        hit(0, 8, 48, 120),
        hit(1, 8, 48, 104),
        hit(2, 4, 48, 36), hit(2, 12, 48, 40),
        hit(3, 2, 52, 82), hit(3, 6, 52, 78), hit(3, 10, 55, 84), hit(3, 14, 52, 80),
        hit(4, 0, 36, 112), hit(4, 11, 34, 96),
        hit(7, 2, 48, 28), hit(7, 6, 48, 26), hit(7, 10, 48, 30), hit(7, 14, 48, 26),
    ])
    stepper = pattern("STEPPER", [
        hit(0, 0, 48, 110), hit(0, 8, 48, 120),
        hit(1, 8, 48, 100),
        hit(3, 2, 52, 80), hit(3, 6, 52, 76), hit(3, 10, 55, 82), hit(3, 14, 52, 78),
        hit(4, 0, 36, 114), hit(4, 6, 36, 80), hit(4, 10, 31, 98),
        hit(5, 4, 48, 50), hit(5, 12, 48, 46),
        hit(6, 0, 48, 70),
    ])
    skank = pattern("SKANK", [
        hit(2, 4, 48, 34), hit(2, 12, 48, 38),
        hit(3, 2, 52, 88), hit(3, 6, 55, 80), hit(3, 10, 52, 86), hit(3, 14, 57, 82),
        hit(4, 0, 36, 108), hit(4, 8, 34, 90), hit(4, 12, 39, 84),
        hit(6, 0, 48, 76), hit(6, 8, 48, 64),
        *[(7, row, 48, 8, 24) for row in range(0, 16, 2)],
    ])
    version = pattern("VERSION", [
        hit(1, 8, 48, 90),
        hit(3, 6, 52, 70), hit(3, 14, 55, 74),
        hit(4, 0, 36, 116), hit(4, 10, 31, 100),
        hit(6, 0, 48, 86), hit(6, 12, 48, 60),
        hit(7, 8, 48, 30),
    ])
    dump(project(
        "One Drop", 72, [one, stepper, skank, version],
        ["KICK", "SNARE", "HAT", "CLAP", "TOM", "RIM", "COWBELL", "CYMBAL"],
        [
            slot(0, "soft kick", "bundled:dub/kick.wav", 70, 48, 116),
            slot(1, "cross stick", "bundled:dub/rim.wav", 112, 48, 96),
            slot(2, "soft hat", "bundled:dub/hat.wav", 108, 48, 60),
            slot(3, "skank chop", "bundled:dub/skank.wav", 92, 52, 90),
            slot(4, "deep bass", "bundled:dub/bass.wav", 48, 36, 112),
            slot(5, "side stick", "bundled:dub/perc.wav", 116, 48, 64),
            slot(6, "organ pad", "bundled:dub/organ.wav", 80, 48, 78),
            slot(7, "shaker", "bundled:dub/shaker.wav", 120, 48, 52),
        ],
        [0, 0, 1, 2, 0, 3],
    ), "one-drop.tsm")


if __name__ == "__main__":
    build()
