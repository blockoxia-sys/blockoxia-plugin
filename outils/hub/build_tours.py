"""LES 4 TOURS DANS LE VIDE (Meox, 01/12 : "les tours faut les deplacer dans le VIDE, fais-moi quelque chose de BIEN").
Les 4 kiosques a dome (vert ou dore) quittent l'ile du centre : chacun part 47 blocs plus loin (vers le nord ou le sud),
dans le vide, entre le chemin du milieu et les allees en diagonale. Lore : les tours tiennent grace aux EMERAUDES ROUGES
des profondeurs ; chacune est posee sur un grand PILIER de quartz qui monte a travers la mer de nuages, veine
d'emeraude (rouge avec le pack), avec des cristaux d'emeraude sous les nuages.
- Un pont (style des allees : 7 de large, gres, calcite au milieu, bords en or, lampadaires, barrieres invisibles
  au-dessus du vide) part de l'anneau et entre dans le kiosque par l'ecart entre deux colonnes. Pente douce (dalles).
- A l'ancienne place : de l'herbe, et l'anneau est complete (il passait dans le kiosque).
Lit une SAUVEGARDE. Ecrit un apercu (dessus + cote) et, avec --datapack, blockoxia_tours : part_N deplace la tour N,
undo_N remet tout a l'identique.
Usage : python build_tours.py <dossier region> <apercu.png> [--datapack <dossier datapacks du hub>]"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

import anvil
import vue_hub

REGION, PREVIEW = sys.argv[1], Path(sys.argv[2])
DATAPACKS = Path(sys.argv[sys.argv.index("--datapack") + 1]) if "--datapack" in sys.argv else None
X0, X1, Z0, Z1, Y0, Y1 = -60, 60, -100, 100, 15, 160
R_RING = 48.0
OLD = [(-31, -31), (31, -31), (-31, 31), (31, 31)]
NEW = [(-31, -78), (31, -78), (-31, 78), (31, 78)]          # 84 blocs du centre, dans le vide
KIOSK = 9.6

ids0, names = anvil.load_box(REGION, X0, X1, Z0, Z1, Y0, Y1)
H, L, W = ids0.shape
short = [vue_hub.short(n) for n in names]


def state(name):
    if name not in names:
        names.append(name)
        short.append(vue_hub.short(name))
    return names.index(name)


AIR = 0
SAND = state("minecraft:smooth_sandstone")
SAND_SLAB = state("minecraft:smooth_sandstone_slab[type=bottom,waterlogged=false]")
CALCITE = state("minecraft:calcite")
QUARTZ_SLAB = state("minecraft:smooth_quartz_slab[type=bottom,waterlogged=false]")
GOLD = state("minecraft:gold_block")
DIRT = state("minecraft:dirt")
GRASS = state("minecraft:grass_block[snowy=false]")
WALL = state("minecraft:diorite_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]")
LANTERN = state("minecraft:lantern[hanging=false,waterlogged=false]")
BARRIER = state("minecraft:barrier[waterlogged=false]")
QBRICKS = state("minecraft:quartz_bricks")
SQUARTZ = state("minecraft:smooth_quartz")
QPILLAR = state("minecraft:quartz_pillar[axis=y]")
CHISELED = state("minecraft:chiseled_quartz_block")
ORE = state("minecraft:emerald_ore")                  # rouge avec le pack Blockoxia
DORE = state("minecraft:deepslate_emerald_ore")
EMERALD = state("minecraft:emerald_block")

EXC = {"air", "cherry_leaves", "pale_hanging_moss", "cherry_log", "cherry_wood", "cave_vines", "cave_vines_plant",
       "grass_block", "dirt", "stone", "mossy_cobblestone", "white_wool", "snow_block", "birch_wood", "pink_petals"}
PLANTS = {"air", "short_grass", "tall_grass", "fern", "dandelion", "poppy", "allium", "azure_bluet", "oxeye_daisy",
          "cornflower", "lily_of_the_valley", "pink_tulip", "white_tulip", "pink_petals", "azalea_leaves",
          "flowering_azalea_leaves", "moss_carpet", "white_wool", "snow_block"}
RING = {"smooth_sandstone", "smooth_sandstone_slab", "calcite", "smooth_quartz_slab", "gold_block", "diorite_wall",
        "lantern", "dirt", "grass_block"}

zz, xx = np.indices((L, W))
X, Z = xx + X0, zz + Z0
ids = ids0.copy()


def at(x, y, z):
    return x - X0, y - Y0, z - Z0


def put(x, y, z, b):
    ids[y - Y0, z - Z0, x - X0] = b


def get(x, y, z):
    return short[ids[y - Y0, z - Z0, x - X0]]


def walk_of(x, z):
    """Hauteur ou l'on marche sur une case de chemin existante (dalle = demi-bloc)."""
    for y in range(106, 94, -1):
        n = short[ids0[y - Y0, z - Z0, x - X0]]
        if n in ("smooth_sandstone", "calcite", "gold_block", "grass_block", "dirt"):
            return y + 1.0
        if n in ("smooth_sandstone_slab", "smooth_quartz_slab"):
            return y + 0.5
    return None


# ---------- 1. les kiosques : on les releve tels quels ----------
masks = []
for cx, cz in OLD:
    r = np.hypot(X - cx, Z - cz)
    m = np.zeros(ids0.shape, bool)
    for y in range(99, 160):
        lim = KIOSK if y <= 103 else 10.5
        m[y - Y0] = (r <= lim) & ~np.isin(np.array(short, dtype=object)[ids0[y - Y0]], list(EXC))
    masks.append(m)
print("kiosques :", [int(m.sum()) for m in masks], "blocs chacun")

lamps = []
for k, ((ox, oz), (nx, nz), m) in enumerate(zip(OLD, NEW, masks)):
    dz = nz - oz
    # a) l'ancienne place : on enleve le kiosque, de l'herbe a la place
    ys, zs, xs = np.nonzero(m)
    for y, z, x in zip(ys, zs, xs):
        ids[y, z, x] = AIR
    foot = np.hypot(X - ox, Z - oz) <= KIOSK
    for z, x in zip(*np.nonzero(foot)):
        for y in range(96, 100):
            if ids[y - Y0, z, x] == AIR:
                ids[y - Y0, z, x] = DIRT
        ids[100 - Y0, z, x] = GRASS
    # b) l'anneau, complete la ou il passait dans le kiosque (et sans les dalles d'approche, devenues inutiles)
    zone = np.hypot(X - ox, Z - oz) <= KIOSK + 3.0
    d = np.hypot(X, Z) - R_RING
    ang0 = np.degrees(np.arctan2(oz, ox))
    sides = []
    for s in (-1, 1):                                   # hauteur de l'anneau juste avant et juste apres le kiosque
        a = np.radians(ang0 + s * 19)
        sides.append(walk_of(int(round(R_RING * np.cos(a))), int(round(R_RING * np.sin(a)))) or 101.0)
    w_ring = float(np.round(np.mean(sides) * 2) / 2)
    for z, x in zip(*np.nonzero(zone & (np.abs(d) <= 3.5))):
        for y in range(99, 107):
            if short[ids[y - Y0, z, x]] in RING | PLANTS:
                ids[y - Y0, z, x] = AIR
        top = int(w_ring) - 1
        ids[top - 1 - Y0, z, x] = DIRT
        if abs(d[z, x]) <= 2.5:
            ids[top - Y0, z, x] = CALCITE if abs(d[z, x]) <= 0.5 else SAND
        else:
            ids[top - Y0, z, x] = GOLD
            ids[top - 1 - Y0, z, x] = GOLD
    for s in (1, -1):                                   # deux lampadaires la ou etait le kiosque
        a = np.radians(ang0)
        rr = R_RING + 3 * s
        lx, lz = int(round(rr * np.cos(a))), int(round(rr * np.sin(a)))
        top = int(w_ring) - 1
        if get(lx, top, lz) == "gold_block":
            put(lx, top + 1, lz, WALL), put(lx, top + 2, lz, WALL), put(lx, top + 3, lz, LANTERN)
            lamps.append((lx, lz))
    # c) le kiosque a sa nouvelle place, a la meme hauteur
    for y, z, x in zip(ys, zs, xs):
        ids[y, z + dz, x] = ids0[y, z, x]
    newm = np.roll(m, dz, axis=1)                       # le kiosque est loin des bords : rien ne fait le tour
    # d) le pilier : chapiteau sous le plancher, fut de quartz veine d'emeraude rouge, racine de cristaux
    r = np.hypot(X - nx, Z - nz)
    ang = (np.degrees(np.arctan2(Z - nz, X - nx)) + 360) % 360
    rng = np.random.default_rng(7 + k)
    for y in range(22, 100):
        if y >= 95:
            ro = 9.5
        elif y >= 86:
            ro = 6.0 + 3.5 * ((y - 86) / 9.0) ** 2          # chapiteau evase
        elif y >= 44:
            ro = 6.0
        else:
            ro = max(1.0, 6.0 * ((y - 22) / 22.0) ** 0.8)   # racine qui s'affine sous les nuages
        ri = ro - 2.2 if y < 99 else -1
        shell = (r <= ro) & (r > ri)
        for z, x in zip(*np.nonzero(shell)):
            if y >= 99 and newm[y - Y0, z, x]:
                continue
            cur = short[ids[y - Y0, z, x]]
            if cur not in ("air", "white_wool", "snow_block"):
                continue
            outer = r[z, x] > ro - 1.0
            b = QBRICKS
            if y == 99 or y in (98,) and r[z, x] > 8.5:
                b = GOLD if r[z, x] > 8.5 else CHISELED
            elif y in (86, 72, 58) and outer:
                b = GOLD                                     # anneaux d'or
            elif y in (87, 71, 57, 73, 59, 85) and outer:
                b = CHISELED
            elif outer:
                b = QPILLAR if int(ang[z, x] // 15) % 2 else SQUARTZ   # cannelures
                helix = (y * 9) % 360
                for h in (helix, (helix + 180) % 360):     # deux veines d'emeraude qui tournent
                    if abs(((ang[z, x] - h + 180) % 360) - 180) <= 9:
                        b = ORE
                if y < 50 and rng.random() < (50 - y) / 40.0:
                    b = DORE if rng.random() < 0.5 else ORE
            if y < 44 and outer and rng.random() < 0.18:
                b = EMERALD
            ids[y - Y0, z, x] = b
    # cristaux d'emeraude qui pendent sous la racine
    for i in range(14):
        a = rng.uniform(0, 2 * np.pi)
        rad = rng.uniform(0, 4.5)
        cx2, cz2 = int(round(nx + rad * np.cos(a))), int(round(nz + rad * np.sin(a)))
        top_y = 22 + int((rad / 6.0) * 16)
        for y in range(top_y - rng.integers(3, 9), top_y + 1):
            if Y0 <= y and short[ids[y - Y0, cz2 - Z0, cx2 - X0]] in ("air", "white_wool", "snow_block"):
                ids[y - Y0, cz2 - Z0, cx2 - X0] = EMERALD
    # e) le pont : de l'anneau jusqu'au kiosque, entre deux colonnes
    c = np.array([nx, nz], float)
    u = c / np.linalg.norm(c)
    v = np.array([-u[1], u[0]])
    P = np.stack([X, Z], -1).astype(float)
    T, Q = P @ u, P @ v
    t_end = np.linalg.norm(c) - 8.8
    band = (T >= R_RING) & (T <= t_end) & (np.abs(Q) <= 3.5)
    jx, jz = int(round(R_RING * u[0])), int(round(R_RING * u[1]))
    w0 = walk_of(jx, jz) or 101.0
    w1 = 102.0
    for z, x in zip(*np.nonzero(band)):
        t, q = T[z, x], abs(Q[z, x])
        dd = abs(np.hypot(X[z, x], Z[z, x]) - R_RING)
        if dd <= 2.5 and q > 2.5:
            continue                                    # pas de bord d'or en travers de l'anneau
        if newm[101 - Y0:104 - Y0, z, x].any():
            continue                                    # le plancher ou une colonne du kiosque
        w = np.round((w0 + (w1 - w0) * (t - R_RING) / (t_end - R_RING)) * 2) / 2
        k0 = int(np.floor(w))
        half = w != k0
        ground = None
        for y in range(103, 94, -1):
            if short[ids0[y - Y0, z, x]] in ("grass_block", "dirt", "stone", "mossy_cobblestone", "smooth_sandstone",
                                             "calcite", "gold_block"):
                ground = y
                break
        for y in range(95, 108):                         # on degage (herbe, fleurs, lampadaire de l'anneau)
            if y >= k0 - 1 and short[ids[y - Y0, z, x]] in RING | PLANTS:
                ids[y - Y0, z, x] = AIR
        if ground is not None:
            for y in range(ground, k0 - 1):
                ids[y - Y0, z, x] = DIRT
        if q <= 2.5:
            ids[k0 - 1 - Y0, z, x] = CALCITE if q <= 0.5 else SAND
            if half:
                ids[k0 - Y0, z, x] = QUARTZ_SLAB if q <= 0.5 else SAND_SLAB
        else:
            ytop = int(np.ceil(w))
            ids[ytop - 1 - Y0, z, x] = GOLD
            ids[ytop - 2 - Y0, z, x] = GOLD
            if ground is None:                           # au-dessus du vide : on ne tombe pas
                ids[ytop - Y0, z, x] = BARRIER
                ids[ytop + 1 - Y0, z, x] = BARRIER
            if q > 2.9 and int(round(t - R_RING)) % 6 == 3:
                ids[ytop - Y0, z, x], ids[ytop + 1 - Y0, z, x], ids[ytop + 2 - Y0, z, x] = WALL, WALL, LANTERN
                if ground is None:
                    ids[ytop + 3 - Y0, z, x] = BARRIER
                lamps.append((int(X[z, x]), int(Z[z, x])))
    print("tour %d : %s -> %s | pont de %.0f blocs (marche %.1f -> %.1f)" % (k, (ox, oz), (nx, nz), t_end - R_RING, w0, w1))

# ---------- apercu : dessus + vue de cote depuis l'est ----------
hide = ("white_wool", "snow_block")
cut = 160 - Y0
top0 = vue_hub.topview(ids0[:cut], names, hide=hide)[0]
top1 = vue_hub.topview(ids[:cut], names, hide=hide)[0]
see = np.array([n not in ("air", "cave_air", "light", "barrier", "structure_void", "cherry_leaves",
                          "pale_hanging_moss") for n in short])
pal = np.array([vue_hub.COLORS.get(n, (150, 150, 150)) for n in short], float)
pal[[i for i, n in enumerate(short) if n in ("emerald_ore", "deepslate_emerald_ore", "emerald_block")]] = (200, 30, 50)
pal[[i for i, n in enumerate(short) if n in ("white_wool", "snow_block")]] = (235, 240, 246)


def side(a):                                            # vu de l'est (on regarde vers l'ouest)
    s = see[a][:, :, ::-1]
    sub = a[:, :, ::-1]
    has = s.any(2)
    first = np.argmax(s, 2)
    blk = sub[np.arange(H)[:, None], np.arange(L)[None, :], first]
    img = pal[blk] * (1 - 0.45 * first / W)[..., None]
    img[~has] = (150, 190, 235)
    return img[::-1].clip(0, 255).astype(np.uint8)


S = 3
gap = np.full((top0.shape[0], 4, 3), 255, np.uint8)
row1 = np.concatenate([top0, gap, top1], 1)
im1 = Image.fromarray(row1).resize((row1.shape[1] * S, row1.shape[0] * S), Image.NEAREST)
sd = side(ids)
im2 = Image.fromarray(sd).resize((sd.shape[1] * S, sd.shape[0] * S), Image.NEAREST)
canvas = Image.new("RGB", (max(im1.width, im2.width), im1.height + im2.height + 40), (255, 255, 255))
canvas.paste(im1, (0, 0))
canvas.paste(im2, (0, im1.height + 40))
dr = ImageDraw.Draw(canvas)
dr.text((6, 4), "AVANT (vu de dessus)", fill=(255, 255, 255), stroke_width=2, stroke_fill=(0, 0, 0))
dr.text((top0.shape[1] * S + 18, 4), "APRES : les 4 tours dans le vide, un pont chacune", fill=(255, 255, 255),
        stroke_width=2, stroke_fill=(0, 0, 0))
dr.text((6, im1.height + 12), "APRES, vu de cote : les piliers sortent de la mer de nuages (rouge = emeraude rouge)",
        fill=(0, 0, 0))
canvas.save(PREVIEW)
print("apercu :", PREVIEW)

if DATAPACKS:
    out = DATAPACKS / "blockoxia_tours"
    fdir = out / "data" / "blockoxia" / "function" / "tours_v1"
    fdir.mkdir(parents=True, exist_ok=True)
    (out / "pack.mcmeta").write_text((DATAPACKS / "blockoxia_ponts" / "pack.mcmeta").read_text(encoding="utf-8"),
                                     encoding="utf-8")
    parts = []
    for k, ((ox, oz), (nx, nz)) in enumerate(zip(OLD, NEW)):
        xa, xb = (0, X1) if ox > 0 else (X0, -1)
        za, zb = (Z0, -1) if oz < 0 else (0, Z1)
        sub0 = ids0[:, za - Z0:zb - Z0 + 1, xa - X0:xb - X0 + 1]
        sub1 = ids[:, za - Z0:zb - Z0 + 1, xa - X0:xb - X0 + 1]
        ys, zs, xs = np.nonzero(sub0 != sub1)
        do, undo = [], []
        for y, z, x in zip(ys, zs, xs):
            wx, wy, wz = int(x) + xa, int(y) + Y0, int(z) + za
            do.append("setblock %d %d %d %s" % (wx, wy, wz, names[sub1[y, z, x]]))
            undo.append("setblock %d %d %d %s" % (wx, wy, wz, names[sub0[y, z, x]]))
        (fdir / ("part_%d.mcfunction" % k)).write_text("\n".join(do) + "\n", encoding="utf-8")
        (fdir / ("undo_%d.mcfunction" % k)).write_text("\n".join(undo) + "\n", encoding="utf-8")
        box = [int(xs.min()) + xa, int(zs.min()) + za, int(xs.max()) + xa, int(zs.max()) + za]
        parts.append({"part": k, "box": box, "blocks": len(do)})
    (out / "plan.json").write_text(json.dumps({"version": "tours_v1", "parts": parts}, indent=1), encoding="utf-8")
    print("datapack :", out, "|", sum(p["blocks"] for p in parts), "blocs changes")
