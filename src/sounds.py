"""The wooden-piece sounds (Mark, 3 Dec 2026: "sound effects for selecting / moving / removed blocks ? wooden piece
effects rather than historical real-world sounds"). Made here from damped resonances and a little filtered noise, as a
wooden block sounds on a wooden board; no recordings, nothing of anyone else's. 44.1 kHz, 16-bit, mono.

    python3 src/sounds.py      writes assets/sounds/pick.wav, place.wav, remove.wav (kept in the repo; deliver.sh copies assets/)
"""
import os
import wave

import numpy as np

RATE = 44100
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def knock(modes, length, noise=0.25, seed=1, attack=0.0008, k=6):
    """A knock: damped sine modes (freq Hz, amplitude, decay s) over a short burst of filtered noise."""
    rng = np.random.default_rng(seed)
    t = np.arange(int(RATE * length)) / RATE
    s = np.zeros_like(t)
    for f, a, d in modes:
        s += a * np.sin(2 * np.pi * f * t + rng.uniform(0, np.pi)) * np.exp(-t / d)
    n = rng.normal(0, 1, len(t))
    # a soft low-pass on the noise (a short moving average), dying away in a few ms: the contact
    n = np.convolve(n, np.ones(k) / k, mode='same') * np.exp(-t / 0.004)
    s += noise * n
    env = np.minimum(1, t / attack)
    return s * env


def place(at, total):
    out = np.zeros(int(RATE * total))
    for start, part in at:
        i = int(RATE * start)
        out[i:i + len(part)] += part[:len(out) - i]
    return out


def save(name, s, peak):
    s = s / max(1e-9, np.max(np.abs(s))) * peak
    fade = int(RATE * 0.004)
    s[-fade:] *= np.linspace(1, 0, fade)
    data = (s * 32767).astype('<i2').tobytes()
    with wave.open(os.path.join(ROOT, 'assets', 'sounds', name), 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(data)


def main():
    os.makedirs(os.path.join(ROOT, 'assets', 'sounds'), exist_ok=True)
    # picked up: a soft, low tick of a block lifted off the board (Mark, 3 Dec 2026: "the click on block sounds is too
    # harsh. soften it off"): lower and rounder than the first take (2.35 kHz), a gentler onset, a darker and quieter
    # contact, and well below the set-down's level
    pick = knock([(980, 1.0, 0.011), (1600, 0.35, 0.007), (560, 0.55, 0.016)], 0.07, noise=0.12, seed=3,
                 attack=0.0035, k=24)
    save('pick.wav', pick, 0.22)
    # set down: a fuller knock, the block on the board with the board's own low body under it
    down = knock([(210, 0.9, 0.035), (760, 1.0, 0.030), (1480, 0.6, 0.020), (2650, 0.3, 0.012)], 0.16, noise=0.3, seed=5)
    save('place.wav', down, 0.8)
    # removed: the block tipped over (two quick knocks) and slid off to the side
    tip = knock([(690, 1.0, 0.028), (1390, 0.55, 0.018), (2400, 0.3, 0.010)], 0.12, noise=0.3, seed=7)
    tip2 = knock([(820, 0.8, 0.022), (1650, 0.45, 0.014)], 0.10, noise=0.25, seed=8)
    rng = np.random.default_rng(9)
    n = int(RATE * 0.16)
    slide = np.convolve(rng.normal(0, 1, n), np.ones(18) / 18, mode='same')
    slide *= np.sin(np.linspace(0, np.pi, n)) * 0.22
    save('remove.wav', place([(0, tip), (0.055, tip2), (0.11, slide)], 0.30), 0.75)


if __name__ == '__main__':
    main()
