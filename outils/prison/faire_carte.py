"""Transforme le decor exporte (monde.bin + monde.json) en vrais blocs Minecraft :
- des .schem (Sponge v2) a coller avec FAWE (//paste -o -a), en 4 morceaux ;
- les reglages du plugin (mines A-Z + PvP, AFK, caisses, Corindon, warps) aux bonnes coordonnees.
Coordonnees Minecraft : x et z comme le decor, y = y du decor + DECALAGE (la mer du decor (20) tombe sur la mer du monde (40))."""
import gzip
import json
import struct
import sys
from pathlib import Path

import numpy as np

R = Path(__file__).parent
OUT = Path(sys.argv[1])
OUT.mkdir(parents=True, exist_ok=True)
J = json.loads((R / "monde.json").read_text(encoding="utf8"))
SX, SY, SZ, MER, CX, M, MX, MZ = (J[k] for k in ("SX", "SY", "SZ", "MER", "CX", "M", "MX", "MZ"))
DECALAGE = 40 - MER
DATA_VERSION = 5023
G = np.fromfile(R / "monde.bin", dtype=np.uint8).reshape(SY, SZ, SX)
HT = np.fromfile(R / "hauteurs.bin", dtype=np.int16).reshape(SZ, SX)
HM = np.fromfile(R / "marge.bin", dtype=np.int16).reshape(MZ, MX)
BL = J["BL"]  # index -> nom du bloc dans le decor (0 = air)

MC = {
    "stone": "stone", "deep": "deepslate", "cobd": "cobbled_deepslate", "tuff": "tuff", "andes": "andesite", "basalt": "basalt",
    "dbricks": "deepslate_bricks", "tiles": "deepslate_tiles", "pdeep": "polished_deepslate", "pbb": "polished_blackstone_bricks",
    "black": "blackstone", "sbr": "stone_bricks", "csbr": "chiseled_stone_bricks", "mossy": "mossy_stone_bricks", "moss": "moss_block",
    "grass": "grass_block", "dirt": "dirt", "gravel": "gravel", "spruce": "dark_oak_planks", "dark_oak": "dark_oak_log",
    "plank": "spruce_planks", "copper": "oxidized_copper", "copper2": "weathered_copper", "ccut": "oxidized_cut_copper",
    "rust": "exposed_copper", "ironb": "iron_block", "chainb": "polished_basalt", "robe": "polished_deepslate", "head": "deepslate",
    "gold": "gold_block", "blade": "iron_block", "path": "cobblestone", "roof": "polished_blackstone", "roofred": "red_nether_bricks",
    "dark": "black_concrete", "chest": "barrel[facing=up]", "banner": "red_wool", "iron": "iron_bars", "chain": "iron_chain[axis=y]",
    "leaf": "dark_oak_leaves[persistent=true]", "vine": "vine", "glass": "glass", "water": "water", "foam": "water",
    "soul": "sea_lantern", "fireb": "shroomlight", "red": "redstone_block", "magma": "magma_block", "goldg": "glowstone",
    "teal": "verdant_froglight", "winw": "ochre_froglight", "purglow": "pearlescent_froglight",
    "diorite": "diorite", "granite": "granite", "calcite": "calcite", "drip": "dripstone_block", "sandstone": "sandstone",
    "red_sandstone": "red_sandstone", "terracotta": "terracotta", "red_terracotta": "red_terracotta", "mcobble": "mossy_cobblestone",
    "bricks": "bricks", "netherrack": "netherrack", "rnb": "red_nether_bricks", "wart": "nether_wart_block", "obsidian": "obsidian",
    "crying": "crying_obsidian", "end_stone": "end_stone", "purpur": "purpur_block", "quartz": "quartz_block", "amethyst": "amethyst_block",
    "coal_ore": "coal_ore", "copper_ore": "copper_ore", "iron_ore": "iron_ore", "lapis_ore": "lapis_ore", "gold_ore": "gold_ore",
    "redstone_ore": "redstone_ore", "diamond_ore": "diamond_ore", "emerald_ore": "emerald_ore", "quartz_ore": "nether_quartz_ore",
    "debris": "ancient_debris", "diamond_block": "diamond_block", "emerald_block": "emerald_block",
}
manque = [b for b in BL[1:] if b not in MC]
assert not manque, manque

# les noms finaux : on garde les numeros du decor, puis on ajoute les variantes
NOMS = ["air"] + [MC[b] for b in BL[1:]]
def num(nom):
    if nom not in NOMS:
        NOMS.append(nom)
    return NOMS.index(nom)
ID = {b: i for i, b in enumerate(BL) if b}

# ---------- le grand tableau final : marge de M blocs autour (sauf au sud, la mer) ----------
haut_decor = int(np.nonzero(G.any(axis=(1, 2)))[0].max()) + 1
HM = np.minimum(HM, 250)
YH = max(haut_decor, int(HM.max()) + 1)
assert YH + DECALAGE <= 319, YH
F = np.zeros((YH, MZ, MX), dtype=np.uint16)
F[:SY if SY <= YH else YH, M:M + SZ, M:M + SX] = G[:YH]
print("decor", SX, "x", SZ, "hauteur", YH, "-> y Minecraft", DECALAGE, "a", YH - 1 + DECALAGE)

# l'interieur des falaises, du piton et de l'ile : plein (sinon des grottes vides sous la peau)
pierre, ard = num("stone"), num("deepslate")
sol_decor = F[:, M:M + SZ, M:M + SX]
plein = sol_decor > 0
premier = np.where(plein.any(axis=0), plein.argmax(axis=0), 0)
terre = (HT > 0) & plein.any(axis=0)
ys = np.arange(YH)[:, None, None]
remplir = (ys < premier[None]) & terre[None] & (sol_decor == 0)
sol_decor[remplir] = pierre
sol_decor[(ys < 8) & remplir] = ard

# les montagnes autour (le prolongement des falaises)
h = HM.astype(np.int32)
dedans = np.zeros((MZ, MX), bool)
dedans[M:, M:M + SX] = True
mont = (h > 0) & ~dedans
zz, xx = np.meshgrid(np.arange(MZ), np.arange(MX), indexing="ij")
bruit = ((xx * 7 + zz * 13 + (xx * zz) % 11) % 10)
cime = np.where(bruit < 4, num("moss_block"), np.where(bruit < 6, num("andesite"), pierre))
for y in range(YH):
    c = mont & (y <= h)
    if not c.any():
        continue
    couche = np.where(y == h, cime, np.where(y >= h - 3, np.where(bruit < 5, pierre, num("tuff")), np.where(y < 8, ard, pierre)))
    F[y][c] = couche[c]

# ---------- les petites lumieres (bougies, torches) : des lanternes ----------
for x, y, z, t, col in J["PETITS"]:
    x, y, z = int(round(x)) + M, int(round(y)), int(round(z)) + M
    if 0 <= y < YH and 0 <= z < MZ and 0 <= x < MX and F[y, z, x] == 0:
        F[y, z, x] = num("soul_lantern[hanging=false]" if col in (0x59d8ff,) else "lantern[hanging=false]")

# ---------- les caisses : un coffre de l'Ender sur chaque autel (le plugin les reconnait a leur place) ----------
CO = J["COUR"]
CAISSES = ["vote", "voteparty", "rankup", "prestige", "cosmetique"]
coffres = []
for i, nom in enumerate(CAISSES):
    import math
    ang = math.pi * (.6 + i * .2)
    x, z = round(CO["x"] + math.cos(ang) * 16), round(CO["z"] + math.sin(ang) * 16)
    y = CO["y"] + 4
    F[y, z + M, x + M] = num("ender_chest[facing=east]")
    coffres.append((nom, x, y, z))

# ---------- les lianes collees a la roche, les barreaux relies a leurs voisins ----------
vigne, barre = ID["vine"], ID["iron"]
vide_ou_fin = lambda a: (a == 0) | (a == vigne) | (a == ID["water"]) | (a == ID["foam"])
def voisins(a):
    n = np.zeros_like(a, dtype=bool); s = n.copy(); e = n.copy(); w = n.copy()
    n[:, 1:, :] = ~vide_ou_fin(a[:, :-1, :]); s[:, :-1, :] = ~vide_ou_fin(a[:, 1:, :])
    w[:, :, 1:] = ~vide_ou_fin(a[:, :, :-1]); e[:, :, :-1] = ~vide_ou_fin(a[:, :, 1:])
    return n, s, e, w
for y0 in range(0, YH, 32):  # par tranches, pour la memoire
    y1 = min(YH, y0 + 32)
    a = F[max(0, y0 - 1):y1 + 1].copy()
    off = y0 - max(0, y0 - 1)
    n, s, e, w = voisins(a)
    tr = slice(off, off + (y1 - y0))
    for code, nom in [((1, 0, 0, 0), "north"), ((0, 1, 0, 0), "south"), ((0, 0, 1, 0), "east"), ((0, 0, 0, 1), "west")]:
        pass
    bloc = a[tr]
    nn, ss, ee, ww = n[tr], s[tr], e[tr], w[tr]
    v = bloc == vigne
    if v.any():
        bits = nn * 1 + ss * 2 + ee * 4 + ww * 8
        for b in np.unique(bits[v]):
            faces = [f for f, k in (("north", 1), ("south", 2), ("east", 4), ("west", 8)) if b & k] or ["north"]
            bloc[v & (bits == b)] = num("vine[" + ",".join(f + "=true" for f in faces) + "]")
    v = bloc == barre
    if v.any():
        bits = nn * 1 + ss * 2 + ee * 4 + ww * 8
        for b in np.unique(bits[v]):
            faces = [f for f, k in (("north", 1), ("south", 2), ("east", 4), ("west", 8)) if b & k]
            bloc[v & (bits == b)] = num("iron_bars[" + ",".join(f + "=true" for f in faces) + "]" if faces else "iron_bars")
    F[y0:y1] = bloc
F[F == ID["foam"]] = ID["water"]

# ---------- l'ecriture des .schem (Sponge v2), en 4 morceaux le long de z ----------
def tag(t, nom, val=None):
    b = struct.pack(">bH", t, len(nom.encode())) + nom.encode()
    return b
def s_int(n, v): return tag(3, n) + struct.pack(">i", v)
def s_short(n, v): return tag(2, n) + struct.pack(">h", v)
def s_str(n, v): return tag(8, n) + struct.pack(">H", len(v.encode())) + v.encode()
def s_ints(n, vs): return tag(11, n) + struct.pack(">i", len(vs)) + b"".join(struct.pack(">i", v) for v in vs)
def s_bytes(n, data): return tag(7, n) + struct.pack(">i", len(data)) + data
def s_comp(n, inner): return tag(10, n) + inner + b"\x00"
def s_list_comp(n, items): return tag(9, n) + struct.pack(">bi", 10, len(items)) + b"".join(i + b"\x00" for i in items)

def varints(a):
    a = a.astype(np.uint32).ravel()
    if a.max() < 128:
        return a.astype(np.uint8).tobytes()
    lon = np.where(a < 128, 1, 2)
    assert a.max() < 16384
    out = np.zeros(int(lon.sum()), np.uint8)
    pos = np.concatenate([[0], np.cumsum(lon)[:-1]])
    out[pos] = np.where(a < 128, a, (a & 127) | 128).astype(np.uint8)
    deux = a >= 128
    out[pos[deux] + 1] = (a[deux] >> 7).astype(np.uint8)
    return out.tobytes()

ENTITES = {"ender_chest", "barrel"}
MORCEAUX = 4
pas = -(-MZ // MORCEAUX)
fichiers = []
for k in range(MORCEAUX):
    z0, z1 = k * pas, min(MZ, (k + 1) * pas)
    part = F[:, z0:z1, :]
    utilises = np.unique(part)
    # plusieurs blocs du decor donnent le meme bloc Minecraft : un seul numero par nom (sinon la palette a des doublons)
    noms_pal = sorted({NOMS[int(u)] for u in utilises})
    num_pal = {n: i for i, n in enumerate(noms_pal)}
    lut = np.zeros(len(NOMS), np.uint32)
    for u in utilises:
        lut[int(u)] = num_pal[NOMS[int(u)]]
    pal = num_pal
    data = varints(lut[part])
    palette = b"".join(s_int("minecraft:" + n, i) for n, i in num_pal.items())
    ents = []
    for u in utilises:
        if NOMS[int(u)].split("[")[0] in ENTITES:
            for y, z, x in np.argwhere(part == u):
                ents.append(s_ints("Pos", [int(x), int(y), int(z)]) + s_str("Id", "minecraft:" + NOMS[int(u)].split("[")[0]))
    corps = (s_int("Version", 2) + s_int("DataVersion", DATA_VERSION) + s_short("Width", MX) + s_short("Height", YH)
             + s_short("Length", z1 - z0) + s_ints("Offset", [-M, DECALAGE, z0 - M]) + s_int("PaletteMax", len(pal))
             + s_comp("Palette", palette) + s_bytes("BlockData", data) + s_list_comp("BlockEntities", ents)
             + s_comp("Metadata", s_int("WEOffsetX", 0) + s_int("WEOffsetY", 0) + s_int("WEOffsetZ", 0)))
    nom = f"prison_mines_rouges_{k + 1}.schem"
    with gzip.open(OUT / nom, "wb", compresslevel=6) as f:
        f.write(s_comp("Schematic", corps))
    fichiers.append(nom)
    print(nom, "z", z0 - M, "a", z1 - 1 - M, "palette", len(pal), "taille", (OUT / nom).stat().st_size // 1024, "Ko")

# ---------- mode zone : refaire un seul rectangle, vides compris (pour effacer ce qu'on a retire du decor) ----------
# python faire_carte.py <sortie> --zone x0 x1 z0 z1  -> prison_zone.schem, a coller avec //paste -o (SANS -a)
if "--zone" in sys.argv:
    zx0, zx1, zz0, zz1 = (int(v) for v in sys.argv[sys.argv.index("--zone") + 1:][:4])
    part = F[:, zz0 + M:zz1 + M + 1, zx0 + M:zx1 + M + 1].copy()
    eau = num("water")
    part[:MER + 1][part[:MER + 1] == 0] = eau  # sous la mer : de l'eau, pas de l'air
    noms_pal = sorted({NOMS[int(u)] for u in np.unique(part)})
    num_pal = {n: i for i, n in enumerate(noms_pal)}
    lut = np.zeros(len(NOMS), np.uint32)
    for u in np.unique(part):
        lut[int(u)] = num_pal[NOMS[int(u)]]
    ents = []
    for u in np.unique(part):
        if NOMS[int(u)].split("[")[0] in ENTITES:
            for y, z, x in np.argwhere(part == u):
                ents.append(s_ints("Pos", [int(x), int(y), int(z)]) + s_str("Id", "minecraft:" + NOMS[int(u)].split("[")[0]))
    corps = (s_int("Version", 2) + s_int("DataVersion", DATA_VERSION) + s_short("Width", part.shape[2]) + s_short("Height", YH)
             + s_short("Length", part.shape[1]) + s_ints("Offset", [zx0, DECALAGE, zz0]) + s_int("PaletteMax", len(num_pal))
             + s_comp("Palette", b"".join(s_int("minecraft:" + n, i) for n, i in num_pal.items())) + s_bytes("BlockData", varints(lut[part]))
             + s_list_comp("BlockEntities", ents) + s_comp("Metadata", s_int("WEOffsetX", 0) + s_int("WEOffsetY", 0) + s_int("WEOffsetZ", 0)))
    with gzip.open(OUT / "prison_zone.schem", "wb", compresslevel=6) as f:
        f.write(s_comp("Schematic", corps))
    print("prison_zone.schem x", zx0, "a", zx1, "z", zz0, "a", zz1)

# ---------- les reglages du plugin ----------
Y = lambda y: y + DECALAGE
def liste(v): return "".join(f"  - {x}\n" for x in v)
mines = ""
for m in J["SITES"]:
    x0, z0, w, L, d = m["x0"], m["z0"], m["w"], m["L"], m["d"]
    xc, z1 = x0 + w // 2, z0 + w - 1
    mines += (f"{m['l']}:\n  monde: prison\n  a:\n{liste([x0, Y(L - d + 1), z0])}  b:\n{liste([x0 + w - 1, Y(L), z1])}"
              f"  arrivee:\n{liste([xc + .5, float(Y(L + 1)), z1 + 9.5, 180.0, 20.0])}")
A = J["ARENE"]
x0, z0 = A["x"] - 13, A["z"] - 13
mines += (f"PVP:\n  monde: prison\n  a:\n{liste([x0, Y(A['L'] - 15), z0])}  b:\n{liste([x0 + 25, Y(A['L']), z0 + 25])}"
          f"  arrivee:\n{liste([A['x'] + .5, float(Y(A['L'] + 1)), A['z'] + 16.5, 180.0, 20.0])}")
(OUT / "prison-mines.yml").write_text(mines, encoding="utf8")
K = J["AFK"]
afk_arr = [K["x"] - 10 + .5, float(Y(K["L"] + 1)), K["z"] + .5, -90.0, 0.0]
(OUT / "prison-afk.yml").write_text(f"monde: prison\na:\n- {K['x'] - 14}\n- {Y(K['L'] + 1)}\n- {K['z'] - 14}\nb:\n- {K['x'] + 14}\n- {Y(K['L'] + 9)}\n- {K['z'] + 14}\n"
                                    "arrivee:\n" + "".join(f"- {v}\n" for v in afk_arr), encoding="utf8")
(OUT / "prison-caisses.yml").write_text("caisses:\n" + "".join(f"- prison;{x};{Y(y)};{z};{n}\n" for n, x, y, z in coffres), encoding="utf8")
C = J["CORINDON"]
(OUT / "prison-pnj.yml").write_text(f"corindon:\n- {C['x'] + .5}\n- {float(Y(C['y'] + 1))}\n- {C['z'] + .5}\n- 0.0\n", encoding="utf8")
S = J["SPAWN"]
spawn = [S["x"] + .5, float(Y(S["y"] + 1)), S["z"] + 6.5, 180.0, 0.0]
warps = {"caisses": [CO["x"] + 18.5, float(Y(CO["y"] + 1)), CO["z"] + .5, 90.0, 10.0], "afk": afk_arr}
(OUT / "warps-prison.json").write_text(json.dumps({"warps": warps, "spawn": spawn, "fichiers": fichiers}), encoding="utf8")
print("spawn", spawn, "caisses", coffres)
