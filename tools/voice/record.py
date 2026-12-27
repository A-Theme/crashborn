"""Record everything the characters say, with Kokoro (free, on this computer). Only new or changed lines are recorded.

  .voice/venv/Scripts/python.exe tools/voice/record.py [--only rival_1,hero] [--try OUTFOLDER] [--first N] [--list]

Writes app/src/main/assets/voices/<key>.ogg and data/voices.json (key and length of every line). The key is the CRC-32 of "who|text",
so the game finds the recording of a line by itself, and a line that was edited can never be spoken with its old words.
Needs ffmpeg. Set up: see tools/voice/speak.py.
"""
import argparse, binascii, hashlib, json, os, pathlib, re, subprocess, sys, time
sys.stdout.reconfigure(encoding='utf-8')
ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
HOME = ROOT / '.voice'
os.environ.update(HF_HOME=str(HOME / 'models'), TEMP=str(HOME / 'tmp'), TMP=str(HOME / 'tmp'), HF_HUB_DISABLE_TELEMETRY='1', HF_HUB_DISABLE_SYMLINKS_WARNING='1', PYTHONWARNINGS='ignore')
OUT, LIST, MADE = ROOT / 'app/src/main/assets/voices', ROOT / 'data/voices.json', HOME / 'made'
CAST = json.loads((ROOT / 'tools/voice/cast.json').read_text('utf-8'))
RATE = 24000

ap = argparse.ArgumentParser(); ap.add_argument('--only', default=''); ap.add_argument('--try', dest='trial'); ap.add_argument('--first', type=int, default=0); ap.add_argument('--list', action='store_true')
a = ap.parse_args()


def spoken():
    """Everything somebody says out loud, as (who, text), each once."""
    out = {}
    for who, moments in json.loads((ROOT / 'data/dialogue.json').read_text('utf-8'))['rivals'].items():
        for lines in moments.values():
            for t in lines: out[(who, t)] = 1
    def walk(o):
        if isinstance(o, dict):
            if o.get('says'): out[(o['who'], o['says'])] = 1
            for v in o.values(): walk(v)
        elif isinstance(o, list):
            for v in o: walk(v)
    walk(json.loads((ROOT / 'data/story.json').read_text('utf-8')))
    return list(out)


key = lambda who, text: '%08x' % binascii.crc32(f'{who}|{text}'.encode('utf-8'))
recipe = lambda who, text: hashlib.sha256(json.dumps([CAST['cast'][who] | {'why': ''}, text, CAST['say'], text in CAST['second_speaks_first'], 3], sort_keys=True).encode()).hexdigest()[:16]


def parts(who, text):
    """Splits the twins' lines into turns. What stands outside the quotes there is told, not said."""
    c = CAST['cast'][who]
    if 'second' not in c: return [(c['voice'], text)]
    voices = [c['voice'], c['second']]
    if text in CAST['second_speaks_first']: voices.reverse()
    return [(voices[i % 2], q) for i, q in enumerate(re.findall(r'"([^"]+)"', text))]


def plain(t):
    t = t.replace('’', "'")
    for w, how in CAST['say'].items(): t = re.sub(rf'\b{w}\b', lambda _: how, t)
    # A word in capitals would be spelled out letter by letter. It is meant to be stressed.
    return re.sub(r"\b[A-Z]{2,}(?:'[A-Z]+)?\b", lambda m: f'[{m[0].lower()}](+2)', t)


todo = [(w, t) for w, t in spoken() if not a.only or w in a.only.split(',')]
if a.first: todo = [x for i, x in enumerate(todo) if [w for w, _ in todo[:i]].count(x[0]) < a.first]      # only so many of each, to listen to
if a.list:
    for w, t in todo: print(key(w, t), w, plain(t))
    sys.exit()

import numpy as np
from kokoro import KModel, KPipeline
OUT.mkdir(parents=True, exist_ok=True); MADE.mkdir(exist_ok=True); (HOME / 'tmp').mkdir(exist_ok=True)
folder = pathlib.Path(a.trial) if a.trial else OUT; folder.mkdir(parents=True, exist_ok=True)
model, pipes, odd = None, {}, []


def talk(voice, text, speed):
    global model
    lang = voice[0]
    if model is None: model = KModel(repo_id='hexgrad/Kokoro-82M').eval()
    if lang not in pipes: pipes[lang] = KPipeline(lang_code=lang, repo_id='hexgrad/Kokoro-82M', model=model)
    sound = []
    for r in pipes[lang](plain(text), voice=voice, speed=speed):
        if '❓' in r.phonemes or not r.phonemes.strip(): odd.append((text, r.phonemes))
        sound.append(r.audio.numpy())
    return trim(np.concatenate(sound))


def trim(x):
    """Cuts the silence before and after the words."""
    n = 240; loud = [float(np.sqrt((x[i:i + n] ** 2).mean())) for i in range(0, len(x) - n, n)]
    on = [i for i, v in enumerate(loud) if v > 0.008]
    return x[max(0, on[0] - 3) * n:(on[-1] + 9) * n] if on else x


def level(x):
    """Every line equally loud, whoever speaks, with the peaks rounded off."""
    n = 1200; p = np.array([np.sqrt((x[i:i + n] ** 2).mean()) for i in range(0, max(1, len(x) - n), n)])
    x = x * (0.16 / max(1e-4, float(np.sqrt((p[p > p.max() * 0.25] ** 2).mean()))))
    return np.where(abs(x) > 0.7, np.sign(x) * (0.7 + 0.28 * np.tanh((abs(x) - 0.7) / 0.28)), x)


t0, n, total = time.time(), 0, 0.0
for who, text in todo:
    k, mark = key(who, text), recipe(who, text)
    note = MADE / f'{k}.txt'
    if not a.trial and (OUT / f'{k}.ogg').exists() and note.exists() and note.read_text().split()[0] == mark: continue
    c = CAST['cast'][who]
    bits = [talk(v, t, c['speed']) for v, t in parts(who, text)]
    gap = np.zeros(int(RATE * 0.07), np.float32)
    x = level(np.concatenate([y for b in bits for y in (b, gap)][:-1]))
    pitch = c.get('pitch', 1.0)
    fx = []
    if pitch != 1.0: fx.append(f'asetrate={int(RATE * pitch)},aresample={RATE},atempo={1 / pitch:.4f}')
    if c.get('speaker'): fx.append('highpass=f=260,lowpass=f=3600,aecho=0.85:0.7:14|23:0.28|0.16')
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 's16le', '-ar', str(RATE), '-ac', '1', '-i', '-', *(['-af', ','.join(fx)] if fx else []), '-c:a', 'libopus', '-b:a', '32k', '-application', 'voip', str(folder / f'{k}.ogg')],
                   input=(x * 32767).astype('<i2').tobytes(), check=True)
    ms = round(len(x) / RATE * 1000)
    if not a.trial: note.write_text(f'{mark} {ms} {len(text)}')
    n += 1; total += ms / 1000
print(f'{n} lines recorded, {total:.0f} s of speech, in {time.time() - t0:.0f} s')
for t, p in odd: print('CHECK the words:', t, '->', p)

if not a.trial and not a.only:
    keys = {key(w, t): (w, t) for w, t in spoken()}
    assert len(keys) == len(spoken()), 'two lines share a key'
    for f in OUT.glob('*.ogg'):
        if f.stem not in keys: f.unlink(); print('old recording removed', f.name)          # only what this script made itself
    lines = {k: int((MADE / f'{k}.txt').read_text().split()[1]) for k in sorted(keys)}
    LIST.write_text(json.dumps({'notes': ['Made by tools/voice/record.py with Kokoro (Apache-2.0). Key: CRC-32 of "who|text". Value: length in milliseconds.'], 'lines': lines}, indent=0) + '\n', 'utf-8', newline='\n')
    print(len(lines), 'lines in', LIST.name, sum(f.stat().st_size for f in OUT.glob('*.ogg')) // 1024, 'KB')
