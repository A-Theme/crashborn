"""Checks the track shapes on the Shapes page and works out where start, strip, bridges and rails go. Writes data/shapes.json.

One unit is half a straight (28 cm). A curve goes one unit forward and one to the side, a straight two forward, so every joint
lies on a whole-number grid. The road is 21 cm wide. Two parts of the road may only meet where one straight crosses another at
right angles in the middle, with one of them raised on two risers. The shapes came out of a search over all half-turn, mirrored
and figure-of-eight loops of up to 12 curves and 8 straights.
"""
import json, math, os
R = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DX = [1, 0, -1, 0]; DY = [0, 1, 0, -1]
GAP = 0.86                                                 # units between two roads that lie side by side: 24 cm

def step(x, y, h, c):
    if c == 'S': return x + 2 * DX[h], y + 2 * DY[h], h
    n = (h + (1 if c == 'L' else -1)) % 4
    return x + DX[h] + DX[n], y + DY[h] + DY[n], n

def points(x, y, h, c, n=7):
    if c == 'S': return [(x + 2 * DX[h] * i / (n - 1), y + 2 * DY[h] * i / (n - 1)) for i in range(n)]
    k = (h + (1 if c == 'L' else -1)) % 4
    cx, cy = x + DX[k], y + DY[k]
    return [(cx - DX[k] * math.cos(i / (n - 1) * math.pi / 2) + DX[h] * math.sin(i / (n - 1) * math.pi / 2),
             cy - DY[k] * math.cos(i / (n - 1) * math.pi / 2) + DY[h] * math.sin(i / (n - 1) * math.pi / 2)) for i in range(n)]

_seen = {}
def meet(c1, h1, c2, h2, dx, dy):
    """How two pieces lie to each other: 0 apart, 1 too close, 2 crossing in the middle at right angles."""
    k = (c1, h1, c2, h2, dx, dy)
    if k not in _seen:
        if c1 == c2 == 'S' and (h1 - h2) % 2 and (DX[h1], DY[h1]) == (dx + DX[h2], dy + DY[h2]): _seen[k] = 2
        else: _seen[k] = int(any(math.hypot(p[0] - q[0], p[1] - q[1]) < GAP for p in points(0, 0, h1, c1) for q in points(dx, dy, h2, c2)))
    return _seen[k]

def look(shape):
    """The crossings as pairs of pieces, or None if the road would run into itself or does not close."""
    x = y = h = 0; P = []; over = []; n = len(shape)
    for i, c in enumerate(shape):
        for j in range(i - 1):
            if i == n - 1 and j == 0: continue
            c2, h2, x2, y2 = P[j]
            if abs(x2 - x) > 4 or abs(y2 - y) > 4: continue
            m = meet(c, h, c2, h2, x2 - x, y2 - y)
            if m == 1: return None
            if m == 2: over.append((j, i))
        P.append((c, h, x, y)); x, y, h = step(x, y, h, c)
    return over if (x, y, h) == (0, 0, 0) and len({k for o in over for k in o}) == 2 * len(over) else None

def same(shape):
    """One name for a shape, whatever piece it begins with, whichever way it is driven, and mirrored."""
    m = shape.translate(str.maketrans('LR', 'RL')); out = []
    for s in (shape, m, shape[::-1], m[::-1]): out += [s[i:] + s[:i] for i in range(len(s))]
    return min(out)

def size(shape):
    x = y = h = 0; X = []; Y = []
    for c in shape:
        for px, py in points(x, y, h, c): X.append(px); Y.append(py)
        x, y, h = step(x, y, h, c)
    return sorted((round((max(v) - min(v)) * 0.28 + 0.21, 2) for v in (X, Y)), reverse=True)

PARTS = {'one': {'curves': 6, 'straights': 4, 'risers': 2, 'rails': 12}, 'both': {'curves': 12, 'straights': 7, 'risers': 4, 'rails': 12}}
MINE = [
    ('Broken Eight', 'SSLLSLSRSRRS'), ('Elbow Drop', 'SSLSLLSSRSRR'), ('Double Knot', 'SLSRRRSLSRRR'), ('Shackles', 'SSLLLSRSRSLLLS'),
    ('Longhorn', 'SLLLSSRRSSLLLS'), ('Chain Gang', 'SSLSRRRSSLSRRR'), ('Snake Pit', 'SLSLSLLRSLRRSRSR'), ('Pile-Up', 'SSLLLSLRRSSLLLSLRR'),
    ('Goggles', 'SSLLLSRLRRLRSLLLSS'), ('Ram Horns', 'SLLLSLRRSSRRLSLLLS'),
    ('Horseshoe', 'SLSLLRRLLSLS'), ('Fork', 'SLSSLLRRLLSSLS'), ('Lightning', 'SSLSRLLSSLSRLL'), ('Dog Bone', 'SSLLRRLLSSLLRRLL'),
    ('Wrench', 'LSRLSLLRRLLSLRSL'), ('Fang', 'LRLSSLLRRLLSSLRL'), ('Girder', 'SSLLRSRLLSSLLRSRLL'), ('Stronghold', 'SSLSLLRRLLRRLLSLSS'),
    ('Hourglass', 'SLSLRRLLSSLLRRLSLS'), ('Bat Wing', 'LSRRSSRLRRLRSSRRSL'),
]

def raised(s):
    """Which road goes over at each crossing. The pieces on either side of a raised one slope, so none of them may lie under the
    other road, and two bridges keep a flat piece between their slopes."""
    o = look(s); n = len(s); best = None
    for m in range(1 << len(o)):
        up = [p[(m >> k) & 1] for k, p in enumerate(o)]; dn = [p[1 - ((m >> k) & 1)] for k, p in enumerate(o)]
        slope = {(u + d) % n for u in up for d in (-1, 0, 1)}
        if slope & set(dn) or any(min((a - b) % n, (b - a) % n) < 4 for a in up for b in up if a != b): continue
        flat = [i for i, c in enumerate(s) if c == 'S' and i not in slope and i not in dn]
        if best is None or (len(flat), 0 not in up) > (len(best[2]), 0 not in best[0]): best = (up, dn, flat)        # and rather not the start piece
    return best

def plan(i, name, s, campaign):
    n = len(s); assert raised(s) is not None, name + ' cannot be built'
    up, dn, flat = raised(s)
    first = 0 if campaign else max(flat or dn, key=lambda k: (s[k - 1] == 'S', -k))        # a straight run up to the line
    s = s[first:] + s[:first]; up = sorted((k - first) % n for k in up)
    _, dn, flat = [sorted((k - first) % n for k in v) for v in (up, dn, flat)]
    room = [k for k in flat if k] or [k for k in dn if k] or [k for k, c in enumerate(s) if c == 'S' and k]
    strip = max(room, key=lambda k: (s[(k + 1) % n] == 'S', s[k - 1] == 'S', -k))           # no curve right behind it if possible
    rails = set(up) | {k for u in up for k in ((u - 1) % n, (u + 1) % n) if s[k] != 'S'} | {k for k in range(n) if s[k] != 'S' and s[k - 1] == s[k - 2] == 'S'}
    c = sum(x != 'S' for x in s); st = n - c
    kit = next((k for k in ('one', 'both') if c <= PARTS[k]['curves'] and st <= PARTS[k]['straights'] and 2 * len(up) <= PARTS[k]['risers']), None)
    assert kit, name + ' needs more than both boxes'
    return {'id': i, 'name': name, 'shape': s, 'curves': c, 'straights': st, 'raised': up, 'strip': strip, 'rails': sorted(rails), 'risers': 2 * len(up), 'size_m': size(s), 'boxes': kit, 'campaign': campaign}

if __name__ == '__main__':
    names = json.load(open(os.path.join(R, 'data', 'characters.json'), encoding='utf-8'))['layouts']
    spec = json.load(open(os.path.join(R, 'data', 'tracks.json'), encoding='utf-8'))['layouts']
    out = [plan(f'shape_{i + 1}', nm, s, False) for i, (nm, s) in enumerate(MINE)] + [plan(l['id'], names[l['id']], l['shape'], True) for l in spec]
    assert len({same(o['shape']) for o in out}) == len(out), 'two shapes are the same'
    note = ['Original shapes, except the eight campaign layouts.', 'Parts per box: from the published box contents (6 curves; 4 straights with the start piece and the strip; 2 risers). One real scan used exactly that many.',
            'Rails: 12 in the box with the strip, none listed for the starter kit. Where they fit is not documented; "rails" lists the places that need them most (estimated).',
            'Two risers per bridge, one under each end of the raised straight: estimated from the box, which has two and allows one crossing.', 'Only one start piece per track: the game counts laps on it, so both boxes give 7 straights, not 8.']
    with open(os.path.join(R, 'data', 'shapes.json'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('{\n "source": "tools/make_shapes.py",\n "label": "estimated",\n "notes": ' + json.dumps(note) + ',\n "parts": ' + json.dumps(PARTS) + ',\n "shapes": [\n  ' + ',\n  '.join(json.dumps(o) for o in out) + '\n ]\n}\n')
    for o in out: print(o['name'], o['shape'], o['curves'], o['straights'], 'raised', o['raised'], 'strip', o['strip'], 'rails', o['rails'], o['size_m'], o['boxes'])
