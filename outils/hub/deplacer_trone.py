"""L'ILE DU TRONE, DERRIERE LE SPAWN (Meox, 03/12 : "l'ile du trone, mets-la derriere le spawn", une croix sur sa
capture vue de haut, a gauche du dome d'or du batiment nord).
Sa camera a ete retrouvee (reperes connus) : la croix tombe sur l'axe du spawn, derriere le batiment nord, vers
(4, -270) a la hauteur y 148. On y met l'ile, TOURNEE D'UN DEMI-TOUR : aujourd'hui son entree est au nord (vers le
centre) et le trone au sud ; derriere le spawn, l'entree et le trone font face au spawn.
L'ile = tout ce qui n'est pas de l'air dans sa boite (x -96..-10, z 66..156, y 195..292) : l'ile, son tapis de nuages
et ses lumieres flottantes. La trainee de petits nuages qui y menait (z 36..65) reste ou elle est.
Aucune entite ni bloc a contenu (coffre, panneau...) sur l'ile : on la recopie bloc par bloc. Seuls des escaliers ont
une orientation : on la tourne ici (nord <-> sud, est <-> ouest), puis l'ile entiere est posee d'un coup avec
/place template (une structure .nbt dans le datapack), au lieu de 100 000 /setblock.
Datapack blockoxia_trone :
  part_0 : vide l'ancienne place (/fill air)        undo_0 : y repose l'ile d'origine
  part_1 : pose l'ile tournee a sa nouvelle place   undo_1 : revide la nouvelle place (elle etait vide)
Usage : python deplacer_trone.py <dossier du serveur> [--dy N] [--apercu] [--datapack]"""
import gzip
import io
import json
import struct
import sys
from pathlib import Path

import numpy as np

import vue_spawn as vs
import vue_hub as vh

SERVER = Path(sys.argv[1])
R = vs.R
BOX = (-96, -10, 66, 156, 195, 292)                 # x0 x1 z0 z1 y0 y1 (inclus)
CENTRE = (-53, 110)                                 # le centre de l'ile aujourd'hui
CIBLE = (4, -270)                                   # son centre derriere le spawn
# -68 d'abord (la hauteur de la croix) ; Meox (03/12) : "descends-la de 20-30 blocs, je veux voir le trone du
# spawn" : a -98, le trone est entier et centre dans l'arche de la porte nord, vu du spawn (apercu_trone_portes.png)
DY = int(sys.argv[sys.argv.index("--dy") + 1]) if "--dy" in sys.argv else -98
A, B = CIBLE[0] + CENTRE[0], CIBLE[1] + CENTRE[1]   # demi-tour : x' = A - x, z' = B - z
DATA_VERSION = 5023                                 # 26.3 (version.json du jeu)


def load(stem):
    a = np.load(R / (stem + ".npy"))
    n = (R / (stem + ".names.txt")).read_text(encoding="utf-8").split("\n")
    return a, n


# ---------- une carte commune pour les apercus : x -200..200, z -380..200, y 0..330
names = ["minecraft:air"]
index = {"minecraft:air": 0}


def remap(a, n):
    lut = np.zeros(len(n), np.int32)
    for i, s in enumerate(n):
        if s not in index:
            index[s] = len(names)
            names.append(s)
        lut[i] = index[s]
    return lut[a]


GX0, GX1, GZ0, GZ1, GH = -200, 200, -380, 200, 331
world0 = np.zeros((GH, GZ1 - GZ0 + 1, GX1 - GX0 + 1), np.int32)


def paste(stem, x0, z0):
    a, n = load(stem)
    a = remap(a, n)
    h, l, w = a.shape
    # la partie qui tombe dans la carte commune
    xa, xb = max(x0, GX0), min(x0 + w - 1, GX1)
    za, zb = max(z0, GZ0), min(z0 + l - 1, GZ1)
    world0[:h, za - GZ0:zb - GZ0 + 1, xa - GX0:xb - GX0 + 1] = a[:, za - z0:zb - z0 + 1, xa - x0:xb - x0 + 1]


paste("hubL", -340, -230)
paste("nord", -120, -380)
paste("trone", -110, 30)
AIR = 0
base = np.array([vs.short(s) for s in names])
is_air = np.isin(base, ["air", "cave_air", "void_air"])

x0, x1, z0, z1, y0, y1 = BOX
ile = world0[y0:y1 + 1, z0 - GZ0:z1 - GZ0 + 1, x0 - GX0:x1 - GX0 + 1].copy()
iy, iz, ix = np.nonzero(~is_air[ile])
blk = ile[iy, iz, ix]
print("ile :", len(iy), "blocs")

# ---------- le demi-tour des blocs orientes
FLIP = {"north": "south", "south": "north", "east": "west", "west": "east"}


def parse(s):
    if "[" not in s:
        return s, {}
    b, p = s.split("[", 1)
    return b, dict(kv.split("=") for kv in p.rstrip("]").split(","))


def tourne(s):
    b, p = parse(s)
    if b.endswith("_stairs"):
        p.setdefault("facing", "north")             # 26.x n'ecrit pas la valeur par defaut
    if "facing" in p:
        p["facing"] = FLIP.get(p["facing"], p["facing"])
    # murs, barrieres, vitres, lianes : leurs cotes s'echangent (aucun sur l'ile aujourd'hui, mais au cas ou)
    p = {FLIP.get(k, k): v for k, v in p.items()}
    if "rotation" in p:
        p["rotation"] = str((int(p["rotation"]) + 8) % 16)
    # un demi-tour ne change ni "axis" ni la forme des escaliers ; les rails, eux, ne sont pas prevus
    if "shape" in p and not b.endswith("_stairs"):
        raise SystemExit("bloc a tourner non prevu : " + s)
    return b, p


rot = {}
for i in np.unique(blk):
    rot[int(i)] = tourne(names[i])

# positions d'arrivee
nx = A - (ix + x0)
nz = B - (iz + z0)
ny = iy + y0 + DY
NB = (int(nx.min()), int(nx.max()), int(nz.min()), int(nz.max()), int(ny.min()), int(ny.max()))
print("nouvelle place : x %d..%d  z %d..%d  y %d..%d" % NB)

# la nouvelle place doit etre vide (lu dans nord.npy / la carte commune)
dest = world0[ny, nz - GZ0, nx - GX0]
gene = ~is_air[dest]
print("blocs deja la a l'arrivee :", int(gene.sum()))
bx0, bx1, bz0, bz1, by0, by1 = NB
zone = world0[by0 - 6:by1 + 7, bz0 - 6 - GZ0:bz1 + 7 - GZ0, bx0 - 6 - GX0:bx1 + 7 - GX0]
print("blocs dans la boite d'arrivee (+6) :", int((~is_air[zone]).sum()))

world1 = world0.copy()
world1[iy + y0, iz + z0 - GZ0, ix + x0 - GX0] = AIR
rot_ids = {}
for i, (b, p) in rot.items():
    s = b + ("[" + ",".join("%s=%s" % (k, p[k]) for k in sorted(p)) + "]" if p else "")
    if s not in index:
        index[s] = len(names)
        names.append(s)
    rot_ids[i] = index[s]
lut = np.zeros(len(names), np.int32)
for i, j in rot_ids.items():
    lut[i] = j
world1[ny, nz - GZ0, nx - GX0] = lut[blk]

if "--apercu" in sys.argv or "--datapack" in sys.argv:
    from PIL import Image, ImageDraw
    vs.X0, vs.Z0 = GX0, GZ0
    # la grille de la porte nord (barreaux, chaines) : on voit a travers, comme en jeu
    vs.SEE_THROUGH = vs.SEE_THROUGH + tuple(sorted({vs.short(n) for n in names if any(
        k in n for k in ("iron_bars", "chain", "pane", "lantern", "vine", "glass"))}))
    views = []
    # depuis le spawn, demi-tour (on regarde au nord), un peu vers le haut ; puis depuis la camera de Meox
    if "--porte" in sys.argv:                       # juste la porte du batiment nord, vue du spawn (zoom)
        vs.render(world1, names, (700, 420), 38, 180, 17, 420).save(R / ("apercu_trone_porte_%d.png" % DY))
        print("porte :", R / ("apercu_trone_porte_%d.png" % DY))
        sys.exit()
    views.append(vs.render(world1, names, (1100, 470), 80, 180, 12, 420))
    views.append(vs.render(world0, names, (1100, 470), 80, 180, 12, 420))
    views.append(vs.render(world1, names, (1100, 470), 65.3, -87.1, -62.9, 420, 0.35, (-58.1, 230.8, -200.8)))
    a, top, has = vh.topview(world1[:, :-250, :], names)
    top_img = Image.fromarray(a).resize((a.shape[1] * 2, a.shape[0] * 2), Image.NEAREST)
    d = ImageDraw.Draw(top_img)
    for gz in range(GZ0, GZ1 - 250, 20):
        d.text((2, (gz - GZ0) * 2), str(gz), fill=(255, 255, 0))
    for gx in range(GX0, GX1, 40):
        d.text(((gx - GX0) * 2, 2), str(gx), fill=(255, 255, 0))
    sheet = Image.new("RGB", (1100 + top_img.width, max(470 * 3, top_img.height)), (20, 20, 20))
    for k, v in enumerate(views):
        sheet.paste(v, (0, 470 * k))
    sheet.paste(top_img, (1100, 0))
    sheet.save(R / "apercu_trone.png")
    print("apercu :", R / "apercu_trone.png")

if "--setblock" in sys.argv:
    # 03/12 : en direct, /place template a repondu "Loaded template" SANS rien poser (aucune erreur au journal). On
    # repose donc l'ile tournee bloc par bloc (/setblock, comme les tours), de bas en haut, en morceaux de 6000.
    # Datapack blockoxia_trone2 : part_N pose, undo_N remet de l'air. Tous les morceaux ont la meme boite : la
    # zone se charge une seule fois (poser_vite.py).
    out = SERVER / "hub" / "datapacks" / "blockoxia_trone2"
    fd = out / "data" / "blockoxia" / "function" / "trone2"
    fd.mkdir(parents=True, exist_ok=True)
    for old in fd.glob("*.mcfunction"):
        old.unlink()
    (out / "pack.mcmeta").write_text((SERVER / "hub" / "datapacks" / "blockoxia_hub" / "pack.mcmeta").read_text(
        encoding="utf-8"), encoding="utf-8")
    o = np.lexsort((nx, nz, ny))
    names_rot = {i: (b + ("[" + ",".join("%s=%s" % (k, p[k]) for k in sorted(p)) + "]" if p else ""))
                 for i, (b, p) in rot.items()}
    do = ["setblock %d %d %d %s strict" % (a, c, d, names_rot[int(e)]) for a, c, d, e in zip(nx[o], ny[o], nz[o], blk[o])]
    undo = ["setblock %d %d %d minecraft:air strict" % (a, c, d) for a, c, d in zip(nx[o], ny[o], nz[o])]
    parts = []
    for c in range(0, len(do), 6000):
        n = len(parts)
        (fd / ("part_%d.mcfunction" % n)).write_text("\n".join(do[c:c + 6000]) + "\n", encoding="utf-8")
        (fd / ("undo_%d.mcfunction" % n)).write_text("\n".join(undo[c:c + 6000]) + "\n", encoding="utf-8")
        parts.append({"part": n, "nom": "poser_ile", "box": [NB[0], NB[2], NB[1], NB[3]], "blocs": len(do[c:c + 6000])})
    (out / "plan.json").write_text(json.dumps({"version": "trone2", "parts": parts}, indent=1), encoding="utf-8")
    print(len(parts), "morceaux,", len(do), "blocs")

if "--datapack" in sys.argv:
    if gene.any():
        sys.exit("la place d'arrivee n'est pas vide : rien ecrit")

    # ---------- une petite ecriture NBT (structure .nbt du jeu, gzip)
    def tag_str(s):
        b = s.encode("utf-8")
        return struct.pack(">H", len(b)) + b

    def payload(v):
        if isinstance(v, dict):
            out = b""
            for k, x in v.items():
                out += bytes([typ(x)]) + tag_str(k) + payload(x)
            return out + b"\x00"
        if isinstance(v, list):
            t = typ(v[0]) if v else 0
            return bytes([t]) + struct.pack(">i", len(v)) + b"".join(payload(x) for x in v)
        if isinstance(v, str):
            return tag_str(v)
        return struct.pack(">i", v)

    def typ(v):
        return 10 if isinstance(v, dict) else 9 if isinstance(v, list) else 8 if isinstance(v, str) else 3

    def structure(ys, zs, xs, ids_, name_of):
        ox, oy, oz = int(xs.min()), int(ys.min()), int(zs.min())
        pal, pidx, blocks = [], {}, []
        for y, z, x, i in zip(ys, zs, xs, ids_):
            s = name_of(int(i))
            if s not in pidx:
                pidx[s] = len(pal)
                b, p = parse(s)
                e = {"Name": b}
                if p:
                    e["Properties"] = dict(p)
                pal.append(e)
            blocks.append({"pos": [int(x - ox), int(y - oy), int(z - oz)], "state": pidx[s]})
        size = [int(xs.max()) - ox + 1, int(ys.max()) - oy + 1, int(zs.max()) - oz + 1]
        root = {"DataVersion": DATA_VERSION, "size": size, "palette": pal, "blocks": blocks, "entities": []}
        raw = b"\x0a" + tag_str("") + payload(root)
        return gzip.compress(raw), (ox, oy, oz), size

    def name_rot(i):
        b, p = rot[i]
        return b + ("[" + ",".join("%s=%s" % (k, p[k]) for k in sorted(p)) + "]" if p else "")

    out = SERVER / "hub" / "datapacks" / "blockoxia_trone"
    fd = out / "data" / "blockoxia" / "function" / "trone"
    sd = out / "data" / "blockoxia" / "structure"
    fd.mkdir(parents=True, exist_ok=True)
    sd.mkdir(parents=True, exist_ok=True)
    (out / "pack.mcmeta").write_text((SERVER / "hub" / "datapacks" / "blockoxia_hub" / "pack.mcmeta").read_text(
        encoding="utf-8"), encoding="utf-8")
    nbt_old, o_old, s_old = structure(iy + y0, iz + z0, ix + x0, blk, lambda i: names[i])
    nbt_new, o_new, s_new = structure(ny, nz, nx, blk, name_rot)
    (sd / "trone_origine.nbt").write_bytes(nbt_old)
    (sd / "trone_tourne.nbt").write_bytes(nbt_new)
    print("structures :", len(nbt_old) // 1024, "Ko et", len(nbt_new) // 1024, "Ko ; origine", o_old, s_old,
          "; tournee", o_new, s_new)

    def fills(xa, xb, za, zb, ya, yb):
        """/fill air par tranches de moins de 32 768 blocs (la limite du jeu)."""
        per = (xb - xa + 1) * (zb - za + 1)
        step = max(1, 32000 // per)
        return ["fill %d %d %d %d %d %d air" % (xa, y, za, xb, min(y + step - 1, yb), zb) for y in range(ya, yb + 1, step)]

    ox, oy, oz = o_old
    old_box = (ox, ox + s_old[0] - 1, oz, oz + s_old[2] - 1, oy, oy + s_old[1] - 1)
    nx_, ny_, nz_ = o_new
    new_box = (nx_, nx_ + s_new[0] - 1, nz_, nz_ + s_new[2] - 1, ny_, ny_ + s_new[1] - 1)
    funcs = {
        "part_0": fills(*old_box),
        "undo_0": ["place template blockoxia:trone_origine %d %d %d" % o_old],
        "part_1": ["place template blockoxia:trone_tourne %d %d %d" % o_new],
        "undo_1": fills(*new_box),
    }
    for k, lines in funcs.items():
        (fd / (k + ".mcfunction")).write_text("\n".join(lines) + "\n", encoding="utf-8")
    parts = [{"part": 0, "nom": "vider_ancienne_place", "box": [old_box[0], old_box[2], old_box[1], old_box[3]]},
             {"part": 1, "nom": "poser_ile_tournee", "box": [new_box[0], new_box[2], new_box[1], new_box[3]]}]
    (out / "plan.json").write_text(json.dumps({"version": "trone", "parts": parts}, indent=1), encoding="utf-8")
    print(json.dumps(parts))
    print("part_0 :", len(funcs["part_0"]), "fill")
