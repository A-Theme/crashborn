"""Makes every sound in the game except the voices and the music (make_music.py) from sine waves and noise, so nothing is recorded, bought or taken from anywhere.

    python tools/make_sounds.py

Writes app/src/main/assets/sounds. Needs numpy. Loops are built on a circle: what rings out at the end is added at the start,
so they repeat without a click. The same seed always gives the same files.
"""
import os, sys, wave
import numpy as np

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'assets', 'sounds')
SR = 32000
rng = np.random.default_rng(2026)
TAU = 2 * np.pi


def t(s): return np.arange(int(s * SR)) / SR
def env(n, attack, half):                                          # quick rise, then halves every `half` seconds
    x = np.arange(n) / SR
    return np.minimum(1, x / max(attack, 1e-4)) * 0.5 ** (np.maximum(0, x - attack) / half)
def sweep(f0, f1, s, bend=1.0): return np.sin(TAU * np.cumsum(f0 + (f1 - f0) * np.linspace(0, 1, int(s * SR)) ** bend) / SR)
def saw(f, n, top=14):                                             # band limited, or it would whistle
    x = np.arange(n) / SR
    return sum(np.sin(TAU * f * k * x) / k for k in range(1, top + 1) if f * k < SR * 0.45) * 0.6
def noise(n, low, high):                                           # filtered on a circle, so it also loops
    f = np.fft.rfft(rng.standard_normal(n)); hz = np.fft.rfftfreq(n, 1 / SR)
    f *= 1 / (1 + (hz / high) ** 6) * (1 - 1 / (1 + (hz / max(low, 1)) ** 6))
    x = np.fft.irfft(f, n)
    return x / np.abs(x).max()
def dirt(x, k): return np.tanh(x * k) / np.tanh(k)
def fade(x, s=0.01):
    n = int(s * SR); x = x.copy(); x[-n:] *= np.linspace(1, 0, n); return x
def cat(*parts): return np.concatenate(parts)
def mix(*parts):
    x = np.zeros(max(len(p) for p in parts))
    for p in parts: x[:len(p)] += p
    return x


def save(name, x, peak):
    x = x / np.abs(x).max() * peak
    with wave.open(os.path.join(OUT, name + '.wav'), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x * 32767).astype('<i2').tobytes())
    made[name] = x


def loop(f, s, build):
    """A tone loop needs a whole number of waves, so the length is moved to the nearest one that fits."""
    n = int(round(round(f * s) / f * SR))
    return build(round(f * s) * SR / n, n)


# ---- engines ----

def engine(fire, growl, hiss):
    """One loop of an engine at rest. The game plays it faster as the car speeds up."""
    def build(f, n):
        x = np.arange(n) / SR
        turn = f / 4                                               # every fourth beat is a little stronger, as in a real engine
        body = sum(np.sin(TAU * f * k * x + k * k) / k ** growl for k in range(1, 22))
        beat = 1 + 0.35 * np.sin(TAU * turn * x) + 0.2 * np.sin(TAU * turn * 2 * x + 1)
        return dirt(body * beat * 0.5, 1.8) + hiss * noise(n, 300, 3000) * (0.5 + 0.5 * np.sin(TAU * f * x)) ** 2
    return loop(fire / 4, 1.0, lambda f, n: build(f * 4, n))


made = {}
if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    # Engines. Low and slow for the truck, a rolling burble for the muscle car, a lighter one for everything else.
    save('engine_truck', engine(52, 0.95, 0.30), 0.55)
    save('engine_muscle', engine(68, 0.75, 0.18), 0.55)
    save('engine_other', engine(92, 1.05, 0.12), 0.50)
    # Start lights and laps.
    beep = lambda f, s: (np.sin(TAU * f * t(s)) + 0.3 * np.sin(TAU * 2 * f * t(s))) * env(int(s * SR), 0.004, s / 4)
    save('count', beep(520, 0.30), 0.6); save('go', mix(beep(1040, 0.7), beep(1560, 0.7) * 0.4), 0.7)
    bell = lambda f, s: sum(a * np.sin(TAU * f * k * t(s)) * env(int(s * SR), 0.002, s / 5 / k ** 0.5) for k, a in ((1, 1), (2.76, 0.5), (5.4, 0.25)))
    save('lap', bell(880, 0.6), 0.45)
    save('last_lap', fade(mix(bell(1175, 1.2), cat(np.zeros(int(0.16 * SR)), bell(1175, 1.0)), cat(np.zeros(int(0.32 * SR)), bell(1568, 1.0)))), 0.6)
    # Shots.
    n = int(0.22 * SR)
    save('shot_starter', fade(mix(sweep(900, 180, 0.12, 0.5) * env(int(0.12 * SR), 0.001, 0.03), noise(n, 500, 5000) * env(n, 0.001, 0.02))), 0.65)
    n = int(0.35 * SR)
    save('shot_short', fade(dirt(mix(noise(n, 150, 6000) * env(n, 0.001, 0.045), sweep(260, 60, 0.3, 0.4) * env(int(0.3 * SR), 0.001, 0.06)), 2)), 0.8)
    n = int(0.7 * SR)
    save('shot_long', fade(dirt(mix(sweep(170, 38, 0.6, 0.35) * env(int(0.6 * SR), 0.002, 0.13), noise(n, 80, 1800) * env(n, 0.001, 0.09) * 0.7), 1.8)), 0.9)
    save('fired_long', fade(dirt(mix(sweep(3200, 240, 0.5, 0.35) * env(int(0.5 * SR), 0.001, 0.1), saw(330, int(0.5 * SR)) * env(int(0.5 * SR), 0.001, 0.06)), 1.5)), 0.7)
    n = int(0.9 * SR)
    save('fired_area', fade(dirt(mix(sweep(420, 45, 0.9, 0.4) * env(n, 0.004, 0.18), noise(n, 100, 2600) * np.sin(np.pi * np.linspace(0, 1, n) ** 0.4)), 1.5)), 0.85)
    save('charge', fade(sweep(140, 1100, 3.0, 1.6) * (0.6 + 0.4 * np.sin(TAU * np.cumsum(np.linspace(6, 26, 3 * SR)) / SR)) * np.linspace(0.25, 1, 3 * SR)), 0.40)
    save('mine_laid', fade(mix(beep(300, 0.1), cat(np.zeros(int(0.12 * SR)), beep(200, 0.16)))), 0.55)
    save('mine_hit', fade(dirt(mix(noise(int(0.6 * SR), 60, 3500) * env(int(0.6 * SR), 0.001, 0.09), sweep(120, 34, 0.6, 0.5) * env(int(0.6 * SR), 0.001, 0.15)), 2.4)), 0.9)
    # Held weapons and gadgets, as loops.
    save('hold_medium', loop(22, 0.5, lambda f, n: dirt(noise(n, 300, 5200) * np.maximum(0, np.sin(TAU * f * np.arange(n) / SR)) ** 3 + 0.5 * saw(f * 6, n) * np.maximum(0, np.sin(TAU * f * np.arange(n) / SR)), 1.6)), 0.55)
    save('hold_shield', loop(110, 1.0, lambda f, n: sum(np.sin(TAU * f * k * np.arange(n) / SR) / k for k in (1, 2, 3, 5)) * (1 + 0.3 * np.sin(TAU * 5 * np.arange(n) / n))), 0.40)
    save('hold_boost', loop(60, 1.0, lambda f, n: noise(n, 200, 4500) + 0.5 * saw(f, n)), 0.60)
    save('hold_tractor', loop(80, 1.0, lambda f, n: np.sin(TAU * f * np.arange(n) / SR + 5 * np.sin(TAU * 4 * np.arange(n) / n)) + 0.4 * np.sin(TAU * 3 * f * np.arange(n) / SR)), 0.45)
    crackle = lambda n: noise(n, 1200, 9000) * (np.abs(noise(n, 1, 18)) ** 1.5)
    save('hold_scrambler', loop(50, 1.0, lambda f, n: crackle(n) * 2 + 0.25 * np.sign(np.sin(TAU * f * np.arange(n) / SR))), 0.45)
    save('hold_brake', loop(700, 0.5, lambda f, n: noise(n, 700, 2600) + 0.5 * np.sin(TAU * f * np.arange(n) / SR + 2 * np.sin(TAU * 9 * np.arange(n) / n))), 0.35)
    # What happens to cars.
    n = int(0.25 * SR)
    save('hit', fade(mix(sum(np.sin(TAU * f * t(0.25)) for f in (610, 987, 1530, 2210)) * env(n, 0.001, 0.025) * 0.4, noise(n, 400, 4000) * env(n, 0.001, 0.018))), 0.65)
    n = int(1.1 * SR)
    save('knockout', fade(dirt(mix(noise(n, 40, 2400) * env(n, 0.001, 0.14), sweep(300, 30, 1.1, 0.45) * env(n, 0.002, 0.3)), 2.2)), 0.95)
    n = int(0.8 * SR); x = t(0.8)
    save('strip', fade(dirt(mix(noise(n, 1500, 11000) * env(n, 0.001, 0.1) * (0.4 + 0.6 * (np.sin(TAU * 47 * x) > 0)), saw(94, n) * env(n, 0.001, 0.2)), 2)), 0.8)
    save('not_ready', fade(cat(beep(190, 0.06), beep(150, 0.09))), 0.45)
    save('off_track', fade(mix(noise(int(0.5 * SR), 500, 2200) * env(int(0.5 * SR), 0.01, 0.1), cat(np.zeros(int(0.3 * SR)), beep(240, 0.3)))), 0.6)
    save('back_in', fade(sweep(180, 760, 0.45, 0.8) * np.sin(np.pi * np.linspace(0, 1, int(0.45 * SR)))), 0.5)
    # Endings and the workshop.
    note = lambda h, s: fade(saw(220 * 2 ** (h / 12), int(s * SR), 9) * env(int(s * SR), 0.006, s / 3))
    at = lambda s, x: cat(np.zeros(int(s * SR)), x)
    save('won', mix(note(0, 0.25), at(0.18, note(4, 0.25)), at(0.36, note(7, 0.25)), *(at(0.54, note(h, 1.4)) for h in (0, 7, 12, 16))), 0.75)
    save('lost', mix(note(3, 0.35), at(0.28, note(0, 0.35)), at(0.56, note(-5, 0.35)), at(0.84, note(-9, 1.2)), at(0.84, note(-21, 1.2))), 0.6)
    save('coin', fade(mix(bell(1319, 0.5), at(0.07, bell(1976, 0.6)))), 0.5)
    save('level', mix(*(at(0.09 * i, note(h + 12, 0.5)) for i, h in enumerate((0, 4, 7, 12, 16)))), 0.6)
    # Two cars in a derby. It comes last, so that everything above keeps the noise it was made with.
    n = int(0.55 * SR)
    save('crash', fade(dirt(mix(noise(n, 60, 5200) * env(n, 0.001, 0.045), sweep(150, 40, 0.55, 0.5) * env(n, 0.001, 0.09), sum(np.sin(TAU * f * t(0.55)) for f in (187, 311, 473, 742, 1187)) * env(n, 0.002, 0.06) * 0.35,
        at(0.05, noise(int(0.45 * SR), 2500, 9500) * (np.abs(noise(int(0.45 * SR), 5, 60)) ** 2) * env(int(0.45 * SR), 0.01, 0.1) * 1.6)), 2.2)), 0.9)
    size = sum(os.path.getsize(os.path.join(OUT, k + '.wav')) for k in made)
    for k, x in made.items():
        step = np.abs(np.diff(x)).max() if k.startswith(('engine', 'hold')) else 0
        seam = abs(x[0] - x[-1]) if step else 0
        print(f'{k:15} {len(x) / SR:5.2f} s  peak {np.abs(x).max():.2f}  rms {np.sqrt((x * x).mean()):.2f}' + (f'  seam {seam:.3f} of {step:.3f}' if step else ''))
        if seam > step * 1.05: sys.exit(f'{k} clicks where it repeats')
    print(f'{len(made)} sounds, {size / 1e6:.1f} MB')
