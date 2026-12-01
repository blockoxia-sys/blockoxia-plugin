"""LES PONTS HABILLES (Meox, 01/12 : "fais-moi LES PONTS, quelque chose de BEAU et incroyable"). Lit une SAUVEGARDE,
retrouve les 5 grandes allees (leur axe, la hauteur du tablier, son dessous, ses bords, le sol des iles a chaque bout)
et ecrit le plan des decors du pack pont (plugins/Blockoxia/plans/ponts.yml), pose ensuite par "deco plan ponts"
(et retire par "deco plan ponts retirer"). Pour chaque allee :
- une arche d'entree geante a chaque bout, deux guirlandes de fanions au-dessus ;
- DESSOUS : deux arches suspendues, une colonne d'emeraude rouge qui plonge dans le vide (2 piliers + le pied en
  cristaux), des lanternes sur chaine, et des lianes qui pendent des deux bords ;
- des cristaux d'emeraude rouge sur l'ile, de part et d'autre du depart et de l'arrivee.
Usage : python plan_ponts.py <dossier region de la sauvegarde> <fichier plan .yml>"""
import math
import sys
from pathlib import Path

import numpy as np

import anvil
import vue_hub

REGION, OUT = sys.argv[1], Path(sys.argv[2])
X0, X1, Z0, Z1, Y0, Y1 = -180, 180, -200, 180, 80, 115
ids, names = anvil.load_box(REGION, X0, X1, Z0, Z1, Y0, Y1)
short = np.array([vue_hub.short(n) for n in names], dtype=object)
H = ids.shape[0]
DECK = {"smooth_sandstone", "smooth_sandstone_slab", "calcite", "gold_block", "smooth_quartz_slab"}
GROUND = {"grass_block", "dirt", "stone", "calcite", "quartz_bricks", "smooth_quartz", "snow_block", "white_wool",
          "smooth_sandstone", "gold_block", "chiseled_quartz_block", "diorite", "mossy_cobblestone"}
SKIP = {"air", "barrier", "lantern", "diorite_wall", "light_weighted_pressure_plate", "light", "short_grass",
        "dandelion", "pink_tulip", "allium", "lily_of_the_valley"}


def column(x, z):
    return short[ids[:, z - Z0, x - X0]]


def deck_top_bottom(x, z):
    """(dessus, dessous) du tablier sur cette colonne, ou None : les blocs de tablier du haut vers le bas."""
    col = column(x, z)
    top = None
    for y in range(H - 1, -1, -1):
        if col[y] in SKIP:
            if top is not None:
                return top + Y0, y + 1 + Y0
            continue
        if top is None:
            if col[y] not in DECK:
                return None
            top = y
    return None


def ground_top(x, z):
    col = column(x, z)
    for y in range(H - 1, -1, -1):
        if col[y] in SKIP:
            continue
        return (y + Y0) if col[y] in GROUND else None
    return None


# les 5 grandes allees : on retrouve leur axe dans les boites du chantier des ponts (01/12)
BOXES = {"NE": (54, -54, 143, -18), "NO": (-142, -54, -54, -18), "SE": (49, 27, 130, 77),
         "SO": (-132, 30, -53, 78), "S": (-3, 58, 3, 152)}
plan = []


def add(decor, x, y, z, yaw):
    plan.append((decor, int(x), int(y), int(z), round(yaw, 1)))


for name, (x1, z1, x2, z2) in BOXES.items():
    pts = [(x, z) for x in range(x1, x2 + 1) for z in range(z1, z2 + 1) if deck_top_bottom(x, z)]
    pts = np.array(pts, float)
    c = pts.mean(0)
    _, _, vt = np.linalg.svd(pts - c, full_matrices=False)
    u = vt[0] / np.linalg.norm(vt[0])
    if u @ c < 0:                                       # vers l'exterieur (du centre du hub vers l'ile)
        u = -u
    T = (pts - c) @ u
    a, L = c + u * T.min(), T.max() - T.min()
    v = np.array([-u[1], u[0]])                         # a gauche de l'allee
    # le devant d'un decor (le nord du modele) regarde dans la direction de son yaw (le jeu retourne les item displays)
    yaw = math.degrees(math.atan2(-u[0], u[1]))         # le devant vers l'ile, l'axe z du modele le long de l'allee

    def at(t, q=0.0):
        p = a + u * t + v * q
        return int(round(p[0] - 0.5)), int(round(p[1] - 0.5))

    def deck(t, q=0.0):
        x, z = at(t, q)
        tb = deck_top_bottom(x, z)
        return (x, z) + tb if tb else None

    count = len(plan)
    for t, turn in ((1.5, 180), (L - 1.5, 0)):          # les arches d'entree, aux deux bouts, face a qui arrive
        d = deck(t)
        if d:
            add("arche_entree", d[0], d[2] + 1, d[1], yaw + turn)
    for t in (L / 3, 2 * L / 3):                        # les guirlandes au-dessus de l'allee
        d = deck(t)
        if d:
            add("guirlande_large", d[0], d[2] + 1, d[1], yaw)
    for t in (L / 4, 3 * L / 4):                        # les arches sous le pont
        d = deck(t)
        if d:
            add("arche_dessous", d[0], d[3] - 1, d[1], yaw)
    d = deck(L / 2)                                     # la colonne d'emeraude rouge qui plonge dans le vide
    if d:
        add("pilier_pont", d[0], d[3] - 1, d[1], yaw)
        add("pilier_pont", d[0], d[3] - 4, d[1], yaw)
        add("pilier_pied", d[0], d[3] - 7, d[1], yaw)
    for t in np.arange(6, L - 4, 10):                   # des lanternes sur chaine, sous le pont
        if min(abs(t - L / 4), abs(t - L / 2), abs(t - 3 * L / 4)) < 3:
            continue
        d = deck(t)
        if d:
            add("chaine_lanterne", d[0], d[3] - 1, d[1], yaw)
    for side, start in ((1, 4.0), (-1, 8.5)):          # les lianes qui pendent des deux bords, tournees vers le vide
        n = v * side
        lyaw = math.degrees(math.atan2(-n[0], n[1]))    # le devant (l'accroche des lianes) vers le vide
        for t in np.arange(start, L - 3, 9):
            d = deck(t, 3 * side)
            if d:
                add("lianes_pont", d[0], d[3] - 1, d[1], lyaw)
    for t in (-2.5, L + 2.5):                          # les cristaux sur les iles, de part et d'autre
        for q in (-5, 5):
            x, z = at(t, q)
            g = ground_top(x, z)
            if g is not None and Y0 <= g + 2 < Y0 + H and column(x, z)[g + 1 - Y0] in SKIP:
                add("cristal_rouge", x, g + 1, z, yaw + 25 * q)
    print("allee %-2s : %3.0f blocs, %2d decors" % (name, L, len(plan) - count))

OUT.parent.mkdir(parents=True, exist_ok=True)
lines = ["# Les ponts habilles (pack pont) : calcule par outils/hub/plan_ponts.py sur une sauvegarde du hub.",
         "# Poser : deco plan ponts   ·   Retirer : deco plan ponts retirer", "monde: hub", "decors:"]
lines += ["  - [%s, %d, %d, %d, %s]" % p for p in plan]
OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
print("plan :", OUT, "|", len(plan), "decors")
