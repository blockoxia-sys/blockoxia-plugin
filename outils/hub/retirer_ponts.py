"""PLUS DE PONTS ENTRE LES ILES (Meox, 02/12 au soir : "on retire tous les ponts ; les iles, on les voit du spawn mais on
n'y a plus acces : des iles flottantes, gigantesques, mais que du decor ; attention au spawn").
Retire les 5 ALLEES qui relient l'ile centrale aux autres iles (ouest, nord-est, sud-est, sud-ouest, sud). L'avenue a
escalier du spawn vers l'ile centrale RESTE (decor ; une limite invisible du plugin empeche de la descendre).
Ne touche QUE les colonnes FINES au-dessus du vide (le pont) dans un couloir autour de chaque allee : jamais le corps
d'une ile (une colonne qui porte un seul bloc d'ile reste entiere), jamais la mer de nuages,
jamais rien sous y 80. Lit le monde EN DIRECT (apres un save-all) ; ecrit un datapack : part_N retire l'allee N,
undo_N la remet a l'identique.
Usage : python retirer_ponts.py <dossier region> <dossier datapacks du monde hub> [apercu.png]"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

import anvil

X0, X1, Z0, Z1, Y0, Y1 = -160, 160, -70, 160, 20, 200
YCUT = 80                         # on ne retire rien sous cette hauteur
HALF = 7                          # la demi-largeur du couloir de chaque allee
ALLEES = [("ouest", (-140, -53), (-54, -14)), ("nord-est", (52, -18), (146, -58)), ("sud-est", (48, 26), (142, 83)),
          ("sud-ouest", (-52, 29), (-132, 77)), ("sud", (0, 55), (0, 150))]

if __name__ == "__main__":
    ids, names = anvil.load_box(sys.argv[1], X0, X1, Z0, Z1, Y0, Y1)
    base = [n.split("[")[0].replace("minecraft:", "") for n in names]
    air_id = names.index("minecraft:air") if "minecraft:air" in names else None
    if air_id is None:
        names.append("minecraft:air")
        air_id = len(names) - 1
    air = np.isin(ids, [i for i, b in enumerate(base) if b in ("air", "cave_air", "void_air")])
    cloud = np.isin(ids, [i for i, b in enumerate(base) if b in ("white_wool", "snow_block")])
    solid = ~air & ~cloud
    H, L, W = ids.shape
    # (02/12) : une colonne n'est retiree que si TOUT ce qu'elle porte (au-dessus de y 80) est du PONT : gres lisse, or,
    # barrieres, murets, lanternes, verre, et ce qui pend dessous. Un seul bloc d'ile (terre, herbe, pierre, quartz,
    # arbre, fleur) et la colonne reste entiere : on ne mord jamais le bord d'une ile.
    PONT = {"smooth_sandstone", "smooth_sandstone_slab", "smooth_sandstone_stairs", "gold_block", "barrier", "diorite_wall",
            "lantern", "glass", "light", "light_weighted_pressure_plate", "end_rod", "cave_vines", "cave_vines_plant",
            "pale_hanging_moss", "pink_petals", "leaf_litter", "smooth_quartz"}
    is_pont = np.array([b in PONT for b in base])
    above = solid.copy()
    above[:YCUT - Y0] = False
    pont_col = above.any(0) & ~(above & ~is_pont[ids]).any(0)
    has = pont_col
    prot = np.zeros_like(has)
    zz, xx = np.mgrid[Z0:Z1 + 1, X0:X1 + 1]
    new = ids.copy()
    parts = []
    for n, (nom, a, b) in enumerate(ALLEES):
        ax, az = a
        bx, bz = b
        dx, dz = bx - ax, bz - az
        ln = math.hypot(dx, dz)
        t = ((xx - ax) * dx + (zz - az) * dz) / (ln * ln)
        dist = np.abs((xx - ax) * dz - (zz - az) * dx) / ln
        inside = (t >= -0.05) & (t <= 1.05) & (dist <= HALF + 1)
        corridor = inside & has
        # le bout de pont POSE sur le rebord d'une ile (terre dessous) : on n'enleve que les blocs de pont AU-DESSUS du
        # dernier bloc d'ile, et seulement loin des bouts (la route en anneau de l'ile centrale reste entiere)
        mixte = (t >= 0.02) & (t <= 0.96) & (dist <= HALF + 1) & ~has & above.any(0)
        cols = np.nonzero(corridor | mixte)
        ycut = YCUT - Y0
        changed = 0
        for z, x in zip(*cols):
            col = new[ycut:, z, x]
            m = ~np.isin(col, [air_id]) & ~cloud[ycut:, z, x]
            if mixte[z, x]:
                ile = np.nonzero(above[ycut:, z, x] & ~is_pont[ids[ycut:, z, x]])[0]
                if len(ile) == 0:
                    continue
                m[:ile.max() + 1] = False                    # rien en dessous du dessus de l'ile
                m &= is_pont[ids[ycut:, z, x]]               # et seulement des blocs de pont
            changed += int(m.sum())
            col[m] = air_id
        box = [int(cols[1].min()) + X0, int(cols[0].min()) + Z0, int(cols[1].max()) + X0, int(cols[0].max()) + Z0] if len(cols[0]) else None
        parts.append({"part": n, "nom": nom, "box": box, "colonnes": int(len(cols[0])), "blocs": changed})
        print("allee %-9s : %4d colonnes, %5d blocs retires, boite %s" % (nom, len(cols[0]), changed, box))
    # le datapack
    out = Path(sys.argv[2]) / "blockoxia_sans_ponts"
    fdir = out / "data" / "blockoxia" / "function" / "sans_ponts_v1"
    fdir.mkdir(parents=True, exist_ok=True)
    (out / "pack.mcmeta").write_text((Path(sys.argv[2]) / "blockoxia_hub" / "pack.mcmeta").read_text(encoding="utf-8"),
                                     encoding="utf-8")
    for p in parts:
        do, undo = [], []
        if p["box"]:
            x1, z1, x2, z2 = p["box"]
            sub0 = ids[:, z1 - Z0:z2 - Z0 + 1, x1 - X0:x2 - X0 + 1]
            sub1 = new[:, z1 - Z0:z2 - Z0 + 1, x1 - X0:x2 - X0 + 1]
            ys, zs, xs = np.nonzero(sub0 != sub1)
            for y, z, x in zip(ys, zs, xs):
                X, Y, Z = int(x) + x1, int(y) + Y0, int(z) + z1
                do.append("setblock %d %d %d minecraft:air" % (X, Y, Z))
                undo.append("setblock %d %d %d %s" % (X, Y, Z, names[sub0[y, z, x]]))
        (fdir / ("part_%d.mcfunction" % p["part"])).write_text("\n".join(do) + "\n", encoding="utf-8")
        (fdir / ("undo_%d.mcfunction" % p["part"])).write_text("\n".join(undo) + "\n", encoding="utf-8")
    plan = [p for p in parts if p["box"]]
    (out / "plan.json").write_text(json.dumps({"version": "sans_ponts_v1", "parts": plan}, indent=1), encoding="utf-8")
    print("datapack :", out, "|", sum(p["blocs"] for p in parts), "blocs")
    if len(sys.argv) > 3:
        from vue_hub import topview
        before = topview(ids, names)[0]
        after = topview(new, names)[0]
        both = np.concatenate([before, np.full((L, 6, 3), 255, np.uint8), after], 1)
        Image.fromarray(both).resize((both.shape[1] * 2, L * 2), Image.NEAREST).save(sys.argv[3])
