"""Speak a line with Kokoro (free, Apache-2.0, runs on this computer). Everything it needs stays in .voice/ in this project.

  .voice/venv/Scripts/python.exe tools/voice/speak.py OUT.wav am_fenrir "The line to say." [speed]

Set up once with Python 3.13:  py -3.13 -m venv .voice/venv   then
  .voice/venv/Scripts/python.exe -m pip install --no-cache-dir --ignore-requires-python --only-binary=:all: --no-binary=docopt kokoro==0.9.4 misaki[en]==0.9.4 torch==2.9.1 "transformers>=4.50,<5"
Kokoro says it wants Python below 3.13, but works. A newer torch does not: it lacks torch.jit.script.
The first run also fetches the voice model (about 330 MB) into .voice/models.
"""
import os, pathlib, sys, time
HOME = pathlib.Path(__file__).resolve().parent.parent.parent / '.voice'
if HOME not in pathlib.Path(sys.executable).resolve().parents and HOME not in pathlib.Path(sys.prefix).resolve().parents:
    raise SystemExit('run this with .voice/venv/Scripts/python.exe')
(HOME / 'tmp').mkdir(exist_ok=True)
os.environ.update(HF_HOME=str(HOME / 'models'), TORCH_HOME=str(HOME / 'models'), TEMP=str(HOME / 'tmp'), TMP=str(HOME / 'tmp'), PIP_NO_CACHE_DIR='1',
                  PYTHONNOUSERSITE='1', HF_HUB_DISABLE_TELEMETRY='1', HF_HUB_DISABLE_SYMLINKS_WARNING='1')
import wave
import numpy as np
from kokoro import KPipeline

out, voice, line = sys.argv[1:4]
speed = float(sys.argv[4]) if len(sys.argv) > 4 else 1.0
talk = KPipeline(lang_code=voice[0], repo_id='hexgrad/Kokoro-82M') if 'repo_id' in KPipeline.__init__.__code__.co_varnames else KPipeline(lang_code=voice[0])
t = time.time()
sound = np.concatenate([np.asarray(r[2], dtype=np.float32) for r in talk(line, voice=voice, speed=speed)])
with wave.open(out, 'wb') as w:
    w.setnchannels(1); w.setsampwidth(2); w.setframerate(24000)
    w.writeframes((np.clip(sound, -1, 1) * 32767).astype('<i2').tobytes())
print(out, round(len(sound) / 24000, 1), 's of speech, made in', round(time.time() - t, 1), 's')
