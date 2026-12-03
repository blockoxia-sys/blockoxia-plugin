"""LES DEUX TOURS DU SUD, DEPLACEES A COTE DU SPAWN (Meox, 03/12 : "les deux grosses tours qui flottent, derriere le
cerisier, on ne les voit pas du tout ; quand on spawn, a droite, mets-en une ; et a gauche, a 90 degres, l'autre").
Les tours (kiosque a dome sur son pilier de quartz qui traverse les nuages) sont en (-31, 78) et (31, 78) : tout ce qui
n'est ni air ni nuage a moins de 13 blocs de leur axe, sous y 151 (8 500 blocs chacune, rien d'autre autour).
On cherche, de chaque cote du joueur au point d'apparition (il regarde au sud : sa droite = l'ouest), la place la plus
proche ou la tour ne touche RIEN (4 blocs de marge, 8 a la hauteur du kiosque pour qu'on ne puisse pas y sauter depuis
l'ile du spawn) ni aucune chaine geante (plugins/Blockoxia : decors + plans chaines_spawn).
Ecrit un apercu (la vue du spawn, a droite et a gauche) et, avec --datapack, blockoxia_tours_spawn :
  part_N : pose une tour a sa nouvelle place, puis retire l'ancienne (le trou dans la mer de nuages est rebouche) ;
  undo_N : remet tout comme avant.
Usage : python deplacer_tours.py <dossier du serveur> [--datapack]"""
import json
import math
import re
import sys
from pathlib import Path

import numpy as np

import vue_spawn as vs

SERVER = Path(sys.argv[1])
R = vs.R
TOURS = [(-31, 78), (31, 78)]
# (cote, angle voulu depuis le regard du spawn (degres, vers la droite = ouest), tolerance)
WANT = {"droite": (45, 5), "gauche": (-90, 0)}
MARGE, MARGE_KIOSQUE = 4, 8

ids = np.load(R / "hubL.npy").astype(np.int32)
names = (R / "hubL.names.txt").read_text(encoding="utf-8").split("\n")
base = np.array([vs.short(n) for n in names])
H, L, W = ids.shape
is_air = np.isin(base, ["air", "cave_air", "void_air"])
is_cloud = np.isin(base, list(vs.CLOUD))
solid = ~is_air[ids] & ~is_cloud[ids]
zz, xx = np.mgrid[0:L, 0:W]


def tower_mask(cx, cz):
    m = solid & (((xx + vs.X0 - cx) ** 2 + (zz + vs.Z0 - cz) ** 2) < 13 * 13)[None]
    m[151:] = False
    return m


masks = [tower_mask(cx, cz) for cx, cz in TOURS]
others = solid & ~masks[0] & ~masks[1]

# les maillons des chaines geantes : position = place du decor (plan) + decalage du maillon
plan = {m[1]: (int(m[2]), int(m[3]), int(m[4])) for m in re.finditer(r"\[(\w+), (-?\d+), (-?\d+), (-?\d+)",
                                                                       (SERVER / "plugins/Blockoxia/plans/chaines_spawn.yml").read_text())}
links = []
cur = None
for line in (SERVER / "plugins/Blockoxia/decors/chaines_spawn.yml").read_text().split("\n"):
    m = re.match(r"  (chaine_spawn_\d+):", line)
    if m:
        cur = plan.get(m[1])
    m = re.search(r"decalage: \[(-?[\d.]+), (-?[\d.]+), (-?[\d.]+)\]", line)
    if m and cur:
        links.append((cur[0] + float(m[1]), cur[1] + float(m[2]), cur[2] + float(m[3])))
links = np.array(links)
print("maillons de chaine :", len(links))


def footprint_by_y(m):
    """Pour chaque hauteur : les colonnes (x, z) occupees par la tour."""
    out = {}
    for y in range(H):
        if m[y].any():
            out[y] = np.argwhere(m[y])
    return out


def dilate2d(a, r):
    out = a.copy()
    for dz in range(-r, r + 1):
        for dx in range(-r, r + 1):
            if dx * dx + dz * dz <= r * r:
                out |= np.roll(np.roll(a, dz, 0), dx, 1)
    return out


# l'espace pris par les AUTRES blocs, grossi de la marge (une carte 2D par tranche de hauteur)
print("marges...")
occ_small = {}
occ_big = {}
for y in range(10, 160):
    sl = others[max(0, y - MARGE):y + MARGE + 1].any(0)
    occ_small[y] = dilate2d(sl, MARGE)
for y in range(88, 125):
    sl = others[max(0, y - MARGE_KIOSQUE):y + MARGE_KIOSQUE + 1].any(0)
    occ_big[y] = dilate2d(sl, MARGE_KIOSQUE)


def fits(k, cx, cz):
    """La tour k, son axe pose en (cx, cz) : touche-t-elle quelque chose ? Rend le nombre de colonnes en conflit."""
    ox, oz = TOURS[k]
    dx, dz = cx - ox, cz - oz
    bad = 0
    for y, cols in FOOT[k].items():
        z = cols[:, 0] + dz
        x = cols[:, 1] + dx
        if (z < 0).any() or (z >= L).any() or (x < 0).any() or (x >= W).any():
            return 10 ** 6
        occ = occ_big.get(y, occ_small.get(y))
        if occ is not None:
            bad += int(occ[z, x].sum())
    # les chaines : a plus de 4 blocs de tout bloc de la tour (a sa hauteur)
    if len(links):
        near = links[(np.abs(links[:, 0] - cx) < 20) & (np.abs(links[:, 2] - cz) < 20)]
        for lx, ly, lz in near:
            y = int(round(ly))
            for yy in range(y - 3, y + 4):
                cols = FOOT[k].get(yy)
                if cols is None:
                    continue
                d2 = (cols[:, 1] + vs.X0 + dx - lx) ** 2 + (cols[:, 0] + vs.Z0 + dz - lz) ** 2
                if (d2 < 16).any():
                    bad += 1
    return bad


FOOT = [footprint_by_y(m) for m in masks]
ex, ez = vs.EYE[0], vs.EYE[2]
best = {}
for side, (ang, tol) in WANT.items():
    found = []
    for a in np.arange(ang - tol, ang + tol + 0.1, 2.5):
        for d in range(60, 160, 2):
            # le regard au spawn = le sud (z+) ; a droite = l'ouest (x-)
            cx = int(round(ex - d * math.sin(math.radians(a))))
            cz = int(round(ez + d * math.cos(math.radians(a))))
            k = 0 if side == "droite" else 1
            if fits(k, cx, cz) == 0:
                found.append((d + abs(a - ang) * 0.6, d, a, cx, cz))
                break
    found.sort()
    best[side] = found[0] if found else None
    print(side, "->", found[:3])

if "--apercu" in sys.argv or "--datapack" in sys.argv:
    new = ids.copy()
    air = names.index("minecraft:air")
    wool = names.index("minecraft:white_wool")
    cloud_ids = np.nonzero(is_cloud)[0]
    moves = []
    for k, side in ((0, "droite"), (1, "gauche")):
        _, d, a, cx, cz = best[side]
        ox, oz = TOURS[k]
        moves.append((k, cx - ox, cz - oz))
    old_cells, new_cells = [], []
    for k, dx, dz in moves:
        y, z, x = np.nonzero(masks[k])
        n_cloud = np.zeros(len(y), int)
        for ddz, ddx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            n_cloud += np.isin(ids[y, np.clip(z + ddz, 0, L - 1), np.clip(x + ddx, 0, W - 1)], cloud_ids)
        fill = np.where(n_cloud >= 2, wool, air)
        new[y, z, x] = fill
        old_cells.append((y, z, x, fill))
    for k, dx, dz in moves:
        y, z, x = np.nonzero(masks[k])
        new[y, z + dz, x + dx] = ids[y, z, x]
        new_cells.append((y, z + dz, x + dx, ids[y, z, x], ids[y, z + dz, x + dx]))
    from PIL import Image
    views = [vs.render(new, names, (1100, 460), 80, yaw, 6) for yaw in (0, 60, -90)]
    sheet = Image.new("RGB", (1100, 460 * 3))
    for i, v in enumerate(views):
        sheet.paste(v, (0, 460 * i))
    sheet.save(R / "apercu_tours_spawn.png")
    print("apercu :", R / "apercu_tours_spawn.png")
    if "--datapack" in sys.argv:
        out = SERVER / "hub" / "datapacks" / "blockoxia_tours_spawn"
        fd = out / "data" / "blockoxia" / "function" / "tours_spawn_v1"
        fd.mkdir(parents=True, exist_ok=True)
        (out / "pack.mcmeta").write_text((SERVER / "hub" / "datapacks" / "blockoxia_hub" / "pack.mcmeta").read_text(
            encoding="utf-8"), encoding="utf-8")
        parts = []
        MAXL = 6000

        def emit(do, undo, xs, zs, nom):
            for c in range(0, len(do), MAXL):
                n = len(parts)
                (fd / ("part_%d.mcfunction" % n)).write_text("\n".join(do[c:c + MAXL]) + "\n", encoding="utf-8")
                (fd / ("undo_%d.mcfunction" % n)).write_text("\n".join(undo[c:c + MAXL]) + "\n", encoding="utf-8")
                sx, sz = xs[c:c + MAXL], zs[c:c + MAXL]
                parts.append({"part": n, "nom": nom, "box": [int(min(sx)), int(min(sz)), int(max(sx)), int(max(sz))],
                              "blocs": len(do[c:c + MAXL])})
        # d'abord les nouvelles tours (de bas en haut : le pilier avant le kiosque), puis on retire les anciennes
        for k, (y, z, x, b, prev) in enumerate(new_cells):
            o = np.lexsort((x, z, y))
            y, z, x, b, prev = y[o], z[o], x[o], b[o], prev[o]
            do = ["setblock %d %d %d %s strict" % (xi + vs.X0, yi, zi + vs.Z0, names[bi]) for yi, zi, xi, bi in zip(y, z, x, b)]
            undo = ["setblock %d %d %d %s strict" % (xi + vs.X0, yi, zi + vs.Z0, names[pi]) for yi, zi, xi, pi in zip(y, z, x, prev)]
            emit(do, undo, list(x + vs.X0), list(z + vs.Z0), "nouvelle_tour_%d" % k)
        for k, (y, z, x, fill) in enumerate(old_cells):
            o = np.lexsort((x, z, -y))                      # de haut en bas : le kiosque avant le pilier
            y, z, x, fill = y[o], z[o], x[o], fill[o]
            do = ["setblock %d %d %d %s strict" % (xi + vs.X0, yi, zi + vs.Z0, names[fi]) for yi, zi, xi, fi in zip(y, z, x, fill)]
            undo = ["setblock %d %d %d %s strict" % (xi + vs.X0, yi, zi + vs.Z0, names[ids[yi, zi, xi]]) for yi, zi, xi in zip(y, z, x)]
            emit(do, undo, list(x + vs.X0), list(z + vs.Z0), "ancienne_tour_%d" % k)
        (out / "plan.json").write_text(json.dumps({"version": "tours_spawn_v1", "parts": parts}, indent=1), encoding="utf-8")
        for p in parts:
            print(p)
