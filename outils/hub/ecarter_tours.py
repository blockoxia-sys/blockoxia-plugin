"""LES DEUX TOURS DEVANT LE SPAWN, PLUS HAUTES ET PLUS ECARTEES (Meox, 03/12 : "les deux devant nous avec le toit vert
et en or, il faudrait les mettre plus hautes et les eloigner d'entre elles, comme sur mon dessin").
Ce sont les kiosques a dome sur leur pilier de quartz, en (-31, -78) (dome d'or) et (31, -78) (dome vert). Sur sa
capture, son dessin les met environ 1,6 fois plus loin du chemin : vers x = -50 et x = 50.
Plus hautes : le pilier se repete tous les 14 blocs (un anneau d'or + 11 couches de fut), on insere UN module de plus
sous le kiosque : la tour garde son pied (dans la mer de nuages) et grandit de 14 blocs, sans couture visible.
La tour = ce qui est a moins de 10,5 blocs de son axe, sauf l'air, les nuages et les racines du bonsai de Matheo
(rondins de sapin, beton et terre cuite verts) qui touchent la tour verte.
Lit hubrender/hubL.npy (sauvegarde fraiche). Ecrit un apercu et, avec --datapack, blockoxia_tours_nord :
  part_N : retire les tours (les nuages rebouches), puis les pose a leur nouvelle place ;
  undo_N : remet chaque bloc touche tel qu'il etait AVANT (donc l'ordre n'a pas d'importance).
Usage : python ecarter_tours.py <dossier du serveur> [--apercu] [--datapack]"""
import json
import math
import re
import sys
from pathlib import Path

import numpy as np

import vue_spawn as vs

SERVER = Path(sys.argv[1])
R = vs.R
TOURS = [(-31, -78), (31, -78)]
TARGET = [(-50, -78), (50, -78)]
RAYON = 10.5
MODULE = (60, 73)                 # un module du pilier : 11 couches de fut + l'anneau (cisele, or, cisele)
K = 1                             # nombre de modules ajoutes
DY = K * (MODULE[1] - MODULE[0] + 1)
PAS_TOUR = ("spruce_log", "green_concrete", "green_terracotta")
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
    m = solid & ~np.isin(base, PAS_TOUR)[ids]
    m &= (((xx + vs.X0 - cx) ** 2 + (zz + vs.Z0 - cz) ** 2) < RAYON ** 2)[None]
    m[150:] = False
    m[:10] = False
    return m


masks = [tower_mask(cx, cz) for cx, cz in TOURS]
for k, m in enumerate(masks):
    print("tour", TOURS[k], ":", int(m.sum()), "blocs, y", np.nonzero(m.any((1, 2)))[0][[0, -1]])
others = solid & ~masks[0] & ~masks[1]


def stretched(m):
    """Les blocs de la tour allongee : (y, z, x, bloc) relatifs a la tour d'origine (z, x inchanges)."""
    y, z, x = np.nonzero(m)
    b = ids[y, z, x]
    out_y, out_z, out_x, out_b = [], [], [], []
    low = y <= MODULE[1]
    out_y.append(y[low]); out_z.append(z[low]); out_x.append(x[low]); out_b.append(b[low])
    mod = (y >= MODULE[0]) & (y <= MODULE[1])
    for j in range(1, K + 1):
        out_y.append(y[mod] + 14 * j); out_z.append(z[mod]); out_x.append(x[mod]); out_b.append(b[mod])
    hi = y > MODULE[1]
    out_y.append(y[hi] + DY); out_z.append(z[hi]); out_x.append(x[hi]); out_b.append(b[hi])
    return [np.concatenate(a) for a in (out_y, out_z, out_x, out_b)]


TALL = [stretched(m) for m in masks]

# les maillons des chaines geantes (entites) : on ne doit pas les traverser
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
    r = MARGE_KIOSQUE if 99 + DY <= y <= 145 + DY else MARGE
    occ[y] = dilate2d(others[max(0, y - r):y + r + 1].any(0), r)


def fits(k, cx, cz):
    ox, oz = TOURS[k]
    ty, tz, tx, _ = TALL[k]
    z, x = tz + (cz - oz), tx + (cx - ox)
    if (z < 0).any() or (z >= L).any() or (x < 0).any() or (x >= W).any() or ty.max() >= H:
        return 10 ** 6
    bad = 0
    for y in np.unique(ty):
        s = ty == y
        if y in occ:
            bad += int(occ[y][z[s], x[s]].sum())
    near = links[(np.abs(links[:, 0] - cx) < 22) & (np.abs(links[:, 2] - cz) < 22)] if len(links) else []
    for lx, ly, lz in near:
        s = np.abs(ty - ly) < 4
        d2 = (x[s] + vs.X0 - lx) ** 2 + (z[s] + vs.Z0 - lz) ** 2
        bad += int((d2 < 16).any())
    return bad


place = []
for k in range(2):
    tx, tz = TARGET[k]
    cands = sorted(((dx * dx + dz * dz, tx + dx, tz + dz) for dx in range(-12, 13) for dz in range(-12, 13)
                    if dx * dx + dz * dz <= 144))
    got = None
    for d2, cx, cz in cands:
        if fits(k, cx, cz) == 0:
            got = (cx, cz)
            break
    print("tour", k, "vise", TARGET[k], "-> place", got, "(a %.1f blocs)" % math.sqrt(d2) if got else "AUCUNE")
    place.append(got)
if None in place:
    sys.exit("pas de place libre : rien ecrit")

# ---------- le monde apres
air = names.index("minecraft:air")
wool = names.index("minecraft:white_wool")
cloud_ids = np.nonzero(is_cloud)[0]
world = ids.copy()
removed = []
for k in range(2):
    y, z, x = np.nonzero(masks[k])
    n_cloud = np.zeros(len(y), int)
    for ddz, ddx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        n_cloud += np.isin(ids[y, np.clip(z + ddz, 0, L - 1), np.clip(x + ddx, 0, W - 1)], cloud_ids)
    fill = np.where(n_cloud >= 2, wool, air)
    world[y, z, x] = fill
    removed.append((y, z, x, fill))
added = []
for k in range(2):
    cx, cz = place[k]
    ox, oz = TOURS[k]
    ty, tz, tx, tb = TALL[k]
    nz, nx = tz + (cz - oz), tx + (cx - ox)
    world[ty, nz, nx] = tb
    added.append((ty, nz, nx, tb))

if "--apercu" in sys.argv or "--datapack" in sys.argv:
    from PIL import Image
    # la vue de la capture de Meox (au spawn, un peu vers le haut, grand angle) : avant / apres
    avant = vs.render(ids, names, (1288, 520), 90, 0, 10)
    apres = vs.render(world, names, (1288, 520), 90, 0, 10)
    sheet = Image.new("RGB", (1288, 1040))
    sheet.paste(avant, (0, 0))
    sheet.paste(apres, (0, 520))
    sheet.save(R / "apercu_tours_nord.png")
    print("apercu :", R / "apercu_tours_nord.png")

if "--datapack" in sys.argv:
    out = SERVER / "hub" / "datapacks" / "blockoxia_tours_nord"
    fd = out / "data" / "blockoxia" / "function" / "tours_nord"
    fd.mkdir(parents=True, exist_ok=True)
    for old in fd.glob("*.mcfunction"):
        old.unlink()
    (out / "pack.mcmeta").write_text((SERVER / "hub" / "datapacks" / "blockoxia_hub" / "pack.mcmeta").read_text(
        encoding="utf-8"), encoding="utf-8")
    parts = []
    MAXL = 6000

    def line(x, y, z, b):
        return "setblock %d %d %d %s strict" % (x + vs.X0, y, z + vs.Z0, names[b])

    def emit(y, z, x, b, nom, top_down):
        o = np.lexsort((x, z, -y if top_down else y))
        y, z, x, b = y[o], z[o], x[o], b[o]
        do = [line(a, c, d, e) for a, c, d, e in zip(x, y, z, b)]
        # l'annulation remet l'etat d'AVANT tout le chantier : juste meme si une tour touche l'ancienne place
        undo = [line(a, c, d, ids[c, d, a]) for a, c, d in zip(x, y, z)]
        for c in range(0, len(do), MAXL):
            n = len(parts)
            (fd / ("part_%d.mcfunction" % n)).write_text("\n".join(do[c:c + MAXL]) + "\n", encoding="utf-8")
            (fd / ("undo_%d.mcfunction" % n)).write_text("\n".join(undo[c:c + MAXL]) + "\n", encoding="utf-8")
            sx, sz = x[c:c + MAXL] + vs.X0, z[c:c + MAXL] + vs.Z0
            parts.append({"part": n, "nom": nom, "box": [int(sx.min()), int(sz.min()), int(sx.max()), int(sz.max())],
                          "blocs": len(do[c:c + MAXL])})
    for k, (y, z, x, fill) in enumerate(removed):
        emit(y, z, x, fill, "retirer_tour_%d" % k, True)
    for k, (y, z, x, b) in enumerate(added):
        emit(y, z, x, b, "poser_tour_%d" % k, False)
    (out / "plan.json").write_text(json.dumps({"version": "tours_nord", "parts": parts}, indent=1), encoding="utf-8")
    for p in parts:
        print(p)
