"""Cuts recorded sounds into the short mono OGG files that the mod plays.

python tools/import_sounds.py SOURCE_DIR OUT_DIR

Needs numpy, scipy and ffmpeg with libvorbis. The source files are not part of this repository.
"""
import subprocess
import sys
from pathlib import Path

import numpy as np
from scipy.signal import butter, resample, sosfilt

SR = 44100
STEPS = "audiopapkin-monster-footsteps-on-gravel-295850.mp3"
TENANT_STEPS = "ElevenLabs_Heavy_aggressive_giant_monster_running_footsteps_pounding_hard_on_concrete_asphalt,_rapid_thunderous.mp3"
RIPPER_STEP = "hund-footsteps.mp3"
MAULER_STEP = "mauler-footstep.mp3"
WINGS = "sound-for-flying-enity.mp3"
DOOR = "Door Knock Sound Effect.mp3"
WINDOW = "window-knock.mp3"
TENANT = "entity-scream-horror.mp3"
KNOCKER = "freesound_community-monster-scream-death-101123.mp3"

# The recording is mostly deep bass that small speakers cannot play. Without some of it the gravel gets louder.
LOW_CUT = {STEPS: 110, TENANT_STEPS: 170, MAULER_STEP: 140, WINGS: 65}
# Screams are dense, so at full level they would be much louder than everything else.
PEAK = {TENANT: 0.6, KNOCKER: 0.6}

# name: (file, start, end, fade out, speed, drive). Times are in seconds. Speed below 1 is slower and deeper.
CUTS = {
    **{f"footstep{i + 1}": (STEPS, at, at + 0.68, 0.25, 1.0, 3.0) for i, at in enumerate((0.40, 2.04, 7.06, 8.70, 17.00))},
    **{f"tenant_step{i + 1}": (TENANT_STEPS, at, at + 0.48, 0.15, 1.0, 4.0) for i, at in enumerate((0.585, 1.187, 1.752, 2.319, 2.927))},
    # Only one step was recorded, so the variants differ in pitch.
    **{f"ripper_step{i + 1}": (RIPPER_STEP, 0.612, 0.95, 0.12, speed, 1.8) for i, speed in enumerate((1.0, 0.92, 1.07, 0.86))},
    **{f"mauler_step{i + 1}": (MAULER_STEP, 0.450, 1.02, 0.30, speed, 5.0) for i, speed in enumerate((1.0, 0.93, 1.07, 0.88))},
    # One beat. The model needs 12 ticks for it.
    **{f"wing{i + 1}": (WINGS, 1.03, 2.0, 0.30, speed, 3.0) for i, speed in enumerate((1.25, 1.15, 1.36))},
    "knock_soft1": (DOOR, 3.30, 4.75, 0.35, 1.0, 1.2),
    "knock_soft2": (DOOR, 3.30, 4.75, 0.35, 0.94, 1.2),
    "knock_hard1": (DOOR, 0.88, 2.20, 0.40, 1.0, 1.8),
    "knock_hard2": (DOOR, 0.88, 2.20, 0.40, 0.88, 1.8),
    "tap_glass1": (WINDOW, 0.80, 2.45, 0.40, 1.0, 1.6),
    "tap_glass2": (WINDOW, 0.80, 1.52, 0.05, 1.0, 1.6),
    "tap_glass3": (WINDOW, 0.80, 2.45, 0.40, 0.94, 1.6),
    # The slow start is cut off: a jumpscare has to be loud at once.
    "scare_tenant": (TENANT, 0.42, 3.60, 1.40, 1.0, 1.8),
    "scare_knocker": (KNOCKER, 0.05, 2.70, 0.80, 1.0, 1.2),
}


def load(path):
    raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(path), "-f", "f32le", "-ac", "1", "-ar", str(SR), "-"],
                         capture_output=True, check=True).stdout
    return np.frombuffer(raw, "<f4").astype(float)


def main(source, out):
    cache = {}
    for name, (file, start, end, fade, speed, drive) in CUTS.items():
        if file not in cache:
            cache[file] = load(source / file)
            if file in LOW_CUT:
                cache[file] = sosfilt(butter(2, LOW_CUT[file], "high", fs=SR, output="sos"), cache[file])
        sound = cache[file][int(start * SR):int(end * SR)].copy()
        if speed != 1:
            sound = resample(sound, int(len(sound) / speed))
        sound = np.tanh(sound / np.abs(sound).max() * drive) / np.tanh(drive) * PEAK.get(file, 0.95)
        attack, release = int(0.004 * SR), int(fade * SR)
        sound[:attack] *= np.linspace(0, 1, attack)
        sound[-release:] *= np.linspace(1, 0, release) ** 1.5
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-", "-map_metadata", "-1",
                        "-c:a", "libvorbis", "-q:a", "5", str(out / f"{name}.ogg")], input=sound.astype("<f4").tobytes(), check=True)
        print(f"{name:14s} {len(sound) / SR:.2f}s")


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]))
