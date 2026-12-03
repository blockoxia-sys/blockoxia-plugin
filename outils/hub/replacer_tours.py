"""LES DEUX TOURS, LA OU MEOX A MIS SES CROIX (03/12, 2e essai). Sur sa capture (vue de haut, au-dessus du spawn), une
croix a gauche (l'est, a 90 degres du regard du spawn) et une a droite (l'ouest, vers le village) ; "et plus hautes,
dans le ciel". La camera de sa capture a ete retrouvee (4 reperes, 1 pixel d'erreur) : ses croix tombent vers
(96, -147) et (-79, -126), au niveau des kiosques.
Les tours sont deja passees une fois (deplacer_tours.py : en (-44, -103) et (66, -144)). Ici, pour chacune :
  - on la retire de sa place actuelle (ce qu'il y avait avant revient : air, nuages) ;
  - on la pose a la place la plus proche de la croix ou elle ne touche rien (memes marges), 20 blocs plus haut ;
  - sous elle, pas de mer de nuages a ces endroits : un BANC DE NUAGES (laine blanche et neige, comme la mer) enrobe le
    bas du pilier, pour qu'il plonge dedans au lieu de pendre dans le vide.
Lit la carte d'AVANT le 1er deplacement (hubrender/hubL.npy). Datapack blockoxia_tours_spawn2 (part_N / undo_N).
Usage : python replacer_tours.py <dossier du serveur> [--datapack]"""
import json
import math
import re
import sys
from pathlib import Path

import numpy as np

import vue_spawn as vs

SERVER = Path(sys.argv[1])
R = vs.R
TOURS = [(-31, 78), (31, 78)]                 # leur place sur la carte lue
FROM = [(-44, -103), (66, -144)]              # ou elles sont maintenant (1er deplacement)
TARGET = [(-79, -126), (96, -147)]            # les croix de Meox
DY = 20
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

plan = {m[1]: (int(m[2]), int(m[3]), int(m[4])) for m in re.finditer(r"\[(\w+), (-?\d+), (-?\d+), (-?\d+)",
                                                                       (SERVER / "plugins/Blockoxia/plans/chaines_spawn.yml").read_text())}
links, cur = [], None
for line in (SERVER / "plugins/Blockoxia/decors/chaines_spawn.yml").read_text().split("\n"):
    m = re.match(r"  (chaine_spawn_\d+):", line)
    if m:
        cur = plan.get(m[1])
    m = re.search(r"decalage: \[(-?[\d.]+), (-?[\d.]+), (-?[\d.]+)\]", line)
    if m and cur:
        links.append((cur[0] + float(m[1]), cur[1] + float(m[2]), cur[2] + float(m[3])))
links = np.array(links)


def dilate2d(a, r):
    out = a.copy()
    for dz in range(-r, r + 1):
        for dx in range(-r, r + 1):
            if dx * dx + dz * dz <= r * r:
                out |= np.roll(np.roll(a, dz, 0), dx, 1)
    return out


occ = {}
for y in range(10, 175):
    r = MARGE_KIOSQUE if 108 <= y <= 145 else MARGE
    occ[y] = dilate2d(others[max(0, y - r):y + r + 1].any(0), r)
FOOT = [{y: np.argwhere(m[y]) for y in range(H) if m[y].any()} for m in masks]


def fits(k, cx, cz):
    ox, oz = TOURS[k]
    dx, dz = cx - ox, cz - oz
    bad = 0
    for y, cols in FOOT[k].items():
        z, x = cols[:, 0] + dz, cols[:, 1] + dx
        if y + DY >= H or (z < 0).any() or (z >= L).any() or (x < 0).any() or (x >= W).any():
            return 10 ** 6
        if y + DY in occ:
            bad += int(occ[y + DY][z, x].sum())
    near = links[(np.abs(links[:, 0] - cx) < 22) & (np.abs(links[:, 2] - cz) < 22)]
    for lx, ly, lz in near:
        for yy in range(int(round(ly)) - 3 - DY, int(round(ly)) + 4 - DY):
            cols = FOOT[k].get(yy)
            if cols is not None:
                d2 = (cols[:, 1] + vs.X0 + dx - lx) ** 2 + (cols[:, 0] + vs.Z0 + dz - lz) ** 2
                bad += int((d2 < 16).any())
    return bad


place = []
for k in range(2):
    tx, tz = TARGET[k]
    cands = sorted(((dx * dx + dz * dz, tx + dx, tz + dz) for dx in range(-20, 21) for dz in range(-20, 21)
                    if dx * dx + dz * dz <= 400))
    got = None
    for d2, cx, cz in cands:
        if fits(k, cx, cz) == 0:
            got = (cx, cz)
            break
    print("tour", k, "croix", TARGET[k], "-> place", got, "(a %.1f blocs de la croix)" % math.sqrt(d2) if got else "")
    place.append(got)

# ---------- le monde apres : les anciennes places videes (comme deplacer_tours), les tours posees, les bancs de nuages
air = names.index("minecraft:air")
wool = names.index("minecraft:white_wool")
snow = names.index("minecraft:snow_block")
cloud_ids = np.nonzero(is_cloud)[0]
world = ids.copy()
for k in range(2):
    y, z, x = np.nonzero(masks[k])
    n_cloud = np.zeros(len(y), int)
    for ddz, ddx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        n_cloud += np.isin(ids[y, np.clip(z + ddz, 0, L - 1), np.clip(x + ddx, 0, W - 1)], cloud_ids)
    world[y, z, x] = np.where(n_cloud >= 2, wool, air)
new_cells, cloud_cells = [], []
rng = np.random.default_rng(3)
for k in range(2):
    cx, cz = place[k]
    ox, oz = TOURS[k]
    y, z, x = np.nonzero(masks[k])
    ny, nz, nx = y + DY, z + (cz - oz), x + (cx - ox)
    new_cells.append((ny, nz, nx, ids[y, z, x], world[ny, nz, nx].copy()))
    world[ny, nz, nx] = ids[y, z, x]
    # le banc de nuages : des boules aplaties autour du bas du pilier (y 40 a 62), seulement dans l'air
    bottom = int(ny.min())
    blob = np.zeros((H, L, W), bool)
    yy, zz2, xx2 = np.mgrid[30:72, (cz - 26 - vs.Z0):(cz + 27 - vs.Z0), (cx - 26 - vs.X0):(cx + 27 - vs.X0)]
    for i in range(9):
        a = rng.uniform(0, 2 * math.pi)
        rr = rng.uniform(0, 11) if i else 0
        bx, bz = cx + rr * math.cos(a), cz + rr * math.sin(a)
        by = rng.uniform(bottom + 8, bottom + 16)
        rad = rng.uniform(7, 11.5) if i else 12
        d = ((xx2 + vs.X0 - bx) / rad) ** 2 + ((zz2 + vs.Z0 - bz) / rad) ** 2 + ((yy - by) / (rad * 0.5)) ** 2
        blob[30:72, (cz - 26 - vs.Z0):(cz + 27 - vs.Z0), (cx - 26 - vs.X0):(cx + 27 - vs.X0)] |= d <= 1
    blob &= world == air
    cy_, cz_, cx_ = np.nonzero(blob)
    mat = np.where(rng.random(len(cy_)) < 0.85, wool, snow)
    world[cy_, cz_, cx_] = mat
    cloud_cells.append((cy_, cz_, cx_, mat))
    print("   banc de nuages :", len(cy_), "blocs, y", cy_.min(), "a", cy_.max(), "| pied du pilier y", bottom)

if "--apercu" in sys.argv or "--datapack" in sys.argv:
    from PIL import Image
    # la vue de la capture de Meox (camera retrouvee) et la vue du spawn (devant, a droite, a gauche)
    meox = vs.render(world, names, (1288, 520), 84.0, -0.1, -54.6, 360, 0.35, (1.0, 188.2, -161.5))
    views = [vs.render(world, names, (1100, 460), 80, yaw, 8) for yaw in (0, 75, -90)]
    sheet = Image.new("RGB", (1288, 520 + 460 * 3))
    sheet.paste(meox, (0, 0))
    for i, v in enumerate(views):
        sheet.paste(v, (0, 520 + 460 * i))
    sheet.save(R / "apercu_tours_spawn2.png")
    print("apercu :", R / "apercu_tours_spawn2.png")

if "--datapack" in sys.argv:
    out = SERVER / "hub" / "datapacks" / "blockoxia_tours_spawn2"
    fd = out / "data" / "blockoxia" / "function" / "tours_spawn_v2"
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

    def line(x, y, z, b):
        return "setblock %d %d %d %s strict" % (x + vs.X0, y, z + vs.Z0, names[b])
    # 1) retirer les tours de leur place actuelle : ce qu'il y avait avant (carte lue) revient
    for k in range(2):
        fx, fz = FROM[k]
        ox, oz = TOURS[k]
        y, z, x = np.nonzero(masks[k])
        z2, x2 = z + (fz - oz), x + (fx - ox)
        o = np.lexsort((x2, z2, -y))
        y, z, x, z2, x2 = y[o], z[o], x[o], z2[o], x2[o]
        do = [line(a, b, c, ids[b, c, a]) for a, b, c in zip(x2, y, z2)]
        undo = [line(a, b, c, ids[b, zo, xo]) for a, b, c, zo, xo in zip(x2, y, z2, z, x)]
        emit(do, undo, list(x2 + vs.X0), list(z2 + vs.Z0), "retirer_tour_%d" % k)
    # 2) les poser a la croix, plus haut (de bas en haut)
    for k, (ny, nz, nx, b, prev) in enumerate(new_cells):
        o = np.lexsort((nx, nz, ny))
        do = [line(a, c, d, e) for a, c, d, e in zip(nx[o], ny[o], nz[o], b[o])]
        undo = [line(a, c, d, e) for a, c, d, e in zip(nx[o], ny[o], nz[o], prev[o])]
        emit(do, undo, list(nx[o] + vs.X0), list(nz[o] + vs.Z0), "poser_tour_%d" % k)
    # 3) les bancs de nuages
    for k, (cy_, cz_, cx_, mat) in enumerate(cloud_cells):
        do = [line(a, c, d, e) for a, c, d, e in zip(cx_, cy_, cz_, mat)]
        undo = [line(a, c, d, air) for a, c, d in zip(cx_, cy_, cz_)]
        emit(do, undo, list(cx_ + vs.X0), list(cz_ + vs.Z0), "nuages_tour_%d" % k)
    (out / "plan.json").write_text(json.dumps({"version": "tours_spawn_v2", "parts": parts}, indent=1), encoding="utf-8")
    for p in parts:
        print(p)
