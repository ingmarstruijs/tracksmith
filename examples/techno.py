#!/usr/bin/env python3
"""Generate Darkness Protocol — modern raw + melodic peak-time techno at 140 BPM (F minor).

Synthesizes 6 studio-processed 48 kHz mono WAVs (warehouse rumble kick, cavernous clap,
metallic 909 rave hat, resonant acid/Reese bass, 7-voice supersaw lead, lush dark Fm pad)
and pairs them with two CC0 human female vocal stems from the Producer Space CC0 Sample
Library (Euphoric Trance Vocals, F minor), writing both examples/darkness-protocol.tsm
and composeApp/src/commonTest/resources/darkness-protocol.tsm.
"""

import json
import math
import os
import subprocess
from pathlib import Path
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

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "composeApp" / "src" / "commonMain" / "resources" / "techno"
TEST_RES = ROOT / "composeApp" / "src" / "commonTest" / "resources"
BPM = 140
BEAT_S = 60.0 / BPM
DOTTED_8TH_S = BEAT_S * 0.75

# Upstream CC0 vocal sources (Producer Space CC0 Sample Library on Archive.org)
VOCAL_SOURCES = {
    "vocal-darkness.wav": (
        "ETV Phrase - 050 - Alone Here The Darkness Surrounds Us - 136 BPM - F minor.wav",
        1.15,   # tail extra seconds
        0.38,   # reverb mix
        0.34,   # delay mix
    ),
    "vocal-adlib.wav": (
        "ETV Adlib - 077 - 136 BPM - F minor.wav",
        0.85,
        0.42,
        0.30,
    ),
}


def make_rumble_kick() -> np.ndarray:
    """Raw warehouse techno kick tuned to F1 (43.65 Hz) + sidechained dark cavern rumble tail.

    Duration matches 1 beat at 140 BPM (0.428 s) so 4-on-the-floor pulses with a continuous
    pumping club rumble underneath the punch.
    """
    dur = BEAT_S * 0.99
    n = int(SR * dur)
    t = np.arange(n, dtype=np.float64) / SR
    rng = np.random.default_rng(140)

    # 1) Hard punchy kick body: fast pitch dive 390 Hz -> 43.65 Hz (F1)
    f0 = note_hz(29)  # F1 = 43.654 Hz
    freq = f0 + 345.0 * np.exp(-t / 0.0115) + 95.0 * np.exp(-t / 0.042)
    phase = np.cumsum(2.0 * np.pi * freq / SR)
    body = np.sin(phase) + 0.16 * np.sin(2.0 * phase)
    body_env = np.exp(-t / 0.125) * np.clip(t / 0.0008, 0.0, 1.0)
    punch = body * body_env

    # 2) Aggressive raw beater transient (bandpassed noise + high zap) so it cuts on headphones & club PAs
    click_noise = eq_fft(rng.standard_normal(n), hp_hz=1200.0, lp_hz=8500.0)
    click = click_noise * np.exp(-t / 0.0045) * 0.72
    zap = np.sin(2.0 * np.pi * (1850.0 * np.exp(-t / 0.0042)) * t) * np.exp(-t / 0.0040) * 0.44

    # Raw analog distortion on the main kick hit (keeps sub weight intact)
    kick_hit = saturate((punch + click + zap) * 1.48, drive=2.45, asym=0.10)
    kick_hit = eq_fft(kick_hit, hp_hz=30.0, lp_hz=8800.0, peak_hz=55.0, peak_db=3.5, peak_q=1.1, shelf_hz=2600.0, shelf_db=3.5)

    # 3) Classic Berlin/Rotterdam techno rumble:
    #    feed the kick into a dark cavernous reverb, lowpass to 145 Hz, saturate, and sidechain-duck
    #    around the main transient so the rumble swells up between beats!
    rumble_raw = hall_reverb(kick_hit, rt60=0.85, mix=0.95, predelay_ms=14.0, damp_hz=900.0, hp_hz=34.0, seed=501)
    rumble_sub = eq_fft(rumble_raw, hp_hz=36.0, lp_hz=155.0, peak_hz=72.0, peak_db=4.0, peak_q=1.0)
    rumble_sub = saturate(rumble_sub * 1.8, drive=2.1, asym=0.06)
    # Sidechain pump envelope: ducked for first 85 ms, swells smoothly across the offbeat, fades before next kick
    sc_attack = np.clip((t - 0.065) / 0.115, 0.0, 1.0) ** 1.4
    sc_release = np.clip((dur - t) / 0.055, 0.0, 1.0) ** 1.3
    rumble = rumble_sub * sc_attack * sc_release * 0.56

    combined = kick_hit * 1.05 + rumble
    combined = saturate(combined, drive=1.22, asym=0.03)
    return fade_edges(combined, attack_ms=0.4, release_ms=14.0)


def make_warehouse_clap() -> np.ndarray:
    """Layered dark techno clap + metallic rim transient + cavernous dark hall tail."""
    dur = 0.58
    n = int(SR * dur)
    t = np.arange(n, dtype=np.float64) / SR
    rng = np.random.default_rng(240)

    # Multi-flam 909 clap bursts (4 micro-slaps spaced 8-11 ms apart)
    raw = np.zeros(n, dtype=np.float64)
    for offset_ms, amp, dec in ((0.0, 0.80, 0.011), (9.5, 0.90, 0.013), (19.0, 1.00, 0.016), (29.0, 0.85, 0.058)):
        start = int(SR * offset_ms / 1000.0)
        rem = n - start
        if rem <= 0:
            continue
        ts = np.arange(rem, dtype=np.float64) / SR
        burst = rng.standard_normal(rem) * np.exp(-ts / dec) * amp
        raw[start:] += burst

    clap_core = eq_fft(raw, hp_hz=420.0, lp_hz=8200.0, peak_hz=1550.0, peak_db=5.5, peak_q=1.1)

    # Add punchy snare/body snap at 210 Hz so it hits with modern techno weight
    body_f = 205.0 + 95.0 * np.exp(-t / 0.014)
    body = np.sin(np.cumsum(2.0 * np.pi * body_f / SR)) * np.exp(-t / 0.045) * 0.42

    dry = saturate(clap_core + body, drive=1.85, asym=0.07)
    wet = hall_reverb(dry, rt60=1.05, mix=0.46, predelay_ms=18.0, damp_hz=4200.0, hp_hz=260.0, seed=502)
    shaped = eq_fft(wet, hp_hz=210.0, lp_hz=11500.0, shelf_hz=4500.0, shelf_db=2.0)
    return fade_edges(shaped, attack_ms=0.6, release_ms=35.0)


def make_rave_hat() -> np.ndarray:
    """Crisp 909-inspired metallic open rave hat with sizzling top end and tight room splash."""
    dur = 0.24
    n = int(SR * dur)
    t = np.arange(n, dtype=np.float64) / SR
    rng = np.random.default_rng(340)

    # Classic 6-oscillator inharmonic metallic cluster (TR-909 / TR-808 style)
    metal = np.zeros(n, dtype=np.float64)
    for hz in (304.4, 449.2, 540.6, 800.0, 1084.0, 1468.0):
        metal += np.sign(np.sin(2.0 * np.pi * hz * t + rng.uniform(0, 6.28)))
    metal = eq_fft(metal / 6.0, hp_hz=5800.0, lp_hz=15500.0)

    # Crisp white noise sizzle
    sizzle = eq_fft(rng.standard_normal(n), hp_hz=6800.0, lp_hz=16500.0)
    env = (0.55 * np.exp(-t / 0.022) + 0.65 * np.exp(-t / 0.075)) * np.clip(t / 0.0012, 0.0, 1.0)
    hat = (metal * 0.52 + sizzle * 0.68) * env
    hat = saturate(hat * 1.4, drive=1.5, asym=0.05)
    hat = hall_reverb(hat, rt60=0.38, mix=0.20, predelay_ms=10.0, damp_hz=9000.0, hp_hz=3200.0, seed=503)
    hat = eq_fft(hat, hp_hz=3800.0, shelf_hz=9000.0, shelf_db=2.5)
    return fade_edges(hat, attack_ms=0.5, release_ms=18.0)


def make_acid_reese_bass() -> np.ndarray:
    """Snarling raw resonant acid/Reese techno bass tuned to F2 (87.31 Hz, root = 41 / F-3)."""
    dur = 0.36
    n = int(SR * dur)
    t = np.arange(n, dtype=np.float64) / SR
    f0 = note_hz(41)  # F2 = 87.307 Hz

    # Detuned Reese saw pair + gnarly square harmonic edge + tight fundamental
    s1 = bandlimited_saw(f0 * (2.0 ** (-14.0 / 1200.0)), n, phase0=0.1, max_harm=44)
    s2 = bandlimited_saw(f0 * (2.0 ** (14.0 / 1200.0)), n, phase0=1.7, max_harm=44)
    sq = bandlimited_square(f0, n, phase0=0.4, max_harm=28) * 0.42
    raw = (s1 + s2) * 0.55 + sq

    # Aggressive TB-303/Moog resonant lowpass envelope (snarls open then bites shut)
    cutoff = 280.0 + 3900.0 * np.exp(-t / 0.072) + 460.0 * np.exp(-t / 0.24)
    filtered = svf_lowpass(raw, cutoff, resonance=0.76)

    # Analog acid overdrive + clean low-end focus (high-pass at 62 Hz so it rides ABOVE the 43.6 Hz kick sub!)
    amp_env = np.clip(t / 0.004, 0.0, 1.0) * (0.35 + 0.65 * np.exp(-t / 0.17))
    shaped = saturate(filtered * amp_env * 2.1, drive=2.9, asym=0.16)
    shaped = eq_fft(shaped, hp_hz=64.0, lp_hz=7200.0, peak_hz=1250.0, peak_db=4.0, peak_q=1.1)
    return fade_edges(shaped, attack_ms=2.0, release_ms=28.0)


def make_melodic_lead() -> np.ndarray:
    """Soaring modern melodic-techno / rave supersaw lead tuned to F4 (349.23 Hz, root = 53 / F-4).

    7 detuned saws + octave shimmer + resonant pluck filter + cavernous warehouse reverb
    + tempo-synced dotted-eighth dub delay tail so every note breathes across the mix.
    """
    core_s = 0.44
    n = int(SR * core_s)
    t = np.arange(n, dtype=np.float64) / SR
    f0 = note_hz(53)  # F4 = 349.228 Hz

    raw = supersaw(
        f0,
        core_s,
        detune_cents=(0.0, -21.0, 21.0, -11.0, 11.0, -32.0, 32.0),
        sub_mix=0.18,
        octave_mix=0.34,
        seed=440,
    )
    # Bright emotional pluck filter envelope with shimmering upper harmonics
    fc = 2100.0 + 9200.0 * np.exp(-t / 0.095) + 1400.0 * np.exp(-t / 0.30)
    filtered = svf_lowpass(raw, fc, resonance=0.34)

    env = np.clip(t / 0.0045, 0.0, 1.0) * np.exp(-t / 0.21)
    dry = saturate(filtered * env * 1.35, drive=1.75, asym=0.07)
    dry = eq_fft(dry, hp_hz=230.0, peak_hz=3200.0, peak_db=3.8, peak_q=1.0, shelf_hz=4500.0, shelf_db=3.5)

    # Bake tempo-synced dotted-eighth dub echo + lush dark hall reverb
    delayed = dub_delay(
        dry,
        delay_s=DOTTED_8TH_S,
        feedback=0.38,
        mix=0.28,
        lp_hz=4800.0,
        hp_hz=320.0,
        taps=3,
        tail_extra_s=0.68,
    )
    wet = hall_reverb(delayed, rt60=1.55, mix=0.40, predelay_ms=22.0, damp_hz=6800.0, hp_hz=240.0, seed=504)
    return fade_edges(wet, attack_ms=2.0, release_ms=45.0)


def make_dark_pad() -> np.ndarray:
    """Lush haunting dark F-minor triad+octave pad (F2, C3, F3, Ab3, C4, F4), 2 full bars at 140 BPM.

    Pure minor voicing (no 9th) so transposing to F-4 (53 -> Fm), Bb-3 (46 -> Bbm), and
    C-4 (48 -> Cm) stays 100% diatonic in F natural minor!
    """
    dur = BEAT_S * 8.0 * 0.99  # 2 full bars at 140 BPM (~3.39 s)
    midis = [41, 48, 53, 56, 60, 65]  # F2, C3, F3, Ab3, C4, F4
    return pad_chord(
        midis=midis,
        seconds=dur,
        attack_s=0.24,
        release_s=0.68,
        cutoff_start=520.0,
        cutoff_peak=2250.0,
        cutoff_end=780.0,
        detune_cents=(-15.0, -5.0, 5.0, 15.0),
        reverb_rt60=2.1,
        reverb_mix=0.48,
        seed=505,
    )


def process_vocals_if_available(raw_dir: Path) -> None:
    """Process the two raw CC0 Producer Space vocal WAVs into club-ready warehouse vocals."""
    for out_name, (src_name, tail_s, rev_mix, del_mix) in VOCAL_SOURCES.items():
        src = raw_dir / src_name
        if not src.exists():
            continue
        # Time-align 136 BPM -> 140 BPM (ratio 1.029412) and decode to 48 kHz mono float32
        ratio = BPM / 136.0
        raw = subprocess.check_output([
            "ffmpeg", "-v", "error", "-i", str(src),
            "-af", f"atempo={ratio:.6f}",
            "-ac", "1", "-ar", str(SR), "-f", "f32le", "pipe:1",
        ])
        x = np.frombuffer(raw, dtype=np.float32).astype(np.float64)
        # Trim leading/trailing silence cleanly
        peak = float(np.max(np.abs(x))) or 1.0
        idx = np.where(np.abs(x) > peak * 0.015)[0]
        if len(idx):
            start = max(0, int(idx[0]) - int(SR * 0.01))
            end = min(len(x), int(idx[-1]) + int(SR * 0.06))
            x = x[start:end]

        # Vocal club chain: HPF 220 Hz, de-mud 340 Hz, crisp presence + air polish, warm saturation
        x = eq_fft(x, hp_hz=220.0, lp_hz=14500.0, peak_hz=340.0, peak_db=-3.0, peak_q=1.4)
        x = eq_fft(x, peak_hz=2900.0, peak_db=5.5, peak_q=0.95, shelf_hz=6200.0, shelf_db=4.5)
        # Gentle RMS leveling / tape warmth
        rms = float(np.sqrt(np.mean(x ** 2))) or 1e-6
        x = saturate(x / (rms * 3.6), drive=1.45, asym=0.05)

        # Dotted-eighth dub delay + cavernous warehouse hall reverb
        delayed = dub_delay(
            x,
            delay_s=DOTTED_8TH_S,
            feedback=0.38,
            mix=del_mix,
            lp_hz=4400.0,
            hp_hz=340.0,
            taps=3,
            tail_extra_s=tail_s,
        )
        wet = hall_reverb(delayed, rt60=1.75, mix=rev_mix, predelay_ms=28.0, damp_hz=6200.0, hp_hz=280.0, seed=606)
        wet = eq_fft(wet, hp_hz=210.0, lp_hz=14500.0)
        write_wav(str(RES / out_name), fade_edges(wet, attack_ms=6.0, release_ms=75.0), target_peak=0.90)


def hit(channel: int, row: int, pitch: int, volume: int):
    return (channel, row, pitch, channel + 1, volume)


def pattern(name: str, hits, rows: int = 32):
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


def sample_slot(index: int, name: str, path: str, cutoff: int, root: int, level: int, decay: int = 127):
    return {
        "slot": index,
        "name": name,
        "path": f"bundled:{path}",
        "cutoff": cutoff,
        "root": root,
        "level": level,
        "decay": decay,
    }


def four_on_floor(vol_down: int = 126, vol_beat: int = 122, rows: int = 32):
    return [hit(0, r, 48, vol_down if r % 16 == 0 else vol_beat) for r in range(0, rows, 4)]


def driving_hats(open_vol: int = 96, ghost_vol: int = 44, rows: int = 32):
    hits = []
    for r in range(rows):
        if r % 4 == 2:
            hits.append(hit(2, r, 48, open_vol))
        elif r % 4 == 3:
            hits.append(hit(2, r, 51, ghost_vol + 10))
        elif r % 4 == 1:
            hits.append(hit(2, r, 53, ghost_vol))
    return hits


def backbeat_claps(vol: int = 104, rows: int = 32):
    return [hit(1, r, 48, vol) for r in (4, 12, 20, 28) if r < rows]


def build_song():
    # Notes in F minor (C-4 = 48):
    # Bass (root 41 = F-3): C-3=36, Db-3=37, Eb-3=39, F-3=41, G-3=43, Ab-3=44, Bb-3=46, C-4=48, Db-4=49
    # Lead (root 53 = F-4): C-4=48, Db-4=49, Eb-4=51, F-4=53, G-4=55, Ab-4=56, Bb-4=58, C-5=60, Db-5=61, Eb-5=63, F-5=65
    # Pad  (root 53 = F-4): Fm=53, Bbm=46, Cm=48

    # 0: INTRO — atmospheric dark warehouse opening, distant rumble kick, moody pad & echoing vocal adlib
    intro = pattern("INTRO", [
        *[hit(0, r, 48, 86) for r in range(0, 32, 4)],
        *[hit(2, r, 48, 56 if r % 4 == 2 else 30) for r in range(2, 32, 2)],
        hit(5, 0, 53, 108),  # 2-bar dark Fm pad
        hit(4, 0, 53, 62), hit(4, 6, 56, 58), hit(4, 12, 60, 64), hit(4, 24, 58, 54),
        hit(7, 16, 53, 98),  # soaring F-minor vocal adlib floats across bar 2
    ])

    # 1: GROOVE — massive 4-on-floor rumble kick + rolling raw acid bass + warehouse clap + brooding Fm pad
    bass_groove = [
        (2, 41, 104), (3, 41, 86), (6, 41, 108), (7, 44, 92),
        (10, 41, 104), (11, 39, 88), (14, 41, 110), (15, 48, 96),
        (18, 41, 104), (19, 41, 86), (22, 44, 108), (23, 46, 94),
        (26, 48, 106), (27, 44, 88), (29, 43, 92), (30, 39, 104), (31, 41, 90),
    ]
    groove = pattern("GROOVE", [
        *four_on_floor(126, 122),
        *backbeat_claps(102),
        *driving_hats(94, 44),
        *[hit(3, r, p, v) for r, p, v in bass_groove],
        hit(5, 0, 53, 88),
        hit(4, 0, 53, 66), hit(4, 14, 56, 62), hit(4, 16, 60, 70), hit(4, 30, 58, 64),
    ])

    # 2: BREAK — kick drops out! "Alone here, the darkness surrounds us" + emotional Fm -> Bbm pad + delicate supersaw arp
    arp_break = [
        (0, 53, 84), (3, 56, 78), (6, 60, 88), (10, 63, 82), (12, 60, 76), (14, 58, 80),
        (16, 56, 86), (19, 58, 80), (22, 61, 90), (26, 60, 84), (28, 56, 78), (30, 55, 82),
    ]
    brk = pattern("BREAK", [
        hit(5, 0, 53, 118),   # Fm pad
        hit(5, 16, 46, 114),  # Bbm pad
        hit(6, 0, 53, 124),   # "Alone here, the darkness surrounds us" (rings across BREAK + BUILD!)
        *[hit(4, r, p, v) for r, p, v in arp_break],
        *[hit(2, r, 48, 36) for r in (6, 14, 22, 30)],
    ])

    # 3: BUILD — dark warehouse tension riser while vocal finishes, Cm -> Fm lift, escalating clap & kick roll
    build = pattern("BUILD", [
        hit(5, 0, 48, 116),   # Cm pad
        # Escalating kick tension into silence before the drop (row 31 breath!)
        hit(0, 0, 48, 92), hit(0, 4, 48, 96), hit(0, 8, 48, 100), hit(0, 12, 48, 106),
        hit(0, 16, 48, 110), hit(0, 18, 48, 102), hit(0, 20, 48, 114), hit(0, 22, 48, 108),
        hit(0, 24, 48, 118), hit(0, 26, 48, 120), hit(0, 28, 48, 124),
        # Accelerating warehouse clap roll
        hit(1, 4, 48, 86), hit(1, 12, 48, 94),
        hit(1, 16, 48, 90), hit(1, 20, 48, 98), hit(1, 24, 48, 106),
        hit(1, 26, 48, 102), hit(1, 28, 48, 114), hit(1, 29, 48, 110), hit(1, 30, 48, 122),
        # Rising acid bass pulse
        *[hit(3, r, 41 if r < 16 else 48, 84 + r) for r in range(2, 30, 2)],
        # Soaring ascending supersaw hook into climax
        hit(4, 0, 56, 86), hit(4, 4, 58, 92), hit(4, 8, 60, 98), hit(4, 12, 61, 104),
        hit(4, 16, 63, 108), hit(4, 20, 60, 112), hit(4, 24, 63, 118), hit(4, 28, 65, 124),
    ])

    # 4: DROP A — MASSIVE melodic + raw peak drop (Fm -> Cm), soaring supersaw anthem melody + rolling acid bass + adlib!
    lead_drop_a = [
        (0, 53, 114), (3, 56, 106), (6, 60, 120), (10, 60, 108), (12, 58, 112), (14, 56, 108),
        (16, 55, 116), (19, 58, 106), (22, 60, 118), (26, 56, 108), (28, 55, 110), (30, 53, 116),
    ]
    bass_drop_a = [
        (2, 41, 112), (3, 41, 90), (6, 41, 114), (7, 44, 96),
        (10, 41, 112), (11, 41, 92), (14, 44, 114), (15, 46, 96),
        (18, 48, 112), (19, 48, 90), (22, 48, 114), (23, 46, 94),
        (26, 44, 110), (27, 43, 92), (30, 39, 112), (31, 41, 96),
    ]
    drop_a = pattern("DROP A", [
        *four_on_floor(127, 124),
        *backbeat_claps(110),
        *driving_hats(102, 50),
        *[hit(3, r, p, v) for r, p, v in bass_drop_a],
        *[hit(4, r, p, v) for r, p, v in lead_drop_a],
        hit(5, 0, 53, 96),   # Fm pad
        hit(5, 16, 48, 92),  # Cm pad
        hit(7, 16, 53, 104), # soaring vocal adlib lifts bar 2
    ])

    # 5: DROP B — harmonic climax lift (Bbm -> Cm -> Fm), high emotional supersaw peak + rhythmic vocal adlib answer!
    lead_drop_b = [
        (0, 61, 118), (3, 60, 110), (6, 58, 116), (10, 60, 112), (12, 63, 122), (14, 60, 110),
        (16, 65, 124), (19, 63, 112), (22, 60, 118), (26, 58, 110), (28, 56, 112), (30, 60, 116),
    ]
    bass_drop_b = [
        (2, 46, 114), (3, 46, 92), (6, 46, 116), (7, 49, 98),
        (10, 48, 114), (11, 46, 94), (14, 44, 112), (15, 46, 96),
        (18, 48, 116), (19, 48, 94), (22, 48, 114), (23, 51, 98),
        (26, 46, 112), (27, 44, 94), (30, 43, 114), (31, 39, 98),
    ]
    drop_b = pattern("DROP B", [
        *four_on_floor(127, 124),
        *backbeat_claps(112),
        *driving_hats(106, 54),
        *[hit(3, r, p, v) for r, p, v in bass_drop_b],
        *[hit(4, r, p, v) for r, p, v in lead_drop_b],
        hit(5, 0, 46, 96),   # Bbm pad
        hit(5, 16, 48, 96),  # Cm pad
        hit(7, 0, 53, 98),   # vocal adlib hit on bar 1
        hit(7, 24, 56, 86),  # pitched Ab-4 rave vocal chop answer
    ])

    # 6: RAW ACID — dark Berlin/Rotterdam peak-time switch: hypnotic 16th acid sequence + pounding rumble + vocal stabs
    acid_riff = [
        (1, 41, 96), (2, 41, 118), (3, 48, 108), (5, 41, 92), (6, 44, 116), (7, 41, 98),
        (9, 39, 94), (10, 41, 118), (11, 46, 106), (13, 41, 92), (14, 49, 118), (15, 48, 104),
        (17, 41, 96), (18, 41, 118), (19, 51, 110), (21, 41, 94), (22, 48, 116), (23, 44, 100),
        (25, 43, 96), (26, 41, 118), (27, 44, 106), (29, 46, 98), (30, 48, 118), (31, 39, 106),
    ]
    raw_acid = pattern("RAW ACID", [
        *four_on_floor(127, 125),
        *backbeat_claps(108),
        *driving_hats(106, 56),
        *[hit(3, r, p, v) for r, p, v in acid_riff],
        # Hypnotic raw supersaw stabs punctuating the acid line
        hit(4, 6, 53, 96), hit(4, 14, 56, 100), hit(4, 22, 60, 104), hit(4, 30, 58, 98),
        hit(5, 0, 53, 76),
        hit(7, 14, 53, 92),  # syncopated vocal adlib chop
    ])

    # 7: VOX PEAK — full club climax: "Alone here, the darkness surrounds us" singing OVER the full pounding drop!
    vox_peak = pattern("VOX PEAK", [
        *four_on_floor(127, 124),
        *backbeat_claps(110),
        *driving_hats(102, 48),
        *[hit(3, r, p, v) for r, p, v in bass_drop_a],
        # Spacious emotional supersaw counter-melody leaving room for the lead vocal
        hit(4, 0, 53, 90), hit(4, 6, 60, 96), hit(4, 14, 58, 92),
        hit(4, 16, 56, 94), hit(4, 22, 60, 98), hit(4, 30, 55, 92),
        hit(5, 0, 53, 98),
        hit(5, 16, 48, 94),
        hit(6, 0, 53, 126),  # Full vocal phrase rings across VOX PEAK + into DROP B!
    ])

    patterns = [intro, groove, brk, build, drop_a, drop_b, raw_acid, vox_peak]

    # 28 two-bar patterns = 56 bars (~1:36) full club track arc
    bars = [
        0, 0,             # Atmospheric dark warehouse intro (4 bars)
        1, 1, 6, 1,       # Raw rolling warehouse groove & acid tease (8 bars)
        2, 3,             # Vocal breakdown ("Alone here...") -> tension build (4 bars)
        4, 5, 4, 5,       # First massive melodic + raw drop (8 bars)
        6, 6, 1, 6,       # Dark raw acid warehouse switch (8 bars)
        2, 3,             # Second emotional vocal breakdown -> tension build (4 bars)
        7, 5, 4, 5,       # Full climax: lead vocal over pounding drop -> soaring melodic peak (8 bars)
        6, 4, 5, 1,       # Peak-time ride out (8 bars)
        0, 0,             # Dark atmospheric warehouse outro (4 bars)
    ]

    samples = [
        sample_slot(0, "rumble kick", "techno/kick-rumble.wav", 126, 48, 102),
        sample_slot(1, "warehouse clap", "techno/clap-hall.wav", 124, 48, 106),
        sample_slot(2, "rave hat", "techno/hat-rave.wav", 127, 48, 86),
        sample_slot(3, "acid reese", "techno/bass-acid.wav", 124, 41, 94),
        sample_slot(4, "supersaw lead", "techno/lead-supersaw.wav", 126, 53, 114),
        sample_slot(5, "dark Fm pad", "techno/pad-fm.wav", 118, 53, 76),
        sample_slot(6, "darkness vocal", "techno/vocal-darkness.wav", 127, 53, 126),
        sample_slot(7, "vocal adlib", "techno/vocal-adlib.wav", 127, 53, 112),
    ]

    return {
        "name": "Darkness Protocol",
        "bpm": BPM,
        "patternLength": 32,
        "patterns": patterns,
        "kit": ["KICK", "SNARE", "HAT", "CLAP", "TOM", "RIM", "COWBELL", "CYMBAL"],
        "slotSamples": samples,
        "activePattern": 0,
        "chain": bars,
        "arrangements": [{"name": "Main", "bars": bars}],
        "arrangement": 0,
    }


def main():
    RES.mkdir(parents=True, exist_ok=True)
    write_wav(str(RES / "kick-rumble.wav"), make_rumble_kick(), target_peak=0.92)
    write_wav(str(RES / "clap-hall.wav"), make_warehouse_clap(), target_peak=0.88)
    write_wav(str(RES / "hat-rave.wav"), make_rave_hat(), target_peak=0.85)
    write_wav(str(RES / "bass-acid.wav"), make_acid_reese_bass(), target_peak=0.89)
    write_wav(str(RES / "lead-supersaw.wav"), make_melodic_lead(), target_peak=0.88)
    write_wav(str(RES / "pad-fm.wav"), make_dark_pad(), target_peak=0.84)
    process_vocals_if_available(Path("/tmp/techno_vocals"))

    doc = build_song()
    text = json.dumps(doc, indent=2) + "\n"
    for folder in (ROOT / "examples", TEST_RES):
        folder.mkdir(parents=True, exist_ok=True)
        (folder / "darkness-protocol.tsm").write_text(text, encoding="utf-8")
    print("Built Darkness Protocol (140 BPM, F minor, 32-row patterns, 56 bars)")


if __name__ == "__main__":
    main()
