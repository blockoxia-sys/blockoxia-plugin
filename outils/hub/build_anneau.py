"""L'ANNEAU autour du bassin central (Meox, 01/12 : "une allee detaillee qui fait tout le tour du bassin et relie les
tours, les portails et les 5 allees"). Style des allees du hub : 7 de large, sol en gres lisse avec une ligne de calcite
au milieu (comme les chemins en croix), bords en or, lampadaires (muret de diorite + lanterne).
- Rayon 48 autour du centre (0, 0) : a ce rayon, l'anneau entre dans chaque kiosque (les 4 tours) par l'ECART entre deux
  colonnes et fait le tour de la fontaine (a 44, il butait sur une colonne).
- 4 bretelles prolongent les allees en diagonale (NO, NE, SO, SE) jusqu'a l'anneau : avant, on arrivait dans l'herbe.
- Les chemins en croix gardent leur trace ; au CROISEMENT, on refait le carre a plat a la hauteur de l'anneau (le chemin
  nord y avait des marches d'un bloc et des escaliers bricoles), sans le bord d'or (passage net).
- Le sol suit le terrain en PENTE DOUCE (dalles, jamais de marche d'un bloc) ; une dalle devant chaque kiosque.
- Ne touche que l'herbe, la terre, les plantes et les buissons ; jamais un batiment (le kiosque, le bassin).
Lit une SAUVEGARDE (pas le monde en marche). Ecrit un apercu avant / apres, et avec --datapack le datapack
blockoxia_anneau : part_N pose un quart de l'anneau, undo_N le remet a l'identique.
Usage : python build_anneau.py <dossier region de la sauvegarde> <apercu.png> [--datapack <dossier datapacks du hub>]"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

import anvil
import vue_hub

REGION, PREVIEW = sys.argv[1], Path(sys.argv[2])
DATAPACKS = Path(sys.argv[sys.argv.index("--datapack") + 1]) if "--datapack" in sys.argv else None
X0, X1, Z0, Z1, Y0, Y1 = -95, 95, -95, 95, 90, 125
R = 48.0                                    # rayon du milieu de l'anneau
TOWERS = [(-31, -31), (31, -31), (-31, 31), (31, 31)]
KIOSK = 9.6                                 # rayon du plancher des kiosques (mesure : 9,3)

ids0, names = anvil.load_box(REGION, X0, X1, Z0, Z1, Y0, Y1)
H, L, W = ids0.shape
short = [vue_hub.short(n) for n in names]


def state(name):
    if name not in names:
        names.append(name)
        short.append(vue_hub.short(name))
    return names.index(name)


SAND = state("minecraft:smooth_sandstone")
SAND_SLAB = state("minecraft:smooth_sandstone_slab[type=bottom,waterlogged=false]")
CALCITE = state("minecraft:calcite")
QUARTZ_SLAB = state("minecraft:smooth_quartz_slab[type=bottom,waterlogged=false]")
GOLD = state("minecraft:gold_block")
DIRT = state("minecraft:dirt")
WALL = state("minecraft:diorite_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]")
LANTERN = state("minecraft:lantern[hanging=false,waterlogged=false]")
AIR = 0

PLANTS = {"air", "short_grass", "tall_grass", "fern", "large_fern", "dandelion", "poppy", "allium", "azure_bluet",
          "oxeye_daisy", "cornflower", "lily_of_the_valley", "pink_tulip", "white_tulip", "red_tulip", "orange_tulip",
          "pink_petals", "azalea_leaves", "flowering_azalea_leaves", "azalea", "flowering_azalea", "moss_carpet",
          "sweet_berry_bush", "bush", "firefly_bush", "leaf_litter", "wildflowers", "glass", "glass_pane"}
GROUND = {"grass_block", "dirt", "coarse_dirt", "rooted_dirt", "moss_block", "podzol", "stone"}
PATH = {"smooth_sandstone", "smooth_sandstone_slab", "smooth_sandstone_stairs", "calcite", "gold_block"}
LAMP = {"diorite_wall", "lantern"}

zz, xx = np.indices((L, W))
X, Z = xx + X0, zz + Z0
RAD = np.hypot(X, Z)
ANG = (np.degrees(np.arctan2(Z, X)) + 360) % 360
kiosk = np.zeros((L, W), bool)
for tx, tz in TOWERS:
    kiosk |= np.hypot(X - tx, Z - tz) <= KIOSK
kiosk_near = np.zeros((L, W), bool)
for tx, tz in TOWERS:
    kiosk_near |= np.hypot(X - tx, Z - tz) <= KIOSK + 2.0


def name_at(y, z, x):
    return short[ids0[y - Y0, z, x]]


def ground_top(z, x):
    """Le dessus du sol (herbe, terre, chemin) entre y 95 et 104, sinon None."""
    for y in range(104, 94, -1):
        n = name_at(y, z, x)
        if n in GROUND or n in PATH:
            return y
    return None


G = np.full((L, W), -1)
for z in range(L):
    for x in range(W):
        if 30 <= RAD[z, x] <= 72:
            g = ground_top(z, x)
            if g is not None:
                G[z, x] = g

# chemins en croix existants (ne bougent pas) : x ou z entre -3 et 3, sol de chemin
top_name = np.array([[name_at(G[z, x], z, x) if G[z, x] >= 0 else "air" for x in range(W)] for z in range(L)])
cross = ((np.abs(X) <= 3) | (np.abs(Z) <= 3)) & np.isin(top_name, list(PATH))

# ---------- les allees en diagonale : leur axe et le bout cote ile ----------
deck = np.zeros((L, W), bool)
for z in range(L):
    for x in range(W):
        if RAD[z, x] < 50 or abs(X[z, x]) < 30 or abs(Z[z, x]) < 8:
            continue
        for y in range(104, 96, -1):
            n = name_at(y, z, x)
            if n in ("smooth_sandstone", "smooth_sandstone_slab", "gold_block"):
                below = [name_at(yy, z, x) for yy in range(max(Y0, y - 6), y)]
                if all(b == "air" for b in below):
                    deck[z, x] = True
                break
spurs = []
for sx, sz in ((1, -1), (-1, -1), (1, 1), (-1, 1)):
    m = deck & (np.sign(X) == sx) & (np.sign(Z) == sz)
    pz, px = np.nonzero(m)
    pts = np.stack([X[m], Z[m]], 1).astype(float)
    c = pts.mean(0)
    _, _, vt = np.linalg.svd(pts - c, full_matrices=False)
    u = vt[0] if vt[0] @ c > 0 else -vt[0]                 # vers l'exterieur
    v = np.array([-u[1], u[0]])
    T = (pts - c) @ u
    t_end = T.min()                                       # bout de l'allee cote ile
    end_pts = pts[T <= t_end + 1.5]
    end_cells = [(int(round(p[1])) - Z0, int(round(p[0])) - X0) for p in end_pts]
    end_walk = np.median([G[cz, cx] + 1 if G[cz, cx] >= 0 else 101 for cz, cx in end_cells])
    # T ou l'axe coupe le cercle du milieu de l'anneau
    b, cc = 2 * (c @ u), c @ c - R * R
    t_ring = (-b + np.sqrt(b * b - 4 * cc)) / 2
    spurs.append({"c": c, "u": u, "v": v, "t_ring": t_ring, "t_end": t_end, "end_walk": float(end_walk),
                  "quad": (sx, sz)})
    print("allee %s : bout cote ile a (%.0f, %.0f), marche a y %.1f ; bretelle de %.0f blocs"
          % ({(1, -1): "NE", (-1, -1): "NO", (1, 1): "SE", (-1, 1): "SO"}[(sx, sz)],
             *(c + u * t_end), end_walk, t_end - t_ring))

# ---------- forme : sol, ligne du milieu, bords ----------
d = RAD - R
floor = np.abs(d) <= 2.5
center = np.abs(d) <= 0.5
border = (np.abs(d) > 2.5) & (np.abs(d) <= 3.5)
spur_id = np.full((L, W), -1)
spur_T = np.zeros((L, W))
for i, s in enumerate(spurs):
    P = np.stack([X, Z], -1) - s["c"]
    T, Q = P @ s["u"], P @ s["v"]
    inside = (T >= s["t_ring"]) & (T < s["t_end"])
    spur_id[inside & (np.abs(Q) <= 3.5)] = i
    spur_T[inside & (np.abs(Q) <= 3.5)] = T[inside & (np.abs(Q) <= 3.5)]
    floor |= inside & (np.abs(Q) <= 2.5)
    center |= inside & (np.abs(Q) <= 0.5) & (np.abs(d) > 2.5)
    border |= inside & (np.abs(Q) > 2.5) & (np.abs(Q) <= 3.5)
border &= ~floor
center &= floor
work = (floor | border) & ~kiosk & (RAD > 36)

# colonnes bloquees : autre chose que des plantes / lampadaires au-dessus du sol (un batiment) -> on n'y touche pas
blocked = np.zeros((L, W), bool)
why = {}
for z, x in zip(*np.nonzero(work)):
    g = G[z, x]
    if g < 0:
        blocked[z, x] = True
        why["pas de sol"] = why.get("pas de sol", 0) + 1
        continue
    for y in range(g + 1, min(g + 7, Y1 + 1)):
        n = name_at(y, z, x)
        if n not in PLANTS and n not in LAMP and n not in GROUND and not (n in PATH and cross[z, x]):
            if not (n == "gold_block" and y <= g + 1):
                blocked[z, x] = True
                why[n] = why.get(n, 0) + 1
                break
work &= ~blocked
print("colonnes de l'anneau :", int(work.sum()), "| laissees telles quelles (batiment) :", int(blocked.sum()), why)

# ---------- hauteur de marche : suit le terrain, lissee, par demi-bloc ----------
ring_band = (np.abs(d) <= 3.5) & ~kiosk & (G >= 0)
raw = np.full(360, np.nan)
for a in range(360):
    sel = ring_band & (np.abs(((ANG - a + 180) % 360) - 180) <= 1.5)
    if sel.any():
        raw[a] = np.median(G[sel]) + 1
idx = np.arange(360)
ok = ~np.isnan(raw)
raw = np.interp(idx, idx[ok], raw[ok], period=360)
med = np.array([np.median(raw[[(a + k) % 360 for k in range(-6, 7)]]) for a in idx])
smooth = np.array([med[[(a + k) % 360 for k in range(-5, 6)]].mean() for a in idx])
ring_walk = np.round(smooth * 2) / 2
WALK = ring_walk[np.round(ANG).astype(int) % 360].astype(float)
for i, s in enumerate(spurs):                       # bretelle : de la hauteur de l'anneau a celle de l'allee
    m = spur_id == i
    a0 = int(round((np.degrees(np.arctan2(*(s["c"] + s["u"] * s["t_ring"])[::-1])) + 360) % 360)) % 360
    w0, w1 = ring_walk[a0], s["end_walk"]
    f = np.clip((spur_T - s["t_ring"]) / max(s["t_end"] - s["t_ring"], 1), 0, 1)
    sw = np.round((w0 + (w1 - w0) * f) * 2) / 2
    take = m & (np.abs(d) > 2.5)
    WALK[take] = sw[take]
WALK[kiosk_near & work] = np.maximum(WALK[kiosk_near & work], 101.5)   # une dalle avant le plancher des kiosques

# ---------- on construit ----------
ids = ids0.copy()
lamps = []


def clear_above(z, x, y_from, n=6):
    for y in range(y_from, min(y_from + n, Y1 + 1)):
        if short[ids[y - Y0, z, x]] in PLANTS | LAMP:
            ids[y - Y0, z, x] = AIR


for z, x in zip(*np.nonzero(work)):
    g, w = G[z, x], WALK[z, x]
    k0 = int(np.floor(w))
    half = w != k0
    if cross[z, x]:                                  # croisement : sol plat, la ligne de calcite du chemin continue
        for y in range(g - 1, g + 2):
            if short[ids[y - Y0, z, x]] in PATH:
                ids[y - Y0, z, x] = DIRT if y < k0 - 1 else AIR
    if floor[z, x] or cross[z, x]:
        is_center = center[z, x] or (cross[z, x] and (X[z, x] == 0 or Z[z, x] == 0))
        top = k0 if half else k0 - 1
        for y in range(g + 1, top + 1):              # on comble sous le sol si le terrain est plus bas
            if short[ids[y - Y0, z, x]] in PLANTS | LAMP | GROUND:
                ids[y - Y0, z, x] = DIRT
        ids[k0 - 1 - Y0, z, x] = CALCITE if is_center else SAND
        if half:
            ids[k0 - Y0, z, x] = QUARTZ_SLAB if is_center else SAND_SLAB
        for y in range(top + 1, top + 7):              # et on enleve l'herbe, les fleurs, les buissons au-dessus
            if short[ids[y - Y0, z, x]] in PLANTS | LAMP | GROUND:
                ids[y - Y0, z, x] = AIR
    else:                                            # bord d'or, a fleur (ou un demi-bloc plus haut sur une dalle)
        ytop = int(np.ceil(w))
        for y in range(g + 1, ytop - 2):
            if short[ids[y - Y0, z, x]] in PLANTS | LAMP | GROUND:
                ids[y - Y0, z, x] = DIRT
        ids[ytop - 1 - Y0, z, x] = GOLD
        ids[ytop - 2 - Y0, z, x] = GOLD
        for y in range(ytop, ytop + 6):
            if short[ids[y - Y0, z, x]] in PLANTS | LAMP | GROUND:
                ids[y - Y0, z, x] = AIR

# lampadaires : sur les bords de l'anneau, tous les 9 degres (8 blocs), en quinconce dedans / dehors,
# jamais a moins de 4 blocs d'un chemin, d'une bretelle ou d'un kiosque
keep_out = cross | kiosk | (spur_id >= 0)
far = np.ones((L, W), bool)
for dz in range(-4, 5):
    for dx in range(-4, 5):
        far &= ~np.roll(np.roll(keep_out, dz, 0), dx, 1)
for k in range(40):
    for side, off in ((1, 0.0), (-1, 4.5)):
        target = (k * 9 + off) % 360
        cand = work & border & (np.sign(d) == side) & far & (spur_id < 0)
        diff = np.abs(((ANG - target + 180) % 360) - 180)
        cand &= diff <= 1.2
        if not cand.any():
            continue
        cz, cx = np.unravel_index(np.argmin(np.where(cand, diff, 999)), cand.shape)
        ytop = int(np.ceil(WALK[cz, cx]))
        ids[ytop - Y0, cz, cx], ids[ytop + 1 - Y0, cz, cx], ids[ytop + 2 - Y0, cz, cx] = WALL, WALL, LANTERN
        lamps.append((int(X[cz, cx]), int(Z[cz, cx])))
print("lampadaires :", len(lamps))

# controle : jamais plus d'un demi-bloc de marche entre deux cases voisines du sol
wk = np.where(work & (floor | cross), WALK, np.nan)
wk = np.where(~work & cross, G + 1.0, wk)          # le chemin juste apres le croisement compte aussi
steps = 0
for dz, dx in ((1, 0), (0, 1)):
    a, b = wk[: L - dz, : W - dx], wk[dz:, dx:]
    mine = work[: L - dz, : W - dx] | work[dz:, dx:]       # seulement la ou on construit (pas les vieilles marches)
    bad = (np.abs(a - b) > 0.5) & mine
    steps += int(bad.sum())
    for z, x in zip(*np.nonzero(bad)):
        print("  marche a (%d, %d) : %.1f -> %.1f" % (X[z, x], Z[z, x], a[z, x], b[z, x]))
print("marches de plus d'un demi-bloc :", steps)

# ---------- apercu : vue de dessus avant / apres (coupee a y 108 : on voit le sol, pas les domes) ----------
hide = ("white_wool", "snow_block", "cherry_leaves", "pale_hanging_moss", "cave_vines", "cave_vines_plant")
cut = 108 - Y0
a_img = vue_hub.topview(ids0[:cut], names, hide=hide)[0]
b_img = vue_hub.topview(ids[:cut], names, hide=hide)[0]
crop = (slice(-70 - Z0, 71 - Z0), slice(-70 - X0, 71 - X0))
a_img, b_img = a_img[crop], b_img[crop]
S = 4
both = np.concatenate([a_img, np.full((a_img.shape[0], 3, 3), 255, np.uint8), b_img], 1)
im = Image.fromarray(both).resize((both.shape[1] * S, both.shape[0] * S), Image.NEAREST)
dr = ImageDraw.Draw(im)
off = (a_img.shape[1] + 3) * S
for lx, lz in lamps:
    px, pz = off + (lx + 70 + 0.5) * S, (lz + 70 + 0.5) * S
    dr.ellipse([px - 3, pz - 3, px + 3, pz + 3], fill=(255, 140, 0), outline=(60, 30, 0))
dr.text((8, 6), "AVANT", fill=(255, 255, 255), stroke_width=2, stroke_fill=(0, 0, 0))
dr.text((off + 8, 6), "APRES (points orange = lampadaires)", fill=(255, 255, 255), stroke_width=2, stroke_fill=(0, 0, 0))
im.save(PREVIEW)
print("apercu :", PREVIEW)

if DATAPACKS:
    out = DATAPACKS / "blockoxia_anneau"
    fdir = out / "data" / "blockoxia" / "function" / "anneau_v1"
    fdir.mkdir(parents=True, exist_ok=True)
    (out / "pack.mcmeta").write_text((DATAPACKS / "blockoxia_ponts" / "pack.mcmeta").read_text(encoding="utf-8"),
                                     encoding="utf-8")
    parts = []
    for i, (sx, sz) in enumerate(((1, -1), (-1, -1), (-1, 1), (1, 1))):   # un quart d'anneau par morceau
        xs = (0, 75) if sx > 0 else (-75, -1)
        zs = (-75, -1) if sz < 0 else (0, 75)
        sub0 = ids0[:, zs[0] - Z0:zs[1] - Z0 + 1, xs[0] - X0:xs[1] - X0 + 1]
        sub1 = ids[:, zs[0] - Z0:zs[1] - Z0 + 1, xs[0] - X0:xs[1] - X0 + 1]
        ys, zz2, xx2 = np.nonzero(sub0 != sub1)
        do, undo = [], []
        for y, z, x in zip(ys, zz2, xx2):
            wx, wy, wz = int(x) + xs[0], int(y) + Y0, int(z) + zs[0]
            do.append("setblock %d %d %d %s" % (wx, wy, wz, names[sub1[y, z, x]]))
            undo.append("setblock %d %d %d %s" % (wx, wy, wz, names[sub0[y, z, x]]))
        (fdir / ("part_%d.mcfunction" % i)).write_text("\n".join(do) + "\n", encoding="utf-8")
        (fdir / ("undo_%d.mcfunction" % i)).write_text("\n".join(undo) + "\n", encoding="utf-8")
        box = [int(xx2.min()) + xs[0], int(zz2.min()) + zs[0], int(xx2.max()) + xs[0], int(zz2.max()) + zs[0]]
        parts.append({"part": i, "box": box, "blocks": len(do)})
    (out / "plan.json").write_text(json.dumps({"version": "anneau_v1", "parts": parts}, indent=1), encoding="utf-8")
    print("datapack :", out, "|", sum(p["blocks"] for p in parts), "blocs changes")
