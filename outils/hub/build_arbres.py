"""LES ARBRES DU HUB, refaits en vrais blocs (Meox, 02/12 : "l'arbre central rose est tres moche, un vrai arbre ca
ressemble pas a ca ; des beaux arbres un peu partout, a des endroits logiques").
Lit une SAUVEGARDE du hub, puis :
- retire l'arbre central (tronc en bouleau, feuilles de cerisier, mousse grise qui pend) et plante a sa place le
  grand cerisier (arbres_blocs.grand_cerisier), le pied au milieu de la fontaine ;
- remplace les petits cerisiers a mousse grise des iles est (tous pareils) et les azalees du village par des arbres
  varies (arbres_blocs.py : 7 especes, une graine differente pour chacun), l'espece choisie selon l'endroit (un saule
  pres de l'eau, des sapins et des chenes au village...) ;
- ajoute quelques arbres sur l'herbe de l'ile centrale, loin des allees ;
- des petales sous les cerisiers, des feuilles mortes sous les erables.
Regles : un arbre ne remplace QUE de l'air, de l'herbe haute et des fleurs (ses racines : aussi l'herbe et la terre) ;
jamais une allee, un mur, de l'eau. On ne vide jamais un bloc qui touche de l'eau (elle coulerait).
Ecrit le datapack blockoxia_arbres : part_N pose, undo_N remet l'ancien a l'identique (poser_datapack_hub.py).
Usage : python build_arbres.py <dossier region de la sauvegarde> <apercu.png> [dossier datapacks du monde hub]"""
import json
import math
import random
import sys
from collections import Counter, deque
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import anvil
import arbres_blocs as A
import rendu_blocs
import vue_hub

REGION, PREVIEW = sys.argv[1], Path(sys.argv[2])
DATAPACKS = Path(sys.argv[3]) if len(sys.argv) > 3 else None
X0, X1, Z0, Z1, Y0, Y1 = -270, 320, -270, 250, 85, 200
print("lecture de la sauvegarde...")
ids0, names = anvil.load_box(REGION, X0, X1, Z0, Z1, Y0, Y1)
names = list(names)
base = [vue_hub.short(n) for n in names]
index = {n: i for i, n in enumerate(names)}


def sid(state):
    """L'indice d'un etat de bloc (ajoute a la palette s'il est nouveau)."""
    full = state if state.startswith("minecraft:") else "minecraft:" + state
    if full not in index:
        index[full] = len(names)
        names.append(full)
        base.append(vue_hub.short(full))
    return index[full]


ids = ids0.copy()
H, L, W = ids.shape
AIR = sid("air")
B = np.array(base, dtype=object)


def kinds(*n):
    return np.isin(ids, [i for i, b in enumerate(base) if b in n])


SOFT = {"air", "short_grass", "tall_grass", "fern", "large_fern", "dandelion", "poppy", "allium", "pink_tulip",
        "lily_of_the_valley", "azure_bluet", "oxeye_daisy", "cornflower", "pink_petals", "leaf_litter", "wildflowers",
        "red_tulip", "orange_tulip", "white_tulip", "bush", "light"}
GROUND = {"grass_block", "dirt", "coarse_dirt", "moss_block", "podzol", "rooted_dirt"}

# ---------- 1. les arbres existants : des groupes de blocs d'arbre qui se touchent ----------
OLD_TREE = {"cherry_wood", "cherry_leaves", "pale_hanging_moss", "birch_wood", "oak_wood", "azalea_leaves",
            "flowering_azalea_leaves"}
pts = set(map(tuple, np.argwhere(kinds(*OLD_TREE))))
N26 = [(a, b, c) for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1) if (a, b, c) != (0, 0, 0)]
seen, comps = set(), []
for p in pts:
    if p in seen:
        continue
    q, comp = deque([p]), []
    seen.add(p)
    while q:
        c = q.popleft()
        comp.append(c)
        for d in N26:
            nb = (c[0] + d[0], c[1] + d[1], c[2] + d[2])
            if nb in pts and nb not in seen:
                seen.add(nb)
                q.append(nb)
    if len(comp) >= 400:
        comps.append(comp)


def world(p):
    return (p[2] + X0, p[0] + Y0, p[1] + Z0)


def arr(wx, wy, wz):
    return (wy - Y0, wz - Z0, wx - X0)


old_spots = []          # (x, y du pied, z, zone, blocs a retirer)
central = None
for comp in comps:
    c = Counter(base[ids[p]] for p in comp)
    trunk = [p for p in comp if base[ids[p]] in ("cherry_wood", "birch_wood", "oak_wood")]
    if not trunk:
        continue
    if c["birch_wood"] > 3000:                                    # l'arbre central
        central = comp
        continue
    # un arbre "pur" : sinon c'est colle a une maison (le bois sombre des poutres) : on n'y touche pas
    if c.get("stripped_dark_oak_wood", 0) > 0 or (c["cherry_wood"] == 0 and c["oak_wood"] == 0):
        continue
    ymin = min(p[0] for p in trunk)
    feet = [p for p in trunk if p[0] <= ymin + 1]
    fx = round(sum(world(p)[0] for p in feet) / len(feet))
    fz = round(sum(world(p)[2] for p in feet) / len(feet))
    zone = "est" if fx > 100 else "village"
    old_spots.append((fx, ymin + Y0, fz, zone, comp))
print("arbres existants a remplacer :", len(old_spots), "| arbre central :", central is not None)


def water_near(p):
    for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, 0, 1), (0, 0, -1)):
        q = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
        if 0 <= q[0] < H and 0 <= q[1] < L and 0 <= q[2] < W and base[ids[q]] in ("water", "sand", "gravel"):
            return True
    return False


def clear(comp, only=OLD_TREE):
    kept = 0
    for p in comp:
        if base[ids[p]] in only:
            if water_near(p):
                kept += 1
                continue
            ids[p] = AIR
    return kept


# les lianes et la mousse qui pendaient SOUS l'ancien arbre central (pas dans son groupe : elles touchent juste)
if central:
    kept = clear(central)
    cx = [p[2] for p in central]
    cz = [p[1] for p in central]
    sub = ids[:, min(cz):max(cz) + 1, min(cx):max(cx) + 1]
    hang = np.isin(sub, [i for i, b in enumerate(base) if b in ("pale_hanging_moss", "cave_vines", "cave_vines_plant")])
    hang[:110 - Y0] = False                                     # seulement en l'air, sous le feuillage
    sub[hang] = AIR
    print("arbre central retire (gardes car touchent l'eau :", kept, ")")
for s in old_spots:
    clear(s[4])

# ---------- 2. planter ----------
changes_by_tree = []


def ground_y(wx, wz, under_trees=False):
    """Le dessus du sol (herbe/terre) dans la colonne, ou None. under_trees : on regarde sous les feuillages."""
    col = ids[:, wz - Z0, wx - X0]
    for y in range(H - 1, -1, -1):
        b = base[col[y]]
        if b in GROUND:
            return y + Y0
        if under_trees and ("leaves" in b or b.endswith("_wood") or "vines" in b or b.endswith("_wool")
                            or b.endswith("_terracotta")):
            continue
        if b not in SOFT:
            return None
    return None


def plant(kind, seed, fx, fy, fz, rot, max_hit=0.04, cover=None, cover_r=6, cover_p=0.25, scale=1.0):
    """Plante un arbre (son pied en fx, fy, fz). Refuse s'il cogne trop de choses (allee, mur, eau)."""
    vox = A.make(kind, seed, scale)
    placed, hits, wood = [], 0, 0
    for (x, y, z), st in vox.items():
        for _ in range(rot):
            x, z = -z, x
        wx, wy, wz = fx + x, fy + y, fz + z
        if not (X0 <= wx <= X1 and Y0 <= wy <= Y1 and Z0 <= wz <= Z1):
            continue
        a = arr(wx, wy, wz)
        b = base[ids[a]]
        is_wood = "_wood" in st or "_log" in st
        wood += is_wood
        ok = b in SOFT or (is_wood and y <= 0 and b in GROUND)
        # les lianes et les feuilles qui pendent : jamais juste au-dessus d'une allee (on passe dessous)
        if ok and ("vines" in st) and not is_wood:
            below = [base[ids[arr(wx, wy - k, wz)]] for k in range(1, 3) if wy - k >= Y0]
            if any(bb not in SOFT for bb in below):
                ok = False
        if not ok:
            hits += is_wood
            continue
        placed.append((a, st))
    if wood and hits / wood > max_hit:
        return None
    before = {}
    for a, st in placed:
        before.setdefault(a, ids[a])
        ids[a] = sid(st)
    # le tapis au sol (petales, feuilles mortes) sur l'herbe libre
    if cover:
        r = random.Random(seed)
        for dx in range(-cover_r, cover_r + 1):
            for dz in range(-cover_r, cover_r + 1):
                if dx * dx + dz * dz > cover_r * cover_r or r.random() > cover_p:
                    continue
                gy = ground_y(fx + dx, fz + dz)
                if gy is None or base[ids[arr(fx + dx, gy, fz + dz)]] != "grass_block":
                    continue
                a = arr(fx + dx, gy + 1, fz + dz)
                if base[ids[a]] == "air":
                    before.setdefault(a, ids[a])
                    ids[a] = sid(cover % (r.choice(["north", "south", "east", "west"]), r.randint(1, 4)))
    return before


PETALS = "pink_petals[facing=%s,flower_amount=%d]"
LITTER = "leaf_litter[facing=%s,segment_amount=%d]"
COVER = {"cerisier": PETALS, "erable": LITTER}
log = []

# l'arbre central
if central:
    got = plant("grand_cerisier", 5, 0, 101, 0, 1, max_hit=0.5, cover=PETALS, cover_r=46, cover_p=0.10)
    log.append(("Arbre central", 0, 0, got is not None))
    if got is not None:
        changes_by_tree.append(("central", got))

rng = random.Random(2026)
VILLAGE = ["chene_tordu", "sapin", "peuplier", "bouleau", "chene_tordu", "sapin"]
EST = ["cerisier", "erable", "chene_tordu", "cerisier", "erable", "bouleau", "peuplier", "chene_tordu"]
vi = ei = willows = 0
FALLBACK = ["cerisier", "bouleau", "peuplier", "erable"]
for fx, fy, fz, zone, comp in sorted(old_spots, key=lambda s: (s[0], s[2])):
    gy = ground_y(fx, fz)                      # le vrai sol (l'ancien tronc etait parfois enfonce)
    fy = gy + 1 if gy is not None else fy
    wet = any(base[ids[arr(fx + dx, fy - 1, fz + dz)]] == "water" or base[ids[arr(fx + dx, fy, fz + dz)]] == "water"
              for dx in range(-7, 8, 2) for dz in range(-7, 8, 2) if Y0 < fy)
    if wet and willows < 3:
        kind = "saule"
        willows += 1
    elif zone == "village":
        kind = VILLAGE[vi % len(VILLAGE)]
        vi += 1
    else:
        kind = EST[ei % len(EST)]
        ei += 1
    got = None
    for kk, sc in [(kind, 1.3)] * 6 + [(kind, 1.1)] * 4 + [(f, 1.0) for f in FALLBACK for _ in range(3)]:
        seed = rng.randint(1, 10 ** 6)
        got = plant(kk, seed, fx, fy, fz, rng.randint(0, 3), max_hit=0.06, cover=COVER.get(kk), scale=sc)
        if got is not None:
            kind = kk
            break
    log.append((A.NAMES[kind], fx, fz, got is not None))
    if got is not None:
        changes_by_tree.append((kind, got))

# de nouveaux arbres sur l'herbe de l'ile centrale (entre les allees, a 42-56 blocs du centre)
NEW = ["erable", "cerisier", "bouleau", "erable", "chene_tordu", "cerisier", "peuplier", "erable"]
spots = []
for k in range(16):
    ang = k * math.pi / 8 + math.pi / 16                        # entre les 8 allees qui partent du centre
    for rad in (55, 54, 56, 53, 43):
        wx, wz = round(math.cos(ang) * rad), round(math.sin(ang) * rad)
        gy = ground_y(wx, wz, True)
        if gy is None or base[ids[arr(wx, gy, wz)]] != "grass_block":
            continue
        # de l'herbe tout autour (3 blocs) : loin des allees
        def grassy(x, z):
            g = ground_y(x, z, True)
            return g is not None and abs(g - gy) <= 1 and base[ids[arr(x, g, z)]] in ("grass_block", "dirt")
        good = all(grassy(wx + dx, wz + dz) for dx in range(-2, 3) for dz in range(-2, 3))
        if good and all(math.hypot(wx - sx, wz - sz) > 16 for sx, sz, _ in spots):
            spots.append((wx, wz, gy))
            break
for i, (wx, wz, gy) in enumerate(spots[:8]):
    kind = NEW[i % len(NEW)]
    got = None
    for tries in range(8):
        got = plant(kind, rng.randint(1, 10 ** 6), wx, gy + 1, wz, rng.randint(0, 3), max_hit=0.02,
                    cover=COVER.get(kind))
        if got is not None:
            break
    log.append((A.NAMES[kind] + " (nouveau)", wx, wz, got is not None))
    if got is not None:
        changes_by_tree.append((kind, got))

for row in log:
    print("  %-26s x %5d z %5d  %s" % (row[0], row[1], row[2], "ok" if row[3] else "PAS DE PLACE"))

# ---------- 3. l'apercu : avant / apres, vu de dessus, et l'ile centrale de 3/4 ----------
hide = ("white_wool", "snow_block")
VEG = {"cherry_leaves": (240, 170, 205), "orange_poplar_leaves": (232, 128, 40), "red_poplar_leaves": (200, 60, 40),
       "yellow_poplar_leaves": (236, 196, 60), "spruce_leaves": (60, 100, 60), "birch_leaves": (128, 167, 85),
       "oak_leaves": (100, 150, 50), "mangrove_leaves": (130, 180, 70), "jungle_leaves": (90, 140, 50),
       "pink_wool": (240, 120, 170), "dark_oak_leaves": (70, 110, 40), "pink_petals": (240, 170, 205),
       "leaf_litter": (180, 120, 60), "flowering_azalea_leaves": (110, 150, 70), "azalea_leaves": (95, 135, 55)}
for k, v in VEG.items():
    vue_hub.COLORS.setdefault(k, v)
top0 = vue_hub.topview(ids0, names, hide=hide)[0]
top1 = vue_hub.topview(ids, names, hide=hide)[0]
S = 2
both = np.concatenate([top0, np.full((top0.shape[0], 6, 3), 255, np.uint8), top1], 1)
im = Image.fromarray(both).resize((both.shape[1] * S, both.shape[0] * S), Image.NEAREST)
font = ImageFont.truetype(r"C:\Windows\Fonts\segoeuib.ttf", 28)
d = ImageDraw.Draw(im)
d.text((14, 10), "AVANT", font=font, fill=(255, 255, 255), stroke_width=3, stroke_fill=(0, 0, 0))
d.text((top0.shape[1] * S + 26, 10), "APRÈS", font=font, fill=(255, 255, 255), stroke_width=3, stroke_fill=(0, 0, 0))
im.save(PREVIEW.with_name(PREVIEW.stem + "_dessus.png"))


def iso(arr3, x0, x1, z0, z1, y0, blk):
    """L'ile centrale de 3/4 (avec les vraies textures)."""
    vox = {}
    sub = arr3[y0 - Y0:, z0 - Z0:z1 - Z0 + 1, x0 - X0:x1 - X0 + 1]
    ys, zs, xs = np.nonzero(sub != AIR)
    for y, z, x in zip(ys, zs, xs):
        b = names[sub[y, z, x]]
        bb = vue_hub.short(b)
        if bb in ("air", "barrier", "light", "white_wool"):
            continue
        vox[(int(x), int(y), int(z))] = b.replace("minecraft:", "")
    return rendu_blocs.render(vox, block=blk)


print("rendu 3/4 de l'ile centrale (avant / apres)...")
a0 = iso(ids0, -60, 60, -60, 60, 92, 6)
a1 = iso(ids, -60, 60, -60, 60, 92, 6)
pair = Image.new("RGB", (a0.width + a1.width, max(a0.height, a1.height)), (88, 146, 218))
pair.paste(a0, (0, 0))
pair.paste(a1, (a0.width, 0))
d = ImageDraw.Draw(pair)
d.text((14, 10), "AVANT", font=font, fill=(255, 255, 255), stroke_width=3, stroke_fill=(0, 0, 0))
d.text((a0.width + 14, 10), "APRÈS", font=font, fill=(255, 255, 255), stroke_width=3, stroke_fill=(0, 0, 0))
pair.save(PREVIEW)
print("apercus :", PREVIEW)

# ---------- 4. le datapack ----------
diff = np.argwhere(ids0 != ids)
print("blocs changes :", len(diff))
if DATAPACKS:
    out = DATAPACKS / "blockoxia_arbres"
    fdir = out / "data" / "blockoxia" / "function" / "arbres_v1"
    fdir.mkdir(parents=True, exist_ok=True)
    (out / "pack.mcmeta").write_text(json.dumps({"pack": {"description": "Blockoxia : les arbres du hub",
                                                          "min_format": 121, "max_format": 121}}), encoding="utf-8")
    # des morceaux de 12 000 blocs au plus, ranges par tranches de x (une boite chacun, chargee avant la pose)
    diff = diff[np.lexsort((diff[:, 0], diff[:, 1], diff[:, 2]))]
    parts = []
    for k in range(0, len(diff), 12000):
        chunk = diff[k:k + 12000]
        do = ["setblock %d %d %d %s" % (x + X0, y + Y0, z + Z0, names[ids[y, z, x]]) for y, z, x in chunk]
        # de BAS en HAUT dans chaque colonne (pose comme annulation) : une liane n'est jamais privee de ce qui la
        # tient pendant la pose (elle casserait et lacherait des baies)
        undo = ["setblock %d %d %d %s" % (x + X0, y + Y0, z + Z0, names[ids0[y, z, x]]) for y, z, x in chunk]
        n = len(parts)
        (fdir / ("part_%d.mcfunction" % n)).write_text("\n".join(do) + "\n", encoding="utf-8")
        (fdir / ("undo_%d.mcfunction" % n)).write_text("\n".join(undo) + "\n", encoding="utf-8")
        box = [int(chunk[:, 2].min()) + X0, int(chunk[:, 1].min()) + Z0, int(chunk[:, 2].max()) + X0,
               int(chunk[:, 1].max()) + Z0]
        parts.append({"part": n, "box": box, "blocks": len(do)})
    (out / "plan.json").write_text(json.dumps({"version": "arbres_v1", "parts": parts}, indent=1), encoding="utf-8")
    print("datapack :", out, "|", len(parts), "morceaux")
