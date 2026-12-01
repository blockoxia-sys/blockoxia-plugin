"""Repere les PONTS du hub dans le vrai monde (copie de sauvegarde) : colonnes minces (peu de blocs pleins) au-dessus du
vide = pont ; on regroupe en morceaux, on mesure leur longueur, leurs hauteurs et ce qui gene la marche (marches d'un
bloc sans escalier, verre). Sort une image vue de dessus avec chaque pont numerote. Lecture seule."""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

import anvil

REGION = sys.argv[1]
OUT = Path(sys.argv[2])
X0, X1, Z0, Z1, Y0, Y1 = -260, 240, -230, 270, 20, 200
ids, names = anvil.load_box(REGION, X0, X1, Z0, Z1, Y0, Y1)
np.save(OUT.with_suffix(".npy"), ids)
OUT.with_suffix(".names.txt").write_text("\n".join(names), encoding="utf-8")
base = [n.split("[")[0].replace("minecraft:", "") for n in names]
nonsolid = {"air", "light", "short_grass", "tall_grass", "fern", "large_fern", "vine", "cave_vines", "cave_vines_plant",
            "weeping_vines", "weeping_vines_plant", "pink_petals", "barrier", "structure_void", "water"}
solid_id = np.array([b not in nonsolid and not b.endswith(("flower", "_sapling", "torch", "lantern", "carpet", "button",
                                                            "_banner", "sign", "_rod", "chain", "pane", "_bars"))
                     or b.endswith("pane") for b in base])
glass_id = np.array(["glass" in b for b in base])
stairs_id = np.array([b.endswith("_stairs") for b in base])
solid = solid_id[ids]
H, L, W = ids.shape
count = solid.sum(0)
has = count > 0
top = np.where(has, H - 1 - np.argmax(solid[::-1], axis=0), -1)
# pont = colonne avec au plus 4 blocs pleins, et du vide sur au moins 12 blocs sous le plus bas
low = np.where(has, np.argmax(solid, axis=0), H)
bridge = has & (count <= 6) & (low >= 12) & (top + Y0 >= 80)
# morceaux (4 voisins)
lab = np.zeros((L, W), dtype=np.int32)
n = 0
for z in range(L):
    for x in range(W):
        if bridge[z, x] and not lab[z, x]:
            n += 1
            stack = [(z, x)]
            lab[z, x] = n
            while stack:
                cz, cx = stack.pop()
                for dz, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    zz, xx = cz + dz, cx + dx
                    if 0 <= zz < L and 0 <= xx < W and bridge[zz, xx] and not lab[zz, xx]:
                        lab[zz, xx] = n
                        stack.append((zz, xx))
img = Image.new("RGB", (W, L), (20, 24, 34))
px = np.zeros((L, W, 3), dtype=np.uint8)
shade = np.clip((top.astype(float) / H) * 200 + 40, 0, 255).astype(np.uint8)
px[has] = np.stack([shade, shade, shade], -1)[has]
keep = []
for k in range(1, n + 1):
    m = lab == k
    size = int(m.sum())
    if size < 25:
        continue
    zs, xs = np.nonzero(m)
    span = max(zs.max() - zs.min(), xs.max() - xs.min()) + 1
    tops = top[m]
    steps = 0
    glass = 0
    for z, x in zip(zs, xs):
        t = top[z, x]
        glass += bool(glass_id[ids[t, z, x]])
        for dz, dx in ((1, 0), (0, 1)):
            zz, xx = z + dz, x + dx
            if 0 <= zz < L and 0 <= xx < W and m[zz, xx] and abs(int(top[zz, xx]) - int(t)) == 1:
                hi = (zz, xx) if top[zz, xx] > t else (z, x)
                if not stairs_id[ids[top[hi], hi[0], hi[1]]]:
                    steps += 1
    keep.append((k, size, span, int(tops.min()) + Y0, int(tops.max()) + Y0, steps, glass,
                 int(xs.min()) + X0, int(xs.max()) + X0, int(zs.min()) + Z0, int(zs.max()) + Z0))
colors = [(255, 90, 90), (90, 200, 255), (255, 210, 60), (140, 255, 120), (230, 120, 255), (255, 150, 60),
          (80, 255, 220), (255, 120, 180)]
for i, (k, *_r) in enumerate(keep):
    px[lab == k] = colors[i % len(colors)]
img = Image.fromarray(px).resize((W * 2, L * 2), Image.NEAREST)
d = ImageDraw.Draw(img)
for i, (k, size, span, ya, yb, steps, glass, xa, xb, za, zb) in enumerate(keep):
    d.text(((xa - X0) * 2, (za - Z0) * 2 - 12), "P%d" % (i + 1), fill=(255, 255, 255))
img.save(OUT)
print("ponts trouves :", len(keep))
for i, (k, size, span, ya, yb, steps, glass, xa, xb, za, zb) in enumerate(keep):
    print("P%-2d %4d colonnes, long %3d | hauteur %d..%d | marches sans escalier %3d | verre %3d | x %d..%d z %d..%d"
          % (i + 1, size, span, ya, yb, steps, glass, xa, xb, za, zb))
