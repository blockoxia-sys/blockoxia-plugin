"""LA VUE DU JOUEUR AU SPAWN, calculee depuis les vrais blocs (hubrender/hub.npy, lu par carte_hub.py) : un lancer de
rayons simple (couleur moyenne de la texture de chaque bloc, faces eclairees, brume au loin). Sert a placer les iles
AVANT de toucher au monde (Meox, 03/12 : "rapproche l'ile centrale, l'ile chinoise, et le village avec les chaines").
En module : render(ids, names, ...) ; move(ids, names, deplacements) -> une copie du hub avec des iles deplacees, et la
liste des chevauchements (une ile qui en touche une autre).
Usage : python vue_spawn.py  -> hubrender/vue_spawn_actuel.png et vue_spawn_proposition.png"""
import io
import json
import math
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image

from vue_hub import COLORS, short

HERE = Path(__file__).parent
R = HERE.parent / "hubrender"
X0, Z0 = -340, -230                               # l origine du tableau hubL.npy (carte_large.py ; y commence a 0)
JAR = zipfile.ZipFile(Path.home() / "AppData" / "Roaming" / ".minecraft" / "versions" / "26.3" / "26.3.jar")
EYE = (0.5, 99.62, -143.5)                        # les yeux du joueur au point d'apparition
CLOUD = ("white_wool", "snow_block")
SEE_THROUGH = ("air", "cave_air", "void_air", "light", "barrier", "structure_void")

# les iles qu'on peut deplacer : une boite (x0, x1, z0, z1) et, si besoin, un cercle (cx, cz, rayon) qui la limite
ILES = {
    "centrale": ((-75, 66, -64, 75), (-5, 0, 70)),
    "village": ((-290, -130, -160, 0), None),
    "chinoise": ((120, 300, -170, 10), None),
    "tour_ouest": ((-46, -22, -92, -62), None),
    "tour_est": ((22, 46, -92, -62), None),
}


def palette(names):
    """La couleur moyenne de la texture de chaque bloc (le dessus si elle existe), teintee pour l'herbe et les feuilles."""
    out = []
    files = set(JAR.namelist())
    for n in names:
        b = short(n)
        if b in COLORS:
            out.append(COLORS[b])
            continue
        cand = [b, b + "_top", b + "_side", b.replace("_stairs", "").replace("_slab", "").replace("_wall", ""),
                b.replace("_stairs", "_block").replace("_slab", "_block"), b.replace("_wood", "_log"),
                b.replace("waxed_", ""), b.replace("waxed_", "").replace("_stairs", "").replace("_slab", "")]
        col = None
        for c in cand:
            p = "assets/minecraft/textures/block/%s.png" % c
            if p in files:
                a = np.array(Image.open(io.BytesIO(JAR.read(p))).convert("RGBA")).reshape(-1, 4).astype(float)
                a = a[a[:, 3] > 128]
                if len(a):
                    col = tuple(a[:, :3].mean(0))
                break
        if col is None:
            col = (150, 150, 150)
        if "leaves" in b and "cherry" not in b and "azalea" not in b:
            col = (col[0] * 0.55, col[1] * 0.9, col[2] * 0.45)
        if b in ("short_grass", "tall_grass", "fern", "vine", "grass_block"):
            col = (110, 170, 70)
        out.append(col)
    return np.array(out, dtype=float)


def island_mask(ids, names, key):
    base = [short(n) for n in names]
    see = np.array([b not in SEE_THROUGH and b not in CLOUD for b in base])
    (x0, x1, z0, z1), circle = ILES[key]
    m = np.zeros(ids.shape, bool)
    sub = see[ids[:, z0 - Z0:z1 - Z0 + 1, x0 - X0:x1 - X0 + 1]]
    if circle:
        cx, cz, r = circle
        zz, xx = np.mgrid[z0:z1 + 1, x0:x1 + 1]
        sub &= ((xx - cx) ** 2 + (zz - cz) ** 2 <= r * r)[None]
    sub[:20] = False
    m[:, z0 - Z0:z1 - Z0 + 1, x0 - X0:x1 - X0 + 1] = sub
    return m


def move(ids, names, moves):
    """moves : {ile: (dx, dy, dz)}. Retire chaque ile (ses blocs deviennent de l'air, ou du nuage s'ils etaient dans la
    mer de nuages, sous y 60) puis la repose decalee. Rend (nouveau tableau, chevauchements {ile: nombre de blocs})."""
    base = [short(n) for n in names]
    air = names.index("minecraft:air")
    wool = names.index("minecraft:white_wool")
    see = np.array([b not in SEE_THROUGH for b in base])
    new = ids.copy()
    cloud_ids = [names.index("minecraft:%s" % c) for c in CLOUD if "minecraft:%s" % c in names]
    masks = {k: island_mask(ids, names, k) for k in moves}
    for k, m in masks.items():
        # le trou laisse par l'ile : de l'air ; mais DANS un nuage (au moins 2 voisins de nuage a l'horizontale), on
        # rebouche avec du nuage (les racines de l'ile plongeaient dans la mer de nuages)
        y, z, x = np.nonzero(m)
        n_cloud = np.zeros(len(y), int)
        for dz, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            zz = np.clip(z + dz, 0, ids.shape[1] - 1)
            xx = np.clip(x + dx, 0, ids.shape[2] - 1)
            n_cloud += np.isin(ids[y, zz, xx], cloud_ids)
        new[y, z, x] = np.where(n_cloud >= 2, wool, air)
    overlaps = {}
    for k, m in masks.items():
        dx, dy, dz = moves[k]
        y, z, x = np.nonzero(m)
        ny, nz, nx = y + dy, z + dz, x + dx
        ok = (ny >= 0) & (ny < ids.shape[0]) & (nz >= 0) & (nz < ids.shape[1]) & (nx >= 0) & (nx < ids.shape[2])
        tgt = new[ny[ok], nz[ok], nx[ok]]
        hit = see[tgt] & ~np.isin(tgt, [names.index("minecraft:%s" % c) for c in CLOUD if "minecraft:%s" % c in names])
        overlaps[k] = int(hit.sum())
        new[ny[ok], nz[ok], nx[ok]] = ids[y[ok], z[ok], x[ok]]
    return new, overlaps


def render(ids, names, size=(860, 360), vfov=80.0, yaw=0.0, pitch=8.0, far=330.0, step=0.35, eye=EYE):
    """La vue en perspective depuis eye (EYE : le spawn ; yaw 0 = vers le sud, pitch > 0 = vers le haut)."""
    pal = palette(names)
    base = [short(n) for n in names]
    see = np.array([b not in SEE_THROUGH for b in base])
    W, H = size
    f = (H / 2) / math.tan(math.radians(vfov) / 2)
    px, py = np.meshgrid(np.arange(W) - W / 2 + 0.5, H / 2 - np.arange(H) - 0.5)
    # repere camera : avant = sud (z+), droite = ouest (x-) quand on regarde au sud, haut = y
    cy, sy = math.cos(math.radians(yaw)), math.sin(math.radians(yaw))
    cp, sp = math.cos(math.radians(pitch)), math.sin(math.radians(pitch))
    fwd = np.array([-sy * cp, sp, cy * cp])
    right = np.array([-cy, 0, -sy])
    up = np.cross(right, fwd)
    d = fwd[None, None] * f + right[None, None] * px[..., None] + up[None, None] * py[..., None]
    d /= np.linalg.norm(d, axis=2, keepdims=True)
    d = d.reshape(-1, 3)
    n = len(d)
    col = np.zeros((n, 3))
    hit = np.zeros(n, bool)
    t = np.full(n, 0.5)
    prev = np.floor(np.array(eye)[None] + d * 0.4).astype(int)
    Hh, L, Wd = ids.shape
    shade = np.ones(n)
    while True:
        alive = ~hit & (t < far)
        if not alive.any():
            break
        idx = np.nonzero(alive)[0]
        p = np.array(eye)[None] + d[idx] * t[idx, None]
        b = np.floor(p).astype(int)
        xi, yi, zi = b[:, 0] - X0, b[:, 1], b[:, 2] - Z0
        inside = (xi >= 0) & (xi < Wd) & (yi >= 0) & (yi < Hh) & (zi >= 0) & (zi < L)
        blk = np.zeros(len(idx), int)
        blk[inside] = ids[yi[inside], zi[inside], xi[inside]]
        solid = inside & see[blk]
        if solid.any():
            j = idx[solid]
            ch = b[solid] != prev[j]
            s = np.where(ch[:, 1], np.where(d[j, 1] < 0, 1.0, 0.55), np.where(ch[:, 0], 0.82, 0.68))
            fog = np.clip((t[j] - 40) / (far - 40), 0, 1)[:, None] ** 1.3
            sky = np.array([160, 200, 240.0])
            col[j] = pal[blk[solid]] * s[:, None] * (1 - fog * 0.75) + sky * fog * 0.75
            hit[j] = True
        prev[idx] = b
        t[idx] += step * (1 + t[idx] / 140)
    # le ciel : degrade
    sky_t = np.clip(d[:, 1] * 2.2 + 0.3, 0, 1)[:, None]
    skyc = np.array([200, 225, 250.0]) * (1 - sky_t) + np.array([95, 150, 230.0]) * sky_t
    col[~hit] = skyc[~hit]
    return Image.fromarray(col.reshape(H, W, 3).clip(0, 255).astype(np.uint8))


PROPOSITION = {
    "centrale": (0, 0, -28),
    "tour_ouest": (-54, 0, -14),
    "tour_est": (54, 0, -14),
    "chinoise": (-55, 18, 64),
    "village": (57, 18, 69),
}

if __name__ == "__main__":
    import sys
    ids = np.load(R / "hubL.npy")
    names = (R / "hubL.names.txt").read_text(encoding="utf-8").split("\n")
    render(ids, names).save(R / "vue_spawn_actuel.png")
    moves = json.loads(sys.argv[1]) if len(sys.argv) > 1 else PROPOSITION
    new, overlaps = move(ids, names, moves)
    print("chevauchements :", overlaps)
    render(new, names).save(R / "vue_spawn_proposition.png")
    np.save(R / "hub_proposition.npy", new)
