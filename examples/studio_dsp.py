#!/usr/bin/env python3
"""Studio DSP helpers for Tracksmith example kits (48 kHz mono float32 -> 16-bit PCM WAV).

Provides band-limited oscillators, time-varying resonant state-variable filters,
FFT convolution hall/warehouse reverb, filtered dub delay, analog saturation,
and layered synth/drum generators so example kits sound like produced records
rather than dry drum-machine blips.
"""

import math
import os
import wave
import numpy as np

SR = 48_000


def note_hz(midi: float) -> float:
    return 440.0 * (2.0 ** ((midi - 69.0) / 12.0))


def dc_block(x: np.ndarray, r: float = 0.996) -> np.ndarray:
    """Simple high-pass DC blocker via FFT (clean zero-phase below 18 Hz)."""
    n = len(x)
    if n < 8:
        return x
    spec = np.fft.rfft(x.astype(np.float64))
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    spec *= (freqs ** 2) / (freqs ** 2 + 18.0 ** 2)
    return np.fft.irfft(spec, n=n).astype(np.float64)


def fade_edges(x: np.ndarray, attack_ms: float = 1.5, release_ms: float = 15.0) -> np.ndarray:
    out = x.astype(np.float64).copy()
    n = len(out)
    a = min(n // 2, max(1, int(SR * attack_ms / 1000.0)))
    r = min(n // 2, max(1, int(SR * release_ms / 1000.0)))
    if a > 1:
        out[:a] *= np.linspace(0.0, 1.0, a)
    if r > 1:
        out[-r:] *= np.linspace(1.0, 0.0, r) ** 1.5
    return out


def write_wav(path: str, samples: np.ndarray, target_peak: float = 0.89) -> None:
    x = dc_block(np.asarray(samples, dtype=np.float64))
    peak = float(np.max(np.abs(x))) or 1.0
    scaled = np.clip(x * (target_peak / peak), -1.0, 1.0)
    pcm = np.round(scaled * 32767.0).astype("<i2")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with wave.open(path, "wb") as handle:
        handle.setnchannels(1)
        handle.setsampwidth(2)
        handle.setframerate(SR)
        handle.writeframes(pcm.tobytes())


def saturate(x: np.ndarray, drive: float = 1.8, asym: float = 0.08) -> np.ndarray:
    """Warm asymmetric analog saturation (even + odd harmonics)."""
    y = np.tanh(x * drive + asym) - math.tanh(asym)
    return y / (math.tanh(drive) + 1e-9)


def eq_fft(
    x: np.ndarray,
    hp_hz: float = 0.0,
    lp_hz: float = 0.0,
    shelf_hz: float = 0.0,
    shelf_db: float = 0.0,
    peak_hz: float = 0.0,
    peak_db: float = 0.0,
    peak_q: float = 1.2,
) -> np.ndarray:
    """Clean studio FFT EQ (zero-phase high-pass, low-pass, high-shelf, bell)."""
    n = len(x)
    nfft = 1 << (n - 1).bit_length()
    spec = np.fft.rfft(x.astype(np.float64), n=nfft)
    f = np.fft.rfftfreq(nfft, 1.0 / SR)
    gain = np.ones_like(f)
    if hp_hz > 0.0:
        gain *= (f ** 4) / (f ** 4 + hp_hz ** 4)
    if lp_hz > 0.0:
        gain *= (lp_hz ** 4) / (f ** 4 + lp_hz ** 4)
    if shelf_hz > 0.0 and shelf_db != 0.0:
        lin = 10.0 ** (shelf_db / 20.0)
        t = (f ** 2) / (f ** 2 + shelf_hz ** 2)
        gain *= 1.0 + (lin - 1.0) * t
    if peak_hz > 0.0 and peak_db != 0.0:
        lin = 10.0 ** (peak_db / 20.0)
        bw = peak_hz / max(0.2, peak_q)
        bell = np.exp(-0.5 * ((f - peak_hz) / bw) ** 2)
        gain *= 1.0 + (lin - 1.0) * bell
    return np.fft.irfft(spec * gain, n=nfft)[:n]


def svf_lowpass(x: np.ndarray, cutoff_hz: np.ndarray, resonance: float = 0.35) -> np.ndarray:
    """Sample-accurate time-varying 2-pole resonant state-variable lowpass filter.

    resonance in [0.0, 0.92]: higher = sharper acid/Moog peak.
    """
    n = len(x)
    fc = np.clip(np.broadcast_to(np.asarray(cutoff_hz, dtype=np.float64), (n,)), 28.0, 14500.0)
    f_arr = (2.0 * np.sin(np.pi * fc / SR)).tolist()
    xl = np.asarray(x, dtype=np.float64).tolist()
    q = max(0.08, 1.0 - resonance)
    lp = 0.0
    bp = 0.0
    out = [0.0] * n
    for i in range(n):
        fi = f_arr[i]
        # mild internal soft saturation inside the feedback path (analog ladder feel)
        hp = xl[i] - lp - q * bp
        bp += fi * hp
        if bp > 1.8:
            bp = 1.8 + math.tanh(bp - 1.8) * 0.4
        elif bp < -1.8:
            bp = -1.8 + math.tanh(bp + 1.8) * 0.4
        lp += fi * bp
        out[i] = lp
    return np.asarray(out, dtype=np.float64)


def svf_bandpass(x: np.ndarray, cutoff_hz: np.ndarray, resonance: float = 0.5) -> np.ndarray:
    n = len(x)
    fc = np.clip(np.broadcast_to(np.asarray(cutoff_hz, dtype=np.float64), (n,)), 40.0, 14500.0)
    f_arr = (2.0 * np.sin(np.pi * fc / SR)).tolist()
    xl = np.asarray(x, dtype=np.float64).tolist()
    q = max(0.10, 1.0 - resonance)
    lp = 0.0
    bp = 0.0
    out = [0.0] * n
    for i in range(n):
        fi = f_arr[i]
        hp = xl[i] - lp - q * bp
        bp += fi * hp
        lp += fi * bp
        out[i] = bp
    return np.asarray(out, dtype=np.float64)


def hall_reverb(
    x: np.ndarray,
    rt60: float = 1.4,
    mix: float = 0.35,
    predelay_ms: float = 20.0,
    damp_hz: float = 4200.0,
    hp_hz: float = 160.0,
    tail_extra_s: float = 0.0,
    seed: int = 101,
) -> np.ndarray:
    """Lush dark warehouse/hall convolution reverb via FFT."""
    rng = np.random.default_rng(seed)
    ir_len = int(SR * min(3.2, rt60 * 1.15))
    t = np.arange(ir_len, dtype=np.float64) / SR
    # Smooth diffuse noise tail with natural frequency-dependent decay
    # High band decays faster than mid/low band (realistic air absorption)
    decay_low = np.exp(-6.908 * t / max(0.12, rt60))
    decay_hi = np.exp(-6.908 * t / max(0.08, rt60 * 0.42))
    n_lo = rng.standard_normal(ir_len)
    n_hi = rng.standard_normal(ir_len)
    ir = eq_fft(n_lo, hp_hz=hp_hz, lp_hz=damp_hz * 0.55) * decay_low
    ir += eq_fft(n_hi, hp_hz=damp_hz * 0.45, lp_hz=damp_hz * 1.8) * decay_hi * 0.55
    # Add realistic warehouse early reflections
    for delay_ms, amp in ((7.3, 0.45), (13.1, -0.38), (19.7, 0.33), (29.4, -0.27), (41.2, 0.22)):
        idx = int(SR * delay_ms / 1000.0)
        if idx < ir_len:
            ir[idx] += amp
    # Smooth attack of diffuse tail after pre-delay
    pre = int(SR * predelay_ms / 1000.0)
    ramp = int(SR * 0.018)
    env = np.ones(ir_len, dtype=np.float64)
    if pre > 0 and pre < ir_len:
        env[:pre] = 0.0
    if pre + ramp < ir_len:
        env[pre:pre + ramp] = np.linspace(0.0, 1.0, ramp)
    ir *= env
    ir /= np.sqrt(np.sum(ir ** 2)) + 1e-9

    out_len = len(x) + int(SR * tail_extra_s)
    padded = np.zeros(out_len, dtype=np.float64)
    padded[:len(x)] = x
    nfft = 1 << (out_len + ir_len - 1).bit_length()
    wet = np.fft.irfft(np.fft.rfft(padded, n=nfft) * np.fft.rfft(ir, n=nfft), n=nfft)[:out_len]
    wet = eq_fft(wet, hp_hz=hp_hz, lp_hz=damp_hz * 1.6)
    return padded * (1.0 - mix * 0.45) + wet * mix


def dub_delay(
    x: np.ndarray,
    delay_s: float,
    feedback: float = 0.42,
    mix: float = 0.32,
    lp_hz: float = 3200.0,
    hp_hz: float = 240.0,
    taps: int = 5,
    tail_extra_s: float = 0.0,
) -> np.ndarray:
    """Tempo-synced tape/dub delay with progressive dark analog filtering on each repeat."""
    out_len = len(x) + int(SR * tail_extra_s)
    out = np.zeros(out_len, dtype=np.float64)
    out[:len(x)] = x
    step = int(round(SR * delay_s))
    echo = x.astype(np.float64).copy()
    gain = mix
    for k in range(1, taps + 1):
        echo = eq_fft(echo, hp_hz=hp_hz, lp_hz=max(900.0, lp_hz * (0.78 ** (k - 1))))
        echo = saturate(echo, drive=1.15, asym=0.04)
        start = k * step
        if start >= out_len:
            break
        end = min(out_len, start + len(echo))
        out[start:end] += echo[:end - start] * gain
        gain *= feedback
    return out


def bandlimited_saw(hz: float, n: int, phase0: float = 0.0, max_harm: int = 42) -> np.ndarray:
    """Clean band-limited additive sawtooth oscillator (zero aliasing)."""
    t = np.arange(n, dtype=np.float64) / SR
    nyq = SR * 0.44
    limit = min(max_harm, int(nyq / max(20.0, hz)))
    out = np.zeros(n, dtype=np.float64)
    base = 2.0 * np.pi * hz * t + phase0
    for k in range(1, limit + 1):
        out += ((-1.0) ** (k + 1)) * np.sin(base * k) / k
    return out * (2.0 / np.pi)


def bandlimited_square(hz: float, n: int, phase0: float = 0.0, max_harm: int = 35) -> np.ndarray:
    t = np.arange(n, dtype=np.float64) / SR
    nyq = SR * 0.44
    limit = min(max_harm, int(nyq / max(20.0, hz)))
    out = np.zeros(n, dtype=np.float64)
    base = 2.0 * np.pi * hz * t + phase0
    for k in range(1, limit + 1, 2):
        out += np.sin(base * k) / k
    return out * (4.0 / np.pi)


def supersaw(
    hz: float,
    seconds: float,
    detune_cents=(0.0, -18.0, 18.0, -9.5, 9.5, -28.0, 28.0),
    sub_mix: float = 0.25,
    octave_mix: float = 0.18,
    seed: int = 7,
) -> np.ndarray:
    """Lush 7-voice detuned trance/techno supersaw with sub and octave shimmer."""
    rng = np.random.default_rng(seed)
    n = int(SR * seconds)
    out = np.zeros(n, dtype=np.float64)
    for idx, cents in enumerate(detune_cents):
        f = hz * (2.0 ** (cents / 1200.0))
        weight = 1.0 if idx == 0 else 0.72
        out += bandlimited_saw(f, n, phase0=float(rng.uniform(0, 2 * np.pi)), max_harm=36) * weight
    out /= len(detune_cents) * 0.65
    if sub_mix > 0.0:
        t = np.arange(n, dtype=np.float64) / SR
        out += np.sin(2.0 * np.pi * (hz * 0.5) * t) * sub_mix
    if octave_mix > 0.0:
        out += bandlimited_saw(hz * 2.0 * (2.0 ** (5.0 / 1200.0)), n, phase0=0.7, max_harm=22) * octave_mix
    return out


def pad_chord(
    midis,
    seconds: float,
    attack_s: float = 0.18,
    release_s: float = 0.65,
    cutoff_start: float = 650.0,
    cutoff_peak: float = 2400.0,
    cutoff_end: float = 900.0,
    detune_cents=(-12.0, 0.0, 12.0),
    reverb_rt60: float = 1.9,
    reverb_mix: float = 0.45,
    seed: int = 33,
) -> np.ndarray:
    """Lush evolving atmospheric pad chord with slow filter movement and hall reverb."""
    rng = np.random.default_rng(seed)
    n = int(SR * seconds)
    t = np.arange(n, dtype=np.float64) / SR
    raw = np.zeros(n, dtype=np.float64)
    for m in midis:
        hz = note_hz(m)
        for c in detune_cents:
            f = hz * (2.0 ** (c / 1200.0))
            raw += bandlimited_saw(f, n, phase0=float(rng.uniform(0, 2 * np.pi)), max_harm=22)
    raw /= max(1, len(midis) * len(detune_cents)) * 0.55

    # Slow breathing filter envelope + subtle LFO motion
    rise = np.clip(t / max(0.05, seconds * 0.45), 0.0, 1.0)
    fall = np.clip((t - seconds * 0.45) / max(0.05, seconds * 0.55), 0.0, 1.0)
    fc = cutoff_start + (cutoff_peak - cutoff_start) * np.sin(rise * np.pi * 0.5)
    fc = np.where(t > seconds * 0.45, cutoff_peak + (cutoff_end - cutoff_peak) * fall, fc)
    fc *= 1.0 + 0.08 * np.sin(2.0 * np.pi * 0.75 * t)
    filtered = svf_lowpass(raw, fc, resonance=0.28)

    # Smooth pad amplitude envelope
    a = int(SR * attack_s)
    r = int(SR * release_s)
    env = np.ones(n, dtype=np.float64)
    if a > 1:
        env[:min(a, n)] = np.sin(np.linspace(0.0, np.pi * 0.5, min(a, n))) ** 1.4
    if r > 1:
        env[-min(r, n):] *= np.cos(np.linspace(0.0, np.pi * 0.5, min(r, n))) ** 1.6
    shaped = saturate(filtered * env, drive=1.25, asym=0.05)
    wet = hall_reverb(shaped, rt60=reverb_rt60, mix=reverb_mix, predelay_ms=26.0, damp_hz=4500.0, hp_hz=130.0, seed=seed + 11)
    return fade_edges(eq_fft(wet, hp_hz=110.0), attack_ms=8.0, release_ms=45.0)
