"""Draw the car pictures. Everything runs on this computer: a private browser window without a screen does the drawing.

  python tools/art/render.py                          all cars, finished size, into app/src/main/assets/cars
  python tools/art/render.py --draft OUT car_truck    quick look, into the folder OUT, plus a contact sheet
  python tools/art/render.py --lamps                  find the lamps in every picture and write them to data/car_art.json; draws no pictures
"""
import argparse, http.server, json, os, pathlib, re, shutil, subprocess, sys, tempfile, threading, time, urllib.parse
import numpy as np
from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parent.parent
VIEWS = ('side', 'front', 'top')
BROWSERS = [r'C:\Program Files\Google\Chrome\Application\chrome.exe', r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe']

ap = argparse.ArgumentParser()
ap.add_argument('cars', nargs='*')
ap.add_argument('--draft', metavar='OUT')
ap.add_argument('--views', default=','.join(VIEWS))
ap.add_argument('--lamps', action='store_true')
ap.add_argument('--jobs', type=int, default=4, help='how many browser windows draw at once')
a = ap.parse_args()
ids = a.cars or [c['id'] for c in json.loads((ROOT / 'data/cars.json').read_text('utf-8'))['cars']] + ['car_unknown']
out = pathlib.Path(a.draft) if a.draft else ROOT / 'app/src/main/assets/cars'
out.mkdir(parents=True, exist_ok=True)
SS = 1 if a.lamps else 2 if a.draft else 3
work = pathlib.Path(tempfile.mkdtemp(prefix='carink_'))      # the raw drawings, before ink.py finishes them
done, errors, made, shapes, t0 = threading.Semaphore(0), [], {}, {}, time.time()


def lamps(rgba, view):
    """Lamps as [x, y, r, colour], fractions of the picture; long lights become two circles; the six largest are kept."""
    from scipy import ndimage
    h, w = rgba.shape[:2]
    lin = (rgba[..., :3].astype(np.float32) / 255) ** 2
    solid = rgba[..., 3] > 100
    near = lambda c: solid & (np.abs(lin - (np.array(c) / 255.) ** 2.2).max(-1) < .02)
    tail = near((230, 58, 30)) if view == 'side' else np.zeros((h, w), bool)      # red block low at the back, seen from the side
    tail[:, int(.13 * w):] = tail[:int(.55 * h)] = False
    found = []
    for mask, colour in ((rgba[..., 3] > 220, None), (near((240, 140, 30)), '#ff9a2e'), (near((250, 214, 40)), '#ffd83a'), (tail, '#ff2a1c')):
        lab, n = ndimage.label(ndimage.binary_dilation(mask), np.ones((3, 3)))
        for k in range(1, n + 1):
            y, x = np.nonzero((lab == k) & mask)
            if len(x) < 22 * (w / 900): continue
            c = np.array([x.mean(), y.mean()]); d = np.stack([x, y], 1) - c
            val, vec = np.linalg.eigh(np.cov(d.T) + np.eye(2) * .1)
            parts = [(c, len(x))]
            if val[1] > 9 * val[0] and len(x) > 60:
                t = d @ vec[:, 1]; parts = [(c + d[s].mean(0), s.sum()) for s in (t < 0, t >= 0)]
            for (px, py), area in parts:
                found.append((area, [round(float(px + .5) / w, 4), round(float(py + .5) / h, 4), round(float(np.sqrt(area / np.pi)) / w, 4), colour or '#fff3dc']))
    return [f for _, f in sorted(found, key=lambda f: -f[0])[:6]]


def save(car, view, w, h, raw, mode):
    if mode == 2:
        shapes[(car, view)] = np.frombuffer(raw, np.uint8).reshape(h, w, 4)[::-1]
        return
    if a.lamps:
        made[(car, view)] = lamps(np.frombuffer(raw, np.uint8).reshape(h, w, 4)[::-1], view)
        return
    np.savez(work / f'{car}-{view}.npz', v=np.frombuffer(raw, np.uint8).reshape(h, w, 4)[::-1], g=shapes.pop((car, view)))
    made[(car, view)] = True


class H(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *k, **q): super().__init__(*k, directory=str(HERE), **q)
    def log_message(self, *k): pass
    def end_headers(self): self.send_header('Cache-Control', 'no-store'); super().end_headers()
    def do_POST(self):
        body = self.rfile.read(int(self.headers.get('Content-Length', 0)))
        u = urllib.parse.urlparse(self.path)
        if u.path == '/img':
            q = {k: v[0] for k, v in urllib.parse.parse_qs(u.query).items()}
            if re.fullmatch(r'car_\w+', q['id']) and q['view'] in VIEWS: save(q['id'], q['view'], int(q['w']), int(q['h']), body, int(q['mode']))
        elif u.path == '/log':
            t = body.decode(); print(t, flush=True)
            if 'ERROR' in t or 'missing' in t: errors.append(t)
        else: done.release()
        self.send_response(204); self.end_headers()


srv = http.server.ThreadingHTTPServer(('127.0.0.1', 0), H)
threading.Thread(target=srv.serve_forever, daemon=True).start()
exe = os.environ.get('CARART_BROWSER') or next(b for b in BROWSERS if os.path.exists(b))
flags = os.environ.get('CARART_FLAGS', '--enable-gpu --ignore-gpu-blocklist --use-angle=gl').split()
runs = []
for part in (ids[i::a.jobs] for i in range(min(a.jobs, len(ids)))):
    prof = tempfile.mkdtemp(prefix='carart_')          # a fresh, empty browser profile: never the user's own
    url = f'http://127.0.0.1:{srv.server_port}/page.html?ss={SS}&cars={",".join(part)}&views={a.views}{"&mask=1" if a.lamps else ""}'
    runs.append((prof, subprocess.Popen([exe, '--headless=new', f'--user-data-dir={prof}', '--no-first-run', '--disable-extensions', '--disable-sync', *flags, url],
                                        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)))
ok = all([done.acquire(timeout=max(1, 580 - (time.time() - t0))) for _ in runs])
for prof, pr in runs: subprocess.run(['taskkill', '/PID', str(pr.pid), '/T', '/F'], capture_output=True)
# Edge can hand its work to a second process, so also stop anything still using exactly these new, empty profiles.
names = '|'.join(re.escape(os.path.basename(prof)) for prof, _ in runs)
subprocess.run(['powershell', '-NoProfile', '-Command', "Get-CimInstance Win32_Process -Filter \"Name='msedge.exe' or Name='chrome.exe'\" | "
                f"Where-Object {{ $_.CommandLine -match '{names}' }} | ForEach-Object {{ Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }}"], capture_output=True)
srv.shutdown()
for prof, _ in runs:
    for _try in range(20):
        shutil.rmtree(prof, ignore_errors=True)
        if not os.path.exists(prof): break
        time.sleep(.25)
t1 = time.time()
if made and not a.lamps and subprocess.run([sys.executable, str(HERE / 'ink.py'), str(work), str(out), str(SS), '4' if a.draft else '6']).returncode: errors.append('ink')
shutil.rmtree(work, ignore_errors=True)
print(f'{len(made)} pictures in {time.time() - t0:.0f} s, {t1 - t0:.0f} s of it drawing' + ('' if ok else ' (timed out)'))
if a.lamps and ok and not errors:
    f = ROOT / 'data/car_art.json'
    art = json.loads(f.read_text('utf-8'))
    for c in art['cars']:
        if (c['id'], 'top') in made: c['lamps'] = {v: made[(c['id'], v)] for v in VIEWS}
    rows = ',\n'.join('    ' + json.dumps(c, ensure_ascii=False) for c in art['cars'])
    f.write_text('{\n  "source": ' + json.dumps(art['source']) + ',\n  "cars": [\n' + rows + '\n  ]\n}\n', 'utf-8', newline='\n')
if a.draft and made:
    rows = [i for i in ids if any(k[0] == i for k in made)]
    sh = Image.new('RGB', (1330, 330 * len(rows)), (120, 124, 130))
    for r, i in enumerate(rows):
        x = 0
        for v, w, h in (('side', 600, 300), ('front', 464, 330), ('top', 165, 330)):
            im = made.get((i, v))
            if im: im = Image.open(out / f'{i}_{v}.webp').convert('RGBA').resize((w, h), Image.LANCZOS); sh.paste(im, (x, 330 * r + (330 - h) // 2), im)
            x += w + 10
    sh.save(out / 'sheet.png')
sys.exit(1 if errors or not ok else 0)
