#!/usr/bin/env python3
"""Generate the four genre example songs for Tracksmith with rich studio-processed 48 kHz kits.

Each song uses layered percussion, resonant analog basslines, lush reverberant chords/pads,
and melodic lead voices so none of them sound like a dry drum machine.
"""

import json
import math
import os
import numpy as np

from studio_dsp import (
    SR,
    bandlimited_saw,
    bandlimited_square,
    dub_delay,
    eq_fft,
    fade_edges,
    hall_reverb,
    note_hz,
    pad_chord,
    saturate,
    supersaw,
    svf_lowpass,
    write_wav,
)

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "composeApp", "src", "commonMain", "resources")
TEST_RES = os.path.join(ROOT, "composeApp", "src", "commonTest", "resources")


def make_kick(f_end: float, f_start: float, seconds: float, body_dec: float, click_amt: float, drive: float, seed: int) -> np.ndarray:
    n = int(SR * seconds)
    t = np.arange(n, dtype=np.float64) / SR
    rng = np.random.default_rng(seed)
    freq = f_end + (f_start - f_end) * np.exp(-t / 0.015) + 45.0 * np.exp(-t / 0.055)
    phase = np.cumsum(2.0 * np.pi * freq / SR)
    body = (np.sin(phase) + 0.14 * np.sin(2.0 * phase)) * np.exp(-t / body_dec)
    click = eq_fft(rng.standard_normal(n), hp_hz=900.0, lp_hz=6800.0) * np.exp(-t / 0.004) * click_amt
    out = saturate((body + click) * 1.25, drive=drive, asym=0.07)
    out = eq_fft(out, hp_hz=28.0, lp_hz=8500.0, peak_hz=f_end * 1.15, peak_db=2.8, peak_q=1.2)
    return fade_edges(out, attack_ms=0.5, release_ms=16.0)


def make_snare(body_hz: float, seconds: float, body_dec: float, noise_dec: float, rev_rt60: float, rev_mix: float, seed: int) -> np.ndarray:
    n = int(SR * seconds)
    t = np.arange(n, dtype=np.float64) / SR
    rng = np.random.default_rng(seed)
    freq = body_hz + 90.0 * np.exp(-t / 0.012)
    body = np.sin(np.cumsum(2.0 * np.pi * freq / SR)) * np.exp(-t / body_dec) * 0.72
    wires = eq_fft(rng.standard_normal(n), hp_hz=950.0, lp_hz=11000.0, peak_hz=2600.0, peak_db=4.0, peak_q=1.1)
    wires = wires * np.exp(-t / noise_dec) * 0.85
    dry = saturate(body + wires, drive=1.65, asym=0.08)
    wet = hall_reverb(dry, rt60=rev_rt60, mix=rev_mix, predelay_ms=14.0, damp_hz=4800.0, hp_hz=240.0, seed=seed + 10)
    return fade_edges(eq_fft(wet, hp_hz=130.0), attack_ms=0.5, release_ms=25.0)


def make_clap(seconds: float, rev_rt60: float, rev_mix: float, seed: int) -> np.ndarray:
    n = int(SR * seconds)
    rng = np.random.default_rng(seed)
    raw = np.zeros(n, dtype=np.float64)
    for offset_ms, amp, dec in ((0.0, 0.75, 0.010), (10.0, 0.88, 0.012), (20.0, 1.0, 0.015), (30.0, 0.82, 0.052)):
        start = int(SR * offset_ms / 1000.0)
        rem = n - start
        if rem > 0:
            ts = np.arange(rem, dtype=np.float64) / SR
            raw[start:] += rng.standard_normal(rem) * np.exp(-ts / dec) * amp
    core = eq_fft(raw, hp_hz=480.0, lp_hz=9200.0, peak_hz=1750.0, peak_db=4.5, peak_q=1.1)
    dry = saturate(core, drive=1.55, asym=0.05)
    wet = hall_reverb(dry, rt60=rev_rt60, mix=rev_mix, predelay_ms=16.0, damp_hz=4600.0, hp_hz=280.0, seed=seed + 20)
    return fade_edges(wet, attack_ms=0.6, release_ms=30.0)


def make_hat(seconds: float, decay: float, bright_hz: float, rev_mix: float, seed: int) -> np.ndarray:
    n = int(SR * seconds)
    t = np.arange(n, dtype=np.float64) / SR
    rng = np.random.default_rng(seed)
    metal = np.zeros(n, dtype=np.float64)
    for hz in (312.0, 463.0, 561.0, 818.0, 1105.0, 1510.0):
        metal += np.sign(np.sin(2.0 * np.pi * hz * t + rng.uniform(0, 6.28)))
    metal = eq_fft(metal / 6.0, hp_hz=bright_hz, lp_hz=15500.0)
    sizzle = eq_fft(rng.standard_normal(n), hp_hz=bright_hz + 800.0, lp_hz=16500.0)
    env = np.exp(-t / decay) * np.clip(t / 0.0012, 0.0, 1.0)
    hat = (metal * 0.45 + sizzle * 0.65) * env
    if rev_mix > 0.0:
        hat = hall_reverb(hat, rt60=0.35, mix=rev_mix, predelay_ms=9.0, damp_hz=8500.0, hp_hz=2800.0, seed=seed + 30)
    return fade_edges(eq_fft(hat, hp_hz=3200.0), attack_ms=0.5, release_ms=14.0)


def make_analog_bass(midi: int, seconds: float, fc_peak: float, fc_base: float, res: float, drive: float, detune: float = 8.0) -> np.ndarray:
    n = int(SR * seconds)
    t = np.arange(n, dtype=np.float64) / SR
    f0 = note_hz(midi)
    s1 = bandlimited_saw(f0 * (2.0 ** (-detune / 1200.0)), n, phase0=0.2, max_harm=34)
    s2 = bandlimited_saw(f0 * (2.0 ** (detune / 1200.0)), n, phase0=1.5, max_harm=34)
    sub = np.sin(2.0 * np.pi * f0 * t) * 0.65
    raw = (s1 + s2) * 0.42 + sub
    fc = fc_base + (fc_peak - fc_base) * np.exp(-t / 0.085)
    filt = svf_lowpass(raw, fc, resonance=res)
    env = np.clip(t / 0.004, 0.0, 1.0) * (0.28 + 0.72 * np.exp(-t / (seconds * 0.55)))
    shaped = saturate(filt * env * 1.4, drive=drive, asym=0.09)
    return fade_edges(eq_fft(shaped, hp_hz=32.0, lp_hz=4200.0), attack_ms=2.0, release_ms=26.0)


def make_rhodes_chord(midis, seconds: float, delay_s: float = 0.0, rev_rt60: float = 1.4, rev_mix: float = 0.38, seed: int = 77) -> np.ndarray:
    """Warm electric Rhodes / FM tine chord with lush room reverb and optional tape delay."""
    n = int(SR * seconds)
    t = np.arange(n, dtype=np.float64) / SR
    out = np.zeros(n, dtype=np.float64)
    for idx, m in enumerate(midis):
        f0 = note_hz(m)
        # Warm Rhodes: fundamental + soft FM bell tine + gentle 2nd/3rd harmonics + subtle tremolo
        tine_env = np.exp(-t / 0.09)
        body_env = np.exp(-t / (seconds * 0.62))
        mod = np.sin(2.0 * np.pi * (f0 * 7.0) * t) * 0.65 * tine_env
        voice = np.sin(2.0 * np.pi * f0 * t + mod) * body_env
        voice += 0.24 * np.sin(2.0 * np.pi * (f0 * 2.0) * t + idx) * np.exp(-t / 0.35)
        voice += 0.08 * np.sin(2.0 * np.pi * (f0 * 3.0) * t) * np.exp(-t / 0.16)
        out += voice
    out /= max(1, len(midis)) * 0.65
    # Subtle analog chorus/tremolo warmth
    out *= 1.0 + 0.08 * np.sin(2.0 * np.pi * 3.8 * t)
    out = saturate(out * 1.25, drive=1.35, asym=0.06)
    out = eq_fft(out, hp_hz=150.0, lp_hz=6800.0, peak_hz=1100.0, peak_db=2.0, peak_q=1.0)
    if delay_s > 0.0:
        out = dub_delay(out, delay_s=delay_s, feedback=0.36, mix=0.28, lp_hz=2800.0, hp_hz=260.0, taps=3, tail_extra_s=0.45)
    wet = hall_reverb(out, rt60=rev_rt60, mix=rev_mix, predelay_ms=20.0, damp_hz=4400.0, hp_hz=180.0, seed=seed)
    return fade_edges(wet, attack_ms=4.0, release_ms=45.0)


def make_pluck_lead(midi: int, core_s: float, delay_s: float, bright: float = 5400.0, res: float = 0.35, seed: int = 88) -> np.ndarray:
    n = int(SR * core_s)
    t = np.arange(n, dtype=np.float64) / SR
    f0 = note_hz(midi)
    raw = supersaw(f0, core_s, detune_cents=(0.0, -14.0, 14.0, -7.0, 7.0), sub_mix=0.20, octave_mix=0.16, seed=seed)
    fc = 720.0 + bright * np.exp(-t / 0.085)
    filt = svf_lowpass(raw, fc, resonance=res)
    env = np.clip(t / 0.005, 0.0, 1.0) * np.exp(-t / (core_s * 0.45))
    dry = saturate(filt * env * 1.3, drive=1.55, asym=0.05)
    dry = eq_fft(dry, hp_hz=200.0, peak_hz=2400.0, peak_db=2.5, peak_q=1.0)
    delayed = dub_delay(dry, delay_s=delay_s, feedback=0.38, mix=0.30, lp_hz=3400.0, hp_hz=300.0, taps=3, tail_extra_s=0.65)
    wet = hall_reverb(delayed, rt60=1.35, mix=0.38, predelay_ms=20.0, damp_hz=5000.0, hp_hz=220.0, seed=seed + 5)
    return fade_edges(wet, attack_ms=2.0, release_ms=40.0)


# --- 1) NIGHT FLOOR (124 BPM — Deep / Melodic House in G minor) ---

def kit_house(folder: str) -> None:
    beat = 60.0 / 124.0
    write_wav(os.path.join(folder, "kick.wav"), make_kick(49.0, 165.0, 0.38, 0.11, 0.38, 1.75, seed=124))
    write_wav(os.path.join(folder, "clap.wav"), make_clap(0.46, rev_rt60=0.95, rev_mix=0.40, seed=125))
    write_wav(os.path.join(folder, "hat.wav"), make_hat(0.11, 0.022, 5800.0, rev_mix=0.14, seed=126))
    write_wav(os.path.join(folder, "open.wav"), make_hat(0.32, 0.11, 5200.0, rev_mix=0.22, seed=127))
    # G1 = 49.0 Hz (midi 31) -> bass tuned to G2 = 98.0 Hz (midi 43, root 43 = G-3)
    write_wav(os.path.join(folder, "bass.wav"), make_analog_bass(43, 0.42, 1350.0, 190.0, 0.42, 1.65, detune=7.0))
    # Warm Rhodes Gm7 chord (G3, Bb3, D4, F4 -> midi 55, 58, 62, 65; root 55 = G-4)
    write_wav(os.path.join(folder, "rim.wav"), make_rhodes_chord([55, 58, 62, 65], 0.85, delay_s=beat * 0.75, rev_rt60=1.5, rev_mix=0.40, seed=128))
    # Lush evolving deep-house Gm pad (2 bars ~3.8s, root 55 = G-4)
    write_wav(os.path.join(folder, "stab.wav"), pad_chord([43, 50, 55, 58, 62], 2.2, attack_s=0.20, release_s=0.55, cutoff_start=520.0, cutoff_peak=1900.0, cutoff_end=760.0, reverb_rt60=1.9, reverb_mix=0.46, seed=129))
    # Melodic house pluck lead (G4 = midi 67? Wait: CellFormat C-4=48, G-4=55 -> synthesize at G4 = 392 Hz, midi 67, root=55)
    write_wav(os.path.join(folder, "shaker.wav"), make_pluck_lead(67, 0.36, delay_s=beat * 0.75, bright=5200.0, res=0.34, seed=130))


# --- 2) BLOCK STEP (92 BPM — Soulful Dusty Boom-Bap in E minor) ---

def kit_boom(folder: str) -> None:
    beat = 60.0 / 92.0
    write_wav(os.path.join(folder, "kick.wav"), make_kick(46.0, 125.0, 0.44, 0.14, 0.25, 1.95, seed=92))
    write_wav(os.path.join(folder, "snare.wav"), make_snare(185.0, 0.42, 0.085, 0.075, rev_rt60=0.72, rev_mix=0.34, seed=93))
    write_wav(os.path.join(folder, "hat.wav"), make_hat(0.11, 0.028, 4600.0, rev_mix=0.14, seed=94))
    write_wav(os.path.join(folder, "open.wav"), make_hat(0.30, 0.095, 4200.0, rev_mix=0.22, seed=95))
    # Deep round boom-bap bass tuned to E2 = 82.4 Hz (midi 40, root 40 = E-3)
    write_wav(os.path.join(folder, "bass.wav"), make_analog_bass(40, 0.62, 680.0, 145.0, 0.28, 1.55, detune=4.0))
    # Soulful dusty electric lead / Rhodes lick (E4 = 329.6 Hz, midi 64, root 52 = E-4)
    write_wav(os.path.join(folder, "perc.wav"), make_rhodes_chord([64, 76], 0.55, delay_s=beat * 0.5, rev_rt60=1.3, rev_mix=0.38, seed=96))
    # Lush jazzy Em9 Rhodes chord (E3, G3, B3, D4, F#4 -> midi 52, 55, 59, 62, 66; root 52 = E-4)
    write_wav(os.path.join(folder, "keys.wav"), make_rhodes_chord([52, 55, 59, 62, 66], 1.55, delay_s=0.0, rev_rt60=1.7, rev_mix=0.44, seed=97))
    # Warm vintage soul pad bed (E minor, 2.4 s, root 52 = E-4)
    write_wav(os.path.join(folder, "crackle.wav"), pad_chord([40, 47, 52, 55, 59], 2.4, attack_s=0.24, release_s=0.60, cutoff_start=460.0, cutoff_peak=1450.0, cutoff_end=620.0, reverb_rt60=1.9, reverb_mix=0.46, seed=98))


# --- 3) RAZOR BREAK (174 BPM — Liquid / Neuro Drum & Bass in Eb minor) ---

def kit_razor(folder: str) -> None:
    beat = 60.0 / 174.0
    write_wav(os.path.join(folder, "kick.wav"), make_kick(58.0, 210.0, 0.22, 0.055, 0.52, 2.05, seed=174))
    write_wav(os.path.join(folder, "snare.wav"), make_snare(215.0, 0.34, 0.055, 0.068, rev_rt60=0.68, rev_mix=0.34, seed=175))
    write_wav(os.path.join(folder, "hat.wav"), make_hat(0.085, 0.018, 6200.0, rev_mix=0.12, seed=176))
    write_wav(os.path.join(folder, "open.wav"), make_hat(0.24, 0.075, 5600.0, rev_mix=0.20, seed=177))
    # Heavy snarling neuro Reese bass tuned to Eb2 = 77.78 Hz (midi 39, root 39 = D#-3)
    write_wav(os.path.join(folder, "bass.wav"), make_analog_bass(39, 0.45, 2400.0, 220.0, 0.64, 2.45, detune=18.0))
    # Lush liquid DnB atmospheric Ebm pad (2.6 s, root 51 = D#-4)
    write_wav(os.path.join(folder, "rim.wav"), pad_chord([39, 46, 51, 54, 58], 2.5, attack_s=0.20, release_s=0.55, cutoff_start=600.0, cutoff_peak=2600.0, cutoff_end=880.0, reverb_rt60=2.0, reverb_mix=0.48, seed=178))
    # Liquid electric Rhodes/piano chord (Ebm7: Eb3, Gb3, Bb3, Db4 -> midi 51, 54, 58, 61; root 51 = D#-4)
    write_wav(os.path.join(folder, "stab.wav"), make_rhodes_chord([51, 54, 58, 61], 0.75, delay_s=beat * 0.75, rev_rt60=1.5, rev_mix=0.42, seed=179))
    # Soaring liquid synth pluck lead (Eb4 = 311.1 Hz, midi 63, root 51 = D#-4)
    write_wav(os.path.join(folder, "ride.wav"), make_pluck_lead(63, 0.30, delay_s=beat * 0.75, bright=6400.0, res=0.38, seed=180))


# --- 4) ONE DROP (72 BPM — Deep Spacey Roots Dub Reggae in D minor) ---

def kit_dub(folder: str) -> None:
    beat = 60.0 / 72.0
    write_wav(os.path.join(folder, "kick.wav"), make_kick(46.0, 108.0, 0.48, 0.17, 0.18, 1.55, seed=72))
    # Authentic dub rimshot drenched in tape dub echo!
    n = int(SR * 0.14)
    t = np.arange(n, dtype=np.float64) / SR
    rng = np.random.default_rng(73)
    rim_core = (np.sin(2.0 * np.pi * 465.0 * t) + 0.55 * np.sin(2.0 * np.pi * 1240.0 * t)) * np.exp(-t / 0.015)
    rim_core += eq_fft(rng.standard_normal(n), hp_hz=1200.0, lp_hz=6800.0) * np.exp(-t / 0.012) * 0.5
    rim_wet = dub_delay(saturate(rim_core, 1.6), delay_s=beat * 0.375, feedback=0.48, mix=0.44, lp_hz=2600.0, hp_hz=320.0, taps=4, tail_extra_s=1.45)
    rim_wet = hall_reverb(rim_wet, rt60=1.25, mix=0.34, predelay_ms=14.0, damp_hz=3800.0, hp_hz=260.0, seed=74)
    write_wav(os.path.join(folder, "rim.wav"), fade_edges(rim_wet, attack_ms=0.5, release_ms=40.0))

    write_wav(os.path.join(folder, "hat.wav"), make_hat(0.11, 0.026, 4800.0, rev_mix=0.16, seed=75))
    # Classic roots dub guitar/clav offbeat skank chord (Dm: D3, F3, A3, D4 -> midi 50, 53, 57, 62; root 50 = D-4) + tape echo!
    write_wav(os.path.join(folder, "skank.wav"), make_rhodes_chord([50, 53, 57, 62], 0.36, delay_s=beat * 0.375, rev_rt60=1.35, rev_mix=0.40, seed=76))
    # Heavy round deep sub-dub bass (D2 = 73.4 Hz, midi 38, root 38 = D-3)
    write_wav(os.path.join(folder, "bass.wav"), make_analog_bass(38, 0.85, 480.0, 125.0, 0.25, 1.45, detune=3.0))
    # Expressive dub melodica / brass lead (D4 = 293.7 Hz, midi 62, root 50 = D-4) with cavernous dub echo!
    write_wav(os.path.join(folder, "perc.wav"), make_pluck_lead(62, 0.55, delay_s=beat * 0.375, bright=3200.0, res=0.46, seed=77))
    # Warm Hammond bubble organ chord (Dm7: D3, F3, A3, C4 -> midi 50, 53, 57, 60; root 50 = D-4)
    write_wav(os.path.join(folder, "organ.wav"), make_rhodes_chord([50, 53, 57, 60], 1.15, delay_s=beat * 0.5, rev_rt60=1.6, rev_mix=0.44, seed=78))
    # Deep atmospheric dub space pad (D minor, 3.0 s, root 50 = D-4)
    write_wav(os.path.join(folder, "shaker.wav"), pad_chord([38, 45, 50, 53, 57], 3.0, attack_s=0.30, release_s=0.75, cutoff_start=420.0, cutoff_peak=1450.0, cutoff_end=580.0, reverb_rt60=2.2, reverb_mix=0.50, seed=79))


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
    for ch in grid:
        while ch and not ch[-1]:
            ch.pop()
    return {
        "name": name,
        "channels": [{"cells": ch} for ch in grid],
    }


def slot(index, name, path, cutoff, root, level, decay=127):
    return {
        "slot": index,
        "name": name,
        "path": path,
        "cutoff": cutoff,
        "root": root,
        "level": level,
        "decay": decay,
    }


def project(name, bpm, patterns, kit, samples, bars, rows=16):
    while len(patterns) < 8:
        patterns.append(pattern("%02d" % (len(patterns) + 1), [], rows))
    return {
        "name": name,
        "bpm": bpm,
        "patternLength": rows,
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


def hats(channel, loud, quiet, rows=16):
    return [hit(channel, row, 48, loud if row % 2 == 0 else quiet) for row in range(rows)]


def build():
    kit_house(os.path.join(RES, "house"))
    kit_boom(os.path.join(RES, "boom"))
    kit_razor(os.path.join(RES, "razor"))
    kit_dub(os.path.join(RES, "dub"))

    kit = ["KICK", "SNARE", "HAT", "CLAP", "TOM", "RIM", "COWBELL", "CYMBAL"]

    # =========================================================================
    # 1. NIGHT FLOOR — 124 BPM Deep / Melodic House in G minor
    #    Bass root=43 (G-3): G=43, Bb=46, C=48, D=50, F=41
    #    Chords/Pad/Lead root=55 (G-4): Gm=55, Cm=48, Dm=50; Lead: G=55, A=57, Bb=58, C=60, D=62, F=65
    # =========================================================================
    nf_intro = pattern("INTRO", [
        hit(0, 0, 48, 118), hit(0, 4, 48, 118), hit(0, 8, 48, 118), hit(0, 12, 48, 116),
        *hats(2, 58, 34),
        hit(3, 2, 48, 66), hit(3, 10, 48, 66),
        hit(5, 0, 55, 92), hit(5, 6, 55, 76),
        hit(6, 0, 55, 98),  # warm Gm pad swell
    ])
    nf_groove = pattern("GROOVE", [
        hit(0, 0, 48, 124), hit(0, 4, 48, 124), hit(0, 8, 48, 124), hit(0, 12, 48, 122),
        hit(1, 4, 48, 104), hit(1, 12, 48, 106),
        *hats(2, 64, 38),
        hit(3, 2, 48, 82), hit(3, 6, 48, 80), hit(3, 10, 48, 84), hit(3, 14, 48, 92),
        hit(4, 0, 43, 108), hit(4, 3, 43, 84), hit(4, 6, 46, 98), hit(4, 10, 48, 102), hit(4, 14, 41, 96),
        hit(5, 0, 55, 96), hit(5, 6, 55, 82), hit(5, 11, 48, 86),
        hit(6, 0, 55, 88),
    ])
    nf_lift = pattern("LIFT", [
        hit(0, 0, 48, 124), hit(0, 4, 48, 124), hit(0, 8, 48, 124), hit(0, 12, 48, 122),
        hit(1, 4, 48, 106), hit(1, 12, 48, 108),
        *hats(2, 68, 44),
        hit(3, 2, 48, 86), hit(3, 6, 48, 84), hit(3, 10, 48, 88), hit(3, 14, 48, 96),
        hit(4, 0, 48, 108), hit(4, 3, 48, 84), hit(4, 6, 46, 96), hit(4, 10, 50, 102), hit(4, 14, 46, 92),
        hit(5, 0, 48, 98), hit(5, 8, 50, 94),
        hit(6, 0, 48, 90),  # Cm pad
        hit(7, 2, 58, 92), hit(7, 6, 62, 98), hit(7, 10, 60, 94), hit(7, 14, 58, 88),
    ])
    nf_break = pattern("BREAK", [
        *hats(2, 46, 28),
        hit(3, 6, 48, 64), hit(3, 14, 48, 76),
        hit(5, 0, 55, 108), hit(5, 8, 50, 102),
        hit(6, 0, 55, 114),
        hit(7, 0, 55, 96), hit(7, 3, 58, 92), hit(7, 6, 62, 104), hit(7, 10, 65, 100), hit(7, 12, 62, 92),
    ])
    nf_build = pattern("BUILD", [
        hit(0, 0, 48, 98), hit(0, 4, 48, 104), hit(0, 8, 48, 112), hit(0, 12, 48, 118),
        hit(1, 4, 48, 88), hit(1, 8, 48, 94), hit(1, 12, 48, 104), hit(1, 14, 48, 112),
        hit(4, 2, 50, 96), hit(4, 6, 50, 102), hit(4, 10, 50, 108), hit(4, 14, 46, 112),
        hit(6, 0, 50, 108),  # Dm pad tension
        hit(7, 0, 58, 96), hit(7, 4, 60, 102), hit(7, 8, 62, 108), hit(7, 12, 65, 116),
    ])
    nf_peak_a = pattern("PEAK A", [
        hit(0, 0, 48, 127), hit(0, 4, 48, 126), hit(0, 8, 48, 127), hit(0, 12, 48, 124),
        hit(1, 4, 48, 112), hit(1, 12, 48, 114),
        *hats(2, 70, 46),
        hit(3, 2, 48, 90), hit(3, 6, 48, 88), hit(3, 10, 48, 92), hit(3, 14, 48, 98),
        hit(4, 0, 43, 112), hit(4, 3, 43, 86), hit(4, 6, 46, 102), hit(4, 8, 48, 106), hit(4, 11, 46, 88), hit(4, 14, 41, 98),
        hit(5, 0, 55, 102), hit(5, 6, 55, 86), hit(5, 12, 48, 92),
        hit(6, 0, 55, 92),
        hit(7, 0, 62, 108), hit(7, 3, 58, 98), hit(7, 6, 60, 104), hit(7, 10, 62, 112), hit(7, 14, 65, 106),
    ])
    nf_peak_b = pattern("PEAK B", [
        hit(0, 0, 48, 127), hit(0, 4, 48, 126), hit(0, 8, 48, 127), hit(0, 12, 48, 124),
        hit(1, 4, 48, 112), hit(1, 12, 48, 114),
        *hats(2, 72, 48),
        hit(3, 2, 48, 92), hit(3, 6, 48, 90), hit(3, 10, 48, 94), hit(3, 14, 48, 100),
        hit(4, 0, 48, 112), hit(4, 3, 48, 86), hit(4, 6, 50, 104), hit(4, 10, 46, 102), hit(4, 14, 41, 98),
        hit(5, 0, 48, 100), hit(5, 8, 50, 96),
        hit(6, 0, 48, 92),
        hit(7, 0, 67, 114), hit(7, 3, 65, 102), hit(7, 6, 62, 108), hit(7, 10, 60, 104), hit(7, 14, 58, 100),
    ])
    nf_outro = pattern("OUTRO", [
        hit(0, 0, 48, 104), hit(0, 4, 48, 100), hit(0, 8, 48, 96), hit(0, 12, 48, 92),
        *hats(2, 48, 26),
        hit(5, 0, 55, 88),
        hit(6, 0, 55, 96),
    ])
    dump(project(
        "Night Floor", 124,
        [nf_intro, nf_groove, nf_lift, nf_break, nf_build, nf_peak_a, nf_peak_b, nf_outro],
        kit,
        [
            slot(0, "house kick", "bundled:house/kick.wav", 122, 48, 120),
            slot(1, "house clap", "bundled:house/clap.wav", 122, 48, 94),
            slot(2, "closed hat", "bundled:house/hat.wav", 127, 48, 66),
            slot(3, "open hat", "bundled:house/open.wav", 124, 48, 72),
            slot(4, "analog bass", "bundled:house/bass.wav", 108, 43, 98),
            slot(5, "rhodes chord", "bundled:house/rim.wav", 118, 55, 90),
            slot(6, "deep Gm pad", "bundled:house/stab.wav", 114, 55, 76),
            slot(7, "melodic lead", "bundled:house/shaker.wav", 124, 55, 88),
        ],
        [0, 0, 1, 2, 1, 2, 3, 4, 5, 6, 5, 6, 1, 2, 3, 4, 5, 6, 5, 6, 0, 7],
    ), "night-floor.tsm")

    # =========================================================================
    # 2. BLOCK STEP — 92 BPM Soulful Dusty Boom-Bap in E minor
    #    Bass root=40 (E-3): E=40, G=43, A=45, B=47, D=38
    #    Keys/Pad/Lead root=52 (E-4): Em=52, Am=45, Bm=47; Lead: E=52, G=55, A=57, B=59, D=62, E5=64
    # =========================================================================
    bm_intro = pattern("INTRO", [
        hit(0, 0, 48, 114), hit(0, 10, 48, 98),
        hit(1, 4, 48, 104), hit(1, 12, 48, 108),
        hit(2, 2, 48, 52), hit(2, 6, 48, 56), hit(2, 10, 48, 50), hit(2, 14, 48, 54),
        hit(6, 0, 52, 108), hit(6, 8, 45, 96),
        hit(7, 0, 52, 96),
    ])
    bm_boom = pattern("BOOM", [
        hit(0, 0, 48, 124), hit(0, 7, 48, 86), hit(0, 10, 48, 112),
        hit(1, 4, 48, 118), hit(1, 12, 48, 120),
        hit(2, 0, 48, 46), hit(2, 2, 48, 60), hit(2, 6, 48, 64), hit(2, 8, 48, 44), hit(2, 10, 48, 56), hit(2, 14, 48, 62),
        hit(3, 14, 48, 68),
        hit(4, 0, 40, 112), hit(4, 6, 38, 92), hit(4, 10, 40, 106), hit(4, 14, 43, 96),
        hit(6, 0, 52, 104), hit(6, 10, 45, 96),
        hit(7, 0, 52, 88),
    ])
    bm_hook_a = pattern("HOOK A", [
        hit(0, 0, 48, 124), hit(0, 8, 48, 92), hit(0, 10, 48, 114),
        hit(1, 4, 48, 118), hit(1, 12, 48, 122),
        hit(2, 2, 48, 62), hit(2, 6, 48, 66), hit(2, 10, 48, 58), hit(2, 14, 48, 64),
        hit(3, 14, 48, 74),
        hit(4, 0, 40, 114), hit(4, 7, 43, 96), hit(4, 10, 45, 108), hit(4, 14, 47, 94),
        hit(5, 0, 59, 98), hit(5, 3, 57, 90), hit(5, 6, 55, 96), hit(5, 10, 52, 102), hit(5, 14, 55, 92),
        hit(6, 0, 52, 108), hit(6, 8, 45, 102),
        hit(7, 0, 52, 92),
    ])
    bm_hook_b = pattern("HOOK B", [
        hit(0, 0, 48, 124), hit(0, 7, 48, 90), hit(0, 10, 48, 114), hit(0, 15, 48, 86),
        hit(1, 4, 48, 118), hit(1, 12, 48, 122),
        hit(2, 2, 48, 62), hit(2, 6, 48, 66), hit(2, 10, 48, 60), hit(2, 14, 48, 66),
        hit(4, 0, 45, 112), hit(4, 6, 47, 104), hit(4, 10, 43, 106), hit(4, 14, 38, 98),
        hit(5, 0, 62, 104), hit(5, 3, 59, 94), hit(5, 6, 57, 98), hit(5, 10, 55, 96), hit(5, 13, 52, 100),
        hit(6, 0, 45, 106), hit(6, 8, 47, 104),
        hit(7, 0, 45, 92),
    ])
    bm_break = pattern("BREAK", [
        hit(2, 2, 48, 44), hit(2, 6, 48, 48), hit(2, 10, 48, 44), hit(2, 14, 48, 48),
        hit(4, 0, 40, 98), hit(4, 8, 45, 94),
        hit(5, 2, 64, 96), hit(5, 6, 62, 92), hit(5, 10, 59, 96), hit(5, 14, 57, 90),
        hit(6, 0, 52, 114), hit(6, 8, 47, 108),
        hit(7, 0, 52, 106),
    ])
    bm_switch = pattern("SWITCH", [
        hit(0, 0, 48, 122), hit(0, 6, 48, 104), hit(0, 10, 48, 110),
        hit(1, 4, 48, 116), hit(1, 12, 48, 120), hit(1, 15, 48, 78),
        hit(2, 0, 48, 46), hit(2, 4, 48, 54), hit(2, 8, 48, 48), hit(2, 12, 48, 54),
        hit(4, 0, 47, 110), hit(4, 6, 45, 100), hit(4, 10, 43, 106), hit(4, 14, 38, 96),
        hit(5, 0, 55, 94), hit(5, 8, 59, 98), hit(5, 12, 62, 102),
        hit(6, 0, 47, 106), hit(6, 8, 52, 102),
        hit(7, 0, 47, 90),
    ])
    bm_outro = pattern("OUTRO", [
        hit(0, 0, 48, 102),
        hit(6, 0, 52, 104),
        hit(7, 0, 52, 102),
    ])
    dump(project(
        "Block Step", 92,
        [bm_intro, bm_boom, bm_hook_a, bm_hook_b, bm_break, bm_switch, bm_hook_a, bm_outro],
        kit,
        [
            slot(0, "dusty kick", "bundled:boom/kick.wav", 118, 48, 122),
            slot(1, "vinyl snare", "bundled:boom/snare.wav", 122, 48, 108),
            slot(2, "swung hat", "bundled:boom/hat.wav", 120, 48, 64),
            slot(3, "open hat", "bundled:boom/open.wav", 118, 48, 66),
            slot(4, "warm bass", "bundled:boom/bass.wav", 96, 40, 106),
            slot(5, "rhodes lead", "bundled:boom/perc.wav", 120, 52, 92),
            slot(6, "Em9 rhodes", "bundled:boom/keys.wav", 118, 52, 100),
            slot(7, "soul Em pad", "bundled:boom/crackle.wav", 112, 52, 80),
        ],
        [0, 1, 2, 3, 1, 2, 3, 4, 5, 2, 3, 2, 3, 0, 7],
    ), "block-step.tsm")

    # =========================================================================
    # 3. RAZOR BREAK — 174 BPM Liquid / Neuro Drum & Bass in Eb minor
    #    Bass root=39 (D#-3): Eb=39, F=41, Gb=42, Ab=44, Bb=46, Db=37
    #    Pad/Chords/Lead root=51 (D#-4): Ebm=51, Abm=44, Bbm=46; Lead: Eb=51, Gb=54, Ab=56, Bb=58, Db=61, Eb5=63
    # =========================================================================
    rz_intro = pattern("INTRO", [
        hit(0, 0, 48, 108), hit(0, 10, 48, 96),
        *hats(2, 56, 36),
        hit(5, 0, 51, 108),  # liquid Ebm pad
        hit(6, 0, 51, 96), hit(6, 6, 51, 82),
        hit(7, 2, 58, 86), hit(7, 10, 61, 88),
    ])
    rz_roll = pattern("ROLL", [
        hit(0, 0, 48, 126), hit(0, 10, 48, 120),
        hit(1, 4, 48, 120), hit(1, 12, 48, 122),
        *hats(2, 68, 44),
        hit(3, 2, 48, 72), hit(3, 14, 48, 84),
        hit(4, 0, 39, 110), hit(4, 6, 39, 92), hit(4, 10, 42, 104), hit(4, 14, 37, 98),
        hit(5, 0, 51, 94),
        hit(6, 0, 51, 96), hit(6, 10, 46, 88),
    ])
    rz_drop_a = pattern("DROP A", [
        hit(0, 0, 48, 127), hit(0, 10, 48, 124),
        hit(1, 4, 48, 124), hit(1, 12, 48, 126),
        *hats(2, 74, 48),
        hit(3, 2, 48, 80), hit(3, 6, 48, 74), hit(3, 10, 48, 82), hit(3, 14, 48, 90),
        hit(4, 0, 39, 116), hit(4, 3, 42, 96), hit(4, 6, 44, 104), hit(4, 10, 46, 112), hit(4, 14, 37, 104),
        hit(5, 0, 51, 96),
        hit(6, 0, 51, 100), hit(6, 6, 51, 86),
        hit(7, 0, 58, 106), hit(7, 3, 61, 102), hit(7, 6, 63, 112), hit(7, 10, 58, 104), hit(7, 14, 54, 100),
    ])
    rz_drop_b = pattern("DROP B", [
        hit(0, 0, 48, 127), hit(0, 6, 48, 98), hit(0, 10, 48, 124),
        hit(1, 4, 48, 124), hit(1, 12, 48, 126), hit(1, 15, 48, 88),
        *hats(2, 76, 50),
        hit(3, 2, 48, 82), hit(3, 10, 48, 86), hit(3, 14, 48, 92),
        hit(4, 0, 44, 114), hit(4, 6, 46, 110), hit(4, 10, 42, 108), hit(4, 14, 39, 112),
        hit(5, 0, 44, 96),  # Abm pad
        hit(6, 0, 44, 98), hit(6, 8, 46, 96),
        hit(7, 0, 63, 114), hit(7, 3, 61, 104), hit(7, 6, 58, 108), hit(7, 10, 56, 104), hit(7, 14, 58, 106),
    ])
    rz_break = pattern("BREAK", [
        *hats(2, 48, 30),
        hit(5, 0, 51, 118),
        hit(6, 0, 51, 108), hit(6, 8, 46, 104),
        hit(7, 0, 54, 98), hit(7, 4, 58, 104), hit(7, 8, 61, 108), hit(7, 12, 63, 112),
    ])
    rz_neuro = pattern("NEURO", [
        hit(0, 0, 48, 127), hit(0, 10, 48, 122), hit(0, 14, 48, 108),
        hit(1, 4, 48, 124), hit(1, 12, 48, 126),
        *hats(2, 76, 52),
        hit(4, 0, 39, 118), hit(4, 2, 39, 98), hit(4, 6, 46, 112), hit(4, 8, 44, 108), hit(4, 10, 42, 114), hit(4, 13, 37, 104),
        hit(5, 0, 46, 88),
        hit(6, 6, 51, 96), hit(6, 14, 46, 92),
        hit(7, 2, 51, 94), hit(7, 10, 58, 98),
    ])
    rz_outro = pattern("OUTRO", [
        hit(0, 0, 48, 106), hit(0, 10, 48, 92),
        *hats(2, 46, 26),
        hit(5, 0, 51, 104),
        hit(6, 0, 51, 92),
    ])
    dump(project(
        "Razor Break", 174,
        [rz_intro, rz_roll, rz_drop_a, rz_drop_b, rz_break, rz_neuro, rz_drop_a, rz_outro],
        kit,
        [
            slot(0, "dnb kick", "bundled:razor/kick.wav", 124, 48, 122),
            slot(1, "neuro snare", "bundled:razor/snare.wav", 124, 48, 114),
            slot(2, "break hat", "bundled:razor/hat.wav", 127, 48, 66),
            slot(3, "open hat", "bundled:razor/open.wav", 124, 48, 70),
            slot(4, "reese bass", "bundled:razor/bass.wav", 114, 39, 98),
            slot(5, "liquid Ebm pad", "bundled:razor/rim.wav", 116, 51, 82),
            slot(6, "liquid rhodes", "bundled:razor/stab.wav", 120, 51, 90),
            slot(7, "liquid lead", "bundled:razor/ride.wav", 124, 51, 88),
        ],
        [0, 0, 1, 1, 2, 3, 2, 3, 4, 4, 5, 5, 2, 3, 2, 3, 5, 2, 3, 1, 7, 7],
    ), "razor-break.tsm")

    # =========================================================================
    # 4. ONE DROP — 72 BPM Deep Spacey Roots Dub Reggae in D minor
    #    Bass root=38 (D-3): D=38, F=41, G=43, A=45, C=36
    #    Skank/Organ/Melodica/Pad root=50 (D-4): Dm=50, Gm=43, Am=45; Lead: D=50, F=53, G=55, A=57, C=60, D5=62
    # =========================================================================
    db_intro = pattern("INTRO", [
        hit(0, 8, 48, 116),
        hit(1, 8, 48, 112),  # classic dub rimshot echo on beat 3!
        hit(2, 0, 48, 48), hit(2, 4, 48, 54), hit(2, 8, 48, 52), hit(2, 12, 48, 56),
        hit(3, 4, 50, 96), hit(3, 12, 50, 92),  # offbeat skank
        hit(6, 0, 50, 96),
        hit(7, 0, 50, 108),  # deep spacey Dm dub pad
    ])
    db_drop = pattern("DROP", [
        hit(0, 8, 48, 126),
        hit(1, 8, 48, 120),
        hit(2, 0, 48, 52), hit(2, 2, 48, 36), hit(2, 4, 48, 58), hit(2, 6, 48, 38),
        hit(2, 8, 48, 56), hit(2, 10, 48, 36), hit(2, 12, 48, 60), hit(2, 14, 48, 40),
        hit(3, 4, 50, 102), hit(3, 12, 50, 98),
        hit(4, 0, 38, 116), hit(4, 3, 38, 92), hit(4, 6, 41, 106), hit(4, 10, 43, 108), hit(4, 14, 36, 98),
        hit(6, 0, 50, 98), hit(6, 6, 50, 82), hit(6, 12, 45, 92),
        hit(7, 0, 50, 96),
    ])
    db_melody = pattern("MELODY", [
        hit(0, 8, 48, 126),
        hit(1, 8, 48, 118),
        hit(2, 0, 48, 54), hit(2, 4, 48, 60), hit(2, 8, 48, 56), hit(2, 12, 48, 60),
        hit(3, 4, 50, 102), hit(3, 12, 43, 98),
        hit(4, 0, 38, 116), hit(4, 6, 45, 108), hit(4, 10, 43, 106), hit(4, 14, 41, 100),
        hit(5, 0, 57, 102), hit(5, 3, 55, 94), hit(5, 6, 53, 100), hit(5, 10, 50, 106), hit(5, 14, 53, 94),
        hit(6, 0, 50, 96), hit(6, 8, 43, 94),
        hit(7, 0, 50, 94),
    ])
    db_space = pattern("SPACE", [
        hit(1, 4, 48, 112), hit(1, 12, 48, 104),
        hit(3, 4, 43, 96), hit(3, 12, 45, 94),
        hit(4, 0, 43, 106), hit(4, 8, 45, 104),
        hit(5, 2, 62, 106), hit(5, 6, 60, 98), hit(5, 10, 57, 104), hit(5, 14, 55, 96),
        hit(6, 0, 43, 104),
        hit(7, 0, 43, 112),
    ])
    db_heavy = pattern("HEAVY", [
        hit(0, 0, 48, 112), hit(0, 8, 48, 126),
        hit(1, 8, 48, 122),
        hit(2, 0, 48, 56), hit(2, 2, 48, 40), hit(2, 4, 48, 62), hit(2, 6, 48, 42),
        hit(2, 8, 48, 58), hit(2, 10, 48, 40), hit(2, 12, 48, 62), hit(2, 14, 48, 44),
        hit(3, 4, 50, 106), hit(3, 12, 50, 102),
        hit(4, 0, 38, 118), hit(4, 3, 41, 102), hit(4, 6, 43, 108), hit(4, 8, 45, 112), hit(4, 12, 36, 104),
        hit(5, 0, 60, 106), hit(5, 4, 57, 100), hit(5, 10, 55, 102), hit(5, 13, 50, 106),
        hit(6, 0, 50, 102), hit(6, 8, 45, 98),
        hit(7, 0, 50, 98),
    ])
    db_outro = pattern("OUTRO", [
        hit(1, 8, 48, 106),
        hit(3, 4, 50, 88),
        hit(6, 0, 50, 94),
        hit(7, 0, 50, 108),
    ])
    dump(project(
        "One Drop", 72,
        [db_intro, db_drop, db_melody, db_space, db_heavy, db_melody, db_drop, db_outro],
        kit,
        [
            slot(0, "dub kick", "bundled:dub/kick.wav", 116, 48, 122),
            slot(1, "dub rim echo", "bundled:dub/rim.wav", 122, 48, 106),
            slot(2, "roots hat", "bundled:dub/hat.wav", 118, 48, 62),
            slot(3, "skank echo", "bundled:dub/skank.wav", 120, 50, 96),
            slot(4, "sub dub bass", "bundled:dub/bass.wav", 92, 38, 112),
            slot(5, "dub melodica", "bundled:dub/perc.wav", 120, 50, 94),
            slot(6, "bubble organ", "bundled:dub/organ.wav", 116, 50, 94),
            slot(7, "dub Dm pad", "bundled:dub/shaker.wav", 110, 50, 84),
        ],
        [0, 1, 2, 1, 2, 3, 4, 2, 4, 3, 1, 2, 5, 7],
    ), "one-drop.tsm")

    print("Rebuilt Night Floor, Block Step, Razor Break, and One Drop with rich studio kits.")


if __name__ == "__main__":
    build()
