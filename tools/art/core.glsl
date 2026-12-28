// Shared part of the car renderer: shape helpers, wheels, lighting and camera.
// Units are centimetres. x = forward (nose), y = up, z = side. Each car adds its own map() and paint().
uniform sampler2D uC; uniform vec2 uX;          // curve table and the x range it covers
uniform vec3 uRo, uR, uU, uF; uniform vec4 uCam; // camera; uCam = half width in cm, half height, perspective, shadow on
uniform vec2 uSize; uniform vec4 uSh[2]; uniform float uMask;
out vec4 outColor;

struct Mat { vec3 col; float metal; float gloss; float rough; };
struct BP { float za, zb, yb, tum, und, r1, r2, r3; };   // how a body is rounded and tucked in

float crv(int i, float u) { u = clamp(u, 0., 1.) * 511.; int a = int(u); return mix(texelFetch(uC, ivec2(a, i), 0).r, texelFetch(uC, ivec2(min(a + 1, 511), i), 0).r, fract(u)); }
float C(int i, float x) { return crv(i, (x - uX.x) / (uX.y - uX.x)); }
float CZ(int i, float z) { return crv(i, z / 3.); }
float smin(float a, float b, float k) { float h = max(k - abs(a - b), 0.) / k; return min(a, b) - h * h * k * .25; }
float smax(float a, float b, float k) { return -smin(-a, -b, k); }
float S(float a, float b, float x) { return smoothstep(a, b, x); }
float inr(float x, float a, float b) { return S(a - .02, a + .02, x) * (1. - S(b - .02, b + .02, x)); }
mat2 rot(float a) { float c = cos(a), s = sin(a); return mat2(c, s, -s, c); }
float box(vec3 p, vec3 b, float r) { vec3 q = abs(p) - b + r; return length(max(q, 0.)) + min(max(q.x, max(q.y, q.z)), 0.) - r; }
float box2(vec2 p, vec2 b, float r) { vec2 q = abs(p) - b + r; return length(max(q, 0.)) + min(max(q.x, q.y), 0.) - r; }
float seg(vec2 p, vec2 a, vec2 b) { vec2 q = p - a, e = b - a; return length(q - e * clamp(dot(q, e) / dot(e, e), 0., 1.)); }
float bar(vec3 p, vec3 a, vec3 b, float r) { vec3 q = p - a, e = b - a; return length(q - e * clamp(dot(q, e) / dot(e, e), 0., 1.)) - r; }
float cylz(vec3 p, float r, float h, float k) { vec2 q = vec2(length(p.xy) - r, abs(p.z) - h) + k; return length(max(q, 0.)) + min(max(q.x, q.y), 0.) - k; }
float quad(vec2 p, vec2 a, vec2 b, vec2 c, vec2 d) {   // signed distance to a four-corner shape
  vec2 v[4] = vec2[4](a, b, c, d); float m = dot(p - a, p - a), s = 1.;
  for (int i = 0, j = 3; i < 4; j = i, i++) { vec2 e = v[j] - v[i], w = p - v[i], q = w - e * clamp(dot(w, e) / dot(e, e), 0., 1.); m = min(m, dot(q, q));
    bvec3 t = bvec3(p.y >= v[i].y, p.y < v[j].y, e.x * w.y > e.y * w.x); if (all(t) || all(not(t))) s = -s; }
  return s * sqrt(m); }
float ext(float d2, float z, float h, float r) { vec2 w = vec2(d2, abs(z) - h) + r; return min(max(w.x, w.y), 0.) + length(max(w, 0.)) - r; }
void U(inout vec2 r, float d, float id) { if (d < r.x) r = vec2(d, id); }

// A body from ten curves: 0 half width, 1 centre height, 2 shoulder height, 3 underside, 4 valley beside the hood,
// 5 waist, 6 cabin height, 7 cabin half width, 8 nose position across the car, 9 tail position across the car.
float hull(vec3 p, int b, BP k) {
  float az = abs(p.z), w = C(b, p.x), u = az / w;
  float t = mix(C(b + 1, p.x), C(b + 2, p.x), S(k.za, k.zb, u)) - C(b + 4, p.x) * exp(-pow((u - .5 * (k.za + k.zb)) / .13, 2.));
  float q = p.y - k.yb, e = .5 * sqrt(q * q + .09); float wy = w - k.tum * (.5 * q + e) - k.und * (e - .5 * q) - C(b + 5, p.x) * .5 * exp(-pow((p.y - k.yb - .1) / .5, 2.));
  float d = smax(p.y - t, az - wy, k.r1);
  d = smax(d, C(b + 3, p.x) - p.y, k.r2);
  d = smax(d, p.x - CZ(b + 8, az), k.r3);
  return smax(d, CZ(b + 9, az) - p.x, k.r3); }
float cabin(vec3 p, int b, float base, float taper, float crown, float r) {
  float az = abs(p.z); float d = smax(p.y - C(b + 6, p.x) + crown * az * az, az - C(b + 7, p.x) + taper * max(p.y - base, 0.), r);
  return smax(max(d, .7 - p.y), max(p.x - CZ(b + 8, az), CZ(b + 9, az) - p.x) + .04, .05); }
float arch(vec3 p, float xf, float xr, float r, float ra, float zin) {   // wheel wells to cut away
  float az = abs(p.z); float d = min(length(p.xy - vec2(xf, r)), length(p.xy - vec2(xr, r))) - ra; return max(max(d, zin - az), p.y - mix(1.5, 3., S(1.84, 2.1, az))); }
// kind: 0 stamped disc, 1 five-point star, 2 many spokes, 3 truck wheel. Ids 90 tyre, 91 rim, 92 rim accent
void wheel(inout vec2 res, vec3 p, float x, float r, float zo, int kind) {
  vec3 q = vec3(p.x - x, p.y - r, abs(p.z) - zo + .42); float l = length(q.xy);
  if (l > r + 1. || abs(q.z) > 1.5) { U(res, max(l - r - .5, abs(q.z) - 1.), 90.); return; }
  float rim = r * (kind == 2 ? .80 : kind == 0 ? .66 : .72);
  float t = cylz(q - vec3(0, 0, .11), r, .31, .11); t = smax(t, -cylz(q - vec3(0, 0, .42), rim, kind == 1 || kind == 2 ? .34 : .13, .02), .03); t = smax(t, -(length(vec2(l - r * .885, q.z - .42)) - .022), .02);
  if (kind == 1 || kind == 2) U(res, cylz(q - vec3(0, 0, .1), rim * .62, .04, .01), 94.);
  U(res, t, 90.);
  float a = atan(q.y, q.x), n = kind == 1 ? 5. : kind == 2 ? 8. : 6., s = 6.2831853 / n, m = mod(a + 1.5708 + .5 * s, s) - .5 * s;
  vec2 v = l * vec2(cos(m), sin(m)); float face = cylz(q - vec3(0, 0, .22), rim, .1, .02), id = 91.;
  if (kind == 1) { float arm = box2(v - vec2(rim * .5, 0.), vec2(rim * .5 - .03, .2 - .06 * v.x / rim), .02), d = max(arm, abs(q.z - .3) - .07);
    U(res, cylz(q - vec3(0, 0, .04), rim, .06, .02), 93.); U(res, d, arm > -.066 && l > .3 * rim ? 92. : 91.); U(res, cylz(q - vec3(0, 0, .31), .13, .08, .03), 91.); U(res, max(abs(l - rim + .03) - .03, abs(q.z - .3) - .09), 91.); return; }
  if (kind == 2) { float arm = box2(v - vec2(rim * .5, 0.), vec2(rim * .5, .05 + .025 * v.x / rim), .02); U(res, cylz(q - vec3(0, 0, .04), rim, .06, .02), 93.); U(res, max(arm, abs(q.z - .27 + .06 * (1. - l / rim)) - .07) * .9, 91.); U(res, cylz(q - vec3(0, 0, .3), .17, .1, .04), 91.); U(res, max(abs(l - rim + .04) - .05, abs(q.z - .32) - .1), 91.); return; }
  if (kind == 3) { face = min(face, length(vec3(v - vec2(rim * .62, 0.), q.z - .33)) - .055); face = smax(face, -cylz(q - vec3(0, 0, .36), rim * .36, .06, .02), .02); U(res, face, 91.); return; }
  float ho = length(v - vec2(rim * .78, 0.)) - .055; face = smax(face, -max(ho, abs(q.z - .34) - .06), .02); face = smax(face, -(abs(l - rim * .42) - .02 + abs(q.z - .33)), .03); U(res, face, 91.); }

#CAR#

float mapd(vec3 p) { return map(p).x; }
vec3 nrm(vec3 p) { vec3 n = vec3(0); for (int i = 0; i < 4; i++) { vec3 e = .5773 * (2. * vec3((((i + 3) >> 1) & 1), ((i >> 1) & 1), (i & 1)) - 1.); n += e * mapd(p + e * .006); } return normalize(n); }
float march(vec3 ro, vec3 rd, float a, float b) { float t = a; for (int i = 0; i < 260; i++) { float d = mapd(ro + rd * t); if (d < .0012) return t; t += d; if (t > b) break; } return -1.; }
float shadow(vec3 p, vec3 l, float k) { float r = 1., t = .06; for (int i = 0; i < 48; i++) { float d = mapd(p + l * t); r = min(r, k * d / t); t += clamp(d, .04, .5); if (r < .01 || t > 9.) break; } return clamp(r, 0., 1.); }
float ao(vec3 p, vec3 n) { float o = 0., s = 1.; for (int i = 1; i < 6; i++) { float h = .11 * float(i); o += (h - mapd(p + n * h) * 1.35) * s; s *= .72; } return clamp(1. - .75 * o, 0., 1.); }
float soft(float x, float w, float e) { return 1. - S(w - e, w + e, abs(x)); }
// Comic look, to sit beside the painted characters: flat light and shadow, brush hatching where they meet, spots of black, crisp shine, a cool light
// from behind, scratches and road dirt. The ink lines round the shapes are drawn afterwards by render.py from normalAt().
float hs(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float vn(vec2 p) { vec2 i = floor(p), f = fract(p); f = f * f * (3. - 2. * f); return mix(mix(hs(i), hs(i + vec2(1, 0)), f.x), mix(hs(i + vec2(0, 1)), hs(i + vec2(1, 1)), f.x), f.y); }
const vec3 INK = vec3(.045, .036, .05);
vec3 shade(vec3 p, vec3 rd, float id, vec2 uv) {   // uv: place in the finished picture, in its own pixels
  vec3 n = nrm(p); Mat m = Mat(vec3(.5), 0., 1., .05);
  if (id > 89.5 && id < 90.5) m = Mat(vec3(.012), 0., .35, .35); else if (id > 93.5) m = Mat(vec3(.3), .9, .8, .2); else if (id > 92.5) m = Mat(vec3(.006), 0., .1, .6); else if (id > 2.5 && id < 3.5) m = Mat(vec3(.005), 0., .1, .6);
  paint(p, n, id, m); float sm = id == 1. ? seam(p) : 0.;
  bool glass = m.gloss > 1.1 && (m.metal < .5 || p.y > 1.7 && id == 2.) && !(abs(m.metal - .3) < .001 && abs(m.rough - .03) < .001), lens = abs(m.metal - .3) + abs(m.gloss - 1.2) + abs(m.rough - .03) < .002, bare = m.metal > .85, body = id < 2.5 && !glass && !lens;
  vec3 l = normalize(vec3(.5, .95, .6)), bk = normalize(vec3(-.55, .5, -.7)), r = reflect(rd, n), base = pow(clamp(m.col, 0., 1.), vec3(1. / 2.2));
  float a = ao(p, n), sh = shadow(p + n * .01, l, 14.), nv = max(-dot(n, rd), 0.), wob = (vn(uv * .02) * .07 + vn(uv * .11) * .035 - .05) * (id > 3.5 && id < 89. || id > 89. ? .4 : 1.);
  float t = max(dot(n, l), 0.) * sh * .86 + .2 * a * (n.y * .5 + .5) + wob - (id < 89. ? .2 * S(1.45, .55, p.y + .2 * n.y) : 0.);
  float lit = S(.42, .47, t), mid = S(.17, .21, t), s = abs(fract((uv.x * .62 - uv.y * .78 + n.x * 34. + n.y * 22. + 5. * vn(uv * .05)) / 8.5) - .5) * 2.;
  base = max(base, vec3(.085, .085, .105));
  vec3 c = base * mix(mix(.40, .70, mid), 1.1, lit) * (.88 + .2 * S(.0, 1.05, t)); c = mix(c, c * vec3(.90, .86, 1.06), 1. - lit); c *= .9 + .16 * S(.4, 2.8, p.y);
  c += (1. - lit) * mid * vec3(.012, .014, .03);
  if (bare) { float b = r.y + .25 * r.x + wob; c = base * mix(.42, 1.12, S(-.12, -.06, b)); c = mix(c, vec3(.93, .95, 1.), S(.38, .42, b) * (1. - S(.72, .76, b))); }
  vec3 tint = max(base - .13, 0.) * 1.1; if (glass) { float g = (uv.x + uv.y * .5 + 30. * n.x) / 178., b = fract(g); c = mix(vec3(.045, .06, .10), vec3(.17, .27, .38), S(1.3, 2.7, p.y + .5 * n.y)) + tint; c = mix(c, vec3(.74, .88, .98), .62 * (S(.12, .13, b) * (1. - S(.3, .31, b)) + S(.35, .36, b) * (1. - S(.385, .395, b)))); }
  if (lens) c = mix(vec3(1., .97, .86), vec3(.72, .78, .84), S(.55, .5, t));
  float w = S(.40, .12, t) * .62, hat = 1. - S(w - .09, w + .09, s);
  if (!glass && !lens) { c = mix(c, INK, hat * (bare ? .4 : .86) * step(.02, w)); c = mix(c, INK, S(.085, .055, t) * .94); }
  float dust = S(1.35, .3, p.y + 1.1 * vn(p.xy * 2.6 + p.z * 1.7) - .25) * (body || id > 2.5 ? 1. : .0); if (!lens && !glass) c = mix(c, vec3(.36, .27, .2) * (.45 + .6 * lit), dust * (id > 89.5 ? .3 : .42));
  if (body) {   // chipped paint and a few scratches
    vec2 q = abs(n.y) > .62 ? p.xz * vec2(1., sign(p.z + .001)) + 7. : p.xy; float ch = vn(q * 11. + 3.) * .75 + .25 * vn(q * 31.), area = S(.60, .74, vn(q * 1.15 + 11.));
    c = mix(c, INK, S(.70, .73, ch) * area * .8); c = mix(c, min(base * 1.25 + .2, 1.), S(.76, .79, ch) * area * .9);
    for (int i = 0; i < 12; i++) { float f = float(i); vec2 o = vec2(hs(vec2(f, 1.)) * 8.4 - 4.2, hs(vec2(f, 2.)) * 2.1 + .5), d = vec2(.35 + .7 * hs(vec2(f, 3.)), (hs(vec2(f, 4.)) - .35) * .5); if (abs(n.y) > .62) o.y = hs(vec2(f, 5.)) * 3.6 + 5.2;
      float e = seg(q, o, o + d), th = .013 * S(0., .3, length(q - o)) * S(0., .3, length(q - o - d)); c = mix(c, INK, (1. - S(th, th + .008, abs(seg(q - vec2(0., -.026), o, o + d)))) * .75); c = mix(c, min(base * 1.3 + .22, 1.), 1. - S(th, th + .008, e)); } }
  float hi = S(.42, .5, pow(max(dot(r, l), 0.), 26.)) * sh * S(.45, .7, m.gloss); if (!bare && !glass) c = mix(c, min(base * .35 + .7, 1.), hi * .88);
  float top = S(.80, .84, n.y + wob * .6) * sh * S(.45, .7, m.gloss); if (body) c = mix(c, min(base * 1.16 + .07, 1.), top * .75);
  float rim = S(.34, .42, pow(1. - nv, 2.6) * S(.05, .55, dot(n, bk)) * (1. - .55 * S(.7, .95, n.y)) + wob * .2); if (id != 3.) c = mix(c, vec3(.62, .73, .95), rim * (glass ? .4 : .62));
  return mix(c, INK, S(.25, .7, sm)); }
// For the ink lines: which way the surface faces the camera (r, g), which part it is (b) and how far away it is (a, never 0 on the car).
vec4 normalAt(vec3 p, float id, float t) { vec3 n = nrm(p); float near = uCam.z > 0. ? uCam.z - 9. : 20.; return vec4(dot(n, uR) * .5 + .5, dot(n, uU) * .5 + .5, id / 100., clamp(.1 + .9 * (t - near) / 18., .1, 1.)); }
// Lamp finder: the plain paint colour, with alpha 1 on clear lamp lenses (the clr() material) and 0.6 on everything else.
vec4 lampAt(vec3 p, float id) { Mat m = Mat(vec3(.5), 0., 1., .05); paint(p, nrm(p), id, m); bool c = abs(m.metal - .3) + abs(m.gloss - 1.2) + abs(m.rough - .03) < .002; return vec4(sqrt(clamp(m.col, 0., 1.)), c ? 1. : .6); }
vec4 px(vec2 f) {
  vec2 q = (f / uSize * 2. - 1.) * uCam.xy; vec3 ro = uRo, rd = uF;
  if (uCam.z > 0.) rd = normalize(uF + (uR * q.x + uU * q.y) / uCam.z); else ro += uR * q.x + uU * q.y;
  float t = march(ro, rd, uCam.z > 0. ? uCam.z * .5 : 0., uCam.z > 0. ? uCam.z * 1.9 : 60.);
  if (uMask > 1.5) { vec3 p = ro + rd * t; return t > 0. ? normalAt(p, map(p).y, t) : vec4(0); }
  if (uMask > .5) { vec3 p = ro + rd * t; return t > 0. ? lampAt(p, map(p).y) : vec4(0); }
  if (t > 0.) { vec3 p = ro + rd * t; return vec4(clamp(shade(p, rd, map(p).y, f / uSize.x * (uSize.x > uSize.y ? 900. : 300.)), 0., 1.), 1.); }
  if (uCam.w > 0.) {                       // soft shadow under the car: one patch for each box in uSh (centre x, half length, half width, strength)
    float o = 0.; for (int i = 0; i < 2; i++) { vec4 b = uSh[i]; if (rd.y < -.01) { vec3 p = ro + rd * (-ro.y / rd.y); o = max(o, b.w * (1. - S(-.95, .75, box2(p.xz - vec2(b.x, -.12), b.yz, .7)))); }
      else o = max(o, b.w * 1.1 * (1. - S(.35, 1., length(vec2((ro.x - b.x) / (b.y + .15), ro.y / .17))))); }
    vec2 g = min(f, uSize - f) / uSize; return vec4(0, 0, 0, o * S(.002, .07, min(g.x, g.y))); }   // fades out before the picture's edge
  return vec4(0); }
void main() { outColor = px(gl_FragCoord.xy); }
