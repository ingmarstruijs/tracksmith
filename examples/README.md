# Tracksmith example songs

Open a `.tsm` from this folder with **FILE → Open**, then press **PLAY**. The app already contains the WAVs referenced by these projects; no separate sample import is needed.

## Redline Signal

Uptempo hardcore at 228 BPM. The 56-bar arrangement opens with a radio call, builds to a distorted kick drop, breaks for a second radio call, and returns with higher-pitched piep kicks.

- **Houston transmission** (`redline/houston.wav`): opening excerpt of [Apollo 13: Houston, We've Had a Problem](https://www.nasa.gov/wp-content/uploads/2015/01/574928main_houston_problem.mp3).
- **Eagle has landed** (`redline/eagle.wav`): [Apollo 11: Eagle Has Landed](https://www.nasa.gov/wp-content/uploads/2015/01/569462main_eagle_has_landed.mp3).

Both radio clips are from [NASA Historical Sounds](https://www.nasa.gov/historical-sounds/), trimmed, filtered and converted to mono 48 kHz WAV. NASA is the source of the recordings and is not affiliated with this project.

The track reuses the built-in distorted hat and clap from Fugue State Audio's [Stargate sample pack](https://github.com/stargatedaw/stargate-sample-pack) and the open hat from [Octal house-core](https://github.com/octalmusic/octal-samples), both CC0. The two kicks and the rave stab are original; `python3 examples/uptempo.py` regenerates those three WAVs and the score using only the Python standard library.
