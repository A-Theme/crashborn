// Every car as numbers: body curves (see hull() in core.glsl), extra parts, and paint. Colours are screen values 0-255.
const f = (n) => Number.isInteger(n) ? n + '.' : '' + n;
const col = `vec3 L(float r, float g, float b) { return pow(vec3(r, g, b) / 255., vec3(2.2)); }
void gls(inout Mat m) { m = Mat(vec3(.005, .006, .008), 0., 1.15, .02); }
void clr(inout Mat m) { m = Mat(vec3(.55, .58, .6), .3, 1.2, .03); }
void blk(inout Mat m) { m = Mat(vec3(.006), 0., .5, .05); }
void mat_(inout Mat m) { m = Mat(vec3(.02), 0., .3, .4); }
void mp(inout Mat m, vec3 c) { m = Mat(c, .45, 1., .03); }
void pl(inout Mat m, vec3 c) { m = Mat(c, .08, 1., .04); }
float el(vec2 p, vec2 c, vec2 r) { return (length((p - c) / r) - 1.) * min(r.x, r.y); }
vec2 hexc(vec2 p, float s) { p /= s; vec2 r = vec2(1., 1.7320508), h = r * .5, a = mod(p, r) - h, b = mod(p - h, r) - h; vec2 g = dot(a, a) < dot(b, b) ? a : b; return g; }
float hexe(vec2 p, float s) { vec2 g = abs(hexc(p, s)); return .5 - max(dot(g, vec2(.5, .8660254)), g.x); }
`;
const DOOR = `float seam(vec3 p) { if (abs(p.z) < 1.3) return 0.; vec2 a = vec2(1., .72), b = vec2(1.2, 1.35), c = vec2(1.02, 2.1), d = vec2(-.42, .72), e = vec2(-.5, 2.2); float s = min(min(seg(p.xy, a, b), seg(p.xy, b, c)), min(seg(p.xy, a, d), seg(p.xy, d, e))); return 1. - S(.01, .024, s); }`;
const NOSEAM = 'float seam(vec3 p) { return 0.; }';
// body shell with cabin, wheel wells, floor and four wheels
const shell = ({ k, R = .86, xf = 2.42, xr = -1.62, zo = 2.1, ra = .97, cab = [1.6, .35, .1, .25], kk = .1, wk = 1, zin = 1.68, pre = '', seam = DOOR }) => col + `
vec2 shell(vec3 p) { float b = hull(p, 0, BP(${k.map(f).join(',')})), c = cabin(p, 0, ${cab.map(f).join(',')}); ${pre}
  float id = c < b ? 2. : 1., d = smin(b, c, ${f(kk)}), a = arch(p, ${f(xf)}, ${f(xr)}, ${f(R)}, ${f(ra)}, ${f(zin)}); d = smax(d, -a, .03); if (-a > min(b, c) - .01) id = 3.; return vec2(d * .5, id); }
void under(inout vec2 r, vec3 p) { U(r, box(p - vec3(.3, .52, 0.), vec3(3.1, .16, 1.3), .05), 3.); wheel(r, p, ${f(xf)}, ${f(R)}, ${f(zo)}, ${wk}); wheel(r, p, ${f(xr)}, ${f(R)}, ${f(zo)}, ${wk}); }
float wd(vec3 p) { return min(length(p.xy - vec2(${f(xf)}, ${f(R)})), length(p.xy - vec2(${f(xr)}, ${f(R)}))); }
const float RA = ${f(ra)};
${seam}
`;
const X = [-4.7, 4.7];

// ---- family A: low racers with a teardrop canopy and separate wings over the wheels (models 1, 2, 3, 4, 7)
const lowCurves = (o = {}) => [
  [[-4.2, 1.9], [-3, 2.12], [-1.7, 2.2], [-.2, 1.84], [.7, 1.82], [2.2, 2.16], [3.2, 2.08], [4.15, 1.8]],
  o.C || [[-4.2, 1.95], [-2.5, 2.05], [0, 1.95], [1.4, 1.75], [2.6, 1.48], [3.6, 1.14], [4.15, .96]],
  o.F || [[-4.2, 1.9], [-3, 2.2], [-1.8, 2.28], [-.5, 1.7], [.5, 1.45], [1.4, 1.98], [2.2, 2.24], [3, 2.05], [3.7, 1.5], [4.15, 1.02]],
  [[-4.2, .75], [-3, .42], [3, .4], [4.1, .45]],
  o.V || [[-3.5, 0], [-1.5, .12], [.6, .15], [1.8, .42], [2.8, .5], [3.6, .25], [4.1, 0]],
  [[-1.1, 0], [.2, .4], [1.2, 0]],
  o.KT || [[-4, 2], [-3, 2.3], [-1.3, 2.62], [-.3, 2.6], [.7, 2.28], [1.6, 1.8], [2.3, 1.3]],
  o.KW || [[-3.9, .4], [-2.2, .75], [-.4, 1.12], [.8, 1.02], [1.6, .6], [2.1, .05]],
  o.NX || [[0, 3.9], [.5, 3.78], [.9, 3.78], [1.35, 4.14], [1.8, 4.08], [2.2, 3.5], [3, 2]],
  [[0, -3.9], [1.6, -4], [2.3, -3.7], [3, -3]]];
const low = (parts, paint, o) => ({ x: X, curves: lowCurves(o), glsl: shell({ k: [.35, .78, 1.05, .16, .16, .26, .12, .12], wk: 0, cab: [1.7, .4, .12, .3], ...(o && o.s) }) + `
float split(vec3 p, float out_) { float az = abs(p.z); return max(max(abs(p.y - .4) - .07, p.x - CZ(8, az) - out_), max(2.9 - p.x, az - 2.12)) * .7; }
vec2 map(vec3 p) { vec2 r = shell(p); under(r, p); float az = abs(p.z); ${parts} return r; }
bool lamp(vec3 p) { return el(vec2(p.x, abs(p.z)), vec2(1.95, .82), vec2(.3, .13)) < 0. && p.y > 1.2; }
void side(vec3 p, vec3 n, inout Mat m) { if (n.z * sign(p.z) > .25 && el(p.xy, vec2(.1, 1.98), vec2(1.15, .33)) < 0.) gls(m); }
void paint(vec3 p, vec3 n, float id, inout Mat m) { float az = abs(p.z); if (id == 91.) m = Mat(vec3(.3), .9, .8, .2); ${paint} if (id == 1. && p.x > 3.05 && p.x > CZ(8, az) - .3 && seg(vec2(az, p.y), vec2(.6, .68), vec2(1.6, .84)) < .035 + .035 * az) m = Mat(vec3(.006), 0., .3, .4); }` });
const wingA = (id, extra = '') => `{ float y = 2.5 + .14 * az; U(r, max(max(abs(p.y - y - .1 * (p.x + 4.)) - .05, abs(p.x + 3.95) - .34), az - 1.78) * .8, ${id}.); U(r, box(vec3(p.x + 3.95, p.y - 2.85, az - 1.76), vec3(.42, .24, .045), .02), ${id}.); U(r, box(vec3(p.x + 3.65, p.y - 2.3, az - .42), vec3(.4, .3, .06), .02), ${id}.); ${extra} }`;

// ---- family B: sharp wedges with a pointed nose (models 5, 11, 20)
const wedge = (paint, o = {}) => ({ x: X, curves: [
  ['lin', [-4.1, 1.95], [-3.4, 2.18], [-2.4, 2.27], [-1.2, 2.22], [0, 1.95], [1, 1.95], [2, 2.24], [2.9, 2.2], [4.1, 1.75]],
  ['lin', [-4.1, 2.2], [-2, 2.3], [0, 2.2], [1.4, 1.95], [2.6, 1.72], [4.1, 1.3]],
  ['lin', [-4.1, 2.12], [-2.6, 2.22], [-1.5, 2.2], [-.3, 1.82], [.7, 1.76], [1.6, 2.06], [2.6, 2.04], [3.4, 1.72], [4.1, 1.22]],
  ['lin', [-4.1, .8], [-3.2, .42], [3.1, .4], [4.1, .52]],
  [[-4, 0], [1, .02], [2, .1], [3, .06], [4, 0]],
  ['lin', [-.9, 0], [0, .34], [.7, .3], [1.3, 0]],
  ['lin', [-4.1, 2.3], [-3, 2.5], [-1.2, 2.68], [-.4, 2.66], [.4, 2.45], [1.6, 1.98], [2.6, 1.62], [3, 1.4]],
  ['lin', [-4.1, 1.45], [-1.6, 1.4], [0, 1.36], [1.2, 1.2], [2.3, .92], [2.9, .7]],
  ['lin', [0, 4.1], [.9, 3.92], [1.9, 3.5], [2.35, 3.05], [3, 2.4]],
  ['lin', [0, -4], [1.4, -4.02], [2.2, -3.65], [3, -3]]],
  glsl: shell({ k: [.45, .8, 1.15, .22, .14, .1, .08, .05], ra: 1.0, cab: [1.9, .75, .03, .1], kk: .04, wk: o.wk ?? 1, pre: 'b = max(b, -max(max(quad(vec2(abs(p.z), p.y), vec2(-.1, .36), vec2(1.3, .36), vec2(1.76, 1.02), vec2(-.1, 1.08)), CZ(8, abs(p.z)) - .34 - p.x), .2 - p.x));' }) + `
vec2 map(vec3 p) { vec2 r = shell(p); under(r, p); float az = abs(p.z); vec3 q = vec3(p.x, p.y, az);
  U(r, bar(q, vec3(4.12, 1.14, 0.), vec3(3.58, 1.16, 1.86), .06), 12.); U(r, bar(q, vec3(3.58, 1.16, 1.86), vec3(3.72, .42, 1.36), .1), 12.); U(r, bar(q, vec3(3.72, .42, 1.36), vec3(4.18, .4, .52), .09), 12.); U(r, bar(q, vec3(4.18, .4, .55), vec3(4.2, .4, 0.), .09), 12.); U(r, bar(q, vec3(4.18, .42, .55), vec3(3.72, 1.1, 1.62), .055), 13.);
  vec3 w = vec3(p.x + 3.72, p.y - ${f(o.wy ?? 2.72)}, p.z); w.xy = rot(.1) * w.xy; U(r, max(box(w, vec3(.46, .05, 1.82), .03), quad(vec2(w.x, az), vec2(-.46, 0.), vec2(.4, 0.), vec2(.46, 1.45), vec2(-.36, 1.82))), 10.); U(r, box(vec3(p.x + 3.6, p.y - 2.4, az - .95), vec3(.35, ${f((o.wy ?? 2.72) - 2.38)}, .05), .02), 14.);
  U(r, box(vec3(p.x - .4, p.y - .5, az - 1.86), vec3(1., .12, .12), .04), 14.); return r; }
bool hood(vec3 p) { float az = abs(p.z), w = p.x > 0. ? mix(1.3, .52, S(0., 3.3, p.x)) : 1.32; return az < w && p.y > 1.2 && p.x < 3.35 - az * .3; }
void paint(vec3 p, vec3 n, float id, inout Mat m) { float az = abs(p.z), w = wd(p); ${paint} if (id == 1. && p.x > 2.9 && p.y < 1.1 && az < 1.78 && CZ(8, az) - p.x > .1 && n.y < .7) m = Mat(vec3(.007), 0., .2, .5); }` });
const hexes = (c1, c2) => `if (id < 3. && hood(p)) { blk(m); float fr = S(2.05, 3.2, p.x) , bk = S(.35, -.1, p.x) * S(-2.1, -.6, p.x); float e = hexe(p.xz + vec2(.1, 0.), .3); if (max(fr, bk) > .02 && e > mix(.5, .07, max(fr, bk))) ${c1}; if (p.x > .55 && p.x < 2.3 && abs(az - mix(.92, .62, S(.55, 2.3, p.x))) < .075) clr(m); if (box2(p.xz + vec2(1.75, 0.), vec2(.42, .26), .2) < 0.) clr(m); }
  if (id < 3. && !hood(p) && w < RA + .2 && n.y < .75) mat_(m); if (id < 3. && p.y < .6) mat_(m); if (id == 12. || id == 13.) blk(m); if (id == 14.) mat_(m);`;

// ---- family C: long-nose coupes with a tall wing (models 6, 10)
const coupe = (paint, o = {}) => ({ x: X, curves: [
  [[-4.2, 1.85], [-3, 2.14], [-1.7, 2.2], [-.3, 1.9], [.8, 1.86], [2.2, 2.16], [3.1, 2.08], [4.2, 1.6]],
  [[-4.2, 2.05], [-2, 2.2], [0, 2.05], [1.2, 1.98], [2.4, 1.86], [3.4, 1.62], [4.2, 1.34]],
  [[-4.2, 1.95], [-3, 2.18], [-1.7, 2.24], [-.5, 1.8], [.6, 1.74], [1.5, 1.98], [2.4, 2.06], [3.2, 1.86], [4.2, 1.24]],
  [[-4.2, .8], [-3.2, .42], [3.2, .42], [4.1, .55]],
  [[-4, 0], [0, 0], [1.4, .1], [2.6, .16], [3.6, .1], [4.2, 0]],
  [[-1, 0], [0, .26], [1.1, 0]],
  [[-4.1, 2.12], [-3, 2.36], [-1.6, 2.68], [-.8, 2.72], [-.1, 2.6], [.7, 2.2], [1.3, 1.9], [2, 1.5]],
  [[-4.1, .85], [-2.6, 1.18], [-1, 1.38], [0, 1.4], [.9, 1.3], [1.5, 1]],
  ['lin', [0, 3.98], [.5, 4.08], [1.05, 3.95], [1.7, 3.62], [2.2, 3.05], [3, 2]],
  [[0, -4], [1.6, -4.02], [2.2, -3.65], [3, -3]]],
  glsl: shell({ k: [.4, .8, 1.1, .2, .14, .2, .1, .07], cab: [1.95, .62, .07, .16], kk: .06, wk: o.wk, pre: 'b = max(b, -max(max(quad(vec2(abs(p.z), p.y), vec2(-.1, .5), vec2(1.5, .5), vec2(1.74, 1.1), vec2(-.1, 1.02)), CZ(8, abs(p.z)) - .34 - p.x), .2 - p.x));' }) + `
vec2 map(vec3 p) { vec2 r = shell(p); under(r, p); float az = abs(p.z); vec3 q = vec3(p.x, p.y, az);
  U(r, max(max(max(abs(p.y - .45) - .09, p.x - CZ(8, az) - .16), 2.9 - p.x), az - 2.08) * .7, 12.); U(r, bar(q, vec3(4.1, .5, .42), vec3(4.12, 1.1, .5), .075), 12.); U(r, bar(q, vec3(3.66, .5, 1.72), vec3(3.62, 1.2, 1.76), .085), 12.); U(r, bar(q, vec3(4.12, 1.1, .5), vec3(3.62, 1.2, 1.76), .075), 13.); U(r, bar(q, vec3(4.12, 1.1, .5), vec3(4.0, 1.0, 0.), .075), 13.);
  vec3 w = vec3(p.x + 3.95, p.y - ${f(o.wy ?? 3.05)}, p.z); vec3 v = w; v.xy = rot(.14) * v.xy; U(r, max(box(v, vec3(.42, .05, 1.95), .04), -10.), 10.); U(r, box(vec3(w.x, w.y - .02, az - 1.95), vec3(.5, .22, .045), .03), 10.); U(r, box(vec3(p.x + 3.7, p.y - 2.55, az - .85), vec3(.24, .5, .055), .03), 14.);
  U(r, box(vec3(p.x - .4, p.y - .48, az - 1.78), vec3(1., .1, .12), .04), 14.); return r; }
bool lamp(vec3 p) { return box2(rot(-.25) * (vec2(p.x, abs(p.z)) - vec2(1.62, .88)), vec2(.24, .16), .08) < 0. && p.y > 1.3; }
void glass(vec3 p, vec3 n, float id, inout Mat m) { float az = abs(p.z); if (id == 2. && ((p.x > -.35 && p.x < 1.32 && az < 1.02 - .1 * p.x && n.x > .12) || (n.z * sign(p.z) > .45 && p.x > -2.3 && p.x < .55 && p.y > 2.02 && p.y < 2.5 + .1 * p.x))) gls(m); }
void paint(vec3 p, vec3 n, float id, inout Mat m) { float az = abs(p.z), w = wd(p); ${paint} if (id == 1. && p.x > 2.9 && p.y < 1.1 && az < 1.78 && CZ(8, az) - p.x > .1 && n.y < .7) m = Mat(vec3(.007), 0., .2, .5); }` });

// ---- family D: cab-forward supercars with a big curved windscreen (models 8, 9, 12)
const dome = (o) => ({ x: X, curves: [
  o.W || [[-4.25, 1.75], [-3, 2.14], [-1.8, 2.24], [-.3, 1.84], [.6, 1.82], [2, 2.2], [2.9, 2.2], [3.7, 1.9], [4.25, 1.3]],
  o.C || [[-4.25, 2.1], [-2, 2.2], [.4, 2.05], [1.8, 1.8], [2.9, 1.62], [3.7, 1.4], [4.25, 1.2]],
  o.F || [[-4.25, 1.95], [-3, 2.2], [-1.8, 2.28], [-.5, 1.8], [.5, 1.7], [1.5, 2], [2.4, 2.12], [3.2, 1.88], [4.25, 1.16]],
  [[-4.25, .85], [-3.2, .42], [3.3, .42], [4.2, .5]],
  [[-4, 0], [.5, .02], [1.8, .16], [2.8, .2], [3.7, .08], [4.2, 0]],
  [[-1.1, 0], [-.1, .42], [1, 0]],
  o.KT || [[-4.2, 2.1], [-3, 2.42], [-1.6, 2.7], [-.6, 2.76], [.5, 2.6], [1.7, 2.12], [2.6, 1.65], [3.1, 1.25]],
  o.KW || [[-4.2, .85], [-2.4, 1.1], [-.6, 1.36], [.8, 1.34], [1.9, 1.08], [2.7, .65], [3.05, .2]],
  o.NX || [[0, 4.2], [.8, 4.12], [1.5, 3.86], [2, 3.4], [2.4, 2.7], [3, 2]],
  o.TX || [[0, -4.05], [1.4, -4.1], [2.1, -3.7], [3, -3]]],
  glsl: shell({ k: [.42, .8, 1.1, .2, .16, .26, .1, .1], cab: [1.9, .55, .1, .22], kk: .08, wk: 1, zo: o.zo ?? 2.12, pre: o.pre ?? 'b = max(b, -max(max(quad(vec2(abs(p.z), p.y), vec2(-.1, .5), vec2(1.5, .5), vec2(1.8, 1.06), vec2(-.1, 1.02)), CZ(8, abs(p.z)) - .3 - p.x), .2 - p.x));' }) + (o.fn || '') + `
vec2 map(vec3 p) { vec2 r = shell(p); under(r, p); float az = abs(p.z); vec3 q = vec3(p.x, p.y, az); U(r, box(vec3(p.x - .4, p.y - .48, az - 1.76), vec3(1., .1, .12), .04), 14.); ${o.parts} return r; }
void paint(vec3 p, vec3 n, float id, inout Mat m) { float az = abs(p.z), w = wd(p); if (id == 14.) mat_(m); ${o.paint} if (id == 1. && p.x > 2.9 && p.y < 1.1 && az < 1.78 && CZ(8, az) - p.x > .1 && n.y < .7) m = Mat(vec3(.007), 0., .2, .5); }` });
// cranium and crossed bones, drawn from circles and lines; < 0 inside
const bones = `float bones(vec2 p) { float d = min(seg(p, vec2(-.52, -.34), vec2(.52, .34)), seg(p, vec2(-.52, .34), vec2(.52, -.34))) - .085; vec2 a = abs(p); d = min(d, min(length(a - vec2(.6, .3)), length(a - vec2(.5, .43))) - .11);
  float h = min(length((p - vec2(0., .12)) * vec2(1., 1.1)) - .34, box2(p - vec2(0., -.2), vec2(.17, .14), .04)); d = min(max(d, -(h - .05)), h); d = max(d, -(length(vec2(a.x, p.y) - vec2(.14, .08)) - .095)); d = max(d, -(length((p - vec2(0., -.07)) * vec2(1.4, 1.)) - .045)); return d; }
`;

export const cars = {
  car_model_01: low(`U(r, split(p, .1), 11.); ${wingA(10, 'U(r, max(quad(p.xy, vec2(-1.9, 2.4), vec2(-3.5, 2.98), vec2(-4.2, 3.0), vec2(-4.1, 2.1)), abs(p.z) - .05) * .9, 10.);')}`,
    `if (id < 3.) pl(m, L(246., 170., 8.)); if (id == 2.) { blk(m); if (n.z * sign(p.z) > .25 && el(p.xy, vec2(.1, 1.98), vec2(1.15, .33)) < 0.) m = Mat(vec3(.06), 0., 1.2, .05); if (box2(p.xz + vec2(1.9, 0.), vec2(.75, .42), .3) < 0.) { pl(m, L(246., 170., 8.)); if (box2(p.xz + vec2(1.9, 0.), vec2(.5, .2), .15) < 0.) clr(m); } }
     if (id == 1. && az > .5 && az < 1. && p.x > .4 && p.x < 1.7 && p.y > 1.2) blk(m); if (lamp(p)) clr(m); if (id == 1. && p.y < .56) mat_(m); if (id == 10. || id == 11.) blk(m);`),
  car_model_02: low(`U(r, split(p, .12), 11.); ${wingA(10)}`,
    `vec3 s = L(118., 120., 127.); if (id < 3.) mp(m, s); if (id == 2.) { side(p, n, m); if (az < mix(.42, .72, S(-1.5, .6, p.x)) || n.x > .5) gls(m); if (box2(p.xz + vec2(1.9, 0.), vec2(.7, .4), .3) < 0.) { pl(m, L(205., 28., 30.)); if (box2(p.xz + vec2(1.95, 0.), vec2(.42, .16), .12) < 0.) clr(m); } }
     if (id == 1. && az > .5 && az < .95 && p.x > .5 && p.x < 1.8 && p.y > 1.2) blk(m); if (lamp(p)) clr(m); if (id == 1. && p.y < .56) mat_(m); if (id == 10. || id == 11.) pl(m, L(214., 26., 30.));`),
  car_model_03: low(`U(r, split(p, .1), 11.); ${wingA(10, 'U(r, max(max(quad(p.xy, vec2(-3.3, 2.2), vec2(-4.4, 2.3), vec2(-4.55, 3.15), vec2(-4.15, 3.1)), abs(az - 1.5 - .1 * (p.y - 2.3)) - .05), -10.), 10.);')}`,
    `vec3 s = L(206., 22., 34.); if (id < 3.) pl(m, s); if (id < 3. && p.x < .75 + .5 * az + .25 * p.y - .4 && p.x > -2.1 - .5 * (p.y - 1.)) m = Mat(vec3(.022), 0., .8, .2); if (id == 2.) { m = Mat(vec3(.02), 0., .8, .18); if (p.x > -.5) gls(m); if (az < .62 + .12 * (p.x + 1.) && p.x < -.85 && p.x > -2.75) { pl(m, s); if (el(p.xz, vec2(-1.75, 0.), vec2(.38, .2)) < 0.) clr(m); } }
     if (lamp(p)) clr(m); if (id == 1. && p.y < .56) mat_(m); if (id == 11.) blk(m); if (id == 10.) pl(m, s);`),
  car_model_04: low(`U(r, max(split(p, .14), .95 - az), 11.); ${wingA(10, 'U(r, max(quad(vec2(p.x, az), vec2(-1.7, -.1), vec2(-1.9, .3), vec2(-3.7, 1.1), vec2(-3.6, -.1)), abs(p.y - 2.62 + .02 * (p.x + 1.7)) - .09) * .8, 10.);')}`,
    `vec3 s = L(17., 24., 112.), g = L(206., 160., 66.); if (id < 3.) mp(m, s); if (id == 2.) { side(p, n, m); if (el(p.xz, vec2(.45, 0.), vec2(1.7, .62)) < 0. || p.x > .9) gls(m); } if (lamp(p)) clr(m); if (id == 1. && p.y < .56) mat_(m); if (id == 10. || id == 11.) pl(m, g); if (id == 10. && el(p.xz, vec2(-2.35, 0.), vec2(.4, .17)) < 0. && n.y > .5) clr(m);`),
  car_model_07: low(`U(r, max(split(p, .1), -10.), 11.); U(r, box(vec3(p.x + 3.75, p.y - 2.28, p.z), vec3(.42, .22, 1.95), .1), 10.); U(r, box(vec3(p.x + 3.75, p.y - 2.52, az - .62), vec3(.25, .12, .16), .05), 13.); U(r, max(abs(az - 2.03) - .1, max(abs(p.x - 3.55 + .3 * (p.y - .7)) - .5, min(abs(p.y - .72), abs(p.y - .95)) - .045)), 11.);`,
    `float k = clamp(n.y, 0., 1.); vec3 s = mix(L(8., 46., 54.), L(66., 26., 104.), S(.1, .5, k)); s = mix(s, L(20., 18., 26.), S(.8, .98, k)); s = mix(s, L(150., 40., 112.), S(.35, .62, k) * (1. - S(.62, .85, k)) * .8); s = mix(s, L(176., 84., 40.), S(.55, .72, n.x) * (1. - S(.75, .9, n.x)) * .7); s = mix(s, L(12., 96., 92.), S(.2, .7, -n.x) * .6); vec3 lm = L(200., 226., 30.);
     if (id < 3.) m = Mat(s, .6, 1.3, .03); if (id == 2.) side(p, n, m); if (id == 2. && p.x > -.6 + .8 * (2.6 - p.y)) gls(m); if (id == 2. && az < .1 + .12 * S(-1., .6, p.x) && p.x < .75) pl(m, lm); if (el(p.xz, vec2(-1.6, 0.), vec2(.55, .3)) < 0. && id == 2.) clr(m);
     if (id == 1. && p.x > 1.2 && p.x < 3.35 && abs(az - (.62 + .2 * (p.x - 1.2))) < .06 + .1 * (p.x - 1.2) && p.y > .9) pl(m, lm); if (id == 1. && abs(az - .95) < .22 && p.x > .2 && p.x < 1.5 && p.y > 1.2) blk(m); if (lamp(p)) clr(m); if (id == 1. && p.y < .5) mat_(m); if (id == 10.) { m = Mat(vec3(.03), 0., 1., .1); if (az < .07) pl(m, lm); } if (id == 11.) m = Mat(s * .8, .5, 1., .05); if (id == 13.) clr(m);`),

  car_model_05: wedge(`if (id < 3.) m = Mat(vec3(.02), .3, 1., .1); if (id < 3. && hood(p)) blk(m); vec3 g = L(240., 92., 24.); if (id < 3. && p.y > 1.7 && quad(vec2(p.x, az), vec2(-.5, 1.25), vec2(-2.3, 1.3), vec2(-2.6, 1.72), vec2(-1.7, 1.75)) < 0.) pl(m, g); if (id < 3. && hood(p) && p.x > .5 && p.x < 2.2 && abs(az - .82 + .12 * (p.x - .5)) < .08) clr(m); if (box2(p.xz + vec2(1.8, 0.), vec2(.42, .24), .2) < 0. && id == 2.) clr(m);
    if (id == 1. && p.y < .58) mat_(m); if (id == 12. || id == 13.) pl(m, g); if (id == 10.) m = Mat(vec3(.2), .5, .9, .15); if (id == 14.) mat_(m); if (id == 91.) m = Mat(vec3(.3), .9, .8, .2);`, { wy: 2.5, wk: 0 }),
  car_model_11: wedge(`vec3 g = L(112., 206., 38.); if (id < 3.) mp(m, g); if (id < 3. && n.x > .97 && p.y < .5) mat_(m); ${hexes('mp(m, g)')} if (id == 10.) { m = Mat(vec3(.05), .2, .9, .15); if (n.y > .5 && az < 1. && hexe(p.xz, .3) > .08 + .3 * az) mp(m, g); } if (id == 91.) m = Mat(vec3(.03), .2, .8, .2); if (id == 92.) mp(m, g);`),
  car_model_20: wedge(`vec3 g = L(196., 199., 204.); if (id < 3.) pl(m, g); ${hexes('pl(m, g)')} if (id == 10.) { m = Mat(vec3(.04), .2, .9, .15); if (n.y > .5 && az < 1. && hexe(p.xz, .3) > .08 + .3 * az) pl(m, g); } if (id == 91.) m = Mat(vec3(.03), .2, .8, .2); if (id == 92.) pl(m, g);`),

  car_model_06: coupe(`vec3 s = L(208., 82., 12.); if (id < 3.) mp(m, s); glass(p, n, id, m); if (lamp(p) && id < 3.) clr(m); if (id == 2. && box2(p.xz + vec2(2.35, 0.), vec2(.36, .2), .1) < 0.) blk(m); if (id == 1. && p.y < .58) mat_(m);  if (id == 12. || id == 13. || id == 10. || id == 14.) blk(m); if (id == 91.) m = Mat(vec3(.3), .9, .8, .2);`, { wk: 0, wy: 2.9 }),
  car_model_10: coupe(`vec3 s = L(142., 8., 28.), g = L(214., 160., 28.); if (id < 3.) mp(m, mix(vec3(.012), s, S(-2.2, -.7, p.x + .25 * (p.y - 1.6)))); glass(p, n, id, m); if (lamp(p) && id < 3.) clr(m); if (id == 2. && box2(p.xz + vec2(2., 0.), vec2(.4, .26), .18) < 0.) clr(m); if (id == 1. && p.y < .58) mat_(m); 
    if (id == 12. || id == 13.) mp(m, g); if (id == 14.) mat_(m); if (id == 10.) { blk(m); if (n.x > .3 && az < 1.5) pl(m, L(232., 84., 30.)); if (n.y > .7 && abs(p.x + 3.95) < .27 && az < 1.6 && abs(p.x + 3.95) > .2) pl(m, L(232., 84., 30.)); } if (id == 91.) m = Mat(vec3(.03), .2, .8, .2); if (id == 92.) mp(m, g);`, { wk: 1 }),

  car_model_08: dome({ parts: `
      U(r, bar(q, vec3(4.3, .74, 0.), vec3(4.24, .74, .62), .07), 12.); U(r, bar(q, vec3(4.24, .74, .62), vec3(4.08, 1.08, .95), .08), 12.); U(r, bar(q, vec3(4.08, 1.08, .95), vec3(3.4, 1.12, 2.), .085), 12.); U(r, bar(q, vec3(3.4, 1.12, 2.), vec3(3.62, .42, 1.92), .09), 12.); U(r, bar(q, vec3(3.62, .42, 1.92), vec3(4.16, .4, 1.), .09), 12.); U(r, bar(q, vec3(4.16, .4, 1.), vec3(4.24, .74, .62), .07), 12.); U(r, bar(q, vec3(4.16, .4, 1.), vec3(4.28, .4, 0.), .08), 12.);
      { float y = 2.86 - .14 * (p.x + 1.4) * (p.x + 1.4) * .5 - .1 * az; float pl_ = quad(vec2(p.x, az), vec2(-.35, -.4), vec2(-1.05, .95), vec2(-3.7, 1.18), vec2(-3.5, -.4)); pl_ = min(pl_, quad(vec2(p.x, az), vec2(-3.2, .4), vec2(-3., 1.2), vec2(-4.45, 1.5), vec2(-4.1, .55))); U(r, max(pl_, abs(p.y - y + .12) - .16) * .7, 13.); }`,
    paint: `vec3 s = L(24., 32., 156.), t = L(14., 140., 204.); if (id < 3.) mp(m, s); if (id == 2. && p.x > -.95 + .9 * (2.65 - p.y)) gls(m); if (id < 3. && p.x > .2 && p.x < 2.35 && abs(az - mix(1.02, .6, S(.2, 2.35, p.x))) < .09 && p.y > 1.7) clr(m);
      if (id == 1. && p.y > 1. && abs(az - (1.3 + .16 * (3.4 - p.x) * .5 - .1)) < .1 + .05 * (p.x - 1.) && p.x > 1.2) mp(m, t); if (id == 1. && n.z * sign(p.z) > .3 && p.x < .2 && abs(p.y - 1.75 - .16 * (-p.x)) < .17) { blk(m); if (abs(p.y - 1.75 + .16 * p.x) < .05) mp(m, t); } if (id == 1. && p.y < .58) mat_(m); 
      if (id == 13.) { mp(m, mix(t, L(20., 96., 190.), S(-2.2, -.6, p.x))); if (p.x > -1.15 - .3 * az) mp(m, s); float v = fract((p.x + .55 * az) * 1.1); if (v < .06 && p.x < -1.) blk(m); if (el(p.xz, vec2(-1.75, 0.), vec2(.62, .3)) < 0.) { m = Mat(vec3(.16), .3, 1.1, .05); } }
      if (id == 12.) mp(m, t); if (id == 91.) m = Mat(vec3(.03), .2, .8, .2); if (id == 92.) mp(m, t);` }),
  car_model_09: dome({ fn: bones, parts: `
      U(r, bar(q, vec3(4.24, 1.12, .3), vec3(3.62, 1.16, 1.72), .09), 12.); U(r, bar(q, vec3(4.24, 1.12, .3), vec3(4.26, .64, .5), .085), 12.); U(r, bar(q, vec3(4.26, .64, .5), vec3(3.66, .66, 1.84), .08), 12.); U(r, bar(q, vec3(3.62, 1.16, 1.72), vec3(3.66, .66, 1.84), .08), 12.); U(r, box(vec3(p.x - 4.2, p.y - 1.1, p.z), vec3(.09, .13, .34), .06), 12.);
      U(r, max(max(abs(p.y - .4) - .1, p.x - CZ(8, az) - .08), max(2.9 - p.x, az - 1.9)) * .7, 13.);
      { float x0 = -3.55 - .32 * az; float y = 3.02 + .05 * az; U(r, max(max(abs(p.y - y - .12 * (p.x - x0)) - .05, abs(p.x - x0) - .42 + .06 * az), az - 1.95) * .75, 10.); U(r, max(max(abs(az - 1.93 - .06 * (p.y - 2.6)) - .05, quad(p.xy, vec2(-3.6, 1.95), vec2(-3.2, 2.05), vec2(-3.75, 3.12), vec2(-4.6, 3.1))), -10.) * .8, 10.); }`,
    paint: `vec3 rd = L(230., 58., 30.); if (id < 3.) m = Mat(vec3(.014), .1, 1., .05); if (id == 2. && p.x > .02 + .9 * (2.65 - p.y)) { gls(m); m.col = mix(L(66., 26., 104.), L(16., 110., 92.), S(-.7, .8, p.z + .4 * (p.x - 1.4))) * .55; m.metal = .75; }
      if (id == 1. && p.x > .9 && p.y > .95 && n.y > .1) { float c = az - (1.02 + .02 * (p.x - 2.)); if (abs(c) < .2) pl(m, vec3(.75)); if (abs(c) < .145) pl(m, rd); } if (id < 3. && n.z * sign(p.z) > .25 && p.x < 1. && p.x > -3.9) { float c = p.y - (1.92 + .1 * sin(p.x * .9)); if (abs(c) < .1) pl(m, vec3(.75)); if (abs(c) < .062) pl(m, rd); }
      if (id == 2. && bones(vec2(p.z, p.x + .72) * 1.02) < 0.) pl(m, vec3(.85)); if (id == 1. && p.z > 0. && n.y > .3 && bones((rot(.35) * (p.zx - vec2(1.52, 2.62))) * 1.75) < 0. && p.y > 1.2) pl(m, vec3(.85)); if (id == 2. && box2(p.xz + vec2(2.25, 0.), vec2(.5, .15), .1) < 0.) clr(m); if (id == 1. && p.y > 1.2 && box2(rot(.3) * (vec2(p.x, az) - vec2(1.9, 1.28)), vec2(.34, .1), .08) < 0.) clr(m);
      if (id == 1. && p.y < .55) mat_(m); if (id == 12. || id == 10.) m = Mat(vec3(.36), .8, .9, .15); if (id == 13.) pl(m, rd); if (id == 91.) m = Mat(vec3(.03), .2, .8, .2); if (id == 92.) pl(m, rd); if (id < 3. && p.x < -3.6 && abs(p.y - 1.45) < .16 && az > .9) pl(m, rd);` }),
  car_model_12: dome({ NX: [[0, 4.24], [.7, 4.1], [1.3, 3.86], [1.9, 3.45], [2.3, 2.8], [3, 2]], parts: `
      U(r, max(max(abs(p.y - .42) - .09, p.x - CZ(8, az) - .14), max(2.8 - p.x, az - 2.04)) * .7, 12.); U(r, bar(q, vec3(4.26, 1.1, 0.), vec3(3.56, 1.12, 1.9), .085), 12.); U(r, bar(q, vec3(4.2, 1.08, .85), vec3(4.24, .45, .7), .09), 12.); U(r, bar(q, vec3(3.56, 1.12, 1.9), vec3(3.66, .45, 1.86), .1), 12.); { float y = 2.72 + .06 * az; float w = max(quad(vec2(p.x, az), vec2(-3.35, -.4), vec2(-3.45, 1.1), vec2(-4.45, 1.95), vec2(-4.1, -.4)), abs(p.y - y) - .06); U(r, w * .8, 10.); U(r, box(vec3(p.x + 3.95, p.y - 2.55, az - 1.78), vec3(.36, .3, .05), .03), 10.); }`,
    paint: `vec3 sv = L(188., 192., 200.), bl = L(24., 112., 206.), nv = L(12., 18., 62.); vec3 s = mix(sv, bl, S(1.7, .1, p.x)); s = mix(s, nv, S(-.6, -2.4, p.x)); if (id < 3.) mp(m, s); float hw = p.x > 0. ? mix(1.12, .5, S(.2, 4., p.x)) : 1.08; if (id == 2. || (id == 1. && az < hw && p.y > 1.)) blk(m); if (id == 2. && p.x > .3) gls(m);
      if (id == 2. && abs(az - .7) < .045 && p.x < .3) pl(m, vec3(.85)); if (id == 2. && az < .45 && p.x < -.3 && p.x > -1.9 && fract((p.x + .7 * az) * 2.2) < .35) m = Mat(vec3(.12), .2, 1., .1); if (id == 2. && box2(p.xz + vec2(2.5, 0.), vec2(.55, .18), .12) < 0.) clr(m); if (id < 3. && p.x > .5 && p.x < 2.1 && abs(az - mix(.88, .74, S(.5, 2.1, p.x))) < .08) clr(m);
      if (id == 1. && n.y > .15 && p.x > 1.7 && p.x < 3.5 && az > 1.15 && az < 2. && fract((p.x + .9 * az) * 1.75) < .42) blk(m); if (id == 1. && max(az - .3, abs(p.x - 3.4) - .3 + .8 * az * step(3.4, p.x)) < 0. && p.y > .85) { pl(m, vec3(.8)); if (max(az - .24, abs(p.x - 3.4) - .24 + .8 * az * step(3.4, p.x)) < 0.) blk(m); }
      if (id == 1. && p.y < .58) mat_(m);  if (id == 12.) blk(m); if (id == 10.) { blk(m); if (p.z > .7 && p.z < 1.6 && fract(p.z * 2.2) < .55 && n.y > .6) pl(m, vec3(.85)); } if (id == 91.) m = Mat(vec3(.05), .3, .8, .2); if (id == 92.) m = Mat(vec3(.45), .7, .9, .15);` }),

  // tall armoured car: narrow front, wide flat-sided rear, angled bumpers
  car_model_14: { zoom: 1.04, shift: .12, x: X, curves: [
    ['lin', [-4.42, 1.1], [-3.7, 1.7], [-2.3, 2.3], [-.5, 2.36], [.7, 2.1], [1.45, 1.55], [2.6, 1.45], [4, 1.2]],
    ['lin', [-4.42, 2.05], [-3.5, 2.72], [-1.6, 2.98], [.5, 2.96], [1.2, 2.8], [3, 1.98], [4, 1.62]],
    ['lin', [-4.42, 1.95], [-3.5, 2.6], [-1.6, 2.84], [.5, 2.82], [1.2, 2.62], [3, 1.86], [4, 1.52]],
    ['lin', [-4.42, 1.35], [-3.5, .95], [-2.8, .75], [.9, .7], [1.6, .6], [4, .7]], [[-4, 0], [4, 0]], [[-4, 0], [4, 0]], [[-4, 0], [4, 0]], [[-4, .2], [4, .2]],
    ['lin', [0, 4.05], [.9, 4], [1.25, 3.7], [3, 3.4]], ['lin', [0, -4.35], [1.05, -4.3], [2.4, -2.9], [3, -2.4]]],
    glsl: shell({ k: [.5, .85, 1.95, .95, .3, .05, .05, .05], R: .92, ra: 1.02, zo: 2.3, xf: 2.5, xr: -1.75, wk: 1, seam: NOSEAM, zin: 1.5 }) + `
vec2 map(vec3 p) { vec2 r = shell(p); if (r.y == 2.) r.y = 1.; under(r, p); float az = abs(p.z); vec3 q = vec3(p.x, p.y, az);
  { float c = quad(vec2(p.x, az), vec2(4.6, 1.42), vec2(4.42, 2.32), vec2(3.62, 2.36), vec2(3.78, 1.32)); float y = max(p.y - 1.62 + .5 * (4.4 - p.x), .42 - p.y); c = max(max(c, y), -max(quad(vec2(p.x, az), vec2(5., 1.62), vec2(5., 2.14), vec2(4.22, 2.16), vec2(4.22, 1.62)), abs(p.y - .95) - .3)); U(r, c * .7, 10.); }
  U(r, box(vec3(p.x - 3.35, p.y - 1.15, az - 1.45), vec3(.45, .2, .5), .04), 12.);
  { vec3 v = vec3(p.x - 2.35, p.y - 1.98, az - 1.75); v.xy = rot(.42) * v.xy; U(r, box(v, vec3(.95, .07, .55), .03), 11.); }
  U(r, max(max(quad(vec2(p.x, az), vec2(.95, -.2), vec2(.55, .72), vec2(-1.1, .8), vec2(-1.3, -.2)), abs(p.y - 2.99) - .08), -quad(vec2(p.x, az), vec2(2., -.2), vec2(2., .52), vec2(-.35, .52), vec2(-.6, -.2))) * .8, 13.);
  for (int i = 0; i < 4; i++) { vec3 v = vec3(p.x + .9 + .62 * float(i), p.y - 2.25, az - 2.16 + .24 * smoothstep(1., 2.8, .62 * float(i))); v.xy = rot(-.5) * v.xy; v.yz = rot(-.72) * v.yz; U(r, box(v, vec3(.1, .34, .12), .03), 12.); }
  U(r, box(vec3(p.x + 2.4, p.y - 2.93 - .09 * (p.x + 2.4), p.z), vec3(1.05, .1, .34), .04) * .9, 14.); return r; }
void paint(vec3 p, vec3 n, float id, inout Mat m) { float az = abs(p.z); vec3 g = L(50., 68., 42.), o = L(204., 160., 72.); if (id < 3. || id == 11.) mp(m, g); if (id == 10.) mp(m, o); if (id == 12.) mat_(m); if (id == 13.) mp(m, o); if (id == 14.) { mp(m, o); if (az < .17 && abs(p.x + 1.95) < .42) clr(m); }
  if (id == 1.) { if (p.x > .78 && p.x < 3.3 && az < .92 - .1 * p.x && n.y > .3) m = Mat(vec3(.004), 0., .4, .05); if (p.x > 1.1 && p.x < 2.6 && abs(az - .82) < .09 && n.y > .3) clr(m); if (n.x > .8 && p.y < 1.45 && p.y > 1.12) gls(m); if (n.x > .5 && abs(az - .75) < .16 && p.y > 1.46) pl(m, L(250., 214., 40.));
    if (n.z * sign(p.z) > .3 && abs(p.x - .42 + .55 * (p.y - 1.6)) < .24) mp(m, o); if (n.z * sign(p.z) > .3 && p.x < -2.9 && p.y < 1.75) mp(m, o); if (n.z * sign(p.z) > .3 && p.y < .92) mat_(m); if (p.x < -3.4 && az < .5) mp(m, o); if (abs(p.y - 1.95) < .02 && p.x < .8) m.col *= .3; if (wd(p) < RA + .13 && n.z * sign(p.z) > .5) mat_(m); }
  if (id == 91.) m = Mat(vec3(.05), .3, .8, .2); if (id == 92.) m = Mat(vec3(.16), .5, .8, .15); }` },

  // pickup in blocky blue-grey camouflage
  car_truck: { x: X, curves: [
    ['lin', [-4.3, 2.0], [-1.7, 2.05], [1.5, 2.02], [2, 2.1], [3.3, 2.1], [4.1, 1.86]],
    ['lin', [-4.3, 2.06], [-1.7, 2.06], [1.2, 2.2], [2, 2.2], [3.4, 2.1], [4.2, 1.95]],
    ['lin', [-4.3, 2.06], [-1.7, 2.06], [1.2, 2.06], [2, 2.06], [3.4, 1.96], [4.2, 1.74]],
    ['lin', [-4.3, .85], [-3, .62], [1.4, .6], [3.6, .7], [4.2, .8]], [[-4, 0], [1.2, 0], [1.8, .1], [3.4, .1], [4, 0]], [[-4, 0], [4, 0]], [[-4, 0], [4, 0]], [[-4, .2], [4, .2]],
    ['lin', [0, 4.12], [1.2, 4.08], [1.9, 3.9], [2.2, 3.5], [3, 3.2]], [[0, -4.28], [3, -4.25]]],
    glsl: shell({ k: [.35, .6, 1.7, .1, .1, .08, .06, .08], R: .95, ra: 1.08, zo: 2.17, xf: 2.45, xr: -1.95, wk: 3, zin: 1.6, seam: `float seam(vec3 p) { if (abs(p.z) < 1.5) return 0.; float a = min(abs(p.x - 1.28), min(abs(p.x + .28), abs(p.x + 1.62))); if (p.y < .85) a = 9.; return 1. - S(.012, .03, a); }`, pre: 'b = max(b, -box(p - vec3(-2.95, 2.25, 0.), vec3(1.12, .8, 1.68), .04));' }) + `
float cabq(vec3 p) { float az = abs(p.z); return max(quad(p.xy, vec2(1.72, 1.9), vec2(.72, 3.02), vec2(-1.42, 3.06), vec2(-1.72, 1.9)), az - 1.94 + .3 * max(p.y - 2., 0.)); }
vec2 map(vec3 p) { vec2 r = shell(p); if (r.y == 2.) r.y = 1.; under(r, p); float az = abs(p.z); U(r, (cabq(p) - .05) * .85, 20.);
  { float g = max(box(p - vec3(4.14, 1.36, 0.), vec3(.19, .62, 1.02), .07), -box(p - vec3(4.34, 1.38, 0.), vec3(.16, .46, .86), .04)); U(r, g, 10.); float zc = p.z - .245 * clamp(round(p.z / .245), -3., 3.); U(r, box(vec3(p.x - 4.24, p.y - 1.38, zc), vec3(.07, .47, .05), .03), 10.5); } U(r, box(p - vec3(4.12, .72, 0.), vec3(.24, .17, 1.72), .07), 12.); U(r, box(vec3(p.x - 4.1, p.y - .78, az - 1.05), vec3(.3, .3, .12), .06), 12.);
  U(r, box(vec3(p.x - 3.98, p.y - 1.42, az - 1.5), vec3(.12, .14, .36), .06), 13.); U(r, box(vec3(p.x - .25, p.y - .62, az - 1.98), vec3(1.25, .09, .2), .05), 12.); U(r, box(vec3(p.x + 4.28, p.y - .85, p.z), vec3(.1, .16, 1.8), .05), 12.); U(r, box(vec3(p.x + 4.24, p.y - 1.5, p.z), vec3(.06, .52, 1.6), .03), 21.);
  float fl = min(abs(length(p.xy - vec2(2.45, .95)) - 1.13), abs(length(p.xy - vec2(-1.95, .95)) - 1.13)) - .085; U(r, max(max(fl, abs(az - 2.06) - .1), .75 - p.y) * .9, 12.); U(r, box(vec3(p.x + 1.95, p.y - 1.95, az - 1.55), vec3(.15, .2, .2), .04), 12.);
  U(r, box(vec3(p.x - 1.35, p.y - 2.38, az - 2.12), vec3(.1, .14, .16), .04), 12.); U(r, box(p - vec3(-1.05, 3.12, 0.), vec3(.35, .05, .3), .03), 14.);
  U(r, box(p - vec3(2.7, 2.12, 0.), vec3(.95, .1, .62), .07), 1.); for (int i = 0; i < 2; i++) U(r, box(vec3(p.x + .02 + 1.36 * float(i), p.y - 1.72, az - 2.03), vec3(.15, .035, .05), .02), 12.);
  U(r, cylz((vec3(p.x - 4.36, p.y - .74, az - 1.42)).zyx, .11, .05, .02), 13.); U(r, box(vec3(p.x - 4.36, p.y - .66, az - .55), vec3(.09, .07, .05), .03), 15.); U(r, box(vec3(p.x - 3.93, p.y - 1.42, az - 1.5), vec3(.12, .2, .44), .05), 12.); U(r, box(vec3(p.x - 3.93, p.y - 1.12, az - 1.55), vec3(.14, .05, .3), .02), 16.);
  U(r, box(vec3(p.x - 2.7, p.y - 2.23, az - .32), vec3(.4, .03, .12), .02), 14.); return r; }
float h2(vec2 p) { p = fract(p * vec2(.3183, .3678) + .1); p *= 17.; return fract(p.x * p.y * (p.x + p.y)); }
vec3 camo(vec3 p, vec3 n) { vec3 a = abs(n); vec2 q = a.y > .82 ? p.xz : a.z > a.x ? p.xy + 7. : p.zy + 13.; vec2 c = floor(q / .13); float b = h2(floor(q / .52)) * .55 + h2(floor(q / .26) + 3.) * .35 + h2(c + 9.) * .22; return b > .68 ? L(25., 27., 32.) : b > .5 ? L(54., 58., 68.) : L(82., 88., 102.); }
void paint(vec3 p, vec3 n, float id, inout Mat m) { float az = abs(p.z); if (id < 3. || id == 20. || id == 21.) m = Mat(camo(p, n), .05, .6, .12); if (id == 1. && p.x < -1.75 && p.y < 2.03 && az < 1.7 && p.x > -4.12) mat_(m); if (id == 1. && p.y < .74) mat_(m);
  if (id == 20.) { float zz = n.z * sign(p.z); if (n.x > .4 && az < 1.66 - .3 * (p.y - 2.) && p.y > 2.12 && p.y < 2.96) gls(m); if (zz > .5 && (quad(p.xy, vec2(1.18, 2.2), vec2(.56, 2.86), vec2(-.2, 2.86), vec2(-.2, 2.2)) < 0. || quad(p.xy, vec2(-.4, 2.2), vec2(-.4, 2.86), vec2(-1.2, 2.86), vec2(-1.36, 2.2)) < 0.)) gls(m); if (n.x < -.6 && p.y > 2.2 && p.y < 2.85 && az < 1.4) gls(m); if (zz > .5 && min(abs(p.x + .3), abs(p.x - 1.28 + .8 * max(p.y - 2.1, 0.))) < .02) m.col *= .2; }
  if (id == 1. && n.y > .5 && abs(az - .62) < .05 && p.x > 1.9 && p.x < 3.2) blk(m); if (id == 10.) { m = Mat(vec3(.045), .2, .5, .3); m.gloss = .9; m.rough = .12; if (n.x > .6 && az < .9 && p.y > .92 && p.y < 1.86) mat_(m); } if (id == 10.5) m = Mat(vec3(.05), .3, 1., .1); if (id == 12.) m = Mat(vec3(.014), 0., .6, .22); if (id == 13.) { clr(m); m.col = vec3(1.7, 1.75, 1.8); } if (id == 14.) blk(m); if (id == 15.) m = Mat(vec3(.45), .9, .9, .15); if (id == 16.) pl(m, L(240., 140., 30.)); if (id == 91.) m = Mat(vec3(.07), .6, .8, .22); }` },

  // classic muscle car with an engine showing at the back
  car_muscle: { x: X, curves: [
    [[-4.3, 1.92], [-3, 2.17], [-1.8, 2.21], [-.2, 1.97], [1.2, 1.97], [2.5, 2.12], [4.3, 1.9]],
    [[-4.3, 2.1], [-2.5, 2.22], [0, 2.12], [1.2, 2.1], [3, 2.02], [4.3, 1.82]],
    [[-4.3, 2.3], [-3, 2.42], [-1.7, 2.42], [-.3, 2.08], [1.2, 2.02], [2.5, 2.08], [4.3, 1.8]],
    ['lin', [-4.3, .9], [-3.2, .5], [3.3, .46], [4.3, .72]], [[-4, 0], [4, 0]], [[-1, 0], [.2, .1], [1.3, 0]],
    [[-3.9, 2.1], [-2.9, 2.5], [-1.6, 2.86], [-.5, 2.9], [.2, 2.72], [1, 2.2], [1.4, 1.9]], [[-3.9, 1.3], [-2.5, 1.62], [-.8, 1.78], [.6, 1.72], [1.4, 1.5]],
    ['lin', [0, 4.3], [1.5, 4.22], [1.9, 4.1], [2.15, 3.7], [3, 3.2]], [[0, -4.2], [1.7, -4.25], [2.2, -3.9], [3, -3.4]]],
    glsl: shell({ k: [.55, .85, 1.2, .14, .16, .16, .1, .08], R: .95, ra: 1.05, cab: [2, .55, .05, .14], kk: .05, wk: 2, zo: 2.14, xr: -1.75, pre: 'b = max(b, -box(p - vec3(4.35, 1.42, 0.), vec3(.22, .24, 1.68), .06)); c = max(c, -box(p - vec3(-3.3, 2.75, 0.), vec3(.95, .55, .75), .05)); b = max(b, -box(p - vec3(-3.3, 2.5, 0.), vec3(.8, .45, .75), .05));' }) + `
vec2 map(vec3 p) { vec2 r = shell(p); under(r, p); float az = abs(p.z); vec3 q = vec3(p.x, p.y, az);
  for (int i = 0; i < 2; i++) { vec3 h = vec3(p.x - 4.2, p.y - 1.42, az - .98 - .46 * float(i)); U(r, max(length(h.yz) - .185, abs(h.x) - .09), 13.); U(r, max(abs(length(h.yz) - .2) - .028, abs(h.x) - .11), 12.); }
  U(r, box(p - vec3(4.27, 1.02, 0.), vec3(.1, .07, 1.82), .06), 12.); { float yc = p.y - 1.42 - .1 * clamp(round((p.y - 1.42) / .1), -1., 1.); U(r, box(vec3(p.x - 4.14, yc, p.z), vec3(.05, .018, .72), .012), 17.); } U(r, box(p - vec3(4.2, 1.42, 0.), vec3(.05, .19, .05), .02), 12.); U(r, box(vec3(p.x + .15, p.y - 1.62, az - 1.97), vec3(.16, .03, .05), .02), 12.); U(r, box(vec3(p.x - 2.05, p.y - 2.13, az - .92), vec3(.42, .1, .2), .07), 1.); U(r, box(vec3(p.x - .35, p.y - .56, az - 1.96), vec3(1.0, .12, .13), .06), 12.);
  U(r, box(p - vec3(-3.25, 2.46, 0.), vec3(.55, .32, .5), .06), 12.); U(r, box(vec3(p.x + 3.25, p.y - 2.86, az - .3), vec3(.5, .12, .16), .06), 12.); U(r, box(p - vec3(-3.3, 2.9, 0.), vec3(.22, .2, .13), .05), 16.); U(r, cylz(vec3(p.x + 2.62, p.y - 2.82, p.z), .2, .32, .04), 12.); U(r, cylz(vec3(p.x + 3.95, p.y - 2.78, p.z), .24, .5, .05), 12.); U(r, bar(q, vec3(-2.7, 2.8, .5), vec3(-3.9, 2.95, .62), .07), 12.); U(r, bar(q, vec3(-3.9, 2.95, .62), vec3(-4.35, 2.75, .7), .09), 12.); return r; }
void paint(vec3 p, vec3 n, float id, inout Mat m) { float az = abs(p.z), zz = n.z * sign(p.z); vec3 g = L(76., 76., 80.); if (id < 3.) m = Mat(g, .7, 1.1, .035); if (id == 1. && n.y > .6 && p.x > 1.1 && p.x < 4.05 && az < .62) m = Mat(vec3(.008), 0., .4, .16); if (id == 1. && n.x > .5 && p.x > 2.2 && p.x < 2.6 && abs(az - .92) < .17 && p.y > 2.08) mat_(m);
  if (id == 2.) { if (n.x > .3 && p.x > -.2 && az < 1.3 && p.y > 2.12) gls(m); float sw = quad(p.xy, vec2(.92, 2.18), vec2(.12, 2.68), vec2(-1.35, 2.72), vec2(-1.75, 2.26)); if (zz > .3 && sw < .05) { if (sw < 0. && abs(p.x + .55) > .05) gls(m); else m = Mat(vec3(.5), .8, 1., .1); } }
  if (id == 1. && p.x > 4.05 && az < 1.7 && p.y > 1.16 && p.y < 1.68) mat_(m); if (id == 1. && p.x < -2.4 && az < .77 && p.y > 1.9 && p.y < 2.32) mat_(m); if (id == 1. && n.x > .6 && p.y < .92) mat_(m); if (id == 12.) m = Mat(vec3(.62), .95, 1., .05); if (id == 12. && p.y < .72 && fract(p.x * 5.) < .3) m.col *= .3; if (id == 13.) { clr(m); float l = length(vec2(p.y - 1.42, abs(az - 1.21) - .23)); m.col = l < .07 ? vec3(2.6) : l < .1 ? vec3(.4) : vec3(1.25); } if (id == 17.) m = Mat(vec3(.05), .5, .9, .12); if (id == 16.) pl(m, L(220., 24., 30.)); if (id == 91.) m = Mat(vec3(.55), .95, 1., .08); }` },

  car_unknown: dome({ parts: `U(r, max(max(abs(p.y - .42) - .08, p.x - CZ(8, az) - .08), max(2.8 - p.x, az - 2.)) * .7, 12.);`,
    paint: `if (id < 3.) m = Mat(vec3(.12, .125, .135), 0., .7, .12); if (id == 2. && ((p.x > .1 && az < 1.12) || (n.z * sign(p.z) > .4 && p.x > -2.2 && p.y > 2.02 && p.y < 2.48))) m = Mat(vec3(.05, .055, .065), 0., .8, .12); if (id == 1. && p.y < .58) mat_(m); if (id == 12.) mat_(m); if (id == 91. || id == 92.) m = Mat(vec3(.2), .2, .5, .3);` }),
};

// ---- the three big trucks: tractor plus trailer in one picture
const BX = [-11.1, 11.1], none = [[-1, 0], [1, 0]];
const rig = (o) => ({ x: BX, big: true, cx: 0, curves: [
  ...[o.cab.W, o.cab.C, o.cab.F || o.cab.C, o.cab.B, none, none, none, none, o.cab.NX, o.cab.TX],
  ...[o.box.W, o.box.C, o.box.F || o.box.C, o.box.B, none, none, none, none, o.box.NX, o.box.TX]],
  shade: o.shade, glsl: col + NOSEAM + (o.fn || '') + `
float cr(vec3 p, float x) { return length(p.xy - vec2(x, .95)); }
void fender(inout vec2 r, vec3 p, float x, float a, float b, float id) { vec2 q = vec2(p.x - x, p.y - .95); float l = length(q), az = abs(p.z); float d = max(max(abs(l - 1.2) - .13, abs(az - ${f(o.fz[0])}) - ${f(o.fz[1])}), max(a - p.y, b * q.x - q.y - .9)); U(r, d * .9, id); }
vec2 map(vec3 p) { float az = abs(p.z); vec2 r = vec2(hull(p, 0, BP(${o.cab.k.map(f).join(',')})) * .48, 1.); float t = hull(p, 10, BP(${o.box.k.map(f).join(',')})); ${o.pre || ''} U(r, t * .55, 2.);
  ${o.axles.map((x) => `wheel(r, p, ${f(x)}, .95, ${f(o.zo)}, 1);`).join(' ')} ${o.parts} return r; }
void paint(vec3 p, vec3 n, float id, inout Mat m) { float az = abs(p.z), zz = n.z * sign(p.z); if (id == 91.) m = Mat(vec3(.04), .2, .8, .2); ${o.paint} }` });

cars.car_model_15 = rig({ shade: [5.3, 4.1, 1.95, .62, -4.2, 5.3, 1.75, .34], zo: 2.08, fz: [1.75, .36], axles: [7.35, 3.1, -8.2],
  cab: { k: [.5, .95, 2.4, .12, .05, .5, .1, .5], W: [[4.9, 1.8], [6.5, 1.98], [8, 1.92], [9.5, 1.5]], C: [[4.9, 4.2], [6, 4.32], [7, 4.2], [8, 3.65], [8.9, 2.7], [9.5, 1.6]], B: [[4, 1.05], [9.6, .8]], NX: [[0, 9.5], [.8, 9.36], [1.3, 9.05], [1.7, 8.55], [2, 8.1], [3, 6.8]], TX: [[0, 5], [3, 5]] },
  box: { k: [.4, .98, 2.9, .3, .16, .7, .2, .4], W: [[-9.7, 1.5], [-8.2, 1.95], [-2, 2.08], [3.5, 2.02], [5, 1.9]], C: [[-9.7, 2.9], [-8.6, 3.5], [-5, 4.02], [0, 4.32], [4.8, 4.3]], B: ['lin', [-9.7, 1.75], [-8.2, 1.55], [-6.4, 1.55], [-4, 1.95], [5, 2.2]], NX: [[0, 4.92], [3, 4.8]], TX: [[0, -9.7], [1.2, -9.5], [1.9, -8.7], [3, -7]] },
  parts: `{ float y = 1.42 + .5 * max(1. - pow((p.x - 7.35) / 1.5, 2.), 0.) + .5 * max(1. - pow((p.x - 3.1) / 1.5, 2.), 0.); float c = smax(smax(p.y - y, az - 2.1 + .1 * max(p.y - 1., 0.), .3), .5 - p.y, .1); c = smax(c, max(p.x - 9.72 + .36 * az * az, 1.45 - p.x), .1); c = max(c, -max(min(cr(p, 7.35), cr(p, 3.1)) - 1.08, 1.2 - az)); U(r, c * .6, 10.); }
    U(r, box(p - vec3(3.2, 1.9, 0.), vec3(1.4, .35, .9), .1), 12.); { float c = max(max(quad(p.xy, vec2(-9.3, 1.75), vec2(-9.6, 1.25), vec2(-6.4, 1.15), vec2(-3.6, 1.98)), az - 1.98), -max(cr(p, -8.2) - 1.08, 1.2 - az)); U(r, c * .8, 11.); } U(r, box(p - vec3(-2.6, 4.18 + .055 * (p.x + 2.6), 0.), vec3(4.6, .12, .42), .06) * .9, 13.);`,
  paint: `vec3 sv = L(136., 139., 144.), gr = L(24., 100., 32.), lm = L(122., 192., 26.); if (id == 1.) { mp(m, sv); if (p.x > 5.5) { if (az > 1.36 && quad(p.xy, vec2(8.5, 2.45), vec2(7.5, 3.75), vec2(5.95, 3.75), vec2(6.05, 2.45)) < 0.) gls(m); if (n.x > .3 && az < 1.2 && p.x > 7. && p.y > 2.45 && az > .035) gls(m); if (n.x > .35 && az < 1. && p.y < 2.36) { m = Mat(vec3(.03), .1, .7, .2); if (fract(p.y * 6.) < .3) m.col = vec3(.002); } } if (p.y > 4.1 && az < .5) pl(m, lm); }
    if (id == 2.) { float s = S(-3.4, 1.6, p.x - 1.1 * abs(p.y - 3.1)); mp(m, mix(gr, sv, s)); if (zz > .3 && p.x > -3.6 && p.x < 3.6) { float a = p.x + 1.15 * abs(p.y - 3.05); if (abs(a - .2) < .16 && p.y > 3.05) pl(m, L(60., 170., 226.)); if (min(abs(a - 1.1), min(abs(a - 1.75), abs(a - 2.4))) < .035) blk(m); } if (p.x < -8.6 + .35 * (p.y - 2.)) gls(m); if (p.x < -3.8 && p.y > 3.32 + .1 * (p.x + 5.)) m.col *= .35; }
    if (id == 10.) mp(m, lm); if (id == 11.) mp(m, L(92., 178., 34.)); if (id == 12.) mat_(m); if (id == 13.) { mp(m, lm); if (abs(p.x - .6) < .7 && az < .25) clr(m); } if (id == 92.) m = Mat(vec3(.5), .7, .9, .15);` });

const fist = `float fist(vec2 p) { float d = 9.; for (int i = 0; i < 4; i++) { vec2 q = p - vec2(-.6 + .4 * float(i), .12 + .1 * sin(float(i) * 1.1)); d = min(d, box2(q, vec2(.16, .56 - .05 * abs(float(i) - 1.2)), .14)); } d = min(d, box2(rot(.12) * (p - vec2(-.02, -.6)), vec2(.62, .17), .15)); return d; }
`;
const brute = (c) => rig({ shade: [6.4, 4.2, 2.1, .62, -4, 6.4, 1.75, .3], zo: 2.2, fz: [1.82, .42], axles: [8.85, 4.75, -9.1], fn: fist,
  cab: { k: [.3, .9, 2.1, .3, .1, .4, .1, .2], W: [[2, 1.2], [4.6, 1.6], [6.6, 1.84], [8.6, 1.6], [10.3, 1.1]], C: [[2, 2], [3.9, 2.5], [4.7, 4.1], [5.6, 4.7], [6.4, 4.68], [7.5, 4.15], [8.7, 3.55], [9.6, 2.95], [10.3, 2]], F: [[2, 1.9], [3.9, 2.2], [4.7, 3.7], [5.6, 4.3], [6.4, 4.25], [7.5, 3.65], [8.7, 3.05], [9.6, 2.45], [10.3, 1.7]], B: [[2, 1], [10, .75]], NX: [[0, 10.35], [.6, 10.28], [1.1, 9.9], [1.6, 9.1], [3, 7]], TX: [[0, 2.4], [3, 2.4]] },
  box: { k: [.45, .92, 3., .22, .3, .32, .16, .2], W: ['lin', [-10.65, 1.75], [-9.6, 2.2], [-7.6, 2.24], [1, 1.86], [4.9, 1.45]], C: ['lin', [-10.65, 3.9], [-9.8, 4.26], [-7, 4.3], [3.6, 3.95], [4.9, 3.6]], B: ['lin', [-10.65, 2.7], [-9.7, 1.9], [-8, 1.72], [-6.6, 1.72], [-4.8, 2.3], [4.9, 2.75]], NX: [[0, 4.85], [1.5, 4.5], [3, 4]], TX: [[0, -10.6], [1.6, -10.5], [2.3, -9.9], [3, -9]] },
  pre: 't = max(t, -max(cr(p, -9.1) - 1.12, 1.2 - az));',
  parts: `fender(r, p, 8.85, .72, -.1, 10.); fender(r, p, 4.75, .72, .0, 10.); U(r, box(vec3(p.x - 6.8, p.y - .95, az - 1.75), vec3(1.05, .34, .36), .1), 10.); U(r, box(p - vec3(3.4, 1.7, 0.), vec3(1.6, .4, .8), .1), 12.); U(r, box(p - vec3(6., .7, 0.), vec3(3.6, .2, 1.2), .05), 12.);
    U(r, max(max(max(abs(p.y - .62) - .13, p.x - 10.62 + .3 * az), 9.75 - p.x), az - 2.25) * .8, 11.); U(r, box(vec3(p.x - 10.35, p.y - .95, az - .5), vec3(.12, .3, .08), .04), 11.); { float k = max(quad(p.xy, vec2(-7.7, 1.9), vec2(-7.2, 1.15), vec2(-6., 1.2), vec2(-4.4, 2.4)), az - 1.5); U(r, k * .8, 13.); } U(r, box(p - vec3(-3., 4.16 - .034 * (p.x + 3.), 0.), vec3(1.2, .06, .22), .03) * .9, 12.);`,
  paint: `vec3 bs = ${c.base}, ac = ${c.accent}, tp = ${c.top}; if (id == 1.) { ${c.metal ? 'mp' : 'pl'}(m, bs); if (p.y > 3.75 - .5 * (p.x - 6.2) * step(p.x, 6.2) * -1. && p.x > 4.2 && p.x < 6.5) mp(m, tp); if (zz > .2 && quad(p.xy, vec2(8.1, 3.15), vec2(6.95, 4.05), vec2(6.15, 4.05), vec2(6.3, 3.3)) < 0.) gls(m); if (n.x > .25 && p.x > 6.7 && p.x < 8.2 && az < 1. && p.y > 3.5) gls(m);
      if (zz > .1 && p.x > 8.35 && p.x < 9.4 && abs(p.y - 2.75 - .3 * (8.8 - p.x)) < .13) { clr(m); m.col = vec3(.85); } if (zz > .2 && min(quad(p.xy, vec2(8.4, 2.5), vec2(6.3, 3.05), vec2(5.4, 1.5), vec2(7.4, 1.5)), quad(p.xy, vec2(9.75, 1.5), vec2(9.35, 2.4), vec2(8.95, 2.45), vec2(9.2, 1.5))) < 0.) ${c.metal ? 'mp' : 'pl'}(m, ac); if (n.x > .3 && p.x > 9.3 && az < .8 && fract((p.y + .6 * az) * 3.4) < .42 && p.y > 1.3 && p.y < 2.7) mat_(m); if (id == 1. && p.x < 4.3) mat_(m); }
    if (id == 2.) { pl(m, bs); if (n.y > .55 || p.y > 3.86 - .034 * p.x + .06 * step(p.x, -7.)) mp(m, tp); else if (zz > .2 || n.x < -.3) { float lo = p.y - mix(2.2, 2.75, S(-6., 4., p.x)); if (lo < .22) mp(m, ac); if (p.x < -4.4 && p.x > -7.3 && p.y > 2.2 && p.y < 3.42 - .16 * (p.x + 7.3) && fract((p.x + .75 * p.y) * .95) < .42) mp(m, ac); if (abs(p.y - 3.62 + .034 * (p.x + 3.)) < .035 && p.x > -7.4) mp(m, ac);
        float h = fist(vec2((p.x + 8.85) * .92, (p.y - 3.05) * .92)); if (h < .1 && zz > .2) { blk(m); if (h < 0.) pl(m, vec3(.85)); } } }
    if (id == 10. || id == 11.) ${c.fender}; if (id == 12.) mat_(m); if (id == 13.) mp(m, ac); if (id == 92.) pl(m, ${c.rim}); if (id == 11. && n.x > .5 && abs(az - 1.35) < .3) { clr(m); m.col = vec3(.8); }` });
cars.car_model_16 = brute({ base: 'L(26., 26., 30.)', accent: 'L(206., 20., 28.)', top: 'L(134., 137., 144.)', fender: 'blk(m)', rim: 'L(214., 26., 34.)', metal: false });
cars.car_model_17 = brute({ base: 'L(196., 199., 205.)', accent: 'L(24., 40., 158.)', top: 'L(92., 97., 108.)', fender: 'pl(m, bs)', rim: 'L(22., 150., 222.)', metal: false });
