# TRACKSMITH

> **No subscriptions. No cloud latency. No browser limitations.**  
> A native, ultra-fast hardware-tracker workstation where **MPC pads**, **FastTracker II precision**, **universal MIDI/SysEx hardware**, and **100% offline Micro-AI** fuse into one.

![Platform](https://shields.io)
![Kotlin](https://shields.io)
![UI](https://shields.io)
![Audio](https://shields.io)
![AI](https://shields.io)

---

## 🔥 Why TRACKSMITH?

Modern DAWs drown musicians in endless menus, subscriptions, and mouse clicks. Browser-based beatmakers suffer from sandbox limits and audio/MIDI restrictions. 

**TRACKSMITH** is built from the ground up as a native, zero-latency music forge for both **Desktop** and **Android tablets/phones**:
- **Tactile MPC Soul:** Velocity-sensitive drum pads with instant `.wav` loading, pitch-shifting, filtering, and live mic resampling.
- **FastTracker II Vertical Precision:** A razor-sharp vertical grid (`NOTE | INST | VOL | FX`) where everything you play on your pads or keys records straight into the matrix.
- **Universal Hardware Freedom:** Instant **MIDI Learn** for any controller (AKAI, Arturia, Novation, Roland, custom Arduino) plus modular **SysEx drivers** to program hardware memory and LEDs directly from the app.
- **100% Offline Embedded Micro-AI:** A local, on-device co-producer (`Gemma` / `Qwen` via `llama.cpp` & `MediaPipe`) that tightens timing, extends patterns, writes lyrics, and turns syllables into playable melodies—with zero internet required.

---

## ✨ Key Features

### 🥁 MPC Pad Bank & Live Sampling
- **8 Velocity-Sensitive Pads** (Touchscreen + Hardware MIDI).
- **Multiple Pad Modes:**
  - `DRUM KIT`: Trigger 8 independent sample channels.
  - `16 LEVELS`: Spread a single sample chromatically across pads.
  - `PATTERN TRIG`: Switch tracker patterns live during a jam.
  - `MIC SAMPLE`: Record straight from your device microphone onto any pad.
- **Zero-Config Fallback:** Built-in mathematical 808-style drum synthesis so you can make beats immediately without loading files.

### 🎹 FastTracker Vertical Sequencer
- **8 Channels × 16/32/64 Rows** with classic hex notation (`C-4 01 64 000`).
- **Live Step-Recording:** Arm `REC` and hit your physical pads or keys to write notes directly into the active row.
- **Sample-Accurate Clock:** Driven directly by the native C/JNI audio callback—zero UI-thread jitter.

### 🔌 Universal MIDI & Direct SysEx Programming
- **Instant MIDI Learn:** Right-click or long-press any pad/knob, touch your controller, and save custom JSON hardware profiles automatically.
- **Modular Hardware Drivers:** Native USB-MIDI access (`javax.sound.midi` on Desktop, `android.media.midi` on Android) with raw SysEx support—starting with full preset syncing for the **Akai MPK Mini**.

### 🧠 On-Device Micro-AI Co-Producer
- **Humanized Quantize:** Fixes sloppy live finger-drumming while preserving natural velocity and groove.
- **Pattern Extender (`16 → 64 steps`):** Autonomously generates fills, ghost notes, and variations from your initial loop.
- **Lyric-to-Melody Forge:** Generates lyrics, breaks down syllable stress, and writes matching MIDI melodies directly into your tracker grid.

---

## 🛠️ Tech Stack & Architecture

| Layer | Technology |
| :--- | :--- |
| **Core & UI** | Kotlin Multiplatform (KMP) + Compose Multiplatform (`commonMain`) |
| **Audio Engine** | `miniaudio` (C library via JNI / C-Interop) — 48kHz, 32-bit float, DSP filters |
| **MIDI & SysEx** | Desktop: `javax.sound.midi` • Android: `android.media.midi` |
| **Embedded AI** | Android: MediaPipe LLM Inference • Desktop: `llama.cpp` JNI (`Gemma 3` / `Qwen 2.5`) |
| **Storage & Files** | `kotlinx-serialization-json` (`.tsm` projects & profiles) + `FileKit` (`.wav` picker) |

---

## 🚀 Getting Started

### Prerequisites
- **JDK 21+**
- **Android Studio** (Ladybug or newer) or **IntelliJ IDEA**
- **Android NDK & CMake** (for compiling the `miniaudio` native C bridge)

### Build & Run

1. **Clone the repository:**
   ```bash
   git clone https://github.com
   cd tracksmith
   ```

2. **Run on Desktop (Windows / macOS / Linux):**
   ```bash
   ./gradlew :composeApp:run
   ```

3. **Run on Android (Device / Tablet / Emulator):**
   ```bash
   ./gradlew :androidApp:installDebug
   ```

---

## 🗺️ Roadmap

- [x] **Vision & Architecture (`MANIFESTO.md`)**
- [ ] **Phase 1:** Industrial Hardware Compose UI, Domain Models & Mock Sequencer
- [ ] **Phase 2:** `FileKit` `.wav` Loader & `miniaudio` Native C/JNI Audio Engine
- [ ] **Phase 3:** `UniversalMidiManager`, JSON `MIDI Learn` & `AkaiMpkMiniDriver` (SysEx)
- [ ] **Phase 4:** Embedded `LocalAiCoproducer` (Quantize, Extend & Lyric-to-Melody)

The proposal through 2030, including on-device sample recipes, is in [`ROADMAP.md`](./ROADMAP.md).

---

## 📜 Manifesto & AI-Assisted Development
This project is built following the principles in [`MANIFESTO.md`](./MANIFESTO.md). If you are contributing or extending TRACKSMITH using AI coding tools (Cursor, Claude Code, Windsurf), point your agent to `MANIFESTO.md` as the single source of truth for data models, threading rules, and UI design tokens.
