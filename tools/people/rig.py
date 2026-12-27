"""Cuts the hero picture into parts that can move, and fills in what each part was hiding.
python tools/people/rig.py cutout.png [preview.png]   -> app/src/main/assets/people/hero/*.webp and data/hero.json
All positions are in the cut-out picture (988 wide, 1521 high)."""
import heapq, json, math, os, sys
import numpy as np, cv2
from palm import fist

OUT = 'app/src/main/assets/people/hero'
SRC = cv2.imread(sys.argv[1], cv2.IMREAD_UNCHANGED); H, W = SRC.shape[:2]; RGB = SRC[..., :3].copy(); A = SRC[..., 3].astype(np.float32) / 255
# rough outlines; the exact cut then follows the nearest ink line
SHAPES = {
    'head': [(385, -5), (605, -5), (610, 150), (590, 215), (560, 285), (520, 318), (462, 312), (415, 250), (400, 196), (372, 180), (372, 125), (392, 110)],
    'tail': [(588, 318), (640, 312), (770, 305), (770, 392), (735, 392), (660, 378), (600, 366), (585, 345)],
    'pad0': [(70, 556), (72, 470), (100, 400), (160, 350), (215, 320), (255, 324), (292, 365), (299, 434), (268, 442), (240, 472), (215, 515), (200, 552)],
    'upper0': [(60, 556), (198, 553), (232, 552), (255, 580), (253, 650), (225, 725), (180, 768), (176, 800), (96, 800), (93, 755), (66, 742), (62, 640)],
    'fore0': [(-5, 1000), (-5, 880), (38, 805), (42, 765), (60, 748), (90, 754), (97, 776), (150, 800), (170, 790), (186, 830), (178, 930), (122, 1070), (118, 1142), (86, 1142), (70, 1146), (14, 1168), (-5, 1160)],
    'hand0': [(-5, 1172), (16, 1166), (70, 1148), (118, 1140), (135, 1150), (215, 1200), (215, 1365), (-5, 1365)],
    'pad1': [(664, 420), (690, 400), (740, 415), (800, 480), (816, 560), (806, 632), (782, 632), (768, 620), (752, 606), (716, 602), (704, 560), (712, 540), (700, 480), (684, 430)],
    'upper1': [(712, 604), (768, 620), (806, 630), (838, 700), (846, 790), (850, 815), (836, 840), (815, 862), (762, 852), (750, 832), (705, 775), (682, 740), (684, 660), (700, 640)],
    'fore1': [(744, 870), (760, 850), (790, 868), (832, 838), (845, 815), (880, 850), (930, 950), (968, 1165), (930, 1158), (918, 1168), (880, 1168), (866, 1120), (830, 1050), (762, 960), (762, 922), (745, 905)],
    'hand1': [(838, 1372), (838, 1230), (880, 1168), (920, 1166), (934, 1158), (992, 1180), (992, 1372)],
    'strap': [(330, 905), (330, 830), (420, 772), (478, 770), (470, 782), (400, 850), (365, 905)],
    'legs': [(420, 772), (500, 754), (640, 772), (658, 816), (676, 900), (760, 1050), (810, 1300), (810, 1530), (170, 1530), (210, 1200), (300, 960), (365, 900), (400, 850)],
    'torso': [(355, 280), (375, 245), (400, 196), (415, 250), (462, 312), (520, 318), (560, 285), (585, 345), (620, 372), (664, 420), (700, 480), (712, 540), (704, 602), (700, 640), (684, 660), (684, 745), (658, 816), (640, 772), (500, 754), (478, 770), (420, 772), (338, 806), (300, 730), (250, 650), (255, 580), (232, 552), (200, 552), (215, 515), (240, 472), (268, 442), (299, 434), (292, 365), (268, 340), (275, 325), (350, 300)],
}
JOINTS = {'neck': (492, 296), 'waist': (545, 880), 's0': (205, 455), 'e0': (110, 786), 'w0': (92, 1140), 's1': (748, 535), 'e1': (806, 868), 'w1': (906, 1156), 'strap': (448, 772), 'eye0': (465.5, 170.5), 'eye1': (551, 186.5)}


def watershed(height, seeds, mask):
    """Every seed grows over low ground first, so two parts meet on the high ridge between them."""
    lab = np.where(mask, seeds, 0).astype(np.int32); todo = mask & (lab == 0); edge = todo & (cv2.dilate((lab > 0).astype(np.uint8), np.ones((3, 3), np.uint8)) > 0)
    h, L, T = height.tolist(), lab.tolist(), todo.tolist(); q = []; n = 0
    for y, x in zip(*np.nonzero(edge)):
        for v, u in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
            if 0 <= v < H and 0 <= u < W and L[v][u] and seeds[v, u]: heapq.heappush(q, (h[y][x], n, int(y), int(x), L[v][u])); n += 1; break
    while q:
        g, _, y, x, k = heapq.heappop(q)
        if not T[y][x]: continue
        T[y][x] = False; L[y][x] = k
        for v, u in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
            if 0 <= v < H and 0 <= u < W and T[v][u]: heapq.heappush(q, (max(g, h[v][u]), n, v, u, k)); n += 1
    return np.array(L, np.int32)


def poly(p, grow=0):
    m = np.zeros((H, W), np.uint8); cv2.fillPoly(m, [np.array(p, np.int32)], 1)
    if grow: m = (cv2.dilate if grow > 0 else cv2.erode)(m, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * abs(grow) + 1,) * 2))
    return m.astype(bool)


names = list(SHAPES); solid = A > .5
near = np.zeros((H, W), np.int32)
for i, n in enumerate(names, 1): near[(near == 0) & poly(SHAPES[n], -9)] = i
near[~solid] = 0
grey = cv2.GaussianBlur(cv2.cvtColor(RGB, cv2.COLOR_BGR2GRAY), (0, 0), 1.2)
label = watershed(255 - grey.astype(np.int32), near, A > .02)            # ink is the high ground, so parts meet on it
# never let a part run far from its own outline
for i, n in enumerate(names, 1): label[(label == i) & ~poly(SHAPES[n], 16)] = 0
back = watershed(255 - grey.astype(np.int32), label, A > .02)
label = back


def tone(v): return np.array([v * 1.08, v * 1.0, v * .98], np.float32)                 # slightly blue steel, in blue-green-red order


def tube(img, mask, a, b, r, dark=20, light=120):
    """A gunmetal rod from a to b, for the insides that the picture never showed."""
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32); d = np.subtract(b, a).astype(np.float32); l = np.hypot(*d); d /= l
    u = (xx - a[0]) * d[0] + (yy - a[1]) * d[1]; v = ((xx - a[0]) * -d[1] + (yy - a[1]) * d[0]) / r; m = (np.abs(v) < 1) & (u > 0) & (u < l)
    s = np.clip(1 - np.abs(v + .35) * 1.6, 0, 1) ** 1.5; ring = (np.mod(u, 26) < 3.5); c = dark + (light - dark) * s; c = np.where(ring | (np.abs(v) > .86), 10, c)
    img[m] = (c[..., None] * tone(1))[m]; mask |= m


def ball(img, mask, x, y, r, dark=16, light=110):
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32); q = np.hypot(xx - x, yy - y) / r; m = q < 1
    s = np.clip(1 - np.hypot(xx - x + r * .35, yy - y + r * .4) / (r * .9), 0, 1) ** 1.3; c = dark + (light - dark) * s
    for k in (.42, .72): c = np.where(np.abs(q - k) < .03, 8, c)
    c = np.where(q > .93, 8, c); img[m] = (c[..., None] * tone(1))[m]; mask |= m


def put(name):
    """The visible pixels of a part, with a little of its neighbours' ink so no gap shows when it moves."""
    i = names.index(name) + 1; own = label == i; wide = cv2.dilate(own.astype(np.uint8), np.ones((5, 5), np.uint8)).astype(bool) & (A > .02)
    dark = grey < 60
    m = own | (wide & dark); n, lab, st, _ = cv2.connectedComponentsWithStats(m.astype(np.uint8), connectivity=4)
    return RGB.astype(np.float32).copy(), lab == 1 + st[1:, cv2.CC_STAT_AREA].argmax()        # no loose crumbs


parts = {}
def save(name, img, mask, under=None):
    """[under] is drawn first: the hidden parts, which the visible ones cover."""
    soft = cv2.GaussianBlur(mask.astype(np.float32), (0, 0), .8); a = np.minimum(np.clip((soft - .25) / .5, 0, 1), A)
    if under is not None:
        ui, um = under; ua = np.clip((cv2.GaussianBlur(um.astype(np.float32), (0, 0), .9) - .25) / .5, 0, 1); oa = a + ua * (1 - a)
        img = (img * a[..., None] + ui * (ua * (1 - a))[..., None]) / np.maximum(oa, 1e-4)[..., None]; a = oa
    ys, xs = np.nonzero(a > .01); x0, x1, y0, y1 = xs.min(), xs.max() + 1, ys.min(), ys.max() + 1
    parts[name] = (np.dstack([img, a * 255]).clip(0, 255).astype(np.uint8)[y0:y1, x0:x1], int(x0), int(y0))


def blank(): return np.zeros((H, W, 3), np.float32), np.zeros((H, W), bool)


# chest, with a neck that goes on behind the head and a ball in the shoulder behind each guard
img, m = put('torso'); u = blank()
for x, r in ((424, 17), (454, 15), (486, 19), (516, 14), (538, 12)): tube(*u, (x + 4, 214), (x, 335), r)
u[1][:, :] &= ~((np.mgrid[0:H, 0:W][0] < 236)); ball(*u, 214, 452, 84); ball(*u, 742, 520, 62)
save('torso', img, m, u)
# legs and belly: the belly goes on up inside the chest and behind the belt
img, m = put('legs'); img[716:764, 480:660] = img[768:816, 480:660]; hid = np.zeros((H, W), bool); hid[716:772, 470:655] = True
gap = poly([(402, 760), (500, 760), (480, 800), (452, 850), (398, 884), (396, 830)]) & (label != names.index('legs') + 1); full = img.clip(0, 255).astype(np.uint8)
full = cv2.inpaint(full, (gap | (poly([(330, 910), (330, 800), (420, 760), (490, 760), (470, 800), (400, 860), (370, 910)]) & ~poly([(470, 780), (400, 860), (380, 900), (700, 900), (700, 780)]))).astype(np.uint8), 5, cv2.INPAINT_TELEA).astype(np.float32)
full[gap] = full[gap] * .55 + 6; save('legs', img, m & ~hid, (full, gap | hid | m))
img, m = put('strap'); save('strap', img, m)
img, m = put('tail'); save('tail', img, m)
# arms: a rod runs on inside each joint
for k, (s, e, w) in enumerate(((JOINTS['s0'], JOINTS['e0'], JOINTS['w0']), (JOINTS['s1'], JOINTS['e1'], JOINTS['w1']))):
    img, m = put(f'pad{k}'); save(f'pad{k}', img, m)
    at = lambda p, q, f: (p[0] + (q[0] - p[0]) * f, p[1] + (q[1] - p[1]) * f)
    img, m = put(f'upper{k}'); u = blank(); tube(*u, at(s, e, -.06), at(s, e, .5), 34); ball(*u, *s, 40); tube(*u, at(s, e, .8), at(s, e, 1.03), 26); save(f'upper{k}', img, m, u)
    img, m = put(f'fore{k}'); u = blank(); ball(*u, *e, 34); tube(*u, at(e, w, .8), at(e, w, 1.04), 22); save(f'fore{k}', img, m, u)
    img, m = put(f'hand{k}'); u = blank(); ball(*u, w[0], w[1] + 12, 26); save(f'hand{k}', img, m, u)
# the palm side of the fists, for raised arms: each hangs straight down from its wrist
p, x, y = fist(RGB[1180:1330, 330:470]); parts['palm0'] = (p, JOINTS['w0'][0] + x, JOINTS['w0'][1] + y)
p = cv2.resize(p[:, ::-1], None, fx=.93, fy=.97, interpolation=cv2.INTER_AREA); parts['palm1'] = (p, round(JOINTS['w1'][0] + x * .93), round(JOINTS['w1'][1] + y * .97))
# head: lamps out and mouth closed up, because the game draws both itself
img, m = put('head'); im = img.clip(0, 255).astype(np.uint8); yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
for x, y in (JOINTS['eye0'], JOINTS['eye1']):
    q = np.hypot(xx - x, yy - y); z = q < 25; c = 15 + 16 * (np.mod(q, 7.5) < 2.2) * np.clip(1 - q / 30, 0, 1) + 14 * np.clip(1 - np.hypot(xx - x + 9, yy - y + 9) / 9, 0, 1)
    k = np.clip((25 - q) / 5, 0, 1)[..., None]; im = (im * (1 - k) + c[..., None] * tone(1) * k).clip(0, 255).astype(np.uint8)
line = np.zeros((H, W), np.uint8); cv2.polylines(line, [np.array([(452, 243), (456, 249), (470, 254), (500, 261), (522, 264), (534, 261), (534, 257)], np.int32)], False, 1, 11)
im = cv2.inpaint(im, line, 4, cv2.INPAINT_TELEA); save('head', im.astype(np.float32), m)

os.makedirs(OUT, exist_ok=True); info = {}
for n, (p, x, y) in parts.items(): cv2.imwrite(f'{OUT}/{n}.webp', p, [cv2.IMWRITE_WEBP_QUALITY, 92]); info[n] = [x, y, p.shape[1], p.shape[0]]
json.dump({'about': 'Where each part of the hero sits in the whole picture. Made by tools/people/rig.py.', 'size': [W, H], 'joints': JOINTS, 'parts': info}, open('data/hero.json', 'w', newline='\n'), indent=1)
print({n: v[2:] for n, v in info.items()}, sum(os.path.getsize(f'{OUT}/{n}.webp') for n in info) // 1024, 'KB')

if len(sys.argv) > 2:                                                                 # a sheet of poses, to check the cuts
    def reach(s, t, a, b, bend):
        dx, dy = t[0] - s[0], t[1] - s[1]; l = min(max(math.hypot(dx, dy), abs(a - b) + 1), (a + b) * .995); g = math.atan2(dy, dx); c = math.acos(max(-1, min(1, (a * a + l * l - b * b) / (2 * a * l)))); q = g + c * bend
        return (s[0] + a * math.cos(q), s[1] + a * math.sin(q)), (s[0] + l * math.cos(g), s[1] + l * math.sin(g))
    OX, OY, CW, CH = 260, 320, 1500, 1500
    def draw(C, n, pivot, to, deg, axis=90., flip=1.):
        """Turns a part by [deg]; [flip] -1 shows it rolled over around the bone that lies along [axis]."""
        p, x, y = parts[n]; R = lambda g: np.array([[math.cos(math.radians(g)), -math.sin(math.radians(g))], [math.sin(math.radians(g)), math.cos(math.radians(g))]]); L = R(deg + axis) @ np.diag([1, flip]) @ R(-axis)
        t = L @ np.array([x - pivot[0], y - pivot[1]]) + [to[0] + OX, to[1] + OY]; q = p.astype(np.float32); q[..., :3] *= q[..., 3:] / 255
        q = cv2.warpAffine(q, np.column_stack([L, t]).astype(np.float32), (CW, CH), flags=cv2.INTER_AREA); C[:] = q[..., :3] + C * (1 - q[..., 3:] / 255)
    def ang(p, q): return math.degrees(math.atan2(q[1] - p[1], q[0] - p[0]))
    def pose(h0, h1, b0, b1, head, bob=0):
        C = np.full((CH, CW, 3), (62, 46, 44), np.float32); J = JOINTS; z = (0, bob); add = lambda p: (p[0], p[1] + bob); draw(C, 'legs', (0, 0), (0, 0), 0); draw(C, 'torso', (0, 0), z, 0); draw(C, 'strap', J['strap'], add(J['strap']), 0); draw(C, 'tail', (0, 0), z, 0); draw(C, 'head', J['neck'], add(J['neck']), head)
        for k, (t, b) in enumerate(((h0, b0), (h1, b1))):
            s, e, w = J[f's{k}'], J[f'e{k}'], J[f'w{k}']; E1, W1 = reach(add(s), t, math.dist(s, e), math.dist(e, w), b); u = ang(add(s), E1) - ang(s, e); f = ang(E1, W1) - ang(e, w); u = (u + 180) % 360 - 180
            way = ang(E1, W1); inside = (90 - way) * (1, -1)[k]; inside = (inside + 180) % 360 - 180; flip = -1 if inside > 135 or inside < -45 else 1; ax = ang(e, w)
            if flip < 0: draw(C, f'palm{k}', w, W1, way - 90, 90, -1)
            else: draw(C, f'hand{k}', w, W1, f)
            draw(C, f'upper{k}', s, add(s), u); draw(C, f'fore{k}', e, E1, f, ax, flip); draw(C, f'pad{k}', s, add(s), u * (.3, .12)[k])
        return C
    J = JOINTS; sheet = np.hstack([pose(J['w0'], J['w1'], 1, -1, 0), pose((20, 60), (930, 90), -1, 1, 5, -14), pose((330, 700), (905, 1150), 1, -1, -6)]); cv2.imwrite(sys.argv[2], cv2.resize(sheet, None, fx=.5, fy=.5, interpolation=cv2.INTER_AREA))
