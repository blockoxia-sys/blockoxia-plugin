"""LA SCULPTURE DES ILES, EN DATAPACK (apres le deplacement des iles avec FAWE, iles_live.py).
Lit le monde du hub TEL QU'IL EST (apres un save-all), retrouve les 3 iles a leur nouvelle place, les sculpte
(sculpter_iles.sculpt : dome arrondi, rideaux de lianes, stalactites, lianes lumineuses, bord adouci) et ecrit le
datapack blockoxia_iles_sculptees : part_N pose, undo_N remet exactement comme avant. Chaque bloc est pose en mode
"strict" (sans reveiller les voisins : aucune liane ne tombe en objets pendant la pose). Ordre : la roche retiree
d'abord, puis la roche nouvelle, puis les lianes du haut vers le bas (chacune tient a celle du dessus).
Usage : python sculpt_datapack.py <dossier region du hub> <dossier datapacks du hub> [apercu.png]"""
import json
import sys
from pathlib import Path

import numpy as np

import anvil
import sculpter_iles as si
import vue_spawn as vs

X0, X1, Z0, Z1, Y0, Y1 = -340, 320, -230, 270, 0, 230
MAX_LINES = 40000

if __name__ == "__main__":
    ids, names = anvil.load_box(sys.argv[1], X0, X1, Z0, Z1, Y0, Y1)
    ids = ids.astype(np.int32)
    base = [vs.short(n) for n in names]
    # les iles a leur NOUVELLE place : les boites et le cercle de vue_spawn decales du deplacement
    masks = {}
    for k, (dx, dy, dz) in si.MOVES.items():
        (x0, x1, z0, z1), circle = vs.ILES[k]
        vs.ILES[k + "_n"] = ((x0 + dx, x1 + dx, z0 + dz, z1 + dz), (circle[0] + dx, circle[1] + dz, circle[2]) if circle else None)
        m = vs.island_mask(ids, names, k + "_n")
        m[:20 + dy] = False
        masks[k] = m
        print(k, "blocs trouves a la nouvelle place :", int(m.sum()))
    new = ids.copy()
    for k, m in masks.items():
        print(si.sculpt(new, names, m, k))
    out = Path(sys.argv[2]) / "blockoxia_iles_sculptees"
    fdir = out / "data" / "blockoxia" / "function" / "iles_v1"
    fdir.mkdir(parents=True, exist_ok=True)
    (out / "pack.mcmeta").write_text((Path(sys.argv[2]) / "blockoxia_hub" / "pack.mcmeta").read_text(encoding="utf-8"),
                                     encoding="utf-8")
    air = names.index("minecraft:air")
    parts = []
    for k, m in masks.items():
        ys, zs, xs = np.nonzero(m)
        x0, x1, z0, z1 = xs.min() - 3, xs.max() + 3, zs.min() - 3, zs.max() + 3
        sub0, sub1 = ids[:, z0:z1 + 1, x0:x1 + 1], new[:, z0:z1 + 1, x0:x1 + 1]
        y, z, x = np.nonzero(sub0 != sub1)
        nb = sub1[y, z, x]
        # l'ordre : la roche retiree (air) d'abord, puis le reste ; et du HAUT vers le BAS (les lianes tiennent)
        is_vine = np.array([("vines" in names[b]) for b in nb])
        key = np.lexsort((-y, is_vine, nb != air))
        lines, undo = [], []
        for i in key:
            X, Y, Z = int(x[i]) + x0 + X0, int(y[i]) + Y0, int(z[i]) + z0 + Z0
            lines.append("setblock %d %d %d %s strict" % (X, Y, Z, names[nb[i]]))
            undo.append("setblock %d %d %d %s strict" % (X, Y, Z, names[sub0[y[i], z[i], x[i]]]))
        box = [int(x0 + X0), int(z0 + Z0), int(x1 + X0), int(z1 + Z0)]
        # part_N pose un morceau ; undo_N remet ce meme morceau, dans l'ordre inverse
        for c in range(0, len(lines), MAX_LINES):
            n = len(parts)
            (fdir / ("part_%d.mcfunction" % n)).write_text("\n".join(lines[c:c + MAX_LINES]) + "\n", encoding="utf-8")
            (fdir / ("undo_%d.mcfunction" % n)).write_text("\n".join(reversed(undo[c:c + MAX_LINES])) + "\n",
                                                           encoding="utf-8")
            parts.append({"part": n, "nom": "%s_%d" % (k, c // MAX_LINES), "box": box,
                          "blocs": len(lines[c:c + MAX_LINES])})
        print(k, ":", len(lines), "blocs a poser, boite", box)
    (out / "plan.json").write_text(json.dumps({"version": "iles_v1", "parts": parts}, indent=1), encoding="utf-8")
    print("datapack :", out, "|", sum(p["blocs"] for p in parts), "blocs en", len(parts), "morceaux")
    if len(sys.argv) > 3:
        vs.render(new, names).save(sys.argv[3])
