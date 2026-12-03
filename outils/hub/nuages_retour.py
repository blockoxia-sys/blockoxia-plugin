"""LES NUAGES COUPES, REMIS (Meox, 03/12 : "tu m'as coupe les nuages a certains endroits, en deplacant les iles").
FAWE (//move) a vide TOUTE la boite de depart de chaque deplacement, nuages compris (le masque ne protegeait que ce qui
bougeait). Ici : partout dans ces boites de depart (les 8 etapes des 3 iles), un bloc qui etait un NUAGE avant le
deplacement (sauvegarde de 03:06) et qui est de l'AIR maintenant redevient ce nuage, a l'identique. Jamais la ou l'ile
est arrivee, ni la ou on a sculpte son dessous (les blocs retires et les lianes du datapack blockoxia_iles_sculptees).
Ecrit le datapack blockoxia_nuages_retour (part_N pose, undo_N remet de l'air).
Usage : python nuages_retour.py <dossier datapacks du hub>   (lit hubrender/hubL.npy = maintenant,
        hubrender/hubL_avant_iles.npy = la sauvegarde d'avant)"""
import json
import re
import sys
from pathlib import Path

import numpy as np

R = Path(__file__).parent.parent / "hubrender"
X0, Z0 = -340, -230
MAX_LINES = 8000                  # des petits morceaux : chacun charge peu de terrain (03/12 : 40 000 = trop large, rien pose)
# les boites de depart de chaque etape (x0, x1, y0, y1, z0, z1), dans l'ordre des deplacements d'iles_live.py
STEPS = []
for (x0, x1, z0, z1, y0, y1), moves in [((-269, -134, -141, -8, 20, 200), [(0, 26, 0), (30, 0, 0), (0, 0, 30)]),
                                        ((131, 273, -144, -4, 20, 200), [(0, 26, 0), (-30, 0, 0), (0, 0, 26)]),
                                        ((-64, 61, -61, 67, 20, 230), [(0, 6, 0), (0, 0, -8)])]:
    for dx, dy, dz in moves:
        STEPS.append((x0, x1, y0, y1, z0, z1))
        x0, x1, y0, y1, z0, z1 = x0 + dx, x1 + dx, y0 + dy, y1 + dy, z0 + dz, z1 + dz

if __name__ == "__main__":
    now = np.load(R / "hubL.npy").astype(np.int32)
    now_names = (R / "hubL.names.txt").read_text(encoding="utf-8").split("\n")
    old = np.load(R / "hubL_avant_iles.npy").astype(np.int32)
    old_names = (R / "hubL_avant_iles.names.txt").read_text(encoding="utf-8").split("\n")
    H, L, W = now.shape
    base_now = np.array([n.split("[")[0].replace("minecraft:", "") for n in now_names])
    base_old = np.array([n.split("[")[0].replace("minecraft:", "") for n in old_names])
    cloud_old = np.isin(base_old[old], ["white_wool", "snow_block"])
    air_now = base_now[now] == "air"
    zone = np.zeros(now.shape, bool)
    for x0, x1, y0, y1, z0, z1 in STEPS:
        zone[max(y0, 0):min(y1, H - 1) + 1, max(z0 - Z0, 0):min(z1 - Z0, L - 1) + 1, max(x0 - X0, 0):min(x1 - X0, W - 1) + 1] = True
    # jamais la ou on a sculpte (roche retiree, lianes) : ces blocs-la sont voulus
    sculpt = np.zeros(now.shape, bool)
    fdir = Path(sys.argv[1]) / "blockoxia_iles_sculptees" / "data" / "blockoxia" / "function" / "iles_v1"
    for f in fdir.glob("part_*.mcfunction"):
        for l in f.read_text().split("\n"):
            m = re.match(r"setblock (-?\d+) (-?\d+) (-?\d+) ", l)
            if m:
                x, y, z = int(m[1]), int(m[2]), int(m[3])
                if 0 <= y < H and 0 <= z - Z0 < L and 0 <= x - X0 < W:
                    sculpt[y, z - Z0, x - X0] = True
    # jamais dans l'espace des iles a leur nouvelle place (un nuage qui flottait la avant y serait entre les maisons) :
    # au-dessus de chaque colonne de l'ile (grossie de 3 blocs), de son dessous jusqu'a 25 blocs au-dessus de son haut
    import vue_spawn as vs
    import sculpter_iles as si
    inside = np.zeros(now.shape, bool)
    for k, (dx, dy, dz) in si.MOVES.items():
        (x0, x1, z0, z1), circle = vs.ILES[k]
        vs.ILES[k + "_n"] = ((x0 + dx, x1 + dx, z0 + dz, z1 + dz), (circle[0] + dx, circle[1] + dz, circle[2]) if circle else None)
        m = vs.island_mask(now, now_names, k + "_n")
        foot = m.any(0)
        for _ in range(3):
            f2 = foot.copy()
            f2[1:] |= foot[:-1]; f2[:-1] |= foot[1:]; f2[:, 1:] |= foot[:, :-1]; f2[:, :-1] |= foot[:, 1:]
            foot = f2
        ys_ = np.nonzero(m.any((1, 2)))[0]
        inside[max(ys_.min() - 2, 0):min(ys_.max() + 26, H), foot] = True
        print(k, "espace de l'ile : y", ys_.min(), "a", ys_.max())
    back = zone & cloud_old & air_now & ~sculpt & ~inside
    ys, zs, xs = np.nonzero(back)
    print("nuages a remettre :", len(ys), "| boites :", len(STEPS))
    out = Path(sys.argv[1]) / "blockoxia_nuages_retour"
    fd = out / "data" / "blockoxia" / "function" / "nuages_v1"
    fd.mkdir(parents=True, exist_ok=True)
    (out / "pack.mcmeta").write_text((Path(sys.argv[1]) / "blockoxia_hub" / "pack.mcmeta").read_text(encoding="utf-8"),
                                     encoding="utf-8")
    # par tranches de x (un morceau = une bande, pour charger peu de terrain a la fois)
    order = np.lexsort((ys, zs, xs))
    ys, zs, xs = ys[order], zs[order], xs[order]
    parts = []
    for c in range(0, len(ys), MAX_LINES):
        sl = slice(c, c + MAX_LINES)
        do = ["setblock %d %d %d %s" % (x + X0, y, z + Z0, old_names[old[y, z, x]]) for y, z, x in zip(ys[sl], zs[sl], xs[sl])]
        undo = ["setblock %d %d %d minecraft:air" % (x + X0, y, z + Z0) for y, z, x in zip(ys[sl], zs[sl], xs[sl])]
        n = len(parts)
        (fd / ("part_%d.mcfunction" % n)).write_text("\n".join(do) + "\n", encoding="utf-8")
        (fd / ("undo_%d.mcfunction" % n)).write_text("\n".join(undo) + "\n", encoding="utf-8")
        box = [int(xs[sl].min() + X0), int(zs[sl].min() + Z0), int(xs[sl].max() + X0), int(zs[sl].max() + Z0)]
        parts.append({"part": n, "nom": "nuages_%d" % n, "box": box, "blocs": len(do)})
    (out / "plan.json").write_text(json.dumps({"version": "nuages_v1", "parts": parts}, indent=1), encoding="utf-8")
    for p in parts:
        print(p)
