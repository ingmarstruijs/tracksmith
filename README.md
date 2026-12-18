# TRACKSMITH

Native offline tracker for desktop and Android. Eight velocity pads, a FastTracker-style grid, a built-in 808, and MIDI learn. No account, no cloud, no browser.

The product rules live in [`MANIFESTO.md`](./MANIFESTO.md).

## Status

- Phase 1: workstation UI, tracker, and `.tsm` projects
- Phase 2: `.wav` loading, microphone sampling, and the miniaudio clock
- Phase 3: MIDI learn and the Akai MPK Mini driver
- Phase 4: on-device co-producer, not started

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

The Android native library builds with the app:

```powershell
.\gradlew.bat :androidApp:assembleDebug
```

## Using the app

PLAY starts the demo beat. Pads sound even when REC is off. With no sample loaded, the slot plays the built-in 808.

WAV loads a file into the channel under the cursor. In 16 LEVELS it loads the selected slot and the pads retune that sample from C-4. CUT− and CUT+ set the lowpass.

MIC SAMPLE records into a pad: tap once to start, tap the same pad again to keep it. Android asks for microphone permission.

A connected MPK Mini is preferred over any other MIDI input. On Windows the input and the output are separate ports that share a name; both are opened. Pads on channel 10 play the eight pads, on every pad bank. The keys write into the grid. Knob K1 is CC 70, the filter. Long-press or right-click a pad, or press LEARN, then touch a control to bind it. The profile is saved as `Tracksmith/midi-profile.json`. SYNC writes the learned pad notes back to an MPK Mini 3 RAM program, and only after that model has sent its current program. An MPK Mini 2 is not sent that query.

Keyboard editing on desktop: `ZSXDCVGBHNJM` and `Q2W3ER5T6Y7U` enter notes, Space toggles PLAY, and `[` `]` change octave.
