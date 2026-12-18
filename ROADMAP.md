# Tracksmith roadmap, through 2030

## Executive summary

Tracksmith is a native desktop and Android workstation: eight velocity pads, an eight-channel tracker, and a built-in 808, with no account, no subscription, and no cloud model. The manifesto still sets the build order. Version 0.1.0 already has the Compose workstation, the domain model, a demo pattern, `.tsm` projects, and a sample-counted 808 clock. That clock is not yet a miniaudio callback. Wav loading and the microphone are missing, the effect column is stored and silent, and MIDI and the co-producer are absent. This roadmap finishes those four phases in order, then puts a local model on the song, the cells, the performance, the drums, the voice, the mix, the controller, and the conversation. New drum sounds are recipes: decay, noise, and tune stay on the pad, an 808 or a local audio model renders the wav, and a named artist is refused. A finished sung record from a prompt stays a cloud trick. The score is what the player reads, previews, undoes, and performs with the network off.

---

## Where the repo actually is

Read against `MANIFESTO.md` and `composeApp/` at version 0.1.0 (December 2026). The manifesto’s own checklist still marks every build phase open. The code is further along than that checklist, and short of what the checklist’s later lines assume.

**Manifesto phase 1 is in the tree, and it is not closed.**

The common UI is a real workstation: transport, an eight-by-N tracker drawn as `NOTE INST VOL FX`, an eight-pad bank, and a layout that stacks on a narrow window. The domain matches the manifesto’s numbers: 8 channels, 8 pads, 8 patterns, lengths 16/32/64, tempo 40–300, cells of pitch, instrument, volume, and a 12-bit effect. Pad modes exist in the sequencer: drum kit, 16 levels, pattern trigger, and mic sample. Record writes notes onto the current row, or onto the playhead while the clock runs. Pattern changes during playback wait for the next row. Projects round-trip through kotlinx serialization as `.tsm`. Desktop opens a file chooser. Android reads and writes a single `project.tsm` in app storage. A demo pattern (kick, snare, hat) is what the app boots into. Computer keys play a tracker layout into the cell under the cursor.

Three holes keep phase 1 from being a finished instrument:

- The effect word is formatted, parsed, clamped, and preserved. Nothing in the synth reads it.
- There is no song. Eight patterns sit in the file, and only the active one plays. There is no chain, no section, no repeat count.
- The keyboard enters pitches. It does not edit the instrument, volume, or effect digits. Those columns are visible and mostly inert.

**Manifesto phase 2 has a preview, not the engine the manifesto names.**

`DrumSynth` is a genuine eight-voice 808: kick, snare, hat, clap, tom, rim, cowbell, cymbal, rendered at 48 kHz in 32-bit float, with pitch ratio for 16-levels. `AudioSequencerClock` counts samples per row (`48_000 × 60 / bpm / 4`, so 6,000 frames at 120 BPM) and renders 256-frame blocks. The app wires that clock, not `MockSequencerClock`. The mock clock remains the test double and the `Workstation` default.

The output path is not miniaudio, and it is not a native callback. Desktop writes 16-bit mono through `javax.sound.sampled`. Android writes 16-bit mono through `AudioTrack`. The render loop runs on a coroutine dispatcher. Each tick calls back into `Workstation`, which takes a mutex with `runBlocking`, and the synth takes the same kind of lock to render. That is a sample count, not a realtime audio thread. There is no C, JNI, or miniaudio anywhere in the tree. There is no FileKit dependency, no wav reader, and no sample voice. Mic sample lights a pad and sets a status line. It does not open an input. Playback ignores any instrument outside 1–8, so the grid cannot yet hold a part the 808 does not already know. The Gradle toolchain is JDK 17; the manifesto asks for 21.

**Manifesto phases 3 and 4 are absent.**

No MIDI manager, no learn profile, no SysEx, no Akai driver. No `LocalAiCoproducer`, no llama.cpp, no MediaPipe. The co-producer’s three jobs (humanize, extend a 16 into a 64, lyric-to-melody) have no types, no UI, and no tests.

The build order does not change because a preview clock exists. Phase 1 closes first. Phase 2 replaces the preview clock with the callback the manifesto describes. Phase 3 teaches hardware. Phase 4 is the first phase allowed to call a model.

## What the field is doing

The products below are the neighborhood as of late 2026. The notes are limited to what matters for an offline pad-and-tracker, and to the moves that would break Tracksmith if copied whole.

**Trackers and pad instruments, the actual peers.**

[Renoise 3.5](https://forum.renoise.com/t/renoise-3-5-and-redux-1-4-released/76590) (July 2025, with 3.5.5 in December 2026) stayed a buy-once tracker and added phrase scripting through [pattrns](https://www.renoise.com/), including Tidal-style mini-notation, plus a splitter effect and microtuning. The generative idea that fits Tracksmith is already here: a phrase is code or data that *emits cells*, and the pattern remains the score. Renoise did not become a prompt box.

[Akai MPC 3.11](https://www.akaipro.com/mpc3/) turns the pad workstation into a small studio: pitch-to-MIDI on a live input or on a sample, automatic kits from a loop, Euclidean patterns per pad, classic drum-machine oscillators, and event mute so a hit can be silenced without being deleted. [MPC Stems](https://www.akaipro.com/stems/) splits a sample into vocal, bass, drums, and other on the device (zplane Efficient on hardware, Pro on desktop) and keeps chop points across the layers. The lesson is the workflow, not the unlock fee: separate, slice onto pads, play. Tracksmith already has the pads and the 808 oscillators. It does not have the slice, the kit-from-a-loop, or the split.

[Ableton Move](https://www.ableton.com/en/release-notes/move-1/) grew from a clip groovebox into a small standalone DAW across 2026: audio tracks and time-stretch in 2.0 (May 2026), clip bounce onto a pad in 2.1 (August 2026), sampling, and USB MIDI to other gear. [Live 12](https://www.ableton.com/en/release-notes/live-12/) remains the desktop it syncs with. Move is the hardware argument for “the instrument is enough.” Tracksmith’s version of that argument is the phone or the laptop plus any controller the player already owns, not a second computer inside a new box.

**DAWs absorbing generation into the arrangement.**

[Live 12.3](https://www.ableton.com/en/blog/live-12-3-is-here/) (November 2025) ships stem separation inside Suite that [runs locally](https://www.ableton.com/en/release-notes/live-12/) on a clip or a browser sample, writing vocals, drums, bass, and other onto new tracks. The same release puts [Splice inside the browser](https://www.ableton.com/en/release-notes/live-12/): an account, a catalog, preview in time with the transport, and Search with Sound, which uploads the character of a selection to find loops. Live 12’s [MIDI tools](https://help.ableton.com/hc/en-us/articles/11535349458588-MIDI-Tools-and-Device-Updates-in-Live-12-FAQ) generate and transform notes in the clip, and those parameters can be MIDI-mapped. That split — local stem and local MIDI tools on one side, a logged-in sample mall on the other — is the choice Tracksmith has to keep making on purpose.

[Bitwig Studio 5.3](https://www.bitwig.com/stories/bitwig-studio-53-brings-you-nice-drums-343/) (February 2025) added 808-family and 909-family drum devices with enough tone controls to leave the preset, plus Stepwise, a per-lane step sequencer with its own rate, length, and accent. [Bitwig Studio 6](https://www.bitwig.com/stories/on-another-level-bitwig-studio-6-is-out-now-416/) (March 2026) treats automation as clips, adds aliases so one pattern edit updates every copy until you make one unique, and puts a key signature on the project. [6.1](https://www.bitwig.com/stories/bitwig-studio-61-is-out-now-458/) (August 2026) slices inside Sampler. Aliases are how a tracker should think about variations: one pattern, many calls, an explicit break when a fill must diverge.

[Logic Pro](https://support.apple.com/en-us/126835) put Session Players (drums, bass, keys that follow a chord track), Stem Splitter, and Flashback Capture on Apple silicon. By [Logic Pro 13](https://support.apple.com/en-us/109503) the assistant takes plain-language mix and edit commands, and Stem Splitter can pull individual kit pieces. The assistant is tied to an Apple Creator Studio subscription, an Apple Account, and a signed-in Mac. Writing Tools in the notepad call out to ChatGPT. The musical ideas (a player that follows *your* chords, a capture of the phrase you forgot to record, kit pieces as separate tracks) are worth stealing. The account and the remote chat are not.

[FL Studio 2026](https://www.theverge.com/tech/963052/fl-studio-2026-music-daw-ai-chatbot) turned [Gopher](https://www.image-line.com/fl-studio/release/2025) from a manual into a control surface: tempo, steps, mixer, plugin parameters, piano-roll scripts, with an approve step before it sees the project. Gopher is [an internal web page](https://www.image-line.com/fl-studio-learning/fl-studio-online-manual/html/gopher/gopher_control.htm). [FL Cloud](https://www.image-line.com/fl-cloud) is the subscription beside the buy-once app: a sample catalog, cloud project backup, and mastering. The useful pattern is a tool list with a confirm. The web view and the catalog are the parts that do not belong in Tracksmith.

**Assistants that rent a library or a voice.**

[Splice Create](https://splice.com/create) is a standalone studio with the Splice catalog inside it. Its [Assist](https://support.splice.com/en/articles/17787804-splice-create-faq) can group tracks, search human-made samples, write a MIDI pattern, or list variations, and one undo reverts the whole request. It does not generate a new recording. That undo rule is the right shape for a tracker. The catalog is the wrong dependency. (Nothing in this pass turned up a music workstation named Spline. The catalog assistant in market is Splice.)

[Output Co-Producer](https://support.output.com/en/articles/10628997-co-producer-user-guide) listens to four or eight bars, plus an optional prompt, and recommends loops from Output’s library. The audio is uploaded for analysis. Re-imagine (1.6, September 2026) will also vary audio you captured. The pitch — “AI finds, you decide” — matches the manifesto. The upload does not.

[BandLab SongStarter](https://www.bandlab.com/songstarter) rolls genre, vibe, and lyric prompts into royalty-free MIDI sketches that open in a browser studio. [AIVA](https://www.aiva.ai/plans) sells compositions whose copyright stays with AIVA on the free and Standard plans and transfers on Pro (€33/month). Its [license](https://www.aiva.ai/legal/1) also takes a training right on MIDI or audio you upload as an influence. A co-producer that claims the song, or that trains on the project, is the opposite of a `.tsm` the player owns.

**Cloud generators.**

[Suno Studio](https://suno.com/studio-welcome) is a browser DAW for Premier subscribers: multitrack editing, MIDI, stems, and plugins, wrapped around generation. Suno’s v6 models are the first it describes as built with industry partners; [v6.1](https://www.musicbusinessworldwide.com/suno-rolls-out-v6-1-ai-music-models-after-users-complain-of-muffled-audio/) (December 2026) is aimed at pronunciation, steady quality across a song, and less bleed between vocal and instrument stems. [Udio’s Warner deal](https://help.udio.com/en/articles/12874375-udio-warner-music-group-wmg-partnership) (November 2025) points the product at remixes and opted-in artist voices inside a walled garden. These systems are the quality bar for “type a sentence, receive a sung record.” They are also accounts, browsers, catalogs, and someone else’s training set.

[Stable Audio 2.5](https://stability.ai/news-updates/stability-ai-introduces-stable-audio-25-the-first-audio-model-built-for-enterprise-sound-production-at-scale) (September 2025) is an enterprise API: minutes of music, inpainting, licensed training data, on-prem only under a commercial license. The weights a person can actually run are the older [Stable Audio Open](https://huggingface.co/stabilityai/stable-audio-open-1.0) and the newer [Stable Audio 3](https://github.com/Stability-AI/stable-audio-3/) small and medium models. Small is described as music or effects, on the order of a few hundred million parameters, able to render a couple of minutes on CPU. That is the class of model Tracksmith may optionally call later, on the desktop, into a wav the pad already knows how to play. It is not a singing Suno, and Open 1.0’s own card says realistic vocals are out of scope.

**Stems, mix, and master.**

[Moises](https://moises.ai/blog/compare/moises-vs-lala/) separates many stem types in the cloud and adds chords, lyrics, and a practice player; its offline app does not export stems. [LALAL.AI](https://moises.ai/blog/compare/moises-vs-lala/) meters minutes and, on the Pro plan, can run a local separator. [iZotope Ozone 12](https://izotope.com/community/blog/ozone-12) (September 2025) analyzes inside the plugin: [Master Assistant](https://docs.izotope.com/ozone12/en/master-assistant.html) matches tonal balance, vocal balance, width, dynamics, and loudness to genre targets “derived from chart-topping hits,” or to a reference file on disk, then leaves an editable chain. Stem EQ EQs vocals, drums, bass, and the rest inside a stereo file. [LANDR](https://www.landr.com/online-audio-mastering) previews a master in the browser and charges about $10 to download one track, or folds mastering into a Studio subscription; the plugin variant can analyze locally, the service is the upload.

Ozone’s editable chain and a user-supplied reference are compatible with Tracksmith. A bundled target trained on the charts, and any master that requires an upload, are not.

**On-device models that already exist.**

Google’s [MediaPipe LLM Inference](https://developers.google.com/edge/mediapipe/solutions/genai/llm_inference) runs Gemma 3 1B fully on device, and the API is now in maintenance, with LiteRT-LM as the path forward. The manifesto’s Android runtime should follow that on-device successor. It should not grow a network fallback. Desktop stays llama.cpp and a GGUF the user places on disk. A small instruct model is enough to read and write hex cells. It is not enough to invent a commercial vocal.

Native audio inference is consolidating in projects such as [audio.cpp](https://github.com/0xShug0/audio.cpp): GGUF runtimes for stem models in the HTDemucs family, ACE-Step and YuE-class music models, and realtime-leaning music models in the Magenta RealTime line. [Basic Pitch](https://github.com/spotify/basic-pitch) remains the right *shape* for audio-to-MIDI: a small network, instrument-agnostic, best on one source at a time, with TFLite and ONNX builds. Tracksmith should absorb that capability as a platform model behind the existing mic and sample slots, not as a Python sidecar.

[Learning Synths](https://learningsynths.ableton.com/) still teaches synthesis in the browser. Tracksmith teaches the same ideas by letting the player turn the 808’s decay, click, and tune and hear the callback change. No web view.

[Maschine+ OS 2.4](https://www.musicradar.com/music-tech/native-instruments-opens-up-maschine-to-custom-firmware-third-party-plugins-and-ai-control) (December 2026) exposes an MCP server so a cloud agent can build clips over Wi-Fi, and it keeps the resulting project on the hardware after the laptop leaves. [Komplete 26](https://www.native-instruments.com/blogs/blog/komplete-26) bundles Kontakt’s phrase tools and Ozone Elements. The part worth copying is “the project remains on the instrument.” The part to refuse is a remote agent as the way you talk to your drums.

## Where a local model cannot catch a cloud generator

These gaps are product facts, not temporary bugs. The roadmap does not schedule a phase that pretends they close.

**A finished sung record from a sentence.** Suno v6 and Stable Audio 2.5 produce minutes of arranged, mixed audio, including intelligible singing, because they are huge models behind a service, trained under licenses Tracksmith does not have and should not need. A phone running Gemma or a desktop running a small GGUF will not match that, in 2027 or in 2030. The local alternative is the score, plus short sounds that fit the kit. The co-producer writes patterns, a chain, lyrics, and a melody in cells. For a new pad it writes a recipe, and the 808 or a local audio model renders one shot or one bar. The grid stays the source of truth. Export is a bounce of that score.

**A licensed voice or “make it like this artist.”** Udio’s 2026 direction is opted-in voices inside a label’s garden. AIVA’s copyright follows the plan you pay for. Tracksmith does not ship a voice that belongs to someone else, and it does not take a training right on the project. The local alternative is a persona file: scale, swing, density, velocity, favored pads, and the edits the player has refused. It describes *this* project. It does not name a discography.

**Chart-grade separation and mastering on a mid-range phone, in one tap.** Moises-class many-stem separation and LANDR-class mastering are services fed by large models and large catalogs. A local four-stem split of a loop is plausible (Ableton, Logic, and the MPC already do versions of this on device). Twenty-seven stems, lead-versus-backing vocals, and a master that has memorized the charts are not the phone feature. The local alternative is a four-stem split of audio the player already recorded or imported, a drum stem sliced onto the eight pads, and a master that is a documented chain measured against LUFS, true peak, and a reference wav on disk.

**A conversation that has seen every song on the internet.** Cloud chats feel knowledgeable because they are large and online. Tracksmith’s chat knows the open project, the persona, the hardware profile, and a short manual baked into the app. When it does not know, it says so and points at the control. That is a worse encyclopedia and a better co-producer.

## Standing rules

These apply to every phase.

1. **The callback only renders.** The native audio thread reads a lock-free queue of note-ons and a published pattern snapshot. It never runs a model, never takes the UI mutex, never waits on disk, and never calls Kotlin code that can block. The current `runBlocking` path is a phase 2 defect to remove, not a pattern to extend.
2. **An AI edit is a tracker operation.** It has a name, a before, an after, a preview, and one undo that restores the whole request. A cell edit shows the hex it is about to write. A sample recipe shows decay, noise, and tune on the pad. Empty output, a scale break, or a write into a channel or pad the player pinned does not land. A named artist is rewritten into timbre, or refused.
3. **Inference stays on the machine.** The player may copy a model file onto the device once. No musical action opens a socket. There is no account, no trial that phones home, and no quiet fallback to a hosted model when the local one is slow. If the model is missing or late, the written pattern plays.
4. **The project is the memory.** Song history, persona, lyrics, and rejected edits live in the `.tsm` or beside it as files the player can copy. They are not training data for a shared model.
5. **Do not start the next manifesto phase until the current one meets the acceptance lines below.**

## How a pad gets a new sound

Locked with the player on 18 December 2026. The language model never emits the wav. It writes a recipe. A renderer on the device makes the sound, and the pad shows the numbers.

Hold a pad and say what should change: "softer, almost a shaker, a bit longer." The request already carries that pad's role, the other pads, the tempo, and the persona. The model answers with a recipe the checker can read:

```text
pad: 3
engine: synth
decay: 0.18s
noise: 0.9
tone: 0.2
tune: +3
```

`synth` renders through the 808, offline, to a short 48 kHz wav. `sample` is for a sound the 808 cannot be: a one-shot or a whole number of bars, a timbre description, and an optional bounce of the current pattern as conditioning. A local audio model renders that wav. Both engines ship in the same version, including **Make me a kit**, which fills empty pads in role order and writes each new recipe only after the previous pad is kept. Locked pads are skipped. The whole kit request is one undo.

The pad shows decay, noise, and tune while the sound previews. "More body" edits those numbers and renders again. Keep writes the wav into the project. One undo restores the previous pad source. Notes in the grid stay put unless the player also asks for notes.

The heavier model runs only while the transport is stopped, one pad at a time, off the audio callback. If its weight file is not on the machine, `synth` still runs, and the status line names the missing file. Nothing about this opens a socket.

Named artists, records, and "in the style of" a person are not prompts. The checker rewrites them into timbre and role, or it refuses. Either way the status line says what it did, and a refused recipe writes nothing.

## Phases

Horizons are product order, not a staffing plan. Each phase ships on desktop and Android, or it names the one platform that waits and what the other platform does instead.

### Phase 1 — Close the grid

**Outcome.** What the grid shows is what the 808 plays, including the effect column, and eight patterns can form a song.

**Ship when.** A player can type or pad-record a cell, hear volume and effect, chain patterns, save a `.tsm`, reopen it, and pass the existing sequencer tests plus new ones for effects and the chain.

This phase does not add a model. It gives later models a score worth writing.

**User-facing**

- A small effect vocabulary in the three hex digits the cell already stores. `000` is empty. `0xy` arpeggiates the sounding pitch. `1xx` and `2xx` slide pitch up and down inside the row. `Axy` slides volume. `Cxx` sets volume. `Dxx` delays the hit by a fraction of the row. `Rxy` retriggers. `Txx` sets tempo within 40–300. Unknown codes are kept and shown, and they do not crash playback. The status line names the effect under the cursor (“delay 18”, “slide up”).
- Digit editing. The cursor has a column inside the cell: note, instrument, volume, effect. Keys change the field in front of them. Delete still clears the whole cell.
- A pattern chain in the project: an ordered list of pattern index and repeat count. Default for old files is “loop the active pattern,” so every existing `.tsm` opens. Transport shows the chain position. Pattern-trig still queues a pattern on the next row; in chain play it can punch a different slot for one pass and then return.
- The 808’s per-pad decay, tune, and click become kit fields in the `.tsm`, with the current sound as the default. The player edits them from the pad bank. This is the instrument Learning Synths points at, without a browser.

**Depends on.** The current domain, `DrumSynth`, and `ProjectCodec`. New fields need defaults so `ignoreUnknownKeys` and missing fields both load.

**Stops here.** No wav, no miniaudio rewrite, no MIDI, no model. Mic sample may keep its armed status; it does not pretend to record.

### Phase 2 — Hear the samples

**Outcome.** The clock is the miniaudio callback at 48 kHz, 32-bit float, and a pad can be an 808 voice, a wav, or a new recording.

**Ship when.** A loaded wav triggers with the same timing as the 808, a mic take lands on the armed pad and survives in the project, and a stress test keeps the callback free of locks while the UI scrubs the grid.

**User-facing**

- File pick for `.wav` onto the pad under the cursor (FileKit, as the manifesto specifies). The sample is stored with the project or referenced by a relative path the player can see. Mono or stereo in, summed or kept as stereo in the voice, always played from the float callback.
- Per-pad source: synth or sample. 16-levels repitches the sample from the pad index the way it already repitches the 808. A one-pole filter and a pitch offset sit on the pad, written into the kit, heard on the next note.
- Mic sample records from the device input into the armed pad, trims silence, and normalizes. The take is a wav in the project, not a status string.
- Pattern length, tempo, and effects from phase 1 apply to samples. `Dxx` delays a sample the same way it delays a kick.

**Engine**

- miniaudio via JNI on both platforms, callback-driven. The coroutine clock and the 16-bit `SourceDataLine` / `AudioTrack` write path retire.
- UI, disk, and (later) the model talk to the callback through a single-producer queue and an atomic snapshot swap at a row boundary. `Workstation.onClockTick` stops taking a mutex on the audio thread. It publishes the row index for the UI and enqueues the notes for that row before the row is due.

**Depends on.** Phase 1’s effect interpreter and kit fields, because samples must honor the same cell. JDK 21, matching the manifesto, so the native toolchain has one baseline.

**Stops here.** No MIDI learn, no stem split, no sample recipes yet. A pad has to be able to play a wav before phase 7 renders one. Resampling quality should be plain and predictable (linear or a short windowed sinc). A neural resampler is a later option, not this phase.

### Phase 3 — Learn the hardware

**Outcome.** Any controller can be mapped by touching it, and the Akai MPK Mini is the first driver that also speaks SysEx.

**Ship when.** A pad, a kit knob, and transport can be learned without editing JSON by hand; the profile reloads with the project; the MPK Mini’s pads play the bank; a SysEx dump the driver sends is byte-for-byte what a test fixture expects.

**User-facing**

- Long-press or right-click a pad, a knob, or a transport key, then move one control. The app binds the MIDI message it hears and writes a hardware profile next to the `.tsm`.
- Profiles are JSON, human-readable, and interchangeable between desktop and Android. Desktop uses `javax.sound.midi`. Android uses `android.media.midi`. Raw SysEx stays in the platform driver, as the manifesto says.
- `AkaiMpkMiniDriver` maps the mini’s pads, knobs, and transport, and can push a pad-light state that matches `litPads`. Other controllers work through learn alone. Arturia, Novation, Roland, and a homemade controller are profiles, not new engines.
- MIDI notes record the same way pad hits already record. CC from a learned knob, while recording, prints the matching effect (`1xx`, `2xx`, filter, volume) into the cell so the performance remains in the grid after the controller is unplugged.
- Flashback, in the modest tracker sense: the callback keeps a few bars of notes that were *played* and not written. The player can commit them into the pattern. Logic’s Flashback Capture is the idea; the implementation is a ring buffer already required for the clock, not a cloud take locker.

**Depends on.** Phase 2’s lock-free queue, so MIDI arrives on the audio side without crossing the UI mutex. Phase 1’s effect vocabulary, so a knob has something legal to write.

**Stops here.** No model naming controls, no network MIDI, no controller account.

### Phase 4 — The co-producer on the grid

**Outcome.** Humanize, extend, and lyric-to-melody run on device and land as undoable edits to cells.

**Ship when.** With the network disabled, each of the three commands changes a pattern, plays the change, and returns to the exact previous cells on undo. A command that would write an empty pattern or break a pinned channel reports why and writes nothing.

This is the manifesto’s phase 4, and the first phase allowed to load a model.

**User-facing**

- **Humanize.** Live recording is already quantized to rows. Humanize does not “fix” that by flattening feel. It writes `Dxx` delays and velocity inside a range the player sets, and it leaves the pitches and instruments alone. A second tap, “tighten,” pulls delays toward zero without deleting ghost notes. Both are one edit.
- **Extend.** From 16 rows toward 32 or 64. The command copies the source pattern into an empty pattern slot and writes fills, ghost notes, and a variation only in the new rows. The original pattern is untouched. If no slot is free, the command stops and says so.
- **Lyric-to-melody.** A lyric field on the project. The player types or pastes. The co-producer splits syllables with local rules, assigns stress, and writes pitches, lengths (by occupying rows and using `Dxx`), and a matching lyric under those rows on one channel. The player picks the scale and the channel first. Playback is still the 808 or a sample, not a singer. Singing waits for phase 7, and only with the player’s own voice or a plain synthesizer.

**How the model is used**

- Desktop: llama.cpp via JNI, a GGUF the player installs (a small Gemma or Qwen instruct model, whichever fits the machine). Android: MediaPipe LLM Inference while it still runs Gemma 3 1B, then LiteRT-LM as the on-device replacement. Same prompt contract on both.
- The prompt is the persona stub (scale, bars, density), the current pattern as the hex the grid already displays, and the command. The model answers with hex and nothing else. A deterministic checker parses every line with `CellFormat`, checks range, scale, and pin, and either commits one `GridEdit` or rejects the answer. The model never writes the project itself.
- The checker is the product. A prettier sentence that fails the checker is a failed take.

**Depends on.** Phases 1–3, because humanize writes effects, extend uses pattern slots, and a MIDI performance has to be in the grid before it can be humanized. The model runs on a worker thread. It never shares a stack with the callback.

**Stops here.** No full-song arrangement, no audio generation, no stem split, no mix assistant. Conversation is three commands plus a repair retry, not an open chatbot.

### Phase 5 — Arrangement, personas, and song memory

**Outcome.** The co-producer arranges the patterns the player already has, and the song remembers what was kept and refused, on device.

**Ship when.** A player can ask for an arrangement, hear the chain, undo it back to the previous chain, reopen the `.tsm` tomorrow, and find the same persona and the same rejected takes.

**User-facing**

- Sections on the chain: Intro, Groove, Fill, Break, Drop, or a name the player types. The co-producer proposes a chain from existing slots. When it needs a new part, it calls the phase 4 extend/variation tool into an empty slot. It does not emit audio.
- A persona stored in the project: root, scale, swing template (a `Dxx` pattern), velocity range, notes per 16 rows, pads that are allowed to be busy, channels that are pinned, and a short description in the player’s words (“dry 808, hats sparse, no cowbell”). The player can edit every field. Generation from phase 4 onward reads it.
- Song memory. Each committed or rejected `GridEdit` appends a one-line reason the player can edit (“too busy”, “keep the fill”). When the hex of the whole song no longer fits the model’s context, older patterns are replaced in the *prompt* by a summary the model drafts and the player confirms. The full patterns stay in the file. The summary is a view, not a lossy save.
- Aliases, in the Bitwig sense, as a tracker feature: a chain entry can point at a pattern or at a variation that still inherits until “make unique.” One edit updates every alias. Undo updates them back.

**Depends on.** Phase 4’s edit type and checker. Phase 1’s chain. The context limit of the installed model, which the app measures at load and shows as “this model can see N patterns at once.”

**Stops here.** No realtime generation during playback. Arrangement is an offline edit the player starts.

### Phase 6 — Play together

**Outcome.** The co-producer can answer inside the next bar, and a gesture becomes the same kind of learned control as a MIDI knob.

**Ship when.** With a pattern playing, a proposal for the next bar is either ready before the bar line or it is skipped cleanly. The callback’s deadline still holds. A tilt or a pad pressure can be learned, recorded into effects, and undone.

**User-facing**

- **Co-performance.** An armed channel accepts a proposal. A worker fills the next 4 or 16 rows from the persona, the last bar, and what the player just played. At the bar line the player commits with a pad or lets the bar pass. Commit is a `GridEdit`. Late proposals are dropped. The player hears the written pattern, never a half-computed one.
- **Embodied control.** MIDI CC and aftertouch from phase 3, plus on-device pad pressure and (on a phone or tablet) tilt, exposed as local control-change sources. Learn binds them like a knob. Record prints them into `1xx`, `2xx`, volume, or a filter effect. The feel survives in the `.tsm` without the hand that played it.
- **Assisted learn.** After the player wiggles a control, the co-producer suggests a name and a curve (“this knob wants filter cutoff”). The profile is not written until the player confirms. The suggestion is a local model reading one MIDI mapping, not a cloud preset lookup.
- Capture, extended: the ring buffer from phase 3 can be committed as the “answer” the co-producer should continue, so a hummed or tapped bar becomes the seed for the next proposal.

**Depends on.** Phase 2’s deadline discipline, phase 3’s learn profiles, phase 4’s checker, phase 5’s persona. The proposal buffer is sized so a missed deadline is a no-op.

**Stops here.** The model does not render audio in the callback. New pad wavs are phase 7, and only while the transport is stopped. Magenta-Realtime-class models stay a desktop experiment behind that rule, not the phone’s metronome.

### Phase 7 — Smart samples, voice, and lyrics

**Outcome.** The player makes pad sounds by recipe, on both engines, and can fill a kit in one request. A voice or a line can still become cells, and lyrics stay tied to the melody.

**Ship when.** With the network off, "softer hat, more noise" changes one pad, shows decay, noise, and tune, previews a wav, and one undo restores the previous source. "Make me a kit" fills the empty pads in order. A one-bar texture renders through the local audio model while the transport is stopped. A request that names an artist or a record is rewritten into timbre words or refused, and a refusal writes nothing. A mic take becomes notes, and lyrics from phase 4 still line up after those notes move.

**User-facing**

- The contract in "How a pad gets a new sound" is this phase. `synth` and `sample` ship together, on desktop and Android. The audio-model weights are a file the player installs once. Until that file is present, synth recipes still run and the status line names the missing file.
- Hand edits of decay, tune, and click from phase 1 remain. A recipe that only retunes the 808 can write those kit fields instead of baking a wav, when the player has not asked for a new recording. A pinned pad is left alone.
- **Voice-to-tracker.** After a mic take or on an imported wav, "to notes" runs a small on-device transcriber in the Basic Pitch family and writes a monophonic line into the chosen channel, with pitch bend approximated by `1xx` / `2xx` where the line slides. Polyphonic material asks which line to keep. A local speech model can draft lyrics from the same take; the player edits the text before it is allowed to drive melody.
- **Syllables stay attached.** Moving a note moves its syllable. Extending a pattern does not orphan the lyric. The lyric is project data, not a caption burned into audio.

**Depends on.** Phase 2, so a rendered wav has a pad to live on. Phase 4's checker and undo. Phase 5's persona, so the recipe fits this kit. The sample-model file and the speech model are on disk. Rendering stays off the callback.

**Stops here.** No generation while the transport is running. No catalog, no named-artist prompt, no cloned singer. The sung result, when the player wants one, is their own voice recorded onto a pad, chopped, and triggered by the melody channel.

### Phase 8 — Stems, mix, and master

**Outcome.** A loop the player already owns can become pads and channels, and the mix and master are project state with numbers the player can read.

**Ship when.** A four-stem split of a user wav completes on desktop without a network, the drum stem can become a kit plus a pattern, one undo restores the pre-split project, and a master reports LUFS and true peak with a bypass.

**User-facing**

- **Stem split.** Four stems: vocal, drums, bass, other. Desktop runs the higher-quality local model. Android runs a smaller one and shows progress. The stems are wavs in the project. “Drums to kit” places transients on the eight pads, writes a pattern that triggers them, and keeps the original drum wav on undo. This is the MPC Stems workflow without a store unlock.
- **Stem-aware edits.** “Fewer hats” means: find the hat pad or the hat channel and thin those cells, or filter that sample. It does not mean regenerating the master from a prompt. If the app cannot see a hat, it says so.
- **Mix.** Per-channel level, pan, and one filter, stored in the project and heard in the callback. “Kick forward, hat back, bass narrow” proposes those values. Preview and undo use the same `GridEdit` family, extended to mix state.
- **Master.** A bounce through a chain the app can name: gain, a gentle EQ, compression, a limiter. Targets are numbers (integrated loudness, true peak) and, if the player supplies one, the tilt of a reference wav on disk. Bypass is instant. Presets are files the player saves from their own masters. The app does not ship a “hit song” target trained on a catalog.

**Depends on.** Phase 2’s wav and callback. Phase 7’s pad loading, including wavs that a recipe just rendered. Phase 4’s undo. A stem model that runs off the audio thread and can be omitted: without it, mix and master still ship, and split stays hidden.

**Stops here.** No online master, no minute-metered separator, no Stem EQ that requires a cloud account. Quality will trail the best hosted splitters. The trade is that the stems are files in the project.

### Phase 9 — The instrument in 2030

**Outcome.** The workstation listens, remembers, and still refuses to do anything the player cannot undo.

**Ship when.** A hummed or tapped bar can seed the next bar’s proposal, the memory of that choice is in the reopened project, and every AI tool in the app goes through the checker. A machine with no model installed remains the phase 2 instrument: pads, samples, MIDI, 808.

**User-facing**

- **The room is an input.** The mic path from phase 2 feeds a worker with pitch, onset, and loudness. Co-performance from phase 6 may answer a hum or a table tap on the next bar. The callback is unchanged.
- **Long memory.** Persona, summaries, kept edits, and refused edits travel with the `.tsm`. Opening the file opens the same co-producer context. Nothing is fetched to reconstruct it.
- **Evaluation as a first-class operation.** Scale, density, pins, empty output, timing collapse (humanize must not zero every `Dxx` unless the command was “tighten”), sample rate, and “did this touch only the armed channel” run on every AI tool. Failures print a reason. Successes preview. One key undoes the whole request, the way Splice Assist’s single undo does, without Splice.
- **The conversation.** By this phase the chat can call the tools from phases 4 through 8 and only those tools. It can explain a control by highlighting it. It cannot browse a store, download a loop, or send the project out. A pad request that names an artist is rewritten into timbre or refused. A sung record in the style of a famous artist points back at lyric-to-melody, the persona, and the mic.

**Depends on.** Every previous phase. The sample model from phase 7 stays part of the instrument on both platforms. A machine with neither the language model nor the sample-model file remains the phase 2 instrument: pads, samples, MIDI, and the 808, with kit numbers the player can still edit by hand.

## Dependencies, in one place

```
Phase 1  grid, effects, chain, kit fields
   └─ Phase 2  miniaudio callback, wav, mic
         └─ Phase 3  MIDI learn, MPK Mini, record CC into effects
               └─ Phase 4  local model, three commands, checker, undo
                     ├─ Phase 5  chain arrangement, persona, summaries
                     │     └─ Phase 6  next-bar proposals, gesture learn
                     └─ Phase 7  pad recipes (808 and local audio model), kit fill, voice-to-tracker
                           └─ Phase 8  local stems, mix, measured master
                                 └─ Phase 9  room input, lasting memory, every tool behind the checker
```

Hard edges:

- No model work starts before phase 4’s checker exists. A model that writes the project directly is a bug. Sample recipes return text. The renderer writes the wav only after the checker accepts the recipe.
- No phase may put work on the audio callback except rendering the published snapshot. The phase 7 audio model runs only while the transport is stopped.
- Phase 7 ships both renderers. The app still boots and plays if the sample-model file is absent, and synth recipes keep working. Phase 8’s stem model can be omitted; mix and master still ship.
- Android’s language runtime follows the on-device stack (MediaPipe, then LiteRT-LM). It does not grow a cloud completion path to paper over a slow phone.
- New `.tsm` fields always have defaults. A project from phase 1 opens in phase 9.

## What this deliberately does not become

A browser DAW, a sample subscription, a stem meter, a mastering upload, an artist-voice product, or a chat that only works when a vendor’s server is up. New pad sounds are rendered on the machine from a visible recipe, not fetched from a catalog. Tracksmith’s bid is a tracker the player can read at the cell and at the pad, with a co-producer that writes both, on hardware they already have, with the network off.

## Sources

- Ableton, [Live 12.3](https://www.ableton.com/en/blog/live-12-3-is-here/) and [Live 12 release notes](https://www.ableton.com/en/release-notes/live-12/) (local stem separation, Splice in the browser); [MIDI tools FAQ](https://help.ableton.com/hc/en-us/articles/11535349458588-MIDI-Tools-and-Device-Updates-in-Live-12-FAQ); [Move release notes](https://www.ableton.com/en/release-notes/move-1/); [Learning Synths](https://learningsynths.ableton.com/).
- Apple, [Logic Pro 11 release notes](https://support.apple.com/en-us/126835), [Logic Pro for Mac release notes](https://support.apple.com/en-us/109503) (assistant, kit-piece stems), [Logic Pro beat-making update](https://www.apple.com/newsroom/2025/05/logic-pro-amplifies-beat-making-on-mac-and-ipad-with-advanced-new-capabilities/).
- Image-Line, [FL Studio 2025](https://www.image-line.com/fl-studio/release/2025), [Gopher Control](https://www.image-line.com/fl-studio-learning/fl-studio-online-manual/html/gopher/gopher_control.htm), [FL Cloud](https://www.image-line.com/fl-cloud); The Verge, [FL Studio 2026](https://www.theverge.com/tech/963052/fl-studio-2026-music-daw-ai-chatbot).
- Bitwig, [Studio 5.3](https://www.bitwig.com/stories/bitwig-studio-53-brings-you-nice-drums-343/), [Studio 6](https://www.bitwig.com/stories/on-another-level-bitwig-studio-6-is-out-now-416/), [Studio 6.1](https://www.bitwig.com/stories/bitwig-studio-61-is-out-now-458/).
- Renoise, [3.5 and Redux 1.4](https://forum.renoise.com/t/renoise-3-5-and-redux-1-4-released/76590), [3.5.5](https://forum.renoise.com/t/renoise-3-5-5-and-redux-1-4-5-bugfix-update/80120).
- Akai, [MPC 3](https://www.akaipro.com/mpc3/), [MPC release notes](https://www.akaipro.com/mpc-release-notes/), [MPC Stems](https://www.akaipro.com/stems/).
- Splice, [Create](https://splice.com/create), [Assist FAQ](https://support.splice.com/en/articles/17787804-splice-create-faq). Output, [Co-Producer guide](https://support.output.com/en/articles/10628997-co-producer-user-guide).
- Suno, [Studio](https://suno.com/studio-welcome). Music Business Worldwide, [Suno v6.1](https://www.musicbusinessworldwide.com/suno-rolls-out-v6-1-ai-music-models-after-users-complain-of-muffled-audio/). Billboard, [Suno’s licensed models](https://www.billboard.com/pro/suno-new-ai-model-industry-licenses-what-music-business-faq/). Udio, [Warner partnership](https://help.udio.com/en/articles/12874375-udio-warner-music-group-wmg-partnership).
- Stability AI, [Stable Audio 2.5](https://stability.ai/news-updates/stability-ai-introduces-stable-audio-25-the-first-audio-model-built-for-enterprise-sound-production-at-scale), [Stable Audio Open 1.0](https://huggingface.co/stabilityai/stable-audio-open-1.0), [Stable Audio 3](https://github.com/Stability-AI/stable-audio-3/).
- Moises, [Moises and LALAL.AI comparison](https://moises.ai/blog/compare/moises-vs-lala/). iZotope, [Ozone 12](https://izotope.com/community/blog/ozone-12), [Master Assistant](https://docs.izotope.com/ozone12/en/master-assistant.html). LANDR, [online mastering](https://www.landr.com/online-audio-mastering).
- BandLab, [SongStarter](https://www.bandlab.com/songstarter). AIVA, [plans](https://www.aiva.ai/plans), [license](https://www.aiva.ai/legal/1).
- Native Instruments, [Komplete 26](https://www.native-instruments.com/blogs/blog/komplete-26). MusicRadar, [Maschine+ OS 2.4](https://www.musicradar.com/music-tech/native-instruments-opens-up-maschine-to-custom-firmware-third-party-plugins-and-ai-control).
- Google, [MediaPipe LLM Inference](https://developers.google.com/edge/mediapipe/solutions/genai/llm_inference). audio.cpp, [local audio models](https://github.com/0xShug0/audio.cpp). Spotify, [Basic Pitch](https://github.com/spotify/basic-pitch).
