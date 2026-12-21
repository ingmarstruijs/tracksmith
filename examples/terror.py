#!/usr/bin/env python3
"""Generate Riot Faint — dark punk hardcore terror at 200 BPM.

Original 48 kHz one-shots inspired by a local Looperman reference crate
(distorted terror kicks, gated reverse bass, metallic leads, amen grit).
Those source loops are not redistributed.

Three vocal shouts — RIOT, NO FUTURE, HEY TERROR — are Windows SAPI takes,
pitched down and driven through a megaphone chain. On machines without SAPI
the last rendered vocal wavs are kept.
"""

from __future__ import annotations

import json
import shutil
import subprocess
import sys
import wave
from pathlib import Path

import numpy as np

from genre_kits import TEST_RES, hit, pattern, project, slot
from studio_dsp import (
    SR,
    bandlimited_saw,
    bandlimited_square,
    dub_delay,
    eq_fft,
    fade_edges,
    hall_reverb,
    note_hz,
    saturate,
    svf_lowpass,
    write_wav,
)

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "composeApp" / "src" / "commonMain" / "resources" / "terror"
BPM = 200
BEAT = 60.0 / BPM

# E minor. Reverse bass sits on E1; metallic stabs climb the same triad.
E1, G1, A1, B1, D2, E2 = 28, 31, 33, 35, 38, 40
E3, G3, B3, D4, E4, G4 = 52, 55, 59, 62, 64, 67


def _time(seconds: float) -> np.ndarray:
    return np.arange(int(SR * seconds), dtype=np.float64) / SR


def make_terror_kick() -> np.ndarray:
    """Short distorted terror kick: click, pitch dive, grit tail that dies inside one 200 BPM beat."""
    seconds = 0.195
    t = _time(seconds)
    rng = np.random.default_rng(200)
    freq = 48.0 + 310.0 * np.exp(-t / 0.0095) + 90.0 * np.exp(-t / 0.028)
    phase = np.cumsum(2.0 * np.pi * freq / SR)
    body = np.sin(phase) + 0.22 * np.sin(2.0 * phase) + 0.08 * np.sin(3.0 * phase)
    click = eq_fft(rng.standard_normal(len(t)), hp_hz=1400.0, lp_hz=7800.0) * np.exp(-t / 0.0038) * 0.62
    grit = eq_fft(rng.standard_normal(len(t)), hp_hz=700.0, lp_hz=4200.0) * np.exp(-t / 0.045) * 0.18
    driven = saturate((body * np.exp(-t / 0.072) + click + grit) * 1.55, drive=2.35, asym=0.11)
    out = eq_fft(driven, hp_hz=32.0, lp_hz=9200.0, peak_hz=62.0, peak_db=3.4, peak_q=1.1)
    return fade_edges(out, attack_ms=0.4, release_ms=14.0)


def make_punk_snare() -> np.ndarray:
    seconds = 0.22
    t = _time(seconds)
    rng = np.random.default_rng(201)
    body = np.sin(2.0 * np.pi * (196.0 + 80.0 * np.exp(-t / 0.01)) * t) * np.exp(-t / 0.055) * 0.55
    wires = eq_fft(rng.standard_normal(len(t)), hp_hz=1100.0, lp_hz=12000.0, peak_hz=2800.0, peak_db=5.0, peak_q=1.0)
    wires *= np.exp(-t / 0.048)
    dry = saturate(body + wires * 0.95, drive=1.85, asym=0.07)
    wet = hall_reverb(dry, rt60=0.42, mix=0.22, predelay_ms=8.0, damp_hz=5200.0, hp_hz=220.0, seed=211)
    return fade_edges(eq_fft(wet, hp_hz=140.0), attack_ms=0.4, release_ms=18.0)


def make_terror_hat() -> np.ndarray:
    seconds = 0.055
    t = _time(seconds)
    rng = np.random.default_rng(202)
    metal = np.zeros_like(t)
    for hz in (287.0, 419.0, 541.0, 733.0, 991.0, 1409.0):
        metal += np.sign(np.sin(2.0 * np.pi * hz * t + rng.uniform(0, 6.28)))
    metal = eq_fft(metal / 6.0, hp_hz=6200.0, lp_hz=16000.0)
    sizzle = eq_fft(rng.standard_normal(len(t)), hp_hz=7000.0, lp_hz=17000.0)
    env = np.exp(-t / 0.016) * np.clip(t / 0.0008, 0.0, 1.0)
    return fade_edges((metal * 0.42 + sizzle * 0.7) * env, attack_ms=0.3, release_ms=8.0)


def make_reverse_bass() -> np.ndarray:
    """Gated reverse-bass stab in E1, short enough to sit between 200 BPM kicks."""
    seconds = 0.24
    t = _time(seconds)
    n = len(t)
    f0 = note_hz(E1)
    saw = bandlimited_saw(f0, n, phase0=0.3, max_harm=28)
    square = bandlimited_square(f0 * 0.5, n, phase0=1.1, max_harm=18)
    raw = saw * 0.72 + square * 0.38 + np.sin(2.0 * np.pi * f0 * t) * 0.45
    # Reverse envelope: swell into the hit, then a hard gate.
    swell = np.clip(t / 0.055, 0.0, 1.0) ** 1.6
    gate = np.clip((seconds - t) / 0.028, 0.0, 1.0)
    body = np.exp(-np.maximum(t - 0.07, 0.0) / 0.07)
    env = swell * gate * (0.35 + 0.65 * body)
    fc = 280.0 + 1900.0 * np.exp(-np.maximum(t - 0.04, 0.0) / 0.05)
    filtered = svf_lowpass(raw, fc, resonance=0.42)
    driven = saturate(filtered * env * 1.7, drive=2.15, asym=0.12)
    return fade_edges(eq_fft(driven, hp_hz=36.0, lp_hz=3800.0), attack_ms=1.2, release_ms=12.0)


def make_metal_stab() -> np.ndarray:
    seconds = 0.28
    t = _time(seconds)
    n = len(t)
    f0 = note_hz(E4)
    mod = np.sin(2.0 * np.pi * f0 * 2.01 * t) * (4.8 * np.exp(-t / 0.07))
    fm = np.sin(2.0 * np.pi * f0 * t + mod)
    clang = np.sin(2.0 * np.pi * f0 * 3.97 * t) * np.exp(-t / 0.04) * 0.35
    fifth = bandlimited_saw(note_hz(B3), n, phase0=0.8, max_harm=16) * 0.22
    env = np.clip(t / 0.003, 0.0, 1.0) * np.exp(-t / 0.09)
    dry = saturate((fm + clang + fifth) * env * 1.3, drive=1.7, asym=0.06)
    wet = hall_reverb(dry, rt60=0.55, mix=0.18, predelay_ms=10.0, damp_hz=4800.0, hp_hz=300.0, seed=213)
    return fade_edges(eq_fft(wet, hp_hz=180.0, lp_hz=9000.0), attack_ms=0.6, release_ms=20.0)


def _read_wav_mono(path: Path) -> tuple[np.ndarray, int]:
    with wave.open(str(path), "rb") as handle:
        channels, width, rate, frames, _, _ = handle.getparams()
        raw = handle.readframes(frames)
    if width != 2:
        raise ValueError(f"{path} is not 16-bit PCM")
    pcm = np.frombuffer(raw, dtype="<i2").astype(np.float64) / 32768.0
    if channels == 2:
        pcm = pcm.reshape(-1, 2).mean(axis=1)
    return pcm, rate


def _resample(pcm: np.ndarray, src_rate: int, dst_rate: int = SR) -> np.ndarray:
    if src_rate == dst_rate:
        return pcm
    duration = len(pcm) / src_rate
    n = int(round(duration * dst_rate))
    x_old = np.linspace(0.0, 1.0, len(pcm), endpoint=False)
    x_new = np.linspace(0.0, 1.0, n, endpoint=False)
    return np.interp(x_new, x_old, pcm)


def _pitch_down(pcm: np.ndarray, semitones: float) -> np.ndarray:
    ratio = 2.0 ** (-semitones / 12.0)
    n = int(round(len(pcm) / ratio))
    x_old = np.linspace(0.0, 1.0, len(pcm), endpoint=False)
    x_new = np.linspace(0.0, 1.0, n, endpoint=False)
    return np.interp(x_new, x_old, pcm)


def process_vocal(pcm: np.ndarray, rate: int, shout: float = 5.5) -> np.ndarray:
    voice = _resample(pcm, rate)
    voice = _pitch_down(voice, shout)
    voice = eq_fft(voice, hp_hz=180.0, lp_hz=6200.0, peak_hz=2100.0, peak_db=5.5, peak_q=1.0)
    voice = saturate(voice * 1.8, drive=2.4, asym=0.14)
    voice = dub_delay(voice, delay_s=BEAT * 0.5, feedback=0.28, mix=0.18, lp_hz=2800.0, hp_hz=300.0, taps=3, tail_extra_s=0.12)
    voice = hall_reverb(voice, rt60=0.38, mix=0.16, predelay_ms=10.0, damp_hz=3800.0, hp_hz=200.0, seed=220)
    # Trim leading silence from TTS, then keep a short shouted tail.
    env = np.abs(voice)
    thresh = max(0.02, float(env.max()) * 0.04)
    start = int(np.argmax(env > thresh))
    start = max(0, start - int(SR * 0.012))
    voice = voice[start:]
    limit = int(SR * 1.15)
    if len(voice) > limit:
        voice = voice[:limit]
    peak = float(np.max(np.abs(voice))) or 1.0
    voice = np.tanh(voice / peak * 1.85) * 0.92
    return fade_edges(voice, attack_ms=3.0, release_ms=55.0)


def _sapi_speak(text: str, dest: Path) -> bool:
    dest.parent.mkdir(parents=True, exist_ok=True)
    script = (
        "Add-Type -AssemblyName System.Speech; "
        "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; "
        "$s.Rate = -1; $s.Volume = 100; "
        f"$s.SetOutputToWaveFile('{str(dest)}'); "
        f"$s.Speak('{text}'); "
        "$s.Dispose();"
    )
    try:
        subprocess.run(
            ["powershell", "-NoProfile", "-Command", script],
            check=True,
            capture_output=True,
            text=True,
        )
        return dest.exists() and dest.stat().st_size > 1000
    except (OSError, subprocess.CalledProcessError):
        return False


def render_vocals(folder: Path) -> None:
    phrases = {
        "vocal-riot.wav": ("RIOT!", 5.0),
        "vocal-nofuture.wav": ("NO FUTURE!", 6.0),
        "vocal-hey.wav": ("HEY! TERROR!", 4.5),
    }
    tmp = folder / "_tts"
    tmp.mkdir(parents=True, exist_ok=True)
    try:
        for name, (text, shift) in phrases.items():
            raw = tmp / name
            target = folder / name
            if _sapi_speak(text, raw):
                pcm, rate = _read_wav_mono(raw)
                write_wav(str(target), process_vocal(pcm, rate, shout=shift), target_peak=0.90)
            elif not target.exists():
                raise SystemExit(f"Need Windows SAPI or an existing {target} to build vocals")
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def lane(channel, steps, pitch=48, volume=100):
    return [hit(channel, step, pitch, volume) for step in steps]


def pitched(channel, notes):
    return [hit(channel, step, pitch, volume) for step, pitch, volume in notes]


def sample(index, name, filename, cutoff, root, level, decay=127):
    return {**slot(index, name, f"bundled:{filename}", cutoff, root, level), "decay": decay}


def drums(kick=True, snare=True, hats=True, crash_rows=()):
    hits = []
    if kick:
        hits += lane(0, (0, 4, 8, 12), volume=127)
    if hats:
        hits += [hit(2, row, 48, 0x5A if row % 2 == 0 else 0x2C) for row in range(16)]
    if snare:
        hits += lane(1, (4, 12), volume=118)
    if crash_rows:
        hits += lane(5, crash_rows, volume=92)
    return hits


def build_song():
    # Pattern 0 keeps channel 3 empty and rows 0/4 free of extra pads so the
    # workstation tests still see kick+hat, then kick+snare+hat.
    riot = pattern("RIOT", [
        *drums(crash_rows=()),
        *pitched(4, [(2, E4, 96), (6, B3, 88), (10, G4, 94), (14, E4, 90)]),
        hit(6, 8, 48, 108),
    ])
    # Force the opening kick to full volume; drums() already uses 127.
    riot["channels"][0]["cells"][0]["volume"] = 127

    build = pattern("BUILD", [
        *drums(crash_rows=(0,)),
        *pitched(3, [(1, E1, 100), (3, E1, 92), (5, G1, 96), (7, E1, 100),
                     (9, A1, 94), (11, E1, 100), (13, B1, 96), (15, E2, 104)]),
        *pitched(4, [(2, E4, 100), (6, G4, 96), (10, B3, 92), (14, E4, 108)]),
        hit(5, 14, 48, 110),
        hit(6, 0, 48, 100),
    ])

    drop = pattern("DROP", [
        *drums(crash_rows=(0,)),
        *pitched(3, [(1, E1, 112), (2, E1, 96), (3, G1, 104),
                     (5, E1, 112), (6, A1, 98), (7, E1, 108),
                     (9, E1, 112), (10, B1, 100), (11, G1, 104),
                     (13, E1, 114), (14, D2, 100), (15, E2, 110)]),
        *pitched(4, [(2, E4, 108), (6, G4, 100), (10, B3, 96), (14, E4, 112)]),
        hit(6, 8, 48, 114),
        hit(7, 0, 48, 100),
        hit(1, 7, 48, 72),
        hit(1, 15, 48, 80),
    ])

    brk = pattern("BREAK", [
        *[hit(2, row, 48, 0x40 if row % 2 else 0x28) for row in range(16)],
        *lane(1, (0, 3, 4, 6, 8, 10, 11, 12, 14), volume=96),
        hit(0, 0, 48, 90),
        hit(0, 10, 48, 78),
        hit(5, 0, 48, 108),
        hit(6, 0, 48, 118),
        hit(7, 8, 48, 112),
        *pitched(4, [(4, E4, 80), (12, B3, 76)]),
    ])

    drop2 = pattern("DROP2", [
        *drums(crash_rows=(0, 8)),
        *pitched(3, [(1, E1, 116), (2, G1, 100), (3, E1, 110),
                     (5, E1, 116), (6, A1, 102), (7, B1, 108),
                     (9, E1, 116), (10, D2, 104), (11, E1, 110),
                     (13, E1, 118), (14, G1, 104), (15, E2, 114)]),
        *pitched(4, [(2, G4, 110), (6, E4, 104), (9, B3, 98), (10, D4, 100), (14, E4, 116)]),
        hit(6, 4, 48, 108),
        hit(7, 12, 48, 114),
        hit(1, 7, 48, 76),
        hit(1, 11, 48, 70),
        hit(1, 15, 48, 86),
    ])

    fill = pattern("FILL", [
        *lane(0, (0, 4, 8), volume=120),
        *lane(1, (4, 10, 12, 13, 14, 15), volume=110),
        *[hit(2, row, 48, 0x50) for row in range(0, 16, 2)],
        hit(5, 0, 48, 100),
        hit(5, 12, 48, 118),
        *pitched(4, [(12, E4, 100), (13, G4, 104), (14, B3, 108), (15, E4, 120)]),
        hit(7, 8, 48, 100),
    ])

    vocal = pattern("VOCAL", [
        hit(0, 0, 48, 100),
        hit(0, 8, 48, 92),
        *lane(1, (4, 12), volume=100),
        *[hit(2, row, 48, 0x38) for row in range(0, 16, 2)],
        hit(6, 0, 48, 122),
        hit(7, 6, 48, 118),
        hit(5, 14, 48, 88),
        *pitched(4, [(2, E4, 72), (10, B3, 70)]),
    ])

    outro = pattern("OUTRO", [
        hit(0, 0, 48, 110),
        hit(0, 8, 48, 80),
        *[hit(2, row, 48, max(0x18, 0x4A - row * 3)) for row in range(0, 12, 2)],
        hit(1, 4, 48, 90),
        hit(5, 0, 48, 84),
        hit(6, 0, 48, 96),
        *pitched(4, [(2, E4, 70), (10, B3, 60)]),
    ])

    samples = [
        sample(0, "terror kick", "terror/kick.wav", 118, 48, 127, 48),
        sample(1, "punk snare", "terror/snare.wav", 122, 48, 112, 70),
        sample(2, "terror hat", "terror/hat.wav", 127, 48, 92, 28),
        sample(3, "reverse bass", "terror/bass.wav", 96, E1, 108, 64),
        sample(4, "metal stab", "terror/stab.wav", 110, E4, 100, 72),
        sample(5, "hey terror", "terror/vocal-hey.wav", 118, 48, 108, 110),
        sample(6, "riot shout", "terror/vocal-riot.wav", 120, 48, 118, 127),
        sample(7, "no future", "terror/vocal-nofuture.wav", 118, 48, 114, 127),
    ]
    bars = [0, 0, 1, 2, 2, 2, 5, 3, 6, 1, 4, 4, 4, 5, 2, 7]
    kit = ["KICK", "SNARE", "HAT", "CLAP", "TOM", "RIM", "COWBELL", "CYMBAL"]
    return project("Riot Faint", BPM, [riot, build, drop, brk, drop2, fill, vocal, outro], kit, samples, bars)


def main() -> None:
    RES.mkdir(parents=True, exist_ok=True)
    write_wav(str(RES / "kick.wav"), make_terror_kick(), target_peak=0.93)
    write_wav(str(RES / "snare.wav"), make_punk_snare(), target_peak=0.88)
    write_wav(str(RES / "hat.wav"), make_terror_hat(), target_peak=0.82)
    write_wav(str(RES / "bass.wav"), make_reverse_bass(), target_peak=0.90)
    write_wav(str(RES / "stab.wav"), make_metal_stab(), target_peak=0.86)
    render_vocals(RES)
    crash = RES / "crash.wav"
    if crash.exists():
        crash.unlink()

    text = json.dumps(build_song(), indent=2) + "\n"
    Path(TEST_RES).mkdir(parents=True, exist_ok=True)
    for folder in (ROOT / "examples", Path(TEST_RES)):
        (folder / "riot-faint.tsm").write_text(text, encoding="utf-8")
    print("Built Riot Faint (200 BPM dark punk hardcore terror)")


if __name__ == "__main__":
    sys.exit(main())
