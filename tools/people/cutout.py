"""Cut a character out of its plain grey background. Usage: python cutout.py picture.png out.png [fine]

fine: also takes away the grey between locks of hair and fingers. Meant for dark hair and dark clothes."""
import sys, numpy as np, cv2
im = cv2.imread(sys.argv[1], cv2.IMREAD_COLOR).astype(np.float32); h, w = im.shape[:2]
# the background may be very slightly uneven, so fit a smooth surface to the picture's border
yy, xx = np.mgrid[0:h, 0:w].astype(np.float32); xx /= w; yy /= h
# only the plain parts of the top and side strips: the figure may touch the edges
edge = np.zeros((h, w), bool); edge[:max(6, h // 60)] = True; tone = np.median(im[edge], 0)
side = np.zeros((h, w), bool); side[:, :max(4, w // 80)] = side[:, -max(4, w // 80):] = True
edge = (edge | side) & (np.abs(im - tone).max(-1) < 14)
A = np.stack([np.ones_like(xx), xx, yy, xx * xx, yy * yy, xx * yy], -1)
bg = A @ np.linalg.lstsq(A[edge], im[edge], rcond=None)[0]
d = np.abs(cv2.GaussianBlur(im, (0, 0), .8) - bg).max(-1); noise = min(np.percentile(d[edge], 97), 9)
near_bg = (d < noise + 7).astype(np.uint8)
flat = cv2.blur(im.mean(-1) ** 2, (5, 5)) - cv2.blur(im.mean(-1), (5, 5)) ** 2                     # paint has brush marks, the background has none
plain = np.percentile(flat[edge], 90) * 2 + 1
n, lab, st, _ = cv2.connectedComponentsWithStats(near_bg, connectivity=4)
back = np.zeros((h, w), np.uint8)
for i in range(1, n):
    x, y, ww, hh, area = st[i]; m = lab == i
    outside = x == 0 or y == 0 or x + ww == w or y + hh == h and area > 200
    if outside or (area > 60 and np.median(d[m]) < 4 and np.median(flat[m]) < plain): back |= m.astype(np.uint8)      # the outside, and holes such as between arm and body
n, lab, st, _ = cv2.connectedComponentsWithStats(1 - back, connectivity=8)                         # drop loose crumbs
back = (lab != 1 + st[1:, cv2.CC_STAT_AREA].argmax()).astype(np.uint8)
soft = cv2.GaussianBlur((1 - back).astype(np.float32), (0, 0), 1.6)                                # an even outline without teeth
inside = (soft > .5).astype(np.uint8)
solid = cv2.erode(inside, np.ones((3, 3), np.uint8), iterations=2)
_, idx = cv2.distanceTransformWithLabels(1 - solid, cv2.DIST_L2, 5, labelType=cv2.DIST_LABEL_PIXEL)
ys, xs = np.nonzero(solid); look = np.zeros((idx.max() + 1, 3), np.float32); look[idx[ys, xs]] = im[ys, xs]; fg = cv2.GaussianBlur(look[idx], (0, 0), 1.)
alpha = np.where(solid > 0, 1, np.clip((soft - .42) / .36, 0, 1)).astype(np.float32)
mix = cv2.GaussianBlur(solid.astype(np.float32), (0, 0), 1.2)[..., None]                           # near the outline use the inner colour, so no grey rim is left
out = np.where(solid[..., None] > 0, im * mix + fg * (1 - mix), fg)
if 'fine' in sys.argv[3:]:
    away = np.abs(im - bg).max(-1); grey = (away < 20).astype(np.uint8)                            # as grey as the background
    n, lab, st, _ = cv2.connectedComponentsWithStats(grey, connectivity=4)
    outside = np.zeros(n, bool); outside[np.unique(lab[(alpha < .05) & (grey > 0)])] = True
    for i in range(1, n):                                                                          # holes: the background's own colour, and big enough to see
        if st[i, cv2.CC_STAT_AREA] > 40 and np.median(away[lab == i]) < 7: outside[i] = True
    outside[0] = False; gone = outside[lab]
    whole = cv2.erode((~gone & (alpha > .05)).astype(np.uint8), np.ones((3, 3), np.uint8), iterations=2)
    _, idx = cv2.distanceTransformWithLabels(1 - whole, cv2.DIST_L2, 5, labelType=cv2.DIST_LABEL_PIXEL)
    ys, xs = np.nonzero(whole); look = np.zeros((idx.max() + 1, 3), np.float32); look[idx[ys, xs]] = im[ys, xs]; near = look[idx]
    share = ((im - bg) * (near - bg)).sum(-1) / np.maximum(((near - bg) ** 2).sum(-1), 1)          # how much of a pixel on the outline is paint
    share = np.where(away > 60, 1, np.clip(share, 0, 1)); share = np.where(gone, 0, share)
    close = cv2.dilate((gone | (alpha < .05)).astype(np.uint8), np.ones((3, 3), np.uint8), iterations=3) > 0
    alpha = np.where(whole > 0, 1, np.where(close, share, alpha)).astype(np.float32)
    clean = np.clip((im - bg * (1 - share[..., None])) / np.maximum(share[..., None], .25), 0, 255)
    out = np.where((whole > 0)[..., None], im, np.where((share > .25)[..., None], clean, near))
x0, x1 = np.nonzero(alpha.max(0) > .1)[0][[0, -1]]; y0 = np.nonzero(alpha.max(1) > .1)[0][0]
res = np.dstack([out, alpha * 255]).clip(0, 255).astype(np.uint8)[max(0, y0 - 6):, max(0, x0 - 6):x1 + 7]
cv2.imwrite(sys.argv[2], res); print('noise', round(float(noise), 1), 'size', res.shape)
