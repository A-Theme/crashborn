"""Draw the app icon from the hero's picture. Everything runs on this computer.

  python tools/icon/make_icon.py        writes app/src/main/res/mipmap-xxxhdpi/ic_launcher_fg.webp
"""
import base64, io, pathlib, subprocess, tempfile
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
BROWSERS = [r'C:\Program Files\Google\Chrome\Application\chrome.exe', r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe']
buf = io.BytesIO()
Image.open(ROOT / 'app/src/main/assets/people/hero.webp').crop((280, 0, 760, 460)).save(buf, 'PNG')
svg = (ROOT / 'tools/icon/icon.svg').read_text('utf-8').replace('HEAD"', 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode() + '"', 1)
with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
    t = pathlib.Path(t)
    (t / 'icon.html').write_text('<body style="margin:0">' + svg, 'utf-8')
    p = subprocess.Popen([next(b for b in BROWSERS if pathlib.Path(b).exists()), '--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check', '--disable-extensions',
                          f'--user-data-dir={t / "profile"}', '--force-device-scale-factor=2', '--window-size=432,432', '--hide-scrollbars', f'--screenshot={t / "icon.png"}', (t / 'icon.html').as_uri()],
                         stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try: p.wait(40)                                                  # a browser that hangs is stopped, with its helpers, and nothing else
    except subprocess.TimeoutExpired: subprocess.run(['taskkill', '/T', '/F', '/PID', str(p.pid)], capture_output=True)
    if not (t / 'icon.png').exists(): raise SystemExit('the browser drew nothing; run it again')
    out = ROOT / 'app/src/main/res/mipmap-xxxhdpi/ic_launcher_fg.webp'
    Image.open(t / 'icon.png').convert('RGB').resize((432, 432), Image.LANCZOS).save(out, 'WEBP', quality=92, method=6)
    print(out, out.stat().st_size, 'bytes')
