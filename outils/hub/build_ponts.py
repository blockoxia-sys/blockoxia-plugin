"""LES ALLEES ENTRE LES ILES, refaites (Meox, 01/12 : "c'est chiant de marcher dessus, il faut escalader"). Les 5 allees
en verre montaient par marches d'un bloc entier. Chacune devient une allee de 7 de large, dans le style du hub :
sol en gres lisse qui monte en PENTE DOUCE (dalles : jamais de saut), bords en or, un lampadaire (muret de diorite +
lanterne) tous les 6 blocs de chaque cote, et 2 blocs de BARRIERE invisible au-dessus des bords (on ne tombe plus).
Part du vrai monde (copie de sauvegarde lue par trouver_ponts.py) ; ne touche QUE les colonnes minces (pont ou vide),
jamais une ile. Ecrit un datapack : part_N pose l'allee N, undo_N remet l'ancienne a l'identique.
Usage : python build_ponts.py <dossier datapacks du monde hub> [apercu.png]"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image

HERE = Path(__file__).parent
ids0 = np.load(HERE.parent / "hubrender" / "ponts.npy")
names = (HERE.parent / "hubrender" / "ponts.names.txt").read_text(encoding="utf-8").split("\n")
X0, Z0, Y0 = -260, -230, 20
H, L, W = ids0.shape
base = [n.split("[")[0].replace("minecraft:", "") for n in names]
air = {"air", "light", "cave_air", "void_air"}
solid = np.array([b not in air for b in base])[ids0]
count = solid.sum(0)
has = count > 0
top = np.where(has, H - 1 - np.argmax(solid[::-1], axis=0), -1)
low = np.where(has, np.argmax(solid, axis=0), H)
thin = (~has) | ((count <= 8) & (low >= 12))          # colonne de pont ou de vide : on peut la refaire
glass = np.array(["glass" in b and "pane" not in b for b in base])[ids0[np.clip(top, 0, H - 1),
                                                                         np.arange(L)[:, None], np.arange(W)[None, :]]]
deck = has & glass & (top + Y0 >= 95)


def components(mask):
    lab = np.zeros(mask.shape, dtype=np.int32)
    n = 0
    for z, x in zip(*np.nonzero(mask)):
        if lab[z, x]:
            continue
        n += 1
        stack = [(z, x)]
        lab[z, x] = n
        while stack:
            cz, cx = stack.pop()
            for dz in (-1, 0, 1):
                for dx in (-1, 0, 1):
                    zz, xx = cz + dz, cx + dx
                    if 0 <= zz < L and 0 <= xx < W and mask[zz, xx] and not lab[zz, xx]:
                        lab[zz, xx] = n
                        stack.append((zz, xx))
    return lab, n


def state(name):
    if name not in names:
        names.append(name)
    return names.index(name)


SANDSTONE, SLAB = state("minecraft:smooth_sandstone"), state("minecraft:smooth_sandstone_slab[type=bottom,waterlogged=false]")
GOLD, BARRIER, AIR = state("minecraft:gold_block"), state("minecraft:barrier"), 0
WALL = state("minecraft:diorite_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]")
LANTERN = state("minecraft:lantern[hanging=false,waterlogged=false]")

ids = ids0.copy()
lab, n = components(deck)
parts = []
zz, xx = np.indices((L, W))
for k in range(1, n + 1):
    m = lab == k
    if m.sum() < 100:
        continue
    pz, px = np.nonzero(m)
    c = np.array([px.mean(), pz.mean()])
    u, s, vt = np.linalg.svd(np.stack([px - c[0], pz - c[1]], 1), full_matrices=False)
    d = vt[0]
    T = (xx - c[0]) * d[0] + (zz - c[1]) * d[1]
    Q = -(xx - c[0]) * d[1] + (zz - c[1]) * d[0]
    m = deck & (np.abs(Q) <= 3.6)                           # TOUT le verre de cette ligne (le reperage peut l'avoir coupee)
    t = T[m]
    tmin, tmax = t.min(), t.max()
    hs = np.median(top[m][t <= tmin + 3]) + 1               # hauteur de marche aux deux bouts (sur l'ancien verre)
    he = np.median(top[m][t >= tmax - 3]) + 1
    corridor = (T >= tmin - 0.5) & (T <= tmax + 0.5) & (np.abs(Q) <= 3.6) & (thin | deck)
    ylo = int(min(hs, he)) - 4                          # tout en indices du tableau (y du monde = indice + Y0)
    yhi = int(max(top[m].max() + 1, hs, he)) + 6
    cz, cx = np.nonzero(corridor)
    for z, x in zip(cz, cx):
        ids[max(ylo, 0):yhi + 1, z, x] = AIR                 # l'ancienne allee part (colonne mince : rien d'autre)
        walk = hs + (he - hs) * (T[z, x] - tmin) / max(tmax - tmin, 1)
        hh = round(walk * 2) / 2
        q = abs(Q[z, x])
        k0 = int(np.floor(hh))                          # bloc ou l'on marche dessus (si hh entier : bloc k0-1)
        if q <= 2.5:
            if hh == int(hh):
                ids[k0 - 1, z, x] = SANDSTONE
            else:
                ids[k0 - 1, z, x] = SANDSTONE
                ids[k0, z, x] = SLAB
        else:
            ytop = int(np.ceil(hh))                     # le bord : un muret d'or a fleur (ou un demi-bloc plus haut)
            ids[ytop - 1, z, x] = GOLD
            ids[ytop - 2, z, x] = GOLD
            ids[ytop, z, x] = BARRIER
            ids[ytop + 1, z, x] = BARRIER
            if q > 2.9 and int(round(T[z, x] - tmin)) % 6 == 0:
                ids[ytop, z, x], ids[ytop + 1, z, x], ids[ytop + 2, z, x] = WALL, WALL, LANTERN
                ids[ytop + 3, z, x] = BARRIER
    box = [int(cx.min()) + X0, int(cz.min()) + Z0, int(cx.max()) + X0, int(cz.max()) + Z0]
    parts.append({"part": len(parts), "box": box, "start": round(float(hs), 1), "end": round(float(he), 1),
                  "length": int(tmax - tmin)})
    print("allee %d : %d de long, marche a y %.1f -> %.1f (ancienne : jusqu'a %d), boite %s" % (len(parts) - 1, tmax - tmin, hs + Y0, he + Y0, top[m].max() + 1 + Y0, box))

if len(sys.argv) > 2:  # apercu : vue de dessus avant / apres (or = bords, sable = sol)
    def topview(a):
        sol = np.array([b not in air and b != "barrier" for b in [n.split("[")[0].replace("minecraft:", "") for n in names]])[a]
        hv = sol.any(0)
        tp = np.where(hv, H - 1 - np.argmax(sol[::-1], axis=0), 0)
        img = np.zeros((L, W, 3), np.uint8)
        g = np.clip(tp * 1.3, 0, 255).astype(np.uint8)
        img[hv] = np.stack([g, g, g], -1)[hv]
        nm = np.array(names, dtype=object)[a[tp, np.arange(L)[:, None], np.arange(W)[None, :]]]
        img[hv & np.vectorize(lambda s: "gold_block" in s)(nm)] = (255, 200, 40)
        img[hv & np.vectorize(lambda s: "sandstone" in s)(nm)] = (235, 215, 160)
        img[hv & np.vectorize(lambda s: "glass" in s)(nm)] = (120, 200, 255)
        return img
    both = np.concatenate([topview(ids0), np.full((L, 8, 3), 255, np.uint8), topview(ids)], 1)
    Image.fromarray(both).resize((both.shape[1] * 2, L * 2), Image.NEAREST).save(sys.argv[2])

np.save(HERE.parent / "hubrender" / "ponts_new.npy", ids)
out = Path(sys.argv[1]) / "blockoxia_ponts"
fdir = out / "data" / "blockoxia" / "function" / "ponts_v1"
fdir.mkdir(parents=True, exist_ok=True)
(out / "pack.mcmeta").write_text((Path(sys.argv[1]) / "blockoxia_hub" / "pack.mcmeta").read_text(encoding="utf-8"),
                                 encoding="utf-8")
for p in parts:
    x1, z1, x2, z2 = p["box"]
    sub0 = ids0[:, z1 - Z0:z2 - Z0 + 1, x1 - X0:x2 - X0 + 1]
    sub1 = ids[:, z1 - Z0:z2 - Z0 + 1, x1 - X0:x2 - X0 + 1]
    ys, zs, xs = np.nonzero(sub0 != sub1)
    do, undo = [], []
    for y, z, x in zip(ys, zs, xs):
        X, Y, Z = int(x) + x1, int(y) + Y0, int(z) + z1
        do.append("setblock %d %d %d %s" % (X, Y, Z, names[sub1[y, z, x]]))
        undo.append("setblock %d %d %d %s" % (X, Y, Z, names[sub0[y, z, x]]))
    (fdir / ("part_%d.mcfunction" % p["part"])).write_text("\n".join(do) + "\n", encoding="utf-8")
    (fdir / ("undo_%d.mcfunction" % p["part"])).write_text("\n".join(undo) + "\n", encoding="utf-8")
    p["blocks"] = len(do)
(out / "plan.json").write_text(json.dumps({"version": "ponts_v1", "parts": parts}, indent=1), encoding="utf-8")
print("datapack :", out, "|", sum(p["blocks"] for p in parts), "blocs changes")
