# TRACKSMITH

Native offline tracker for desktop and Android. Eight velocity pads, a FastTracker-style grid, a built-in 808, wav pads, microphone sampling, and MIDI learn. No account, no subscription, no cloud model, no browser.

![TRACKSMITH workstation with Block Step open](docs/workstation.png)

## Status

The workstation, the song file, samples, and hardware mapping are in the app. The co-producer writes cells, and it does that without a loaded model.

- **Workstation.** Transport, an 8-channel tracker (`NOTE | INST | VOL | FX`), lengths 16/32/64, and an arrangement of pattern bars on their own row. Each bar shows playback progress and can loop on its own. The row keeps the playing bar in view. Pads are `DRUM`, `16 LEVELS`, `PATTERN TRIG`, and `MIC`. Column headers stay put while the grid scrolls and hold that pad's cutoff, level, tune, decay, and mute. Tempo, swing, delay, and drive stay on the song strip. Master and a 16-band spectrum sit beside them. On an MPK Mini, K1–K4 still follow the column under the cursor.
- **Sound.** A built-in 808 plays when a pad has no wav. `.wav` files load onto a pad. The microphone records a take onto a pad. Cutoff is a lowpass on that pad. Songs save as `.tsm` on this machine.
- **Hardware.** MIDI learn binds pads and knobs. An Akai MPK Mini is preferred. On a Mini 3, SYNC writes pad notes, tempo, octave, and knob names into the RAM program.
- **Co-producer, drafts only.** `humanize`, `extend`, and `lyric` edit the grid. `vocal` reads a wav on a pad and writes a melody plus kit tones. The status line says the local model is not loaded. These drafts are not Gemma or Qwen yet.
- **Still open.** The effect column is stored and shown, and playback ignores it. The sample clock is a miniaudio callback on Windows (WASAPI) and Android (AAudio). The Linux desktop build falls back to the JVM mixer. The callback still calls into Kotlin.

The order after this is in [`ROADMAP.md`](./ROADMAP.md).

## Example songs

Open a `.tsm` from [`examples/`](./examples/) with **FILE → Open**. The wavs are already in the app. Sources are credited in [`examples/README.md`](./examples/README.md).

- `darkness-protocol.tsm` — raw and melodic techno, 140 BPM
- `night-floor.tsm` — deep house, 124 BPM
- `block-step.tsm` — boom-bap, 92 BPM
- `razor-break.tsm` — drum and bass, 174 BPM
- `one-drop.tsm` — dub, 72 BPM
- `redline-signal.tsm` — uptempo hardcore, 228 BPM
- `soundz-floor.tsm` — hardcore, 186 BPM
- `riot-faint.tsm` — dark punk hardcore terror, 200 BPM

The app boots into Riot Faint, dark punk hardcore terror at 200 BPM.

## Requirements

- JDK 17
- For Android: Android SDK, NDK, and CMake
- For the desktop miniaudio library on Windows: [Zig](https://ziglang.org/) unpacked so `tools/*/zig.exe` exists. Without it, desktop playback uses the system mixer instead.

## Run

From the repo root.

Desktop:

```bash
./gradlew :composeApp:run
```

Windows:

```powershell
.\gradlew.bat :composeApp:run
```

Tests, without opening a window or an audio device:

```powershell
.\gradlew.bat :composeApp:desktopTest
```

Android, with a device or emulator connected:

```powershell
.\gradlew.bat :androidApp:installDebug
```

## Using the app

PLAY starts the arrangement at bar 1. Pads sound even when REC is off. REC writes pad hits and keyboard notes into the grid. It does not open the microphone. ↻ on an arrangement bar repeats that bar. The line under each bar fills while it plays.

WAV loads a file into the pad under the cursor. In 16 LEVELS the pads retune that sample from C-4. Drop a wav onto a pad. MIC names the input and shows its level. Tap a pad to record, tap it again to keep the take.

FILE is New, Open, Save, and Save As (`Ctrl+N`, `Ctrl+O`, `Ctrl+S`, `Ctrl+Shift+S`). CARRY and CATCH move a `.tsm` between machines. The project stays on the device.

Keyboard editing on desktop: `ZSXDCVGBHNJM` and `Q2W3ER5T6Y7U` enter notes, Space toggles PLAY, and `[` `]` change octave. Notes land in the grid only while REC is on. `Ctrl+K` opens GO. Commands include `bpm 120`, `len 64`, `humanize`, `extend`, `lyric walk the line`, `vocal`, and `undo`.

A connected MPK Mini is preferred over any other MIDI input. Bank A plays the eight pads. Bank B jumps to slots 01–08. Knob K1 is CC 70, the filter. Right-click a pad, or press LEARN, then touch a control to bind it. The profile is saved as `Tracksmith/midi-profile.json`.
