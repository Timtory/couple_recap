"""Generate the original recap soundtrack used by Our Moments.

The melody, rhythm, and arrangement are written for this project.
No third-party samples or copyrighted recordings are used.
"""

from __future__ import annotations

import math
import wave
from pathlib import Path

import numpy as np

SAMPLE_RATE = 44100
BPM = 126
BEATS = 64  # 16 bars, loops cleanly
OUTPUT = Path(__file__).resolve().parents[1] / "backend" / "src" / "main" / "resources" / "recap" / "our-moments-upbeat.wav"


def midi(note: float) -> float:
    return 440.0 * (2.0 ** ((note - 69.0) / 12.0))


def env(length: int, attack: float, release: float) -> np.ndarray:
    attack_n = max(1, int(attack * SAMPLE_RATE))
    release_n = max(1, int(release * SAMPLE_RATE))
    values = np.ones(length, dtype=np.float64)
    values[:attack_n] = np.linspace(0.0, 1.0, attack_n)
    if release_n < length:
        values[-release_n:] *= np.linspace(1.0, 0.0, release_n)
    else:
        values *= np.linspace(1.0, 0.0, length)
    return values


def tone(freq: float, duration: float, volume: float, attack: float = 0.01, release: float = 0.08) -> np.ndarray:
    n = int(duration * SAMPLE_RATE)
    t = np.arange(n) / SAMPLE_RATE
    wave_a = np.sin(2 * math.pi * freq * t)
    wave_b = 0.35 * np.sin(4 * math.pi * freq * t)
    wave_c = 0.12 * np.sin(6 * math.pi * freq * t)
    return volume * (wave_a + wave_b + wave_c) * env(n, attack, release)


def kick(duration: float = 0.28) -> np.ndarray:
    n = int(duration * SAMPLE_RATE)
    t = np.arange(n) / SAMPLE_RATE
    freq = 148.0 * np.exp(-t * 18.0) + 42.0
    phase = 2 * math.pi * np.cumsum(freq) / SAMPLE_RATE
    body = np.sin(phase) * np.exp(-t * 10.0)
    click = 0.18 * np.sin(2 * math.pi * 1800 * t) * np.exp(-t * 70.0)
    return 0.95 * (body + click)


def snare(duration: float = 0.22) -> np.ndarray:
    n = int(duration * SAMPLE_RATE)
    t = np.arange(n) / SAMPLE_RATE
    noise = np.random.default_rng(7).normal(0.0, 1.0, n)
    tone_part = np.sin(2 * math.pi * 196 * t) * np.exp(-t * 16.0)
    return 0.42 * (0.72 * noise * np.exp(-t * 18.0) + 0.28 * tone_part)


def hat(duration: float = 0.06, open_hat: bool = False) -> np.ndarray:
    n = int((0.16 if open_hat else duration) * SAMPLE_RATE)
    t = np.arange(n) / SAMPLE_RATE
    noise = np.random.default_rng(11).normal(0.0, 1.0, n)
    decay = 14.0 if open_hat else 55.0
    bright = noise - np.concatenate(([0.0], noise[:-1]))
    return 0.16 * bright * np.exp(-t * decay)


def place(track: np.ndarray, clip: np.ndarray, start: int) -> None:
    end = min(len(track), start + len(clip))
    track[start:end] += clip[: end - start]


def main() -> None:
    beat = 60.0 / BPM
    total = int(BEATS * beat * SAMPLE_RATE)
    mix = np.zeros(total, dtype=np.float64)

    chords = [
        (60, 64, 67),  # C
        (67, 71, 74),  # G
        (69, 72, 76),  # Am
        (65, 69, 72),  # F
    ]
    bass_roots = [36, 43, 45, 41]
    melody = [
        76, 79, 81, 79, 76, 74, 72, 74,
        76, 79, 84, 83, 81, 79, 76, 74,
        72, 76, 79, 76, 74, 72, 71, 72,
        74, 76, 79, 81, 79, 76, 74, 72,
    ]

    for beat_index in range(BEATS):
        start = int(beat_index * beat * SAMPLE_RATE)
        bar = beat_index // 4
        chord = chords[bar % 4]
        root = bass_roots[bar % 4]

        place(mix, kick(), start)
        if beat_index % 2 == 1:
            place(mix, snare(), start)
        place(mix, hat(open_hat=beat_index % 4 == 3), start)
        place(mix, hat(), start + int(0.5 * beat * SAMPLE_RATE))

        bass_note = root if beat_index % 2 == 0 else root + 7
        place(mix, tone(midi(bass_note), beat * 0.92, 0.28, 0.005, 0.08), start)

        if beat_index % 2 == 0:
            for note in chord:
                place(mix, tone(midi(note), beat * 1.6, 0.09, 0.01, 0.2), start)

        melody_note = melody[beat_index % len(melody)]
        place(mix, tone(midi(melody_note), beat * 0.72, 0.16, 0.008, 0.1), start + int(0.08 * beat * SAMPLE_RATE))

    peak = np.max(np.abs(mix))
    if peak > 0:
        mix = mix / peak * 0.89
    pcm = np.clip(mix * 32767.0, -32768, 32767).astype(np.int16)

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    with wave.open(str(OUTPUT), "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(SAMPLE_RATE)
        wav.writeframes(pcm.tobytes())
    print(f"wrote {OUTPUT} ({OUTPUT.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
