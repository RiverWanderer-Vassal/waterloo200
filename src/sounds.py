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
    # Mark, 6 Dec 2026: "block sounds need to be a little softer and more tap of wood". Each is now a wooden tap: a
    # short, hollow knock whose overtones follow a wooden bar's (about 1 : 2.76 : 5.4), a rounded onset, a dark and quiet
    # contact noise, and lower levels than before (same 44.1 kHz, 16-bit quality)
    # picked up: a light tap, quietest of the three
    pick = knock([(720, 1.0, 0.012), (1990, 0.22, 0.006), (430, 0.35, 0.016)], 0.07, noise=0.06, seed=3,
                 attack=0.004, k=40)
    save('pick.wav', pick, 0.16)
    # set down: a fuller wooden tap, the board's low body under it
    down = knock([(520, 1.0, 0.026), (1435, 0.32, 0.014), (2810, 0.10, 0.007), (190, 0.45, 0.030)], 0.13, noise=0.10,
                 seed=5, attack=0.0025, k=36)
    save('place.wav', down, 0.42)
    # removed: two soft taps as the block tips over, and a quiet slide off to the side
    tip = knock([(560, 1.0, 0.022), (1545, 0.30, 0.012), (230, 0.35, 0.026)], 0.11, noise=0.10, seed=7, attack=0.0025, k=36)
    tip2 = knock([(640, 0.8, 0.018), (1765, 0.25, 0.010)], 0.09, noise=0.08, seed=8, attack=0.0025, k=36)
    rng = np.random.default_rng(9)
    n = int(RATE * 0.16)
    slide = np.convolve(rng.normal(0, 1, n), np.ones(30) / 30, mode='same')
    slide *= np.sin(np.linspace(0, np.pi, n)) * 0.14
    save('remove.wav', place([(0, tip), (0.055, tip2), (0.11, slide)], 0.30), 0.42)


if __name__ == '__main__':
    main()
