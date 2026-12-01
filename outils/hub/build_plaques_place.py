"""Deux petits chantiers du hub (Meox, 01/12), chacun dans son datapack, annulable a l'identique :
- blockoxia_pads : une PLAQUE D'OR sur chaque jump pad (comme sur Paladium) ; au milieu des allees en pente, la dalle
  sous la plaque devient un bloc plein (une plaque ne tient pas sur une dalle). Les pads viennent de jump-pads.yml.
- blockoxia_place : la PLACE NORD, devant le temple : "juste du quartz brique, il faut que ce soit simple" : le soleil
  dore du milieu (rayon 21,5 autour de (0, -144)) devient des briques de quartz.
Lit une SAUVEGARDE. Usage : python build_plaques_place.py <dossier region> <jump-pads.yml> <dossier datapacks du hub>"""
import json
import re
import sys
from pathlib import Path

import numpy as np

import anvil
import vue_hub

REGION, PADS_YML, DATAPACKS = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
X0, X1, Z0, Z1, Y0, Y1 = -170, 170, -200, 170, 90, 110
ids0, names = anvil.load_box(REGION, X0, X1, Z0, Z1, Y0, Y1)
short = [vue_hub.short(n) for n in names]


def state(name):
    if name not in names:
        names.append(name)
        short.append(vue_hub.short(name))
    return names.index(name)


PLATE = state("minecraft:light_weighted_pressure_plate[power=0]")
SAND = state("minecraft:smooth_sandstone")
QBRICKS = state("minecraft:quartz_bricks")


def get(a, x, y, z):
    return short[a[y - Y0, z - Z0, x - X0]]


def write(pack, version, ids, box_list):
    out = DATAPACKS / pack
    fdir = out / "data" / "blockoxia" / "function" / version
    fdir.mkdir(parents=True, exist_ok=True)
    (out / "pack.mcmeta").write_text((DATAPACKS / "blockoxia_ponts" / "pack.mcmeta").read_text(encoding="utf-8"),
                                     encoding="utf-8")
    # un morceau par groupe de blocs proches (au plus 128 x 128 blocs) : le chargement force du serveur est limite
    # a 256 chunks par commande
    groups = []
    for y, z, x in sorted(zip(*np.nonzero(ids0 != ids)), key=lambda c: (c[2], c[1], c[0])):
        wx, wz = int(x) + X0, int(z) + Z0
        for g in groups:
            bx = [min(g["box"][0], wx), min(g["box"][1], wz), max(g["box"][2], wx), max(g["box"][3], wz)]
            if bx[2] - bx[0] < 128 and bx[3] - bx[1] < 128:
                g["box"], g["cells"] = bx, g["cells"] + [(y, z, x)]
                break
        else:
            groups.append({"box": [wx, wz, wx, wz], "cells": [(y, z, x)]})
    parts = []
    for i, g in enumerate(groups):
        cells = sorted(g["cells"])                      # du bas vers le haut : le bloc plein avant la plaque
        do = ["setblock %d %d %d %s" % (x + X0, y + Y0, z + Z0, names[ids[y, z, x]]) for y, z, x in cells]
        undo = ["setblock %d %d %d %s" % (x + X0, y + Y0, z + Z0, names[ids0[y, z, x]]) for y, z, x in cells]
        (fdir / ("part_%d.mcfunction" % i)).write_text("\n".join(do) + "\n", encoding="utf-8")
        (fdir / ("undo_%d.mcfunction" % i)).write_text("\n".join(undo) + "\n", encoding="utf-8")
        parts.append({"part": i, "box": g["box"], "blocks": len(do)})
    (out / "plan.json").write_text(json.dumps({"version": version, "parts": parts}, indent=1), encoding="utf-8")
    print(pack, ":", sum(q["blocks"] for q in parts), "blocs en", len(parts), "morceaux")


# ---------- les plaques ----------
text = PADS_YML.read_text(encoding="utf-8")
pads = re.findall(r"^  (\w+):\n    pos: \[(-?\d+), (-?\d+), (-?\d+)\](?:\n    rayon: [\d.]+)?(\n    vers: \[[^\]]*\])?",
                  text, re.M)
ids = ids0.copy()
for pid, x, y, z, vers in pads:
    x, y, z = int(x), int(y), int(z)
    if not vers:
        continue                                        # point d'arrivee seulement : pas de plaque
    if pid == "temple":
        continue                                        # le balcon a deja son rond lumineux
    below = get(ids0, x, y - 1, z)
    if below.endswith("_slab"):
        ids[y - 1 - Y0, z - Z0, x - X0] = SAND
    elif below not in ("smooth_sandstone", "calcite", "quartz_bricks", "smooth_quartz", "gold_block"):
        print("  ATTENTION", pid, "pose sur", below)
    if get(ids0, x, y, z) != "air":
        print("  ATTENTION", pid, ": la case de la plaque n'est pas vide :", get(ids0, x, y, z))
        continue
    ids[y - Y0, z - Z0, x - X0] = PLATE
print("plaques :", int(((ids != ids0) & (ids == PLATE)).sum()))
write("blockoxia_pads", "pads_v1", ids, None)

# ---------- la place nord en briques de quartz ----------
ids = ids0.copy()
for z in range(-166, -121):
    for x in range(-23, 24):
        if np.hypot(x, z + 144) <= 21.5 and get(ids0, x, 96, z) == "air" and get(ids0, x, 95, z) != "air":
            ids[95 - Y0, z - Z0, x - X0] = QBRICKS
write("blockoxia_place", "place_v1", ids, None)
