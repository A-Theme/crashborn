"""Makes the sound effects of the themes, again from nothing but sine waves and noise. "Crash Lab", the first theme, is make_sounds.py.

    python tools/make_theme_sounds.py [theme ...] [--out FOLDER]

Every theme brings its own note, shot, blow and engine. One list, `effects`, turns them into the same 32 sounds
make_sounds.py makes, equally long and equally loud, so a theme never makes a warning easier or harder to hear.
Writes app/src/main/assets/sounds/<theme>/. Needs numpy.
"""
import argparse, os, sys, wave
import numpy as np
import make_sounds as M
from make_sounds import SR, TAU, t, env, sweep, saw, dirt, fade, cat, mix, loop

HERE = os.path.dirname(os.path.abspath(__file__))
at = lambda s, x: cat(np.zeros(int(s * SR)), x)
N = lambda s: int(s * SR)
hz = lambda h: 220 * 2 ** (h / 12)


def noise(n, low, high): return M.noise(n, low, high)
def square(f, n, duty=0.5): return np.where((np.arange(n) * f / SR) % 1 < duty, 1.0, -1.0)
def steps(x, k): return np.round(x * k) / k                        # coarse volume steps, like an old console
def held(x, every): return np.repeat(x[::every], every)[:len(x)]   # and a coarse clock
def slide(f0, f1, s, bend=1.0): return f0 + (f1 - f0) * np.linspace(0, 1, N(s)) ** bend
def wave_of(f): return np.cumsum(f) / SR                            # turns made so far by a tone that changes pitch


def string(f, s, bright=0.5, ring=0.996):
    """A plucked string: a burst of noise going round and losing its highs."""
    n = N(s); p = max(2, int(SR / f)); y = np.zeros(n); y[:p] = M.rng.uniform(-1, 1, p)
    for a in range(p, n, p):                                        # one round of the string at a time
        b = min(a + p, n); last = y[a - p:a]; y[a:b] = (ring * ((0.5 + bright / 2) * last + (0.5 - bright / 2) * np.roll(last, 1)))[:b - a]
    return y


# ---- the five themes: tone(f, s), zap(f0, f1, s), blow(s, weight), engine(f, n), hum(f, n) ----

class Neon:
    """Synthesisers and lasers."""
    def tone(f, s): return sum(np.sin(TAU * f * d * k * t(s)) / k * 0.5 ** (t(s) * k / (s * 1.4)) for d in (0.994, 1.006) for k in range(1, 12) if f * k < 12000) * env(N(s), 0.003, s / 3)
    def zap(a, b, s): p = wave_of(slide(a, b, s, 0.35)); return np.sin(TAU * p + 2.5 * np.sin(TAU * 2 * p)) * env(N(s), 0.001, s / 4)
    def blow(s, w): return dirt(mix(sweep(300 / w, 32, s, 0.3) * env(N(s), 0.001, s / 5), noise(N(s), 400, 9000) * env(N(s), 0.001, s / 14) * 0.5, Neon.zap(1800, 90, s * 0.7) * 0.5), 1.8)
    def engine(f, n): x = np.arange(n) / SR; return dirt(sum(np.sin(TAU * f * 2 * k * x + k) / k ** 1.3 for k in range(1, 10)) * (1 + 0.25 * np.sin(TAU * f / 4 * x)), 1.2) + 0.25 * np.sin(TAU * f * 9 * x + 1.5 * np.sin(TAU * f / 2 * x))
    def hum(f, n): x = np.arange(n) / SR; return sum(np.sin(TAU * f * k * x) / k for k in (1, 2, 3, 4, 6)) * (1 + 0.4 * np.sin(TAU * 4 * np.arange(n) / n))

class Dust:
    """Steel strings, ricochets, big old engines and gravel."""
    def tone(f, s): return mix(string(f, s, 0.6, 0.997), string(f * 1.004, s, 0.3, 0.996) * 0.6) * env(N(s), 0.001, s / 2.5)
    def zap(a, b, s): n = N(s); f = slide(max(a, b) * 1.1, min(a, b) * 0.9 + 500, s, 0.6) * (1 + 0.02 * np.sin(TAU * 31 * t(s))); return mix(noise(n, 700, 9000) * env(n, 0.0005, 0.012) * 1.4, np.sin(TAU * wave_of(f)) * env(n, 0.012, s / 3.2) * 0.7)
    def blow(s, w): n = N(s); return dirt(mix(noise(n, 50, 2200 / w) * env(n, 0.001, s / 8), sweep(130, 34, s, 0.5) * env(n, 0.001, s / 5), noise(n, 2500, 9000) * env(n, 0.03, s / 6) * (M.rng.random(n) > 0.985) * 3), 2.0)
    def engine(f, n): x = np.arange(n) / SR; b = np.maximum(0, np.sin(TAU * f * x)) ** 2 * (1 + 0.55 * np.sin(TAU * f / 4 * x) + 0.3 * np.sin(TAU * f / 2 * x + 1)); return dirt(b * sum(np.sin(TAU * f * k * x + k * k) / k ** 0.7 for k in range(1, 26)), 2.2) + 0.35 * noise(n, 250, 2600) * b
    def hum(f, n): x = np.arange(n) / SR; return noise(n, f * 2, f * 14) * (0.6 + 0.4 * np.sin(TAU * 3 * np.arange(n) / n)) + 0.6 * np.sin(TAU * f * x + 0.8 * np.sin(TAU * f / 2 * x))

class Blueprint:
    """Pencils, rulers, music boxes and clockwork."""
    def tone(f, s): return sum(a * np.sin(TAU * f * 2 * k * t(s)) * env(N(s), 0.0008, s / 4 / k) for k, a in ((1, 1), (3.01, 0.35), (6.2, 0.15)) if f * 2 * k < 14000)
    def zap(a, b, s):                                               # a ruler let go over the edge of a table
        f = slide(55, 210, s, 1.4) * (max(a, b) / 1500) ** 0.25; return np.sin(TAU * wave_of(f) + 1.8 * np.sin(TAU * wave_of(f))) * env(N(s), 0.001, s / 3.5) + 0.5 * noise(N(s), 1800, 8000) * env(N(s), 0.0005, 0.008)
    def blow(s, w): n = N(s); return mix(noise(n, 300, 5200 / w) * env(n, 0.0008, s / 16), np.sin(TAU * 190 / w * t(s)) * env(n, 0.001, s / 9), *(at(0.05 + 0.055 * i, noise(N(.05), 900, 6000) * env(N(.05), 0.0005, 0.008) * 0.55 ** (i + 1)) for i in range(int(s / 0.09))))
    def engine(f, n):                                               # teeth of two wheels, one twice as fast
        x = np.arange(n) / SR; a = np.exp(-((x * f / 2) % 1) * 9); b = np.exp(-((x * f + 0.35) % 1) * 12)
        return a * np.sin(TAU * f * 14 * x) + 0.6 * b * np.sin(TAU * f * 23 * x) + 0.5 * a * noise(n, 900, 7000) + 0.35 * np.sin(TAU * f * x)
    def hum(f, n): x = np.arange(n) / SR; return noise(n, 1500, 7500) * (0.35 + 0.65 * np.abs(np.sin(TAU * 3 * np.arange(n) / n))) + 0.5 * np.sin(TAU * f * 2 * x)

class Arcade:
    """Four voices and no more, as on an old games machine."""
    def tone(f, s): return steps(square(f, N(s), 0.25) * env(N(s), 0.0001, s / 3), 8)
    def zap(a, b, s): return steps(np.sign(np.sin(TAU * wave_of(np.repeat(slide(a, b, s, 0.5)[::400], 400)[:N(s)]))) * env(N(s), 0.0001, s / 3), 8)
    def blow(s, w): n = N(s); return steps(np.sign(held(noise(n, 20, 9000), int(6 * w + 3))) * env(n, 0.0001, s / 5), 8) + 0.5 * Arcade.zap(300 / w, 40, s)
    def engine(f, n): return steps(0.6 * square(f, n) + 0.5 * square(f / 2, n, 0.25) + 0.25 * held(noise(n, 30, 6000), 8), 10)
    def hum(f, n): return steps(square(f, n, 0.25) * (0.7 + 0.3 * square(8 * SR / n, n)) , 8)

class Toxic:
    """Bubbles, steam, chains and something far away."""
    def tone(f, s): x = t(s); return np.sin(TAU * f * x + 3 * np.exp(-x / (s / 6)) * np.sin(TAU * f * 1.41 * x)) * env(N(s), 0.002, s / 3)
    def zap(a, b, s): n = N(s); return mix(noise(n, 1800, 10000) * np.sin(np.pi * np.linspace(0, 1, n) ** 0.35) * 0.7, *(at(0.03 + 0.07 * i, sweep(260 + 90 * i, 900 + 160 * i, 0.06) * env(N(.06), 0.004, 0.02)) for i in range(int((s - 0.09) / 0.07))))
    def blow(s, w): n = N(s); return dirt(mix(noise(n, 40, 1500 / w) * env(n, 0.002, s / 6), sweep(210, 30, s, 0.5) * env(n, 0.001, s / 5), *(at(0.02 + 0.04 * i, sum(np.sin(TAU * f * (1 + 0.07 * i) * t(.12)) for f in (930, 1710, 2890)) * env(N(.12), 0.0008, 0.018) * 0.22) for i in range(int(s / 0.09)))), 1.8)
    def engine(f, n): x = np.arange(n) / SR; m = np.sin(TAU * f / 2 * x); return dirt(np.sin(TAU * f * x + 3.2 * m) + 0.6 * np.sin(TAU * f * 3 * x + 2 * m), 1.6) + 0.35 * noise(n, 900, 6000) * (0.5 + 0.5 * m) ** 2
    def hum(f, n): x = np.arange(n) / n; return noise(n, 700, 6000) * (0.3 + 0.3 * np.sin(TAU * 2 * x)) + np.sin(TAU * f * np.arange(n) / SR + 3 * np.sin(TAU * 6 * x)) * (0.6 + 0.4 * np.sin(TAU * 7 * x))


# ---- one list of effects for all of them ----

def effects(T):
    n, z, b = T.tone, T.zap, T.blow; still = lambda x: fade(x, 0.012)
    chirp = lambda f, k: loop(f, 1.0, lambda g, m: T.hum(g, m) * (1 + 0.6 * np.sin(TAU * k * np.arange(m) / m)))
    e = {
        'engine_truck': (loop(13, 1.0, lambda f, m: T.engine(f * 4, m)), .55), 'engine_muscle': (loop(17, 1.0, lambda f, m: T.engine(f * 4, m)), .55), 'engine_other': (loop(23, 1.0, lambda f, m: T.engine(f * 4, m)), .50),
        'count': (n(hz(12), .30), .6), 'go': (mix(n(hz(24), .7), n(hz(31), .7) * .5), .7),
        'lap': (n(hz(24), .6), .45), 'last_lap': (mix(n(hz(26), 1.2), at(.16, n(hz(26), 1.0)), at(.32, n(hz(31), 1.0))), .6),
        'shot_starter': (z(1200, 300, .22), .65), 'shot_short': (mix(b(.35, 1.0), z(900, 200, .3) * .5), .8), 'shot_long': (mix(b(.7, 1.4), z(2400, 200, .55) * .5), .9),
        'fired_long': (z(3000, 240, .5), .7), 'fired_area': (mix(b(.9, 1.3), z(700, 80, .85) * .7), .85),
        'charge': (cat(*(n(hz(h * 1.5), 3.0 / 24) * (.3 + .03 * h) for h in range(24))), .40),
        'mine_laid': (mix(n(hz(5), .12), at(.12, n(hz(-2), .16))), .55), 'mine_hit': (b(.6, 1.2), .9),
        'hold_medium': (loop(22, .5, lambda f, m: T.hum(f * 6, m) * np.maximum(0, np.sin(TAU * f * np.arange(m) / SR)) ** 2), .55),
        'hold_shield': (loop(110, 1.0, T.hum), .40), 'hold_boost': (loop(60, 1.0, lambda f, m: T.engine(f, m) + noise(m, 300, 4500) * .8), .60),
        'hold_tractor': (chirp(80, 4), .45), 'hold_scrambler': (loop(50, 1.0, lambda f, m: T.hum(f * 3, m) * (np.abs(noise(m, 1, 18)) ** 1.2) * 2), .45),
        'hold_brake': (loop(350, .5, lambda f, m: noise(m, 700, 2600) * .7 + T.hum(f, m) * .6), .35),
        'hit': (b(.25, .8), .65), 'knockout': (mix(b(1.1, 1.6), at(.12, b(.8, 1.0)) * .5), .95), 'strip': (mix(z(500, 3000, .8), b(.4, .8) * .6), .8),
        'not_ready': (cat(n(hz(-3), .06), n(hz(-7), .09)), .45), 'off_track': (mix(b(.4, .9) * .6, at(.3, n(hz(2), .3))), .6), 'back_in': (mix(n(hz(5), .2), at(.12, n(hz(12), .33))), .5),
        'won': (mix(n(hz(0), .3), at(.18, n(hz(4), .3)), at(.36, n(hz(7), .3)), *(at(.54, n(hz(h), 1.4)) for h in (0, 7, 12, 16))), .75),
        'lost': (mix(n(hz(3), .4), at(.28, n(hz(0), .4)), at(.56, n(hz(-5), .4)), at(.84, n(hz(-9), 1.2)), at(.84, n(hz(-21), 1.2))), .6),
        'coin': (mix(n(hz(31), .5), at(.07, n(hz(38), .5))), .5), 'level': (mix(*(at(.09 * i, n(hz(h + 12), .5)) for i, h in enumerate((0, 4, 7, 12, 16)))), .6),
        'crash': (mix(b(.55, 1.0), at(.04, b(.35, .6)) * .7, z(1500, 260, .3) * .35), .9),                 # last, so the others keep their noise
    }
    if T is Toxic:                                                  # the siren
        s = 1.32; e['last_lap'] = (np.sin(TAU * wave_of(560 + 190 * np.sin(TAU * 1.5 * t(s) - 1.5)) + 0.8 * np.sin(TAU * 2 * wave_of(560 + 190 * np.sin(TAU * 1.5 * t(s) - 1.5)))) * np.sin(np.pi * np.linspace(0, 1, N(s))) ** .5, .6)
    return {k: (x if k.startswith(('engine', 'hold')) else still(x), p) for k, (x, p) in e.items()}


THEMES = {'neon': Neon, 'dust': Dust, 'blueprint': Blueprint, 'arcade': Arcade, 'toxic': Toxic}

if __name__ == '__main__':
    a = argparse.ArgumentParser(); a.add_argument('themes', nargs='*'); a.add_argument('--out', default=M.OUT); a = a.parse_args()
    bad = []; total = 0
    for name in a.themes or THEMES:
        M.rng = np.random.default_rng(2026 + list(THEMES).index(name)); folder = os.path.join(a.out, name); os.makedirs(folder, exist_ok=True); told = []
        for k, (x, peak) in effects(THEMES[name]).items():
            x = x - x.mean(); x = x / np.abs(x).max() * peak
            # As loud to the ear as the first theme's sound, not just as high a peak.
            with wave.open(os.path.join(M.OUT, k + '.wav')) as w: o = np.frombuffer(w.readframes(w.getnframes()), '<i2') / 32767
            loud = lambda y: np.sqrt(np.convolve(y * y, np.ones(1600) / 1600, 'same').max())
            y = x
            for push in (0, 1.5, 2.5, 4, 6, 9, 14, 20):             # short ticks run out of height first, so they are pressed flatter until they carry as far
                x = np.tanh(y / np.abs(y).max() * push) if push else y
                x = x * np.clip(loud(o) / loud(x), 0.25, 0.97 / np.abs(x).max())
                if loud(x) > 0.9 * loud(o): break
            if k.startswith(('engine', 'hold')) and name != 'arcade' and abs(x[0] - x[-1]) > np.abs(np.diff(x)).max() * 1.05: bad.append(f'{name}/{k} clicks where it repeats')
            if abs(len(x) - len(o)) / SR > 0.35: bad.append(f'{name}/{k} is {len(x) / SR:.2f} s instead of {len(o) / SR:.2f} s')
            with wave.open(os.path.join(folder, k + '.wav'), 'wb') as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x * 32767).astype('<i2').tobytes())
            told.append(loud(x) / loud(o)); total += 2 * len(x)
        print(f'{name:10} {len(told)} sounds, loudness against the first theme {min(told):.2f} to {max(told):.2f}')
    print(f'{total / 1e6:.1f} MB'); sys.exit('\n'.join(bad) or 0)
