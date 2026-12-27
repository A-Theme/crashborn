"""The palm side of the hero's fists, for when his arms are up. Drawn here in the look of the picture, with its shell texture.
The wrist is at 0, 0, the knuckles point down and the thumb is on the right, as on his right hand when it hangs."""
import numpy as np, cv2

K = 4                                                                                  # drawn four times larger, then reduced
W0, H0, OX, OY = 190, 240, 95, 26
INK = (12, 10, 11)


def smooth(p, tight=.16):
    """Rounds the corners of a polygon a little."""
    p = np.array(p, float); out = []
    for i in range(len(p)):
        a, b, c = p[i - 1], p[i], p[(i + 1) % len(p)]; u, v = b + (a - b) * tight, b + (c - b) * tight
        for t in np.linspace(0, 1, 7): out.append((1 - t) ** 2 * u + 2 * t * (1 - t) * b + t * t * v)
    return np.array(out)


def px(p): return np.round((np.array(p) + [OX, OY]) * K * 8).astype(np.int32)


def fill(shape, p): m = np.zeros(shape, np.uint8); cv2.fillPoly(m, [px(p)], 255, cv2.LINE_AA, 3); return m.astype(np.float32) / 255


def form(img, alpha, p, skin, light, dark, lit=(-.45, .85), line=4.2, gloss=1.):
    """One hard shell or steel piece: skin texture, a shaded far side, a crisp highlight and an ink contour."""
    p = smooth(p); s = img.shape[:2]; m = fill(s, p); hard = (m > .5).astype(np.uint8); d = cv2.distanceTransform(cv2.copyMakeBorder(hard, 1, 1, 1, 1, cv2.BORDER_CONSTANT), cv2.DIST_L2, 5)[1:-1, 1:-1] / K
    ys, xs = np.nonzero(hard); c = np.array([xs.mean(), ys.mean()]); e = np.array([np.ptp(xs), np.ptp(ys)]).max() / 2 + 1; yy, xx = np.mgrid[0:s[0], 0:s[1]]
    side = ((xx - c[0]) * lit[0] + (yy - c[1]) * lit[1]) / e                               # -1 away from the light, 1 towards it
    q = skin * (1 + .16 * np.clip(side, -1, 1))[..., None]; k = np.clip((-side - .12) / .5, 0, 1)[..., None]; q = q * (1 - .52 * k) + np.array(dark) * .52 * k
    rim = np.clip(1 - np.abs(d - 3.1) / 1.1, 0, 1) * np.clip(side * 1.4 + .35, 0, 1) * gloss; q = q * (1 - rim[..., None]) + np.array(light) * rim[..., None]
    img[:] = img * (1 - m[..., None]) + q * m[..., None]; alpha[:] = np.maximum(alpha, m); cv2.polylines(img, [px(p)], True, INK, int(line * K), cv2.LINE_AA, 3)
    o = np.zeros(s, np.uint8); cv2.polylines(o, [px(p)], True, 255, int(line * K), cv2.LINE_AA, 3); alpha[:] = np.maximum(alpha, o.astype(np.float32) / 255)


def streak(img, a, b, w, colour=(250, 252, 255), op=.9):
    o = np.zeros(img.shape[:2], np.uint8); cv2.line(o, tuple(px([a])[0]), tuple(px([b])[0]), 255, int(w * K), cv2.LINE_AA, 3); o = (o.astype(np.float32) / 255 * op)[..., None]; img[:] = img * (1 - o) + np.array(colour) * o


def fist(texture):
    """[texture]: a clean patch of the hero's shell, blue-green-red."""
    S = (H0 * K, W0 * K); img = np.zeros(S + (3,), np.float32); alpha = np.zeros(S, np.float32)
    t = cv2.resize(texture, None, fx=K * .55, fy=K * .55, interpolation=cv2.INTER_CUBIC).astype(np.float32); t = np.tile(np.concatenate([np.concatenate([t, t[:, ::-1]], 1), np.concatenate([t[::-1], t[::-1, ::-1]], 1)]), (4, 4, 1))
    skin = lambda n: t[(n * 97) % 300:(n * 97) % 300 + S[0], (n * 61) % 300:(n * 61) % 300 + S[1]]
    steel = np.ones(S + (3,), np.float32) * (66, 60, 58); bone = dict(light=(248, 252, 255), dark=(72, 84, 104)); iron = dict(light=(214, 206, 200), dark=(14, 12, 12))
    form(img, alpha, [(-36, -14), (36, -14), (42, 18), (-42, 18)], steel, **iron)                                # wrist ring
    form(img, alpha, [(-46, 40), (-66, 60), (-66, 104), (50, 104), (66, 60), (46, 30)], steel * .35, **iron)      # the dark inside of the hand
    form(img, alpha, [(-46, 14), (-14, 10), (36, 12), (56, 40), (44, 72), (14, 88), (-26, 92), (-62, 84), (-66, 46)], skin(1), **bone)      # heel of the hand
    k = fill(S, [(-8, 12), (36, 12), (56, 40), (44, 72), (14, 88), (-4, 88)])[..., None] * .16; img[:] = img * (1 - k) + np.array(bone['dark']) * k
    streak(img, (-52, 38), (-55, 74), 5.5); streak(img, (-6, 14), (-9, 88), 2.6, INK, .95); streak(img, (-2.6, 17), (-5.4, 84), 1.5, op=.75)
    for i, x in enumerate((-50, -18, 14, 45)):                                                                     # little finger first
        w = (15, 16, 16.5, 15.5)[i]; top = (176, 190, 194, 186)[i]; low = (94, 90, 92, 96)[i]; slant = (-3, -1, 1, 3)[i]
        form(img, alpha, [(x - w * .8, 126), (x + w * .8, 126), (x + w * .85 + slant, 152), (x - w * .85 + slant, 152)], steel, **iron, line=3.4)
        form(img, alpha, [(x - w * .7, low - 4), (x + w * .7, low - 4), (x + w, low + 8), (x + w, 130), (x + w * .7, 137), (x - w * .7, 137), (x - w, 130), (x - w, low + 8)], skin(3 + i), **bone, line=4)
        streak(img, (x - w * .5, low + 9), (x - w * .5, 128), 3.4); streak(img, (x + w * .42, low + 6), (x + w * .42, 132), 1.6, INK, .45)
        form(img, alpha, [(x - w * .9, 146), (x + w * .9, 146), (x + w + slant, 156), (x + w * .95 + slant * 2, top - 9), (x + w * .5 + slant * 2, top), (x - w * .5 + slant * 2, top), (x - w * .95 + slant * 2, top - 9), (x - w + slant, 156)], skin(8 + i), **bone, line=4)
        streak(img, (x - w * .5 + slant, 156), (x - w * .5 + slant * 2, top - 9), 4); streak(img, (x + w * .4 + slant, 152), (x + w * .4 + slant * 2, top - 6), 1.6, INK, .45)
    # the thumb folds across the fingers
    form(img, alpha, [(44, 22), (66, 30), (84, 58), (70, 74), (46, 58)], steel, **iron); form(img, alpha, [(52, 48), (74, 46), (90, 66), (84, 104), (62, 116), (46, 96)], skin(14), **bone); streak(img, (62, 58), (56, 94), 5); streak(img, (76, 58), (72, 104), 2, INK, .5)
    form(img, alpha, [(36, 94), (66, 98), (62, 130), (34, 130)], steel, **iron, line=3.8); form(img, alpha, [(-14, 104), (30, 94), (46, 98), (52, 118), (40, 134), (-6, 142), (-22, 126)], skin(17), **bone); streak(img, (-8, 134), (36, 127), 4.4); streak(img, (-12, 112), (40, 104), 1.8, INK, .45)
    form(img, alpha, [(-40, 114), (-18, 106), (-10, 138), (-32, 142)], steel, **iron, line=3.8)
    # everything between the plates is black, and nothing sticks out past them
    a8 = (alpha > .5).astype(np.uint8); shut = cv2.morphologyEx(a8, cv2.MORPH_CLOSE, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (12 * K + 1,) * 2)); gap = (shut > 0) & (a8 == 0); img[gap] = INK; alpha[gap] = 1
    edge = cv2.distanceTransform(shut, cv2.DIST_L2, 5) / K; left = np.mgrid[0:S[0], 0:S[1]][1] < (OX - 34) * K; k = (np.clip(1 - np.abs(edge - 5.2) / 1.3, 0, 1) * left * .85)[..., None]; img[:] = img * (1 - k) + np.array((255, 205, 160)) * k      # the cool light along one side
    # chips and grime
    r = np.random.default_rng(5)
    for _ in range(46):
        q = np.array([r.uniform(-56, 66), r.uniform(26, 186)]); l = r.uniform(.8, 3.4); g = r.uniform(0, 6.3); streak(img, q, q + [np.cos(g) * l, np.sin(g) * l], r.uniform(.9, 2.6), (30, 34, 44), .8)
    a = cv2.resize(alpha, (W0, H0), interpolation=cv2.INTER_AREA); c = cv2.resize(img * alpha[..., None], (W0, H0), interpolation=cv2.INTER_AREA) / np.maximum(a, 1e-3)[..., None]
    return np.dstack([c, a * 255]).clip(0, 255).astype(np.uint8), -OX, -OY


if __name__ == '__main__':
    import sys
    src = cv2.imread(sys.argv[1]); p, _, _ = fist(src[1180:1330, 330:470]); a = p[..., 3:] / 255.; v = (p[..., :3] * a + np.array((62, 46, 44)) * (1 - a)).astype(np.uint8)[::-1]
    cv2.imwrite(sys.argv[2], cv2.resize(v, None, fx=3, fy=3, interpolation=cv2.INTER_CUBIC))
