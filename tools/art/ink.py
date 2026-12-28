"""Finishes the raw car drawings from render.py: ink lines, then scaled down and saved. render.py calls this by itself.

  python tools/art/ink.py RAW_FOLDER OUT_FOLDER SCALE METHOD
"""
import os, pathlib, sys
from concurrent.futures import ProcessPoolExecutor
import cv2
import numpy as np
from PIL import Image

cv2.setNumThreads(1)


def away(mask):
    """Distance of every pixel from the nearest pixel in mask."""
    return cv2.distanceTransform((~mask).astype(np.uint8), cv2.DIST_L2, 5) if mask.any() else np.full(mask.shape, 99., np.float32)


def ink(v, g, car, view, SS):
    """Draws the ink lines over the picture v: heavy round the outside, thinner where parts meet or a panel folds, uneven like a brush."""
    rng = np.random.default_rng(sum(map(ord, car + view)))
    h, w = v.shape[:2]
    def rough(cell):
        n = rng.random((h // cell + 3, w // cell + 3)).astype(np.float32)
        return cv2.resize(n, None, fx=cell, fy=cell, interpolation=cv2.INTER_LINEAR)[:h, :w]
    car_, part, depth = g[..., 3] > 0, g[..., 2].astype(np.int16), g[..., 3].astype(np.float32) / 255 / .9 * 18
    n = g[..., :2].astype(np.float32) / 127.5 - 1
    n = np.dstack([n, np.sqrt(np.clip(1 - (n ** 2).sum(-1), 0, 1))])
    fold, step, join = (np.zeros((h, w), bool) for _ in range(3))
    k = max(1, round(1.3 * SS))
    for ax in (0, 1):
        A, B = np.roll(n, k, ax), np.roll(n, -k, ax)
        inside = car_ & np.roll(car_, k, ax) & np.roll(car_, -k, ax)
        fold |= inside & ((A * B).sum(-1) < .72)
        step |= inside & (np.abs(np.roll(depth, k, ax) + np.roll(depth, -k, ax) - 2 * depth) > .16)
        join |= inside & (np.roll(part, 1, ax) != part)
    # nothing but the tread and the spokes matters on a wheel, or it turns into a black disc
    wheel = cv2.dilate((part > 225).astype(np.uint8), np.ones((2 * SS + 1,) * 2, np.uint8)) > 0
    fold &= ~wheel
    wob = .55 + .5 * rough(26 * SS) + .4 * rough(7 * SS)
    far = away(car_) + away(~car_)
    scale = SS * (1.15 if view == 'top' else 1.)
    def line(mask, width):
        return np.clip(width * scale * wob - away(mask) + .5, 0, 1)
    dark = np.maximum.reduce([line(step, 1.5), line(join, .85), line(fold, .8) * .92, np.clip(np.where(car_, 1.6, 3.9) * scale * (.75 + .3 * wob) - far + .5, 0, 1)])
    # worn edges: a broken light line just above a fold
    worn = np.roll(line(fold, .5), round(1.7 * SS), 0) * (rough(13 * SS) > .52) * car_
    rgb = v[..., :3] + (np.minimum(v[..., :3] * 1.25 + .2, 1) - v[..., :3]) * (worn * .75)[..., None]
    rgb += (np.array([.045, .036, .05], np.float32) - rgb) * dark[..., None]
    return np.dstack([rgb, np.maximum(v[..., 3], dark)]).astype(np.float32)


def finish(job):
    f, out, SS, method = job
    car, view = f.stem.split('-')
    with np.load(f) as z: v, g = z['v'].astype(np.float32) / 255, z['g']
    h, w = v.shape[:2]
    full, solid = v, g[..., 3] > 0                                # only the part with the car on it needs work
    ys, xs = np.nonzero(solid); m = 8 * SS
    y0, y1, x0, x1 = (max(0, ys.min() - m), min(h, ys.max() + m), max(0, xs.min() - m), min(w, xs.max() + m))
    full = v.copy(); full[y0:y1, x0:x1] = ink(v[y0:y1, x0:x1], g[y0:y1, x0:x1], car, view, SS)
    full[..., :3] *= full[..., 3:]                                # average with see-through pixels counted correctly
    full = full.reshape(h // SS, SS, w // SS, SS, 4).mean((1, 3))
    full[..., :3] /= np.maximum(full[..., 3:], 1e-4)
    Image.fromarray((full * 255 + .5).clip(0, 255).astype(np.uint8), 'RGBA').save(out / f'{car}_{view}.webp', quality=90, method=method, alpha_quality=95)


if __name__ == '__main__':
    raw, out, SS, method = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4])
    with ProcessPoolExecutor(min(6, max(1, (os.cpu_count() or 2) // 2))) as pool:
        list(pool.map(finish, [(f, out, SS, method) for f in sorted(raw.glob('*.npz'))]))
