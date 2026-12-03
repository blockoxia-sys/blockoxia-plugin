"""LES CHAINES GEANTES qui retiennent les iles du hub (Meox, 02/12 : "des chaines gigantesques pour accrocher les iles,
comme si elles etaient attachees quelque part sous les nuages, pour pas qu'elles s'envolent ; une courbe, qu'elles aillent
loin, animees ; c'est toi qui les places").
Chaque chaine part du DESSOUS d'une ile (un peu a l'interieur du bord, enfoncee d'un bloc), descend en courbe vers
l'exterieur et s'enfonce dans la MER DE NUAGES. Elle est faite de maillons geants (modele chaine_maillon du pack, peint),
enlaces : un sur deux est tourne d'un quart de tour autour de la chaine. Elle se balance doucement autour de la droite
qui relie ses deux bouts (les accroches ne bougent pas, le ventre oscille).
Lit la carte du hub (hubrender/hub.npy, faite par carte_hub.py sur une sauvegarde). Ecrit, pour la baguette (DecoTool) :
  <serveur>/plugins/Blockoxia/decors/chaines_spawn.yml  (un decor par chaine : ses maillons, places et tournes)
  <serveur>/plugins/Blockoxia/plans/chaines_spawn.yml   (ou les poser : /deco plan chaines_spawn, ou "... retirer")
et l'apercu hubrender/apercu_chaines.png (vue de cote de chaque chaine, avec l'ile et les nuages).
Usage : python chaines.py <dossier du serveur> [<autre dossier>...]"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = Path(__file__).parent
R = HERE.parent / "hubrender"
X0, Z0 = -340, -230                # la carte LARGE (carte_large.py : hubL.npy)
ECHELLE = 1.7                   # (Meox, 02/12 : "beaucoup plus grosses") : les maillons agrandis (x 1,7)
PAS = 30 * ECHELLE / 16         # le pas entre deux maillons (blocs) : voir chaine_maillon.py
DEMI = 24 * ECHELLE / 16        # la moitie de la longueur d'un maillon

# les chaines : (nom, centre de l'ile x, z, angle en degres (0 = est, 90 = sud), portee dehors en blocs)
# (Meox, 02/12 : "plus vers l'exterieur de l'ile") : accrochees sur le FLANC, pres du bord, et elles partent loin
# (03/12) : les iles ont bouge (variante B) : le village est en (-167, -44), l'ile chinoise en (172, -48). Les chaines
# partent du cote du spawn (nord) mais filent vers l'EXTERIEUR (jamais sous l'ile du spawn) ; 3 de plus sous l'ile chinoise.
CHAINES = [
    # (03/12 apres-midi, Meox : "quand je spawn, je dois VOIR les chaines") : sur le flanc tourne vers le spawn, en
    # eventail ; elles filent vers l'avant de la place, sans jamais passer sous l'ile du spawn ni sous l'ile centrale
    ("chaine_spawn_1", -167, -44, 305, 50),
    ("chaine_spawn_2", -167, -44, 322, 54),
    ("chaine_spawn_3", -167, -44, 340, 50),
    ("chaine_spawn_4", 172, -48, 236, 50),
    ("chaine_spawn_5", 172, -48, 218, 54),
    ("chaine_spawn_6", 172, -48, 200, 50),
]

ids = np.load(R / "hubL.npy").astype(np.int32)
names = (R / "hubL.names.txt").read_text(encoding="utf-8").split("\n")
base = [n.split("[")[0].replace("minecraft:", "") for n in names]
cloud = np.isin(ids, [i for i, b in enumerate(base) if b in ("white_wool", "snow_block")])
air = np.isin(ids, [i for i, b in enumerate(base) if b in ("air", "light", "barrier", "cave_air", "structure_void")])
solid = ~air & ~cloud
solid[:50] = False
cnt = solid.sum(0)
# la TERRE de l ile (pas les maisons) : pour accrocher les chaines dans la paroi naturelle
nature = np.isin(ids, [i for i, b in enumerate(base) if b in ("grass_block", "dirt", "coarse_dirt", "rooted_dirt", "stone", "mossy_cobblestone", "cobblestone", "moss_block", "podzol", "andesite", "tuff", "gravel", "calcite", "diorite")])
has = cnt >= 3
bot = np.where(solid.any(0), np.argmax(solid, 0), -1)
cl = cloud.copy()
cl[60:] = False
ctop = np.where(cl.any(0), cl.shape[0] - 1 - np.argmax(cl[::-1], 0), -1)


def col(x, z):
    return int(math.floor(z)) - Z0, int(math.floor(x)) - X0


def rim(cx, cz, ang):
    a = math.radians(ang)
    last = 0
    for r in range(0, 120):
        zi, xi = col(cx + r * math.cos(a), cz + r * math.sin(a))
        if not (0 <= zi < has.shape[0] and 0 <= xi < has.shape[1]):
            break
        if has[zi, xi]:
            last = r
    return last


def courbe(A, B, sag):
    """La chaine : la corde de A a B, creusee vers le bas (une parabole), echantillonnee finement."""
    t = np.linspace(0, 1, 800)[:, None]
    P = A + (B - A) * t
    P[:, 1] -= sag * 4 * t[:, 0] * (1 - t[:, 0])
    seg = np.linalg.norm(np.diff(P, axis=0), axis=1)
    s = np.concatenate([[0], np.cumsum(seg)])
    return P, s


def quat(M):
    """Matrice de rotation 3 x 3 -> quaternion (x, y, z, w)."""
    m = M
    tr = m[0, 0] + m[1, 1] + m[2, 2]
    if tr > 0:
        S = math.sqrt(tr + 1.0) * 2
        w, x, y, z = 0.25 * S, (m[2, 1] - m[1, 2]) / S, (m[0, 2] - m[2, 0]) / S, (m[1, 0] - m[0, 1]) / S
    elif m[0, 0] > m[1, 1] and m[0, 0] > m[2, 2]:
        S = math.sqrt(1.0 + m[0, 0] - m[1, 1] - m[2, 2]) * 2
        w, x, y, z = (m[2, 1] - m[1, 2]) / S, 0.25 * S, (m[0, 1] + m[1, 0]) / S, (m[0, 2] + m[2, 0]) / S
    elif m[1, 1] > m[2, 2]:
        S = math.sqrt(1.0 + m[1, 1] - m[0, 0] - m[2, 2]) * 2
        w, x, y, z = (m[0, 2] - m[2, 0]) / S, (m[0, 1] + m[1, 0]) / S, 0.25 * S, (m[1, 2] + m[2, 1]) / S
    else:
        S = math.sqrt(1.0 + m[2, 2] - m[0, 0] - m[1, 1]) * 2
        w, x, y, z = (m[1, 0] - m[0, 1]) / S, (m[0, 2] + m[2, 0]) / S, (m[1, 2] + m[2, 1]) / S, 0.25 * S
    return x, y, z, w


F = np.diag([-1.0, 1.0, -1.0])    # le demi-tour que le jeu fait faire a chaque item display (voir DecoTool.toWorld)


def chaine(name, cx, cz, ang, portee):
    a = math.radians(ang)
    d = np.array([math.cos(a), 0, math.sin(a)])
    r0 = rim(cx, cz, ang)
    # l'accroche du haut : sur le FLANC de l'ile, a 1,5 bloc du bord, 5 blocs sous le dessus (enfoncee dans la paroi)
    ax, az = cx + (r0 - 1.5) * d[0], cz + (r0 - 1.5) * d[2]
    zi, xi = col(ax, az)
    ys = np.nonzero(nature[:, zi, xi])[0]          # la terre de l ile, pas les maisons
    A = np.array([math.floor(ax) + 0.5, float(ys.max() - 5), math.floor(az) + 0.5])
    # l'accroche du bas : "portee" blocs dehors, enfoncee d'un bloc et demi dans les nuages
    bx, bz = cx + (r0 + portee) * d[0], cz + (r0 + portee) * d[2]
    zi, xi = col(bx, bz)
    cy = ctop[zi, xi]
    if cy < 0:                                    # pas de nuage juste la : le plus proche autour (jusqu'a 30 blocs)
        best = None
        for dz in range(-30, 31):
            for dx in range(-30, 31):
                if not (0 <= zi + dz < ctop.shape[0] and 0 <= xi + dx < ctop.shape[1]):
                    continue
                if ctop[zi + dz, xi + dx] >= 0 and (best is None or dx * dx + dz * dz < best[0]):
                    best = (dx * dx + dz * dz, dx, dz)
        if best is None:
            raise SystemExit("%s : aucun nuage a moins de 30 blocs du bout : changer l'angle ou la portee" % name)
        bx, bz, cy = bx + best[1], bz + best[2], ctop[zi + best[2], xi + best[1]]
    B = np.array([math.floor(bx) + 0.5, cy + 1 - 1.5, math.floor(bz) + 0.5])
    chord = np.linalg.norm(B - A)
    P, s = courbe(A, B, chord * 0.2)          # bien creusee : elle tombe a pic du flanc, puis file au loin
    # l'entite : au-dessus des nuages, a l'air libre pres du bas (la lumiere du ciel ; les maillons sont places depuis elle)
    feet = (int(math.floor(B[0])), int(cy) + 3, int(math.floor(B[2])))
    E = np.array([feet[0] + 0.5, feet[1] + 0.5, feet[2] + 0.5])
    n = np.cross(B - A, [0, 1, 0])
    n /= np.linalg.norm(n)
    links, k = [], 0
    while DEMI + k * PAS < s[-1] - DEMI * 0.3:
        si = DEMI + k * PAS
        j = min(len(s) - 2, int(np.searchsorted(s, si)))
        c = P[j]
        tg = P[j + 1] - P[j - 1 if j > 0 else j]
        Y = -tg / np.linalg.norm(tg)                     # le long du maillon : vers le haut de la chaine
        X = n if k % 2 == 0 else np.cross(Y, n)
        X = X / np.linalg.norm(X)
        Z = np.cross(X, Y)
        M = np.stack([X, Y, Z], axis=1)
        q = quat(M @ F)
        links.append((c, q))
        k += 1
    # verification : la chaine ne traverse pas l'ile (hors du premier bloc)
    hits = 0
    for p, si in zip(P[::4], s[::4]):
        if si < 3:
            continue
        zi, xi = col(p[0], p[2])
        y = int(math.floor(p[1]))
        if 0 <= y < solid.shape[0] and solid[y, zi, xi]:
            hits += 1
    axis = (B - A) / chord
    return dict(name=name, A=A, B=B, E=E, feet=feet, links=links, axis=axis, P=P, hits=hits, d=d, cx=cx, cz=cz, r0=r0)


def yml(ch):
    out = ["  %s:" % ch["name"], "    hauteur-centre: 0.5", "    echelle: %g" % ECHELLE, "    parties:"]
    c = ch["A"] - ch["E"]
    for p, q in ch["links"]:
        t = p - ch["E"]
        out.append("      - {modele: chaine_maillon, decalage: [%.3f, %.3f, %.3f], rot: [%.5f, %.5f, %.5f, %.5f], "
                   "animation: balance, axe: [%.4f, %.4f, %.4f], centre: [%.3f, %.3f, %.3f], amplitude: 2.5, periode: 7}"
                   % (t[0], t[1], t[2], q[0], q[1], q[2], q[3], ch["axis"][0], ch["axis"][1], ch["axis"][2], c[0], c[1], c[2]))
    return "\n".join(out)


def apercu(chs):
    """Vue de cote de chaque chaine, dans son plan : le dessous de l'ile, les nuages, les maillons."""
    font = ImageFont.truetype(r"C:\Windows\Fonts\segoeuib.ttf", 16)
    W, H, k = 560, 560, 6
    sheet = Image.new("RGB", (W * len(chs), H), (150, 195, 245))
    for i, ch in enumerate(chs):
        img = Image.new("RGB", (W, H), (150, 195, 245))
        g = ImageDraw.Draw(img)
        d = ch["d"]
        def to(px, py):
            return 40 + px * k, H - 30 - (py - 30) * k
        for r in range(0, 100):
            x, z = ch["cx"] + r * d[0], ch["cz"] + r * d[2]
            zi, xi = col(x, z)
            if not (0 <= zi < solid.shape[1] and 0 <= xi < solid.shape[2]):
                continue
            ys = np.nonzero(solid[:, zi, xi])[0]
            for y in ys:
                if y > 30 + (H - 30) / k:
                    continue
                g.rectangle([*to(r - ch["r0"] + 20, y + 1), *to(r - ch["r0"] + 21, y)], fill=(110, 100, 90))
            cy = ctop[zi, xi]
            if cy >= 0:
                g.rectangle([*to(r - ch["r0"] + 20, cy + 1), *to(r - ch["r0"] + 21, 30)], fill=(245, 248, 252))
        for p, q in ch["links"]:
            r = (p[0] - ch["cx"]) * d[0] + (p[2] - ch["cz"]) * d[2]
            x, y = to(r - ch["r0"] + 20, p[1])
            g.ellipse([x - 6, y - 9, x + 6, y + 9], outline=(40, 40, 46), width=3)
        g.text((10, 8), "%s : %d maillons, %.0f blocs, %s" % (ch["name"], len(ch["links"]), len(ch["links"]) * PAS,
                                                          "OK" if ch["hits"] == 0 else "%d blocs traverses" % ch["hits"]),
               font=font, fill=(20, 20, 30))
        sheet.paste(img, (i * W, 0))
    sheet.save(R / "apercu_chaines.png")


if __name__ == "__main__":
    chs = [chaine(*c) for c in CHAINES]
    apercu(chs)
    decors = "# Ecrit par outils/hub/chaines.py (ne pas modifier a la main : relancer l'outil)\ndecors:\n" + \
             "\n".join(yml(c) for c in chs) + "\n"
    plan = "# Ecrit par outils/hub/chaines.py : /deco plan chaines_spawn (ou /deco plan chaines_spawn retirer)\nmonde: hub\ndecors:\n" + \
           "\n".join("  - [%s, %d, %d, %d, 0]" % (c["name"], *c["feet"]) for c in chs) + "\n"
    for srv in sys.argv[1:]:
        folder = Path(srv) / "plugins" / "Blockoxia"
        (folder / "decors").mkdir(exist_ok=True)
        (folder / "plans").mkdir(exist_ok=True)
        (folder / "decors" / "chaines_spawn.yml").write_text(decors, encoding="utf-8")
        (folder / "plans" / "chaines_spawn.yml").write_text(plan, encoding="utf-8")
        print("ecrit dans", folder)
    for c in chs:
        print(c["name"], "A", c["A"], "B", c["B"], len(c["links"]), "maillons, traverse :", c["hits"])
