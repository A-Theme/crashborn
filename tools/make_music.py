"""Makes the music: ten styles, each with a tune for the menus, one for races and one for battles. Every tune was written for this game,
every instrument is worked out from sine waves and noise. Nothing is recorded, bought or taken from anywhere.

    python tools/make_music.py [part of a name ...]          e.g. "jazz" or "ska_race"

Writes app/src/main/assets/sounds/music_<style>_<where>.wav. Needs numpy. The tunes are built on a circle, so they repeat without a click.
"""
import os, sys, zlib
from concurrent.futures import ProcessPoolExecutor
import numpy as np
import make_sounds as M
from make_sounds import SR, TAU, env, sweep, saw, dirt, fade, mix

STYLES = ('metal', 'rock', 'jazz', 'classical', 'hiphop', 'ska', 'lofi', 'dubstep', 'house', 'dnb')


# ---- instruments: (hertz, samples the note is held) -> sound, which may ring on ----

def held(m, rise, fall, more):
    """Loudness of a note that is held and then let go."""
    n = m + int(more * SR); e = np.minimum(1, np.arange(n) / SR / rise); e[m:] *= np.exp(-np.arange(n - m) / SR / fall); e[-200:] *= np.linspace(1, 0, 200)
    return n, e

def partials(f, n, parts, soft=0.0):
    """@param parts (times the note, loudness, seconds to fall to a third)"""
    x = np.arange(n) / SR
    return sum(a * np.sin(TAU * f * k * x + k) * np.exp(-x / d) for k, a, d in parts if f * k < 11000)

def piano(f, m):
    n, e = held(m, 0.002, 0.10, 0.35); long = 1.5 * (200 / f) ** 0.4
    return e * (partials(f, n, [(k * (1 + 0.0004 * k * k), 1 / k ** 1.25, long / (1 + 0.45 * k)) for k in range(1, 12)]) + 0.10 * M.noise(n, 400, 3000) * env(n, 0.001, 0.006))

def epiano(f, m):
    n, e = held(m, 0.004, 0.14, 0.4); x = np.arange(n) / SR
    y = np.sin(TAU * f * x + 1.5 * np.exp(-x / 0.5) * np.sin(TAU * f * x)) * np.exp(-x / 1.6) + 0.12 * np.sin(TAU * f * 7 * x) * np.exp(-x / 0.09)
    return e * y * (1 + 0.18 * np.sin(TAU * 5.1 * x))

def organ(f, m):
    n, e = held(m, 0.006, 0.02, 0.08); x = np.arange(n) / SR; w = x + 0.00025 * np.sin(TAU * 6.3 * x)
    return e * sum(a * np.sin(TAU * f * k * w + k) for k, a in ((0.5, .5), (1, 1), (1.5, .45), (2, .7), (3, .4), (4, .35), (6, .15), (8, .18)))

def strings(f, m, rise=0.05):
    n, e = held(m, rise, 0.09, 0.3); x = np.arange(n) / SR; y = 0
    for i, d in enumerate((0.995, 0.9985, 1.0015, 1.0052)):
        w = x + 0.0006 * np.sin(TAU * (5.3 + 0.4 * i) * x + i) * np.minimum(1, x / 0.3) / 3
        y = y + sum(np.sin(TAU * f * d * k * w + i * k) / k ** 1.15 for k in range(1, 15) if f * k < 7500)
    return e * y * 0.4

def spiccato(f, m): return strings(f, min(m, int(0.085 * SR)), 0.008) * 1.25

def brass(f, m):
    n, e = held(m, 0.025, 0.05, 0.15); x = np.arange(n) / SR; w = x + 0.0005 * np.sin(TAU * 5.6 * x) * np.minimum(1, np.maximum(0, x - 0.18) / 0.2) / 2
    open_ = np.clip(e, 0, 1) * (0.72 + 0.28 * np.exp(-x / 0.12))       # the louder a horn, the brighter
    return e * sum(np.sin(TAU * f * d * k * w + k) / k ** 0.75 * open_ ** (0.55 * k) for d in (0.998, 1.003) for k in range(1, 16) if f * k < 8000) * 0.5

def sax(f, m):
    n, e = held(m, 0.022, 0.05, 0.12); x = np.arange(n) / SR; w = x + 0.0009 * np.sin(TAU * 5.2 * x) * np.minimum(1, np.maximum(0, x - 0.12) / 0.2) / 2
    y = sum(a * np.sin(TAU * f * k * w + 1.7 * k) for k, a in ((1, .8), (2, 1), (3, .75), (4, .5), (5, .42), (6, .25), (7, .2), (8, .12), (10, .07)) if f * k < 8000)
    return e * (dirt(y * 0.4, 1.5) + 0.03 * M.noise(n, 1500, 6000))

def vibes(f, m):
    n, e = held(m, 0.002, 0.35, 0.7); x = np.arange(n) / SR
    return e * partials(f, n, [(1, 1, 1.3), (3.99, .35, .35), (9.6, .12, .08)]) * (1 + 0.3 * np.sin(TAU * 5.5 * x))

def pluck(f, m):
    n, e = held(m, 0.001, 0.12, 0.3); return e * string(f, n, 3.2)

def skank(f, m):
    m = min(m, int(0.075 * SR)); n, e = held(m, 0.001, 0.02, 0.08); return e * string(f, n, 7) * 1.2

def upright(f, m):
    n, e = held(m, 0.006, 0.05, 0.15); x = np.arange(n) / SR
    y = sum(a * np.sin(TAU * f * k * x + 0.4 * k) * np.exp(-x / d) for k, a, d in ((1, 1, .8), (2, .8, .5), (3, .55, .3), (4, .32, .2), (5, .2, .14), (6, .12, .1)))
    return e * (dirt(y * 0.6, 1.2) + 0.12 * M.noise(n, 500, 2500) * env(n, 0.001, 0.008))

def bassgit(f, m):
    n, e = held(m, 0.003, 0.03, 0.1); return e * dirt(string(f, n, 2.6) * 0.8, 1.6)

def sub(f, m):                                                     # a phone cannot play the deep note itself, so the dirt has to tell
    n, e = held(m, 0.002, 0.06, 0.15); x = np.arange(n) / SR
    return e * dirt(np.sin(TAU * (f * x + 2.2 * (1 - np.exp(-x / 0.03)))) * np.exp(-x / 0.9), 3.2)

def bell(f, m):
    n, e = held(m, 0.001, 0.25, 0.5); return e * partials(f, n, [(1, 1, .6), (2, .4, .35), (3.01, .3, .2), (5.4, .15, .1)])

def timpani(f, m):
    n = int(0.9 * SR); return np.minimum(1, np.arange(n) / 90) * fade(partials(f, n, [(1, 1, .4), (1.5, .7, .3), (1.98, .5, .22), (2.44, .3, .15), (3.9, .2, .06)]) + 0.35 * M.noise(n, 80, 900) * env(n, 0.001, 0.02))

def wobble(hz, bite):
    """A bass whose brightness swings [hz] times a second."""
    def play(f, m):
        n, e = held(m, 0.004, 0.02, 0.05); x = np.arange(n) / SR
        cut = 180 + bite * (0.5 - 0.5 * np.cos(TAU * hz * x)) ** 1.6
        y = sum(np.sin(TAU * f * d * k * x + k) / k ** 0.8 / (1 + (f * k / cut) ** 4) for d in (0.996, 1.004) for k in range(1, 44) if f * k < 4200)
        return e * dirt(y * 0.8, 2.6)
    return play

def growl(f, m):
    n, e = held(m, 0.003, 0.02, 0.05); x = np.arange(n) / SR
    y = np.sin(TAU * f * x + (2.5 + 2.2 * np.sin(TAU * 9.3 * x)) * np.sin(TAU * 2 * f * x) + 1.4 * np.sin(TAU * 3.01 * f * x))
    return e * dirt(y, 2.4)

def reese(f, m):
    n, e = held(m, 0.006, 0.03, 0.08); x = np.arange(n) / SR; cut = 700 + 350 * np.sin(TAU * 0.9 * x)
    return e * dirt(sum(np.sin(TAU * f * d * k * x + 3 * k * d) / k / (1 + (f * k / cut) ** 4) for d in (0.988, 1.0, 1.013) for k in range(1, 30)) * 0.5, 2.2)

def stab(f, m):                                                    # many saws, slightly apart
    n, e = held(m, 0.004, 0.05, 0.15); x = np.arange(n) / SR
    return e * sum(np.sin(TAU * f * d * k * x + 7 * d * k) / k ** 1.05 for d in (0.990, 0.995, 1.0, 1.006, 1.011) for k in range(1, 18) if f * k < 9000) * 0.3

def hoover(f, m):                                                  # the same, sliding up into the note
    n, e = held(m, 0.012, 0.06, 0.15); x = np.arange(n) / SR; w = np.cumsum(1 - 0.22 * np.exp(-x / 0.045) + 0.006 * np.sin(TAU * 5.5 * x)) / SR
    return e * dirt(sum(np.sin(TAU * f * d * k * w + 5 * d * k) / k for d in (0.5, 0.993, 1.0, 1.008) for k in range(1, 16) if f * k < 8000) * 0.45, 1.4)

def donk(f, m):
    n = int(0.16 * SR); x = np.arange(n) / SR
    return fade(np.sin(TAU * f * x + 3.2 * np.exp(-x / 0.025) * np.sin(TAU * f * 1.5 * x)) * env(n, 0.001, 0.035))

BAND = dict(wob8=wobble(4.67, 1700), wob12=wobble(7.0, 2200), wob16=wobble(9.33, 2600), growl=growl, reese=reese, stab=stab, hoover=hoover, donk=donk, piano=piano, epiano=epiano, organ=organ, strings=strings, spiccato=spiccato, brass=brass, sax=sax, vibes=vibes, pluck=pluck, skank=skank, upright=upright, bassgit=bassgit, sub=sub, bell=bell, timpani=timpani)


# ---- drums ----

def drums(kind):
    s = lambda sec: int(sec * SR); no = lambda sec, lo, hi, rise, half: M.noise(s(sec), lo, hi) * env(s(sec), rise, half)
    metal = lambda sec, half, hi: (sum(np.sin(TAU * f * np.arange(s(sec)) / SR + f) for f in (2093, 2741, 3389, 4127, 5231, 6011)) * 0.12 + M.noise(s(sec), 4000, hi)) * env(s(sec), 0.001, half)
    soft = {'jazz': 1, 'reggae': 1}.get(kind, 0)
    kit = {'h': (no(.05, 7000, 14000, .0005, .010), .20), 'o': (no(.28, 5500, 14000, .0005, .06), .18), 'c': (no(1.6, 2600, 13000, .001, .33), .24),
           'r': (metal(.5, .11, 12000), .20), 't': (sweep(180, 80, .3, .5) * env(s(.3), .001, .07), .75), 'g': (no(.09, 1200, 7000, .002, .014), .22),
           'k': (mix(sweep(170, 50, .28, .3) * env(s(.28), .001, .06), no(.01, 1500, 6000, .0005, .003) * .35), .9),
           's': (dirt(mix(no(.24, 800, 9000, .0008, .032), sweep(280, 180, .14, .5) * env(s(.14), .0008, .028) * .8), 1.5), .62),
           'x': (mix(np.sin(TAU * 1750 * np.arange(s(.06)) / SR) * env(s(.06), .0005, .008), no(.05, 1800, 6000, .0005, .006)), .45)}
    if kind == 'jazz': kit['k'] = (sweep(110, 60, .22, .4) * env(s(.22), .003, .05), .5); kit['s'] = (no(.22, 1500, 9000, .012, .045), .32); kit['h'] = (no(.05, 6000, 13000, .001, .012), .26)
    if kind == 'hiphop':
        kit['k'] = (dirt(mix(sweep(190, 44, .42, .22) * env(s(.42), .001, .10), no(.012, 1200, 5000, .0005, .004) * .5), 1.8), 1.0)
        kit['s'] = (dirt(mix(no(.3, 900, 8000, .0008, .040), sweep(240, 170, .15, .5) * env(s(.15), .001, .03) * .7, np.concatenate([np.zeros(s(.011)), no(.2, 1100, 6000, .0005, .025) * .6])), 1.8), .78)
    if kind == 'house':
        kit['k'] = (dirt(mix(sweep(260, 50, .34, .18) * env(s(.34), .001, .075), no(.008, 2000, 7000, .0005, .003) * .5), 2.0), 1.0)
        kit['s'] = (mix(*(np.concatenate([np.zeros(s(d)), no(.16, 1000, 8000, .0005, h) * v]) for d, h, v in ((0, .006, .7), (.011, .006, .7), (.022, .030, 1)))), .50); kit['o'] = (no(.2, 6000, 14000, .001, .05), .30)
    if kind in ('dubstep', 'dnb'):
        kit['k'] = (dirt(mix(sweep(230, 52, .26, .2) * env(s(.26), .001, .06), no(.01, 1500, 6000, .0005, .003) * .6), 1.9), 1.0)
        kit['s'] = (dirt(mix(no(.3, 900, 9500, .0006, .034 if kind == 'dnb' else .055), sweep(330, 200, .16, .4) * env(s(.16), .0008, .035) * 1.0), 1.9), .85)
        kit['g'] = (kit['s'][0][:s(.09)] * np.linspace(1, 0, s(.09)), .22)
    if kind == 'ska': kit['s'] = (dirt(mix(no(.18, 1200, 10000, .0006, .024), sweep(420, 290, .12, .5) * env(s(.12), .0006, .024) * .9), 1.5), .62)
    if kind == 'classical': kit['s'] = (no(.14, 1500, 9000, .001, .022), .26); kit['c'] = (no(1.8, 2200, 12000, .02, .40), .26)
    return kit


# ---- metal and rock ----

def band(x, low, high, steep=4):                                   # filters a whole loop on a circle, so it still repeats without a click
    f = np.fft.rfft(x); hz = np.fft.rfftfreq(len(x), 1 / SR)
    return np.fft.irfft(f / (1 + (hz / high) ** steep) * (1 - 1 / (1 + (hz / low) ** steep)), len(x))


def string(f, n, damp):
    """A struck string: high overtones die first. A hand on the bridge (a big damp) turns the ring into a chug."""
    x = np.arange(n) / SR; ks = np.arange(1, 25)
    return sum(np.sin(TAU * f * k * (1 + 0.00012 * k * k) * x + k) / k ** 0.8 * np.exp(-x * damp * (1 + 0.09 * k)) for k in ks if f * k < 5000)


def heavy(bpm, bars, low, parts, drive, lead_vol, hard):
    """Loud guitars, bass and drums. @param low the lowest string, in hertz @param parts (riff, drums, lead) for each bar in turn.
    riff: 16 steps. A number is a short chug that many half tones up, with ! it rings on through every - after it, a dot is silence.
    drums: k kick, s snare, h hat, o open hat, c crash, t tom, several per step split by |. lead: like the riff, one note.
    @param hard metal rather than rock: louder drums, more bite, and everything gives way to the kick"""
    step = 60 / bpm / 4; n = int(round(bars * 16 * step * SR))
    guitars = [np.zeros(n), np.zeros(n)]; bass, beat, tune, duck = np.zeros(n), np.zeros(n), np.zeros(n), np.ones(n)
    def put(bus, at, x, vol=1.0): np.add.at(bus, (int(round(at * step * SR)) + np.arange(len(x))) % n, x * vol)
    m = int(0.30 * SR); kick = mix(sweep(210, 48, 0.30, 0.22) * env(m, 0.001, 0.055), M.noise(int(0.012 * SR), 1800, 7000) * env(int(0.012 * SR), 0.0005, 0.003) * 0.7)
    m = int(0.42 * SR); snare = dirt(mix(M.noise(m, 700, 9000) * (env(m, 0.0008, 0.030) + 0.16 * env(m, 0.004, 0.11)), sweep(330, 185, 0.16, 0.5) * env(int(0.16 * SR), 0.0008, 0.030) * 0.9), 1.9)
    m = int(0.05 * SR); hat = M.noise(m, 6500, 14000) * env(m, 0.0005, 0.010)
    m = int(0.30 * SR); open_hat = M.noise(m, 5000, 14000) * env(m, 0.0005, 0.07)
    m = int(1.6 * SR); crash = M.noise(m, 2600, 13000) * env(m, 0.001, 0.33)
    m = int(0.30 * SR); tom = sweep(190, 78, 0.30, 0.5) * env(m, 0.001, 0.07)
    kit = {'k': (kick, 1.0), 's': (snare, 0.85 if hard else 0.68), 'h': (hat, 0.15), 'o': (open_hat, 0.15), 'c': (crash, 0.30 if hard else 0.22), 't': (tom, 0.7)}
    dip = 1 - (0.45 if hard else 0.35) * env(int(0.13 * SR), 0.004, 0.035)
    def notes(line):
        """(step, half tones, rings, steps long)"""
        w = line.split(); assert len(w) == 16, line
        for i, c in enumerate(w):
            if c in '.-': continue
            k = 1
            while i + k < 16 and w[i + k] == '-': k += 1
            yield i, int(c.rstrip('!')), c.endswith('!'), k
    for b in range(bars):
        riff, drums, lead = parts[b % len(parts)]
        for i, h, rings, k in notes(riff):
            f = low * 2 ** (h / 12); m = int((k if rings else 0.92) * step * SR)
            for g, off in zip(guitars, (0.9975, 1.0028)):          # played twice, never quite alike
                x = sum(string(f * r * off, m, 1.6 if rings else 17) * v for r, v in ((1, 1), (1.4983, 0.75), (2, 0.55)))
                put(g, b * 16 + i, fade(x * env(m, 0.0012, 9), min(0.006, m / SR / 3)))
            put(bass, b * 16 + i, fade(dirt(saw(f / 2, m, 9), 2.2) * env(m, 0.002, 1.2 if rings else 0.09), min(0.006, m / SR / 3)))
        for i, h, rings, k in notes(lead) if lead else ():
            f = low * 4 * 2 ** (h / 12); m = int((k + 0.25) * step * SR); x = np.arange(m) / SR
            wobble = np.cumsum(1 + 0.006 * np.sin(TAU * 6.2 * x) * np.minimum(1, x / 0.25)) / SR
            y = sum(np.sin(TAU * f * d * q * wobble) / q for d in (0.996, 1.004) for q in range(1, 9))
            for echo, v in ((0, 1), (3, 0.28), (6, 0.12)): put(tune, b * 16 + i + echo, fade(dirt(y * 0.5, 2) * env(m, 0.004, 0.5), 0.02), v)
        for i, w in enumerate(drums.split()):
            for c in w.replace('.', ''): put(beat, b * 16 + i, *kit[c])
            if 'k' in w: j = (int(round((b * 16 + i) * step * SR)) + np.arange(len(dip))) % n; duck[j] = np.minimum(duck[j], dip)
        assert len(drums.split()) == 16, drums
    # Overdriven, then through a speaker box: no rumble, no fizz, and a bite where a phone is loudest.
    wall = sum(band(np.tanh(band(g, 90, 6000) * drive), 95, 4300 if hard else 3500) for g in guitars)
    wall += (0.55 if hard else 0.35) * band(wall, 1500, 3400)
    out = duck * ((0.45 if hard else 0.39) * wall / np.abs(wall).max() + 0.42 * band(bass, 40, 1400) + lead_vol * band(tune, 300, 6500)) + 0.62 * beat
    return np.tanh(out / np.abs(out).max() * (2.1 if hard else 1.5))


# ---- one tune ----

def tune(bpm, chords, parts, kit=None, beats=(), kit_vol=1.0, swing=0.0, swing16=0.0, key=130.81, pump=0.0, warm=0):
    """@param chords one per bar: (root, notes), in half tones above [key] @param parts (instrument, loudness, bars in turn[, half tones up])
    A bar has 16 steps. C is the whole chord, cN its Nth note, rN is N above the root, nN is N above the root of the next bar, a plain number counts
    from the key. - holds the note, . is a rest, a/b strikes two at once. Drums: one letter each, H three quick hats.
    @param pump how far everything steps back for each kick @param warm cuts off the highs above so many hertz and adds the crackle of an old record"""
    step = 60 / bpm / 4; bars = len(chords); n = int(round(bars * 16 * step * SR)); out = np.zeros(n)
    def when(b, s):
        late = swing * {2: 2 / 3, 3: 1 / 3, 1: 1 / 3}.get(s % 4, 0) + (swing16 * 0.33 if s % 2 else 0)
        return (b * 16 + s + late) * step
    def put(sec, x, vol): np.add.at(out, (int(round(sec * SR)) + np.arange(len(x))) % n, x * vol)
    def pitch(w, b):
        (root, c), nxt = chords[b], chords[(b + 1) % bars][0]
        if w == 'C': return list(c)
        if w[0] == 'c': i = int(w[1:]); return [c[i % len(c)] + 12 * (i // len(c))]
        return [root + int(w[1:])] if w[0] == 'r' else [nxt + int(w[1:])] if w[0] == 'n' else [int(w)]
    known = {}
    for part in parts:
        name, vol, lines = part[:3]; up = part[3] if len(part) > 3 else 0
        for b in range(bars):
            w = lines[b % len(lines)].split()
            if not w: continue
            assert len(w) == 16, (name, lines[b % len(lines)], len(w))
            for i, c in enumerate(w):
                if c in '.-': continue
                k = 1
                while i + k < 16 and w[i + k] == '-': k += 1
                m = int((when(b, i + k) if i + k < 16 else (b + 1) * 16 * step) * SR - when(b, i) * SR) - 60
                for h in (h for t in c.split('/') for h in pitch(t, b)):
                    q = (name, h + up, m)
                    if q not in known: known[q] = BAND[name](key * 2 ** ((h + up) / 12), m)
                    put(when(b, i), known[q], vol * (1.0 if i % 4 == 0 else 0.88))
    if pump:
        dip = 1 - pump * env(int(0.22 * SR), 0.004, 0.07); duck = np.ones(n)
        for b in range(bars):
            for i, hits in enumerate(beats[b % len(beats)].split()):
                if 'k' in hits: j = (int(round(when(b, i) * SR)) + np.arange(len(dip))) % n; duck[j] = np.minimum(duck[j], dip)
        out *= duck
    if kit:
        d = drums(kit)
        for b in range(bars):
            w = beats[b % len(beats)].split(); assert len(w) == 16, (beats[b % len(beats)], len(w))
            for i, hits in enumerate(w):
                for c in hits.replace('.', ''):
                    if c == 'H':
                        for j in range(3): put(when(b, i) + j * step / 3, d['h'][0], d['h'][1] * kit_vol * (0.75 + 0.12 * j))
                    else: put(when(b, i), d[c][0], d[c][1] * kit_vol * (1.0 if i % 4 == 0 else 0.85))
    if warm:
        out = band(out, 45, warm); ticks = np.zeros(n); at = M.rng.integers(0, n, int(n / SR * 9)); ticks[at] = M.rng.uniform(-1, 1, len(at)) ** 3
        out = out / np.abs(out).max() + 0.35 * band(ticks, 900, 6000) + 0.006 * M.noise(n, 500, 6000)
    return out


def solo(seed, chords, scale, low, high, busy=0.8, long=0.25):
    """A line that walks: on the beat it picks a note of the chord, in between it steps along the scale. The seed decides, so it is always the same."""
    r = np.random.default_rng(seed); at = (low + high) // 2; lines = []; way = 1
    for root, c in chords:
        w = []
        while len(w) < 16:
            s = len(w)
            if r.random() > busy: w += ['.', '.']; continue
            if s % 4 == 0: near = sorted((abs(x + 12 * o - at - 2 * way), x + 12 * o) for x in c for o in range(-2, 4) if low <= x + 12 * o <= high); at = near[int(r.integers(0, min(2, len(near))))][1]
            else:
                line = [x + 12 * o for o in range(-2, 4) for x in scale if low <= x + 12 * o <= high]; i = min(range(len(line)), key=lambda j: abs(line[j] - at)) + way
                if not 0 <= i < len(line): way = -way; i += 2 * way
                at = line[i]
            if r.random() < 0.2: way = -way
            k = 2 if r.random() > long or s % 4 else 4
            w += [str(at)] + ['-'] * (k - 1)
        lines.append(' '.join(w[:16]))
    return lines


# ---- the tunes ----

def loud_ones(where, hard):
    """Metal and rock share their riffs. Metal is faster, dirtier and has the double kick."""
    pick = lambda a, b: a if hard else b
    if where == 'menu':
        stomp, stomp2 = pick('kc . h . s . h k k . h . s . h .', 'kc . h . s . h . k . h . s . h .'), pick('k . h . s . h k k k h . s . s s', 'k . h . s . h k k . h . s . s .')
        r1, r2 = '0 . 0 0 3! - - . 0 . 0 0 1! - - .', '0 . 0 0 6! - - . 5! - 3! - 1! - - -'
        slow = '12! - - - 10! - - - 8! - - - 7! - - -'
        return heavy(pick(104, 100), 8, 73.42, [(r1, stomp, ''), (r2, stomp2, ''), (r1, stomp, ''), (r2, stomp2, ''), (r1, stomp, slow), (r2, stomp2, '6! - - - - - 5! - 3! - - - 1! - - -'), (r1, stomp, slow),
                                                ('0! - - - - - - - 1! - - - 1 1 1 1', 'kc . h . s . h . k k k k s s s s', '12! - - - - - - - 13! - - - - - - -')], pick(5.0, 2.4), 0.16, hard)
    if where == 'race':
        gallop, roll = pick('kc . kh k s . kh k k . kh k s . kh k', 'kc . h k s . h . k . h k s . h .'), pick('k k kh k sk k kh k k k kh k sk k s s', 'k . h k s . h k k . h k s . s s')
        a1, a2, a3 = '0 0 0 0 3! - 0 0 0 0 5! - 3! - 1! -', '0 0 0 0 3! - 0 0 6! - 5! - 3! - 1! -', '0 0 0 0 0 0 7! - 0 0 0 0 8! - 7! -'
        c1, c2, c3, c4 = '0! - - 0 0! - 0 0 0! - - 0 0! - 0 0', '-4! - - -4 -4! - -4 -4 -4! - - -4 -4! - -4 -4', '-2! - - -2 -2! - -2 -2 -2! - - -2 -2! - -2 -2', '1! - - 1 1! - 1 1 3! - - 3 1 1 1 1'
        return heavy(pick(174, 162), 16, 82.41, [(a1, gallop, ''), (a1, roll, ''), (a2, gallop, ''), (a3, roll, ''), (a1, gallop, ''), (a1, roll, ''), (a2, gallop, ''), (a3, pick('k k k k s . k k s . k k s s s s', 'k . k . s . k . s . k . s s s s'), ''),
                                                 (c1, gallop, '12! - - - 15! - - - 14! - - - 12! - - -'), (c2, roll, '15! - - - - - 14! - 12! - - - 10! - - -'), (c3, gallop, '10! - - - 14! - - - 17! - - - 14! - - -'), (c4, roll, '13! - - - 12! - 13! - 15! - - - 13! - - -'),
                                                 (c1, gallop, '19! - - - 15! - - - 14! - - - 12! - - -'), (c2, roll, '20! - - - - - 19! - 15! - - - 12! - - -'), (c3, gallop, '22! - - - 19! - - - 17! - - - 14! - - -'),
                                                 ('1! - - - 1 1 1 1 1 . 1 . 1 1 1 1', pick('kc . . . k k k k s . s . s s s s', 'kc . . . k . k . s . s . s s s s'), '13! - - - - - - - 13! - - - - - - -')], pick(6.5, 3.0), 0.17, hard)
    chug, fall = pick('kc . k k s . k . k . k k s . k .', 'kc . h k s . h . k . h k s . h .'), pick('kc . h k h . h k s . h k h k h .', 'kc . h . h . h k s . h . h k h .')
    b1, b2 = '0 . 0 0 . 0 1! - 0 . 0 0 6! - 5! -', '0 . 0 0 . 0 1! - 0 0 0 0 7! - 6! -'
    d1, d2 = '0! - - 0 . 0 . 0 1! - - 0 . 0 0 .', '0! - - 0 . 0 . 0 6! - - - 5! - 1! -'
    siren = '12! - 13! - 12! - 13! - 12! - 13! - 18! - - -'
    return heavy(pick(152, 142), 12, 69.30, [(b1, chug, ''), (b2, chug, ''), (b1, chug, siren), (b2, pick('k k k k s . k k s . k k s s s s', 'k . k k s . h k s . h k s . s s'), '12! - 13! - 12! - 13! - 19! - 18! - 13! - - -'),
                                             (b1, chug, ''), (b2, chug, ''), (b1, chug, siren), ('0 0 0 0 0 0 0 0 1 1 1 1 1 1 1 1', pick('k k k k sk k k k sk k k k s s s s', 'k . k . s . k . s . k . s s s s'), '13! - - - - - - - - - - - - - - -'),
                                             (d1, fall, ''), (d2, fall, '24! - - - - - - - 18! - - - 17! - - -'), (d1, fall, ''), ('0! - - 0 . 0 . 0 1 1 1 1 1 1 1 1', 'kc . h k h . h k s . t . t t s s', '24! - - - - - - - 25! - - - - - - -')], pick(7.5, 3.4), 0.15, hard)


def crunch(f, m):                                                  # one overdriven chord, for the punk side of ska
    n, e = held(m, 0.002, 0.02, 0.08); x = sum(string(f * r, n, 2.2) * v for r, v in ((1, 1), (1.4983, .75), (2, .55)))
    y = np.tanh(x * 2.6); y = np.concatenate([y, np.zeros(400)]); return e * band(y, 110, 3300)[:n]
BAND['crunch'] = crunch


def jazz(where):
    cm9, fm9, dm, g7, cm6 = (0, (3, 7, 10, 14)), (5, (3, 7, 8, 12)), (2, (5, 8, 12, 14)), (-5, (5, 8, 11, 14)), (0, (3, 7, 9, 14))
    ab, bb, eb = (-4, (3, 7, 12, 15)), (-2, (2, 8, 12, 14)), (3, (2, 7, 10, 14))
    walk = ['r0 - - - c1 - - - c2 - - - n-1 - - -', 'r0 - - - c0 - - - c1 - - - n1 - - -']
    minor = (0, 2, 3, 5, 7, 8, 10)
    if where == 'menu':
        return tune(112, [cm9, fm9, cm9, cm9, ab, dm, g7, cm6], [
            ('upright', .60, walk, -12), ('epiano', .13, ['. . . . . . C - - . . . . . . .', 'C - - . . . C - - - . . . . . .']),
            ('vibes', .26, ['. . . . 15 - 19 - 22 - - - 19 - 15 -', '20 - - - 19 - 15 - - - - - . . . .', '. . . . 15 - 19 - 24 - - - 22 - 19 -', '21 - - - - - - - . . . . . . . .',
                            '. . 24 - 22 - 19 - 15 - - - 12 - 15 -', '14 - - - 17 - 20 - 24 - - - . . . .', '23 - - - 20 - 17 - 14 - - - 17 - 14 -', '15 - - - - - - - - - - - . . . .'])],
            'jazz', ['kr . . . rhs . r . r . . . rhs . r .', 'kr . . . rhs . r . kr . . . rhs . r g'], .9, swing=1)
    if where == 'race':
        ch = [cm9, cm9, fm9, fm9, dm, g7, cm6, cm6, fm9, bb, eb, ab, dm, g7, cm6, g7]
        hits = ['C . . . . . C - . . . . . . . .', '. . . . . . . . . . C . . . C -']
        return tune(232, ch, [('upright', .62, walk, -12), ('piano', .16, ['. . C . . . . . C - . . . . . .', '. . . . . . C . . . . . C - . .']), ('sax', .34, solo(11, ch, minor, 10, 31, .88, .2)),
                              ('brass', .075, [''] * 8 + hits * 4, 12)], 'jazz', ['kr . . . rh . r . r . . . rh . r .', 'kr . . . rh . rs . r . s . rh . r .', 'kr . . . rh . r . r . . . rh . r .', 'kr . s . rh . r s kr . s . srh . s s'], 1.25, swing=.7)
    ab7 = (-4, (3, 6, 8, 12)); ch = [cm6, cm6, cm6, cm6, fm9, fm9, cm6, cm6, ab7, g7, cm6, cm6, ab7, g7, cm6, g7]
    riff = 'r0 . r0 . r3 - . r0 . . r5 - r6 - r5 -'
    return tune(186, ch, [('upright', .36, ['r0 - - - r0 - - - r0 - - - c1 - - -', 'r0 - - - r0 - - - c0 - - - n-1 - - -'], -12), ('brass', .20, [riff, riff, riff, 'r0 - - - . . . . . . . . . . . .'], -12),
                          ('brass', .095, ['', '', '', '. . . . . . C . C - - - . . C -', '', '', '', 'C - - . C - - . C . C . C - - -'], 12), ('sax', .30, [''] * 8 + solo(23, ch, minor, 12, 31, .8, .3)[8:])],
                'jazz', ['tk . . t th . tk . t . t . tkh . t .', 'tk . . t th . tk . t . t s ts . t s'], 1.25, swing=.8)


def classical(where):
    am, f, dm, e, g, c, bflat = (0, (0, 3, 7)), (-4, (0, 3, 8)), (5, (0, 5, 8)), (-5, (-1, 2, 7)), (-2, (-2, 2, 5)), (3, (-2, 3, 7)), (1, (1, 5, 8))
    if where == 'menu':
        return tune(88, [am, f, dm, e, am, c, dm, e], [
            ('piano', .30, ['c0 c1 c2 c3 c2 c1 c2 c1 c0 c1 c2 c3 c4 c3 c2 c1']), ('strings', .16, ['r0 - - - - - - - - - - - - - - -'], -12), ('strings', .045, ['C - - - - - - - - - - - - - - -']),
            ('strings', .17, ['12 - - - - - - - 15 - - - 14 - 12 -', '15 - - - - - - - 12 - - - - - - -', '17 - - - - - - - 20 - - - 19 - 17 -', '19 - - - - - - - 14 - - - - - - -',
                              '24 - - - - - 22 - 19 - - - 15 - - -', '19 - - - - - - - 15 - - - - - - -', '17 - - - 15 - - - 20 - - - 17 - - -', '14 - - - - - - - 11 - - - - - - -'])], key=220)
    if where == 'race':
        run = ['c0 c2 c1 c2 c3 c2 c1 c2 c0 c2 c1 c2 c3 c2 c1 c2', 'c3 c2 c1 c0 c1 c2 c3 c2 c3 c4 c3 c2 c1 c2 c3 c2']
        return tune(150, [am, am, f, g, am, c, dm, e, f, g, dm, e], [
            ('spiccato', .20, run, 12), ('spiccato', .26, ['r0 . r0 . r0 . r0 . r0 . r0 . r0 . r0 .'], -12), ('spiccato', .12, ['C . . C . . C . . . C . C . . .']),
            ('strings', .17, ['', '', '', '', '24 - - - - - - - 27 - - - 26 - 24 -', '27 - - - 31 - - - 27 - - - 22 - - -', '29 - - - - - 27 - 24 - - - 20 - - -', '23 - - - 26 - - - 31 - - - 26 - - -',
                              '27 - - - 24 - - - 20 - - - 24 - - -', '26 - - - 22 - - - 29 - - - 26 - - -', '29 - - - 32 - - - 36 - - - 32 - - -', '35 - - - - - - - 31 - - - 26 - - -']),
            ('brass', .13, [''] * 8 + ['r0 - - - - - - - r12 - - - - - - -'] * 4), ('timpani', .5, ['r0 . . . . . . . r0 . . . . . . .', 'r0 . . . . . r0 . r0 . r0 . r0 r0 r0 r0'], -12)],
            'classical', ['c . . . . . . . . . . . . . . .'] + ['. . . . . . . . . . . . . . . .'] * 3, 1, key=220)
    return tune(132, [am, am, bflat, am, f, dm, e, e, am, bflat, dm, e], [
        ('spiccato', .32, ['r0 . r0 r0 r0 . r0 r0 r0 . r0 r0 r0 . r0 .'], -12), ('spiccato', .14, ['C . . . C . . . C . . . C . C .']),
        ('brass', .20, ['12 - - - - - 11 - 12 - - - 15 - - -', '19 - - - - - - - 17 - 15 - 14 - 12 -', '13 - - - - - - - 17 - - - 20 - - -', '19 - - - - - - - - - - - . . . .', '20 - - - - - 19 - 20 - - - 24 - - -', '17 - - - - - - - 20 - - - 17 - - -',
                        '19 - - - 14 - - - 11 - - - 14 - - -', '23 - - - - - - - 19 - - - - - - -', '24 - - - - - 22 - 19 - - - 15 - - -', '20 - - - - - - - 17 - - - 13 - - -', '17 - - - 20 - - - 24 - - - 20 - - -', '23 - - - - - - - - - - - . . . .'], -12),
        ('strings', .10, [''] * 8 + ['C - - - - - - - - - - - - - - -'] * 4, 12), ('timpani', .55, ['r0 . . . r0 . . . r0 . . . r0 . r0 .', 'r0 . . . r0 . . . r0 . r0 . r0 r0 r0 r0'], -12)],
        'classical', ['cs . s s s . s . s . s s s . s .', 's . s s s . s . s s s s s s s s'], 1.1, key=220)


def hiphop(where):
    am9, fj, dm9, e7 = (0, (15, 19, 22, 26)), (-4, (12, 15, 19, 22)), (5, (8, 12, 15, 19)), (-5, (11, 14, 17, 22))
    if where == 'menu':
        return tune(86, [am9, fj, dm9, e7] * 2, [
            ('epiano', .17, ['C - - - - - . . . . C - - - . .', 'C - - - - - . C - - . . C - - -']), ('sub', .36, ['r0 - - . . . r0 - . . r0 - - . r7 .', 'r0 - - . . . r0 - . . r0 - - . n-1 .'], -12),
            ('bell', .13, ['. . . . . . . . 24 - 27 - 26 - 24 -', '. . . . . . . . . . . . . . . .', '. . . . 29 - 27 - 24 - - - 20 - - -', '23 - - - - - - - . . . . . . . .'])],
            'hiphop', ['kh . h . sh . h k h . kh . sh . h .', 'kh . h . sh . h k h k kh . sh . h h'], .85, swing16=1, key=110)
    if where == 'race':
        am, f, e = (0, (12, 15, 19)), (-4, (12, 15, 20)), (-5, (11, 14, 19))
        a, b = 'kh . h . h . H . sh . h k h . H H', 'kh . h h h . h k sh . H . kh . h H'
        return tune(146, [am, am, f, e] * 3, [
            ('sub', .42, ['r0 - - - - - . r0 . . r0 - - - r12 -', 'r0 - - - - - - . r0 - . r0 - . n0 -'], -12), ('strings', .055, ['C - - - - - - - - - - - - - - -']),
            ('bell', .20, ['24 - . 27 - . 26 - 24 - . 19 - . 22 -', '24 - . 27 - . 31 - 29 - . 27 - . 26 -', '24 - . 27 - . 26 - 24 - . 20 - . 19 -', '23 - . 26 - . 23 - 19 - . 20 - . 23 -'], 12),
            ('brass', .10, [''] * 8 + ['C - - . . . . . . . . C - . . .'] * 4)],
            'hiphop', [a, b, a, 'kh . h . h . H . sh . s . s s s s'], .9, key=110)
    am, bf, dm, e = (0, (12, 15, 19)), (1, (13, 17, 20)), (5, (12, 17, 20)), (-5, (11, 14, 19))
    return tune(95, [am, am, bf, e, am, am, dm, e], [
        ('piano', .34, ['12 - . 12 - . 11 - 12 - . 15 - . 14 -', '12 - . 12 - . 11 - 12 - . 7 - . 8 -', '13 - . 13 - . 12 - 13 - . 17 - . 13 -', '11 - . 11 - . 14 - 19 - - - 17 - 14 -']),
        ('sub', .38, ['r0 - - r0 - . . r0 - . r0 - . . . .', 'r0 - - r0 - . . r0 - . r0 - . r0 n-1 -'], -12), ('brass', .15, ['C . . . . . . . . . . . . . . .', '', 'C . . . . . . C . . . . . . . .', 'C - - - - - - - . . . . . . . .']),
        ('strings', .07, ['', '', '', '', '24 - - - - - - - - - - - - - - -', '24 - - - 27 - - - 26 - - - 24 - - -', '29 - - - - - - - 27 - - - 24 - - -', '23 - - - - - - - - - - - - - - -'])],
        'hiphop', ['kh . h k sh . h . h k kh . sh . h k', 'kh . h k sh . h . h k kh . sh . sh s'], 1, swing16=.6, key=110)


def ska(where):
    c, am, f, g, e = (0, (0, 4, 7)), (-3, (0, 4, 9)), (5, (0, 5, 9)), (-5, (-1, 2, 7)), (4, (-1, 4, 8))
    if where == 'menu':
        return tune(76, [am, g, f, g] * 2, [
            ('skank', .34, ['. . . . C . . . . . . . C . . .'], 12), ('organ', .055, ['. . C . . . C . . . C . . . C .'], 12), ('bassgit', .58, ['r0 - - . c1 - . c2 - - . . r0 - c1 -', 'r0 - - . r0 - . c1 - - . c2 - . n-1 -'], -12),
            ('organ', .13, ['. . 12 - 16 - 21 - 19 - - - 16 - . .', '19 - - - 14 - - - . . . . . . . .', '. . 12 - 17 - 21 - 19 - - - 17 - . .', '19 - - - 23 - 19 - 14 - - - . . . .',
                            '. . 21 - 24 - 21 - 19 - - - 16 - . .', '19 - - - 14 - 19 - 23 - - - . . . .', '21 - - - 17 - - - 12 - 17 - 21 - - -', '19 - - - - - - - . . . . . . . .'], 12)],
            'reggae', ['h . h . h . h . kxh . h . h . o .', 'h . h . h . h . kxh . h . h h o .'], 1, swing16=.5)
    lift = '. . C . . . C . . . C . . . C .'
    if where == 'race':
        ch = [c, c, f, g, c, am, f, g, f, f, c, c, f, g, c, g]
        horns = ['12 . 16 . 19 - - . 16 . 19 - - - . .', '21 - 19 - 16 - . . 12 . 14 . 16 - - -', '17 . 21 . 24 - - . 21 . 24 - - - . .', '23 - 21 - 19 - . . 14 . 16 . 19 - - -',
                 '12 . 16 . 19 - - . 16 . 19 - - - . .', '21 - 19 - 16 - . . 12 . 14 . 16 - - -', '17 - - - 21 - - - 24 - - - 21 - - -', '19 - - - 23 - - - 26 - - - - - - -', '', '', '', '',
                 '17 . 17 . 21 . 21 . 24 - - - 21 - . .', '19 . 19 . 23 . 23 . 26 - - - 23 - . .', '24 - - - - - - - 19 - 16 - 19 - - -', '23 - - - 19 - - - 14 - - - 19 - - -']
        return tune(168, ch, [('skank', .40, [lift], 12), ('bassgit', .55, ['r0 - - - c1 - - - c2 - - - n-1 - - -', 'r0 - - - c2 - - - c1 - - - n1 - - -'], -12), ('brass', .15, horns), ('sax', .13, horns, 12),
                              ('organ', .12, [''] * 8 + solo(5, ch, (0, 2, 4, 5, 7, 9, 11), 12, 31, .85, .2)[8:12] + [''] * 4)],
                    'ska', ['kh . o . sh . o . kh . o . sh . o .', 'kh . o . sh . o k kh . o . sh . s s'], 1)
    horns = ['21 . 21 . 24 - 21 - 28 - - - 26 - 24 -', '23 - - - 26 - - - 23 - 19 - 14 - - -', '21 . 21 . 24 - 21 - 29 - - - 28 - 24 -', '23 - - - 28 - - - 32 - 28 - 23 - - -']
    f_low = (-7, f[1]); e_low = (-8, e[1]); punk = 'r0 . r0 . r0 . r0 . r0 . r0 . r0 . r0 .'
    return tune(180, [am, g, f_low, e_low] * 4, [
        ('skank', .42, [lift] * 8 + [''] * 8, 12), ('bassgit', .50, ['r0 - - - r0 - - - r0 - r12 - r7 - n0 -'], -12), ('crunch', .30, [''] * 8 + [punk] * 8),
        ('brass', .16, [''] * 4 + horns + horns + ['r12 - - - - - - - - - - - - - - -'] * 4), ('sax', .13, [''] * 4 + horns + horns + horns, 0)],
        'ska', ['kh . o . sh . o . kh . o . sh . o .'] * 7 + ['kh . s . s . s . s s s s s s s s'] + ['kc . h . sh . h k kh . h . sh . h .', 'kh . h . sh . h k kh . h . sh . h k'] * 4, 1)


def lofi(where):
    fj, em, dm, cj, am, e7 = (-4, (12, 15, 19, 22)), (-5, (10, 14, 17, 19)), (5, (8, 12, 15, 19)), (3, (10, 14, 19, 22)), (0, (10, 14, 15, 19)), (-5, (11, 14, 17, 22))
    lazy = ['kh . h . sh . h . . h kh . sh . h .', 'kh . h . sh . h k . h kh . sh . h h']; keys = ['C - - - - - - . . . C - - - - .', 'C - - - - - C - - - - - . . . .']
    if where == 'menu':
        return tune(76, [fj, em, dm, cj, fj, em, am, am], [('epiano', .20, keys), ('upright', .50, ['r0 - - - - - r0 - . . r7 - - - . .', 'r0 - - - - - r0 - . . r0 - r7 - n-1 -'], -12),
                    ('vibes', .15, ['. . . . . . 24 - 22 - - - 19 - - -', '. . . . . . . . . . . . . . . .', '. . 20 - 19 - - - 15 - - - 12 - - -', '14 - - - - - - - . . . . . . . .',
                                    '. . . . 27 - 26 - 24 - - - 22 - - -', '22 - - - 19 - - - . . . . . . . .', '. . 24 - - - 22 - 19 - 15 - - - - -', ''])], 'hiphop', lazy, .42, swing16=1, key=110, warm=3800)
    if where == 'race':
        return tune(94, [am, dm, fj, e7] * 2, [('piano', .24, ['C - - . . . C - - . . . C - . .', '. . C - - . . . C - - - . . . .']), ('upright', .55, ['r0 - - r0 - . r7 - . . r0 - - - n-1 -'], -12),
                    ('pluck', .24, ['24 - . 22 - . 19 - . . 15 - 19 - . .', '20 - . 19 - . 17 - . . 15 - 12 - . .', '. . 15 - 19 - 22 - 24 - - - 22 - 19 -', '23 - - - 20 - - - 17 - - - . . . .',
                                    '24 - . 22 - . 19 - . . 27 - 24 - . .', '29 - - 27 - - 24 - . . 20 - 17 - . .', '. . 27 - 26 - 24 - 22 - 24 - 19 - - -', '23 - - - - - - - 20 - 17 - 14 - - -'])], 'hiphop', ['kh . h k sh . h . kh . kh . sh . h .', 'kh . h k sh . h k . h kh . sh . h h'], .6, swing16=.9, key=110, warm=4600)
    return tune(84, [am, am, fj, e7, am, dm, fj, e7], [('epiano', .20, ['C - - . . . C - . . . . . . . .', '. . . . C - - - . . C - - - . .']), ('sub', .30, ['r0 - - . . . r0 - . . r0 - - - . .', 'r0 - - . . . r0 - . . r0 - r12 - n-1 -'], -12),
                    ('sax', .15, ['. . 19 - 22 - 24 - - - - - 22 - 19 -', '21 - - - - - - - . . . . . . . .', '. . 19 - 15 - 12 - 15 - - - 19 - - -', '20 - - - 17 - - - 14 - - - . . . .', '. . 24 - 26 - 27 - - - 26 - 24 - 22 -', '24 - - - 20 - - - 17 - - - . . . .', '. . 15 - 19 - 22 - - - 19 - 15 - - -', '17 - - - 14 - - - 11 - - - . . . .'])], 'hiphop', ['kh . h . sh . h k . k h . sh . h .', 'kh . h k sh . h . kh . h k sh . sh h'], .6, swing16=.9, key=110, warm=4200)


def dubstep(where):
    f, db, eb, c = (0, (12, 15, 19)), (-4, (12, 15, 20)), (-2, (10, 14, 17)), (-5, (11, 14, 19)); loop = [f, f, db, c]
    half = ['kh . h . h . h k sh . h . kh . h h', 'kh . h k h . h . sh . h k h . H h']; hold = ['C - - - - - - - - - - - - - - -']
    call = ['24 - . 27 - . 31 - 29 - . 27 - . 24 -', '24 - . 27 - . 31 - 34 - - - 31 - - -', '24 - . 27 - . 32 - 31 - . 27 - . 24 -', '23 - - - 26 - - - 31 - - - 29 - 26 -']
    if where == 'menu':
        return tune(140, loop * 3, [('strings', .07, hold), ('bell', .16, call, 12), ('sub', .30, ['r0 - - - - - - - . . r0 - - - . .'], -12), ('wob8', .22, [''] * 8 + ['r0 - - - - - - - r0 - - - - - r3 -', 'r0 - - - - - - - r0 - - - n0 - - -'] * 2)],
                    'dubstep', [half[0]] * 11 + ['k . k . k . k . s s s s s s s s'], .8, key=87.31, pump=.35)
    if where == 'race':
        return tune(150, loop * 3, [('wob8', .36, ['r0 - - - - - - - . . . . . . . .', '. . . . . . . . r0 - - - - - r3 -']), ('wob16', .36, ['. . . . . . . . r0 - - - r3 - - -', 'r0 - - - . . . . . . . . . . . .']),
                    ('growl', .16, ['', '. . . . r12 - r0 - . . . . . . . .']), ('stab', .10, ['C . . . . . . . . . . . . . . .', '. . . . . . . . C . C . . . . .']), ('bell', .14, [''] * 4 + call * 2, 12), ('sub', .28, ['r0 - - - - - - - r0 - - - - - - -'], -12)],
                    'dubstep', ['kh . h k h . k h sh . h . kh . h k', 'kh . h k h . h . sh . h k kh . H h'], .95, key=87.31, pump=.45)
    gb = (1, (13, 17, 20))
    return tune(142, [f, f, gb, c] * 3, [('growl', .24, ['r0 - r0 . . . r12 - . . . . . . . .', 'r0 - r0 . r0 - . . . . r12 - r0 - r12 .']), ('wob12', .38, ['. . . . . . . . r0 - - - - - - -', '. . . . . . . . r0 - . . . . . .']), ('wob16', .32, ['', '', '. . . . r12 - - - . . . . . . . .', '. . . . . . r0 - - - - - r7 - - -']),
                    ('stab', .13, ['C . . . . . . . . . . . . . . .', '', 'C . . C . . C . . . . . . . . .', 'C - - - - - - - . . . . . . . .']), ('hoover', .10, [''] * 8 + ['24 - - - - - - - 25 - - - 24 - - -', '27 - - - - - - - 24 - - - - - - -', '25 - - - - - - - 29 - - - 25 - - -', '23 - - - - - - - 31 - - - - - - -']), ('sub', .28, ['r0 - - - - - - - r0 - - - - - - -'], -12)],
                    'dubstep', ['kc . h . k . h . s . h . h k k .', 'k . h . k . h k s . h . k . s s', 'k . h k . h k . s . h . h k k .', 'k . k . k . h k s . h . s s s s'], 1, key=87.31, pump=.45)


def house(where):
    am, f, g, em, dm, bf = (0, (12, 15, 19)), (-4, (12, 15, 20)), (-2, (10, 14, 17)), (-5, (10, 14, 19)), (5, (12, 17, 20)), (1, (13, 17, 20)); four = ['kh . o . ksh . o . kh . o . ksh . o .', 'kh . o . ksh . o h kh . o . ksh . oh h']
    if where == 'menu':
        return tune(128, [am, f, g, em] * 2 + [am, f, dm, em], [('piano', .20, ['C . . C . . C . . . C . . C . .', 'C . . C . . C . . C . . C . . .']), ('donk', .55, ['. . r0 . . . r0 . . . r0 . . . r12 .']), ('strings', .05, ['C - - - - - - - - - - - - - - -'], 12),
                    ('stab', .11, [''] * 4 + ['24 - . 27 - . 31 - . . 29 - 27 - . .', '24 - . 27 - . 32 - . . 31 - 27 - . .', '26 - . 29 - . 34 - . . 33 - 29 - . .', '31 - - - 26 - - - 22 - - - . . . .'] * 2)], 'house', four, .9, key=110, pump=.5)
    if where == 'race':
        riff = ['24 . 24 27 . 24 . 31 . 24 . 29 . 27 . 24', '24 . 24 27 . 24 . 32 . 24 . 31 . 27 . 24', '26 . 26 29 . 26 . 34 . 26 . 33 . 29 . 26', '31 . 31 29 . 26 . 31 . 34 . 31 . 29 . 26']
        return tune(152, [am, f, g, em] * 3, [('donk', .62, ['. . r0 . . . r0 . . . r0 . . . r12 .']), ('stab', .16, riff), ('hoover', .13, [''] * 8 + ['24 - - - - - 27 - 24 - - - 31 - - -', '32 - - - - - 31 - 27 - - - 24 - - -', '26 - - - - - 29 - 34 - - - 33 - - -', '31 - - - - - - - 38 - - - 34 - - -']), ('reese', .12, ['r0 - r0 - r0 - r0 - r0 - r0 - r0 - r0 -'])],
                    'house', [four[0]] * 7 + ['ks . s . ks . s . ks s s s ks s s s'] + ['kch . o . ksh . o . kh . o . ksh . o .'] + [four[1]] * 3, 1, key=110, pump=.55)
    return tune(156, [am, am, bf, am] * 2 + [am, bf, dm, em], [('donk', .62, ['. . r0 . . . r0 . . . r0 . . r0 r12 .']), ('hoover', .20, ['12 . 12 . . 12 . 13 . 12 . . 18 - 17 -', '12 . 12 . . 12 . 13 . 12 . . 7 - 10 -', '13 . 13 . . 13 . 17 . 13 . . 20 - 17 -', '12 - - - 24 - - - 12 - - - 10 - 11 -'], 0),
                    ('stab', .13, [''] * 4 + ['C . . . . . C . . . C . . . . .', '. . C . . C . . C . . . C . . .'] * 4, 12), ('reese', .13, ['r0 - r0 - r0 - r0 - r0 - r0 - r0 - r0 -'])],
                    'house', [four[0]] * 3 + ['kh . o . ksh . o . ks . ks . ks s s s'] + [four[1]] * 7 + ['ks . ks . ks . ks . ks s ks s s s s s'], 1.05, key=110, pump=.55)


def dnb(where):
    gm, eb, bb, f, cm, d = (0, (12, 15, 19)), (-4, (12, 15, 20)), (3, (10, 15, 19)), (-2, (10, 14, 17)), (5, (12, 17, 20)), (-5, (11, 14, 18)); ab = (1, (13, 17, 20))
    roll = ['kh . h . sh . h g . g kh . sh . h g', 'kh . h . sh . h g kh . kh . sh g h .', 'kh . h . sh . h g . g kh . sh . h g', 'kh . h k sh . h g . g kh k sh . sh s']
    if where == 'menu':
        nine = [(0, (10, 14, 15, 19)), (-4, (12, 14, 15, 19)), (3, (10, 14, 17, 19)), (-2, (9, 12, 14, 17))]
        return tune(170, [c for c in nine for _ in (0, 1)] * 2, [('epiano', .19, ['C - - - - - - - - - C - - - - -', '. . . . C - - - - - - - . . . .']), ('strings', .045, ['C - - - - - - - - - - - - - - -']), ('sub', .34, ['r0 - - - - - - - - - r0 - - - - -', 'r0 - - - - - r7 - - - - - r12 - n0 -'], -12),
                    ('vibes', .15, ['. . . . 31 - 29 - 26 - - - 24 - - -', '26 - - - - - - - . . . . . . . .', '. . . . 27 - 26 - 24 - - - 19 - - -', '22 - - - - - - - . . . . . . . .', '. . . . 31 - 34 - 31 - - - 29 - - -', '26 - - - - - 27 - 26 - - - 22 - - -', '. . . . 24 - 26 - 29 - - - 26 - - -', '24 - - - - - - - . . . . . . . .'])], 'dnb', roll, .62, key=98)
    if where == 'race':
        lead = ['31 - . 31 - . 34 - . . 31 - 29 - 26 -', '27 - - - - - 26 - 27 - - - 31 - - -', '34 - . 34 - . 38 - . . 34 - 31 - 29 -', '29 - - - - - 33 - 36 - - - 33 - - -']
        return tune(176, [gm, eb, bb, f] * 4, [('reese', .34, ['r0 - - - - - r0 - . . r0 - - - r12 -', 'r0 - - - - - - - . . r0 - r7 - n0 -']), ('stab', .10, ['C . . . . . C . . . . . C . . .', '. . . . C . . . . . C . . . . .']), ('strings', .05, ['C - - - - - - - - - - - - - - -'], 12),
                    ('hoover', .10, [''] * 8 + lead * 2), ('sub', .26, ['r0 - - - - - - - - - r0 - - - - -'], -12)], 'dnb', roll[:3] + [roll[3]] + ['kc . h . sh . h g . g kh . sh . h g'] + roll[1:], 1, key=98, pump=.25)
    return tune(174, [gm, gm, ab, d] * 4, [('growl', .20, ['r0 - r0 . . . r0 - . . . . . . . .', '. . r0 - . . r12 - . . r0 - r0 . r1 -']), ('reese', .36, ['. . . . . . . . . . r0 - - - - -', 'r0 - . . r0 - . . r0 - . . . . . .']), ('wob16', .20, [''] * 8 + ['', '. . . . . . . . r0 - - - - - - -'] * 4), ('stab', .13, ['C . . . . . . . . . . . . . . .', '', 'C . . C . . C . . . . . . . . .', 'C - - - . . . . . . C . C . . .']),
                    ('sub', .28, ['r0 - - - - - - - - - r0 - - - - -'], -12)], 'dnb', roll + ['kc . h . sh . h g . g kh . sh . h g', roll[1], roll[2], 'k . k . s . k . k . k . s s s s'], 1.1, key=98, pump=.25)


# ---- all of it ----

LOUD = {'metal': .085, 'rock': .073, 'jazz': .064, 'classical': .064, 'hiphop': .068, 'ska': .068, 'lofi': .052, 'dubstep': .076, 'house': .074, 'dnb': .074}

def master(x, loud):
    """Every style equally strong on a small speaker (300 to 9000 Hz), with the peaks rounded off."""
    x = x / np.abs(x).max(); y = x
    for _ in range(6):
        f = np.fft.rfft(y); hz = np.fft.rfftfreq(len(y), 1 / SR); near = np.fft.irfft(f * ((hz > 300) & (hz < 9000)), len(y))
        x = x * loud / np.sqrt((near * near).mean()); y = 0.62 * np.tanh(x / 0.62)
    return y


def make(name):
    style, where = name.split('_'); M.rng = np.random.default_rng(zlib.crc32(name.encode()))
    x = {'metal': lambda w: loud_ones(w, True), 'rock': lambda w: loud_ones(w, False), 'jazz': jazz, 'classical': classical, 'hiphop': hiphop, 'ska': ska, 'lofi': lofi, 'dubstep': dubstep, 'house': house, 'dnb': dnb}[style](where)
    x = master(x, LOUD[style]); M.save('music_' + name, x, np.abs(x).max())
    step = np.abs(np.diff(x)).max(); seam = abs(x[0] - x[-1])
    return f'{name:17}{len(x) / SR:5.1f} s  peak {np.abs(x).max():.2f}  rms {np.sqrt((x * x).mean()):.2f}  seam {seam:.3f} of {step:.3f}' + ('  CLICKS where it repeats' if seam > step * 1.05 else '')


if __name__ == '__main__':
    os.makedirs(M.OUT, exist_ok=True)
    names = [f'{s}_{w}' for s in STYLES for w in ('menu', 'race', 'battle') if not sys.argv[1:] or any(a in f'{s}_{w}' for a in sys.argv[1:])]
    with ProcessPoolExecutor(3) as pool: lines = list(pool.map(make, names))
    print('\n'.join(lines))
    if any('CLICKS' in l for l in lines): sys.exit(1)
