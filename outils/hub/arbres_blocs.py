"""LES ARBRES EN VRAIS BLOCS (Meox, 02/12 : "les arbres c'est trop repetitif, on voit les planes ; fais-en 6-7
differents, comme les beaux builds", photos de shovel1241 et MrMattRanger). Chaque arbre est CALCULE (pas dessine a
la main) : un tronc qui tourne et s'evase en racines, des branches, des touffes de feuilles en "chou-fleur" (claires
dessus, sombres dessous, comme sur les photos), des lianes qui pendent. Une graine = un arbre different : on en pose
beaucoup sans qu'ils se ressemblent.
Les feuilles sont posees en persistent=true (elles ne tombent jamais, meme loin d'un tronc).
En module : make(kind, seed) -> {(x, y, z): etat}, le pied du tronc en (0, 0, 0), y = 0 au-dessus du sol.
Usage : python arbres_blocs.py [dossier]  -> planche d'apercu des arbres (rendu_blocs.py)."""
import math
import random
import sys
from pathlib import Path

LEAF = "[persistent=true]"
SC = 1.0          # la taille (make(..., scale)) : 1 = normal, 1.3 = un grand arbre d'ile


def L(name):
    return name + LEAF


# ---------- un bruit doux (pour des bords de feuillage organiques) ----------
def _h(ix, iy, iz, seed):
    n = (ix * 374761393 + iy * 668265263 + iz * 2147483647 + seed * 144665) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def noise(x, y, z, seed, s=3.0):
    x, y, z = x / s, y / s, z / s
    ix, iy, iz = math.floor(x), math.floor(y), math.floor(z)
    fx, fy, fz = x - ix, y - iy, z - iz
    fx, fy, fz = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy), fz * fz * (3 - 2 * fz)
    v = 0.0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (fx if dx else 1 - fx) * (fy if dy else 1 - fy) * (fz if dz else 1 - fz)
                v += w * _h(ix + dx, iy + dy, iz + dz, seed)
    return v * 2 - 1


class Tree:
    def __init__(self, seed):
        self.v = {}
        self.r = random.Random(seed)
        self.seed = seed

    # priorite : bois > feuilles > lianes (une liane ne remplace jamais une feuille)
    def put(self, p, state, rank):
        p = (int(round(p[0])), int(round(p[1])), int(round(p[2])))
        old = self.v.get(p)
        if old is None or old[1] <= rank:
            self.v[p] = (state, rank)

    def wood(self, path, r0, r1, bark, flare=0.0):
        """Un tronc ou une branche : une suite de boules le long du chemin (rayon de r0 a r1)."""
        pts = smooth(path, 6)
        total = sum(dist(pts[i], pts[i + 1]) for i in range(len(pts) - 1)) or 1
        done = 0.0
        for i in range(len(pts) - 1):
            a, b = pts[i], pts[i + 1]
            seg = dist(a, b)
            n = max(1, int(seg / 0.35))
            for k in range(n):
                t = (done + seg * k / n) / total
                c = lerp(a, b, k / n)
                rad = r0 + (r1 - r0) * t + flare * math.exp(-t * 9)
                self.ball(c, rad, bark, t)
            done += seg

    def ball(self, c, rad, bark, t):
        R = int(math.ceil(rad)) + 1
        for dx in range(-R, R + 1):
            for dy in range(-R, R + 1):
                for dz in range(-R, R + 1):
                    p = (round(c[0]) + dx, round(c[1]) + dy, round(c[2]) + dz)
                    d = math.sqrt((p[0] - c[0]) ** 2 + (p[1] - c[1]) ** 2 + (p[2] - c[2]) ** 2)
                    if d <= max(rad, 0.5):
                        self.put(p, bark(p, c, t), 3)

    def blob(self, c, rx, ry, rz, pick, flat=0.45, lumpy=0.45, bites=0.0):
        """Une touffe de feuilles : un ovale bossele (bruit), le dessous aplati. pick(h) choisit la feuille selon la
        hauteur relative h (-1 dessous, 1 dessus)."""
        for dx in range(-int(rx) - 2, int(rx) + 3):
            for dy in range(-int(ry) - 2, int(ry) + 3):
                for dz in range(-int(rz) - 2, int(rz) + 3):
                    hy = dy / ry
                    if hy < -flat:
                        continue
                    e = (dx / rx) ** 2 + hy ** 2 + (dz / rz) ** 2
                    p = (c[0] + dx, c[1] + dy, c[2] + dz)
                    nz = noise(p[0], p[1], p[2], self.seed, 2.2)
                    if e < 1 + lumpy * nz and (bites == 0 or self.r.random() > bites * max(0, e - 0.5)):
                        self.put(p, pick(hy, self.r), 2)

    def cluster(self, c, size, pick, n=6, flat=0.45, wide=1.0):
        """Un "chou-fleur" (comme les photos) : un dome au dessous plat, couvert de bosses rondes sur le dessus et
        les cotes. pick recoit la hauteur dans le DOME entier (les bosses du haut restent claires)."""
        ry = size * 0.62 / wide
        rx = size * wide
        self.blob(c, rx, ry, rx, lambda h, r: pick(h, r), flat)
        for _ in range(int(n * wide)):
            a = self.r.uniform(0, 2 * math.pi)
            el = self.r.uniform(0.15, 1.0)
            d = rx * 0.8
            cc = (c[0] + math.cos(a) * math.cos(el) * d, c[1] + math.sin(el) * ry * 0.95,
                  c[2] + math.sin(a) * math.cos(el) * d)
            s = self.r.uniform(0.38, 0.52) * size
            h0 = (cc[1] - c[1]) / ry
            self.blob((round(cc[0]), round(cc[1]), round(cc[2])), s, s * 0.8, s,
                      lambda h, r, h0=h0: pick(max(-1, min(1, h0 + h * 0.5)), r), 0.3)

    def vines(self, chance, lo, hi, berries=0.15, leaf_names=None, kind="cave"):
        """Des lianes qui pendent sous les feuilles (cave_vines : vertes, quelques baies qui brillent)."""
        leaves = [p for p, (s, rk) in self.v.items() if rk == 2]
        for p in leaves:
            below = (p[0], p[1] - 1, p[2])
            if below in self.v or self.r.random() > chance:
                continue
            n = self.r.randint(lo, hi)
            ys = [p[1] - 1 - k for k in range(n)]
            if any((p[0], y, p[2]) in self.v for y in ys) or ys[-1] < 1:
                continue
            for k, y in enumerate(ys):
                tip = k == n - 1
                if kind == "cave":
                    st = "cave_vines[age=25,berries=%s]" if tip else "cave_vines_plant[berries=%s]"
                    st = st % ("true" if self.r.random() < berries else "false")
                else:
                    st = kind
                self.put((p[0], y, p[2]), st, 1)

    def drips(self, chance, leaf, lo=1, hi=3):
        """Des feuilles qui "coulent" sous la touffe (le saule, le cerisier) : des colonnes de feuilles."""
        leaves = [p for p, (s, rk) in self.v.items() if rk == 2]
        for p in leaves:
            if (p[0], p[1] - 1, p[2]) in self.v or self.r.random() > chance:
                continue
            for k in range(1, self.r.randint(lo, hi) + 1):
                q = (p[0], p[1] - k, p[2])
                if q in self.v or q[1] < 1:
                    break
                self.put(q, leaf, 2)

    def out(self):
        return {p: s for p, (s, rk) in self.v.items()}


def dist(a, b):
    return math.sqrt(sum((a[i] - b[i]) ** 2 for i in range(3)))


def lerp(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def smooth(pts, k):
    """Catmull-Rom : un chemin courbe qui passe par les points."""
    if len(pts) < 3:
        return pts
    out = []
    P = [pts[0]] + list(pts) + [pts[-1]]
    for i in range(1, len(P) - 2):
        p0, p1, p2, p3 = P[i - 1], P[i], P[i + 1], P[i + 2]
        for j in range(k):
            t = j / k
            out.append(tuple(0.5 * ((2 * p1[c]) + (-p0[c] + p2[c]) * t + (2 * p0[c] - 5 * p1[c] + 4 * p2[c] - p3[c]) * t * t
                                    + (-p0[c] + 3 * p1[c] - 3 * p2[c] + p3[c]) * t ** 3) for c in range(3)))
    out.append(pts[-1])
    return out


def spiral_bark(light, dark, extra=None, twist=0.35, bands=3, seed=0):
    """L'ecorce en spirale (photos : du bois clair veine de sombre qui tourne autour du tronc)."""
    def bark(p, c, t):
        ang = math.atan2(p[2] - c[2], p[0] - c[0])
        s = math.sin(ang * bands + p[1] * twist + noise(p[0], p[1], p[2], seed, 2.0) * 1.6)
        if extra and _h(p[0], p[1], p[2], seed + 7) < 0.08:
            return extra
        return dark if s > 0.25 else light
    return bark


def trunk_path(r, height, lean, wiggle, seg=5):
    """Le chemin du tronc : il monte en penchant et en ondulant."""
    a = r.uniform(0, 2 * math.pi)
    lx, lz = math.cos(a) * lean, math.sin(a) * lean
    ph = r.uniform(0, 6.28)
    pts = []
    for i in range(seg + 1):
        t = i / seg
        w = math.sin(t * math.pi * 1.4 + ph) * wiggle
        pts.append((lx * t ** 1.4 + w * math.sin(a + 1.6), height * t, lz * t ** 1.4 + w * math.cos(a + 1.6)))
    return pts


def roots(tree, bark, n, reach, y0, r0=1.3):
    r = tree.r
    a0 = r.uniform(0, 2 * math.pi)
    for i in range(n):
        a = a0 + i * 2 * math.pi / n + r.uniform(-0.35, 0.35)
        d = reach * r.uniform(0.7, 1.15)
        mid = (math.cos(a) * d * 0.45, y0 * 0.45, math.sin(a) * d * 0.45)
        end = (math.cos(a) * d, -0.4, math.sin(a) * d)
        tree.wood([(0, y0, 0), mid, end], r0, 0.45, bark)


def branch_to(tree, start, end, r0, r1, bark, rise=0.35):
    mid = lerp(start, end, 0.5)
    mid = (mid[0], mid[1] + dist(start, end) * rise * 0.3, mid[2])
    tree.wood([start, mid, end], r0, r1, bark)


def point_on(path, t):
    pts = smooth(path, 6)
    i = min(len(pts) - 1, int(t * (len(pts) - 1)))
    return pts[i]


# ---------- les feuilles : clair dessus, sombre dessous ----------
def layered(top, mid, low, mix=0.12):
    def pick(h, r):
        x = h + r.uniform(-mix, mix) * 3
        return L(top if x > 0.35 else (low if x < -0.15 else mid))
    return pick


def mixed(choices):
    """choices : [(feuille, poids)] tire au hasard (les feuilles d'automne melangees)."""
    names = [c for c, w in choices]
    weights = [w for c, w in choices]

    def pick(h, r):
        return L(r.choices(names, weights)[0])
    return pick


# ---------- les 7 arbres ----------
def chene_tordu(seed):
    """Le chene tordu (photo 1) : tronc clair veine de sombre qui tourne, racines, 4-5 touffes en plateaux, lianes."""
    t = Tree(seed)
    r = t.r
    H = r.randint(16, 20) * SC
    path = trunk_path(r, H, r.uniform(2, 4) * SC, r.uniform(1.2, 2.2))
    bark = spiral_bark("stripped_oak_wood", "spruce_wood", "oak_wood", seed=seed)
    t.wood(path, 1.7 * SC ** 0.7, 0.7, bark, flare=1.2)
    roots(t, bark, r.randint(4, 6), r.uniform(3.5, 5) * SC, 2.5)
    pick = layered("azalea_leaves", "oak_leaves", "spruce_leaves")
    top = path[-1]
    t.cluster((round(top[0]), round(top[1]) + 1, round(top[2])), 4.2 * SC, pick, 6)
    k = r.randint(3, 4)
    a0 = r.uniform(0, 6.28)
    for i in range(k):
        tt = r.uniform(0.45, 0.85)
        s = point_on(path, tt)
        a = a0 + i * 2 * math.pi / k + r.uniform(-0.4, 0.4)
        ln = r.uniform(5, 7.5) * SC
        e = (s[0] + math.cos(a) * ln, s[1] + r.uniform(1.5, 3.5) * SC, s[2] + math.sin(a) * ln)
        branch_to(t, s, e, 0.9 * SC, 0.5, bark)
        t.cluster((round(e[0]), round(e[1]) + 1, round(e[2])), r.uniform(2.8, 3.6) * SC, pick, 4)
    t.vines(0.10, 3, 9)
    return t.out()


def saule(seed):
    """Le saule pleureur (photo 3) : tronc court et large qui se divise, un grand dome, des rideaux qui pendent."""
    t = Tree(seed)
    r = t.r
    bark = spiral_bark("stripped_oak_wood", "dark_oak_wood", "oak_wood", twist=0.25, seed=seed)
    H = r.randint(7, 9) * SC
    path = trunk_path(r, H, 1.0, 0.8, 3)
    t.wood(path, 2.0 * SC ** 0.7, 1.3, bark, flare=1.2)
    roots(t, bark, 5, 4.5 * SC, 2.0, 1.4)
    pick = layered("azalea_leaves", "mangrove_leaves", "jungle_leaves")
    top = path[-1]
    k = 5
    a0 = r.uniform(0, 6.28)
    ends = []
    for i in range(k):
        a = a0 + i * 2 * math.pi / k + r.uniform(-0.3, 0.3)
        ln = r.uniform(4.5, 6) * SC
        e = (top[0] + math.cos(a) * ln, top[1] + r.uniform(3, 5) * SC, top[2] + math.sin(a) * ln)
        branch_to(t, top, e, 1.1, 0.6, bark, 0.6)
        ends.append(e)
    # le dome : un grand chapeau rond, bossele, pose sur les bouts des branches
    cy = round(top[1] + 5 * SC)
    t.blob((round(top[0]), cy, round(top[2])), 8.0 * SC, 4.2 * SC, 8.0 * SC, pick, flat=0.15, lumpy=0.35)
    for e in ends:
        t.cluster((round(e[0]), round(e[1]) + 2, round(e[2])), 3.6 * SC, pick, 4, flat=0.3)
    # les rideaux : longs sur le pourtour, courts dedans
    cx, cz = top[0], top[2]
    leaves = [q for q, (st, rk) in t.v.items() if rk == 2 and (q[0], q[1] - 1, q[2]) not in t.v]
    for q in leaves:
        rad = math.hypot(q[0] - cx, q[2] - cz)
        if rad > 5.0 * SC and r.random() < 0.5:
            n = r.randint(4, 9)
        elif r.random() < 0.15:
            n = r.randint(1, 3)
        else:
            continue
        for kk in range(1, n + 1):
            pp = (q[0], q[1] - kk, q[2])
            if pp in t.v or pp[1] < 1:
                break
            t.put(pp, L("mangrove_leaves") if r.random() < 0.75 else L("jungle_leaves"), 2)
    t.vines(0.25, 1, 3, berries=0.08)
    return t.out()


def cerisier(seed):
    """Le cerisier (photo 4, en plus petit) : tronc sombre qui penche, plateaux roses, petales qui coulent."""
    t = Tree(seed)
    r = t.r
    bark = spiral_bark("stripped_dark_oak_wood", "mangrove_wood", "cherry_wood", twist=0.3, seed=seed)
    H = r.randint(12, 15) * SC
    path = trunk_path(r, H, r.uniform(3, 5) * SC, 1.2)
    t.wood(path, 1.6 * SC ** 0.7, 0.7, bark, flare=1.0)
    roots(t, bark, 4, 3.5 * SC, 2.0)

    def pick(h, rr):
        x = rr.random()
        if h < -0.2:
            return L("cherry_leaves") if x < 0.8 else "pink_wool"
        return L("cherry_leaves") if x < 0.93 else ("pink_wool" if x < 0.97 else "white_wool")
    top = path[-1]
    t.cluster((round(top[0]), round(top[1]) + 1, round(top[2])), 4.6 * SC, pick, 6, flat=0.35, wide=1.15)
    k = 3
    a0 = r.uniform(0, 6.28)
    for i in range(k):
        s = point_on(path, r.uniform(0.5, 0.8))
        a = a0 + i * 2 * math.pi / k + r.uniform(-0.4, 0.4)
        ln = r.uniform(5.5, 7.5) * SC
        e = (s[0] + math.cos(a) * ln, s[1] + r.uniform(0.5, 2.5) * SC, s[2] + math.sin(a) * ln)
        branch_to(t, s, e, 0.9 * SC, 0.5, bark)
        t.cluster((round(e[0]), round(e[1]) + 1, round(e[2])), r.uniform(3.2, 4.0) * SC, pick, 5, flat=0.3,
                  wide=1.15)
    t.drips(0.08, L("cherry_leaves"), 1, 2)
    return t.out()


def erable(seed):
    """L'erable d'automne (ton chaud) : un dome rond de feuilles orange, rouges et jaunes (peupliers de la 26.x)."""
    t = Tree(seed)
    r = t.r
    bark = spiral_bark("dark_oak_wood", "spruce_wood", "stripped_dark_oak_wood", twist=0.4, seed=seed)
    H = r.randint(10, 12) * SC
    path = trunk_path(r, H, 1.2, 0.7, 4)
    t.wood(path, 1.4 * SC ** 0.7, 0.7, bark, flare=0.9)
    roots(t, bark, 4, 3.0, 1.8, 1.0)
    warm = r.choice([[("orange_poplar_leaves", 5), ("red_poplar_leaves", 3), ("yellow_poplar_leaves", 2)],
                     [("red_poplar_leaves", 5), ("orange_poplar_leaves", 4), ("yellow_poplar_leaves", 1)],
                     [("yellow_poplar_leaves", 5), ("orange_poplar_leaves", 4), ("red_poplar_leaves", 1)]])
    pick = mixed(warm)
    top = path[-1]
    for i in range(4):
        a = i * math.pi / 2 + r.uniform(-0.4, 0.4)
        s = point_on(path, r.uniform(0.55, 0.8))
        e = (s[0] + math.cos(a) * 4.5 * SC, s[1] + r.uniform(2, 3.5) * SC, s[2] + math.sin(a) * 4.5 * SC)
        branch_to(t, s, e, 0.8, 0.5, bark)
    t.cluster((round(top[0]), round(top[1]) - 1, round(top[2])), 6.0 * SC, pick, 8, flat=0.55)
    return t.out()


def sapin(seed):
    """Le sapin : des jupes de branches en etages, de plus en plus petites, pointe fine."""
    t = Tree(seed)
    r = t.r
    H = round(r.randint(17, 22) * SC)
    bark = spiral_bark("spruce_wood", "dark_oak_wood", None, twist=0.2, seed=seed)
    t.wood([(0, -0.5, 0), (0, H * 0.5, 0), (0, H - 1, 0)], 1.2, 0.5, bark, flare=0.6)
    roots(t, bark, 4, 2.2, 1.2, 0.8)
    pick = layered("spruce_leaves", "spruce_leaves", "dark_oak_leaves", 0.05)
    y = 3
    while y < H - 1:
        f = 1 - (y - 3) / (H - 3)
        rad = 1.5 + 5.5 * SC * f ** 1.1
        # un etage : un disque fin dont le bord retombe d'un bloc (la jupe), puis un vide avant l'etage du dessus
        for dx in range(-int(rad) - 1, int(rad) + 2):
            for dz in range(-int(rad) - 1, int(rad) + 2):
                d = math.hypot(dx, dz) / rad + 0.25 * noise(dx, y, dz, seed, 1.6)
                if d > 1:
                    continue
                t.put((dx, y + 1, dz), pick(0.2, r), 2)
                if d < 0.55:
                    t.put((dx, y + 2, dz), pick(0.5, r), 2)
                if d > 0.7:
                    t.put((dx, y, dz), pick(-0.5, r), 2)
        y += 3 if f > 0.45 else 2
    for k in range(4):
        t.put((0, H - 1 + k, 0), L("spruce_leaves"), 2)
    return t.out()


def bouleau(seed):
    """Le bouleau : deux troncs blancs fins, petites touffes legeres (vert tendre et une pointe de jaune)."""
    t = Tree(seed)
    r = t.r

    def bark(p, c, tt):
        return "birch_wood" if _h(p[0], p[1], p[2], seed) > 0.12 else "stripped_birch_wood"
    pick = mixed([("birch_leaves", 6), ("azalea_leaves", 2)])
    for j in range(3):
        H = (r.randint(13, 17) - j * 2) * SC
        a = r.uniform(0, 6.28)
        lean = r.uniform(1.5, 3)
        path = [(0, 0, 0), (math.cos(a) * lean * 0.4, H * 0.5, math.sin(a) * lean * 0.4),
                (math.cos(a) * lean, H, math.sin(a) * lean)]
        t.wood(path, 0.8, 0.45, bark)
        for k in range(3):
            s = point_on(path, 0.55 + k * 0.18)
            b = a + r.uniform(-1.5, 1.5)
            e = (s[0] + math.cos(b) * 2.5, s[1] + 1.5, s[2] + math.sin(b) * 2.5)
            branch_to(t, s, e, 0.5, 0.45, bark)
            t.cluster((round(e[0]), round(e[1]), round(e[2])), 2.6, lambda h, rr: pick(h, rr), 3)
        top = path[-1]
        t.cluster((round(top[0]), round(top[1]) + 1, round(top[2])), 3.2, lambda h, rr: pick(h, rr), 4)
    return t.out()


def peuplier(seed):
    """Le peuplier dore (arbre de la 26.x) : une grande flamme etroite de feuilles jaunes et orange."""
    t = Tree(seed)
    r = t.r

    def bark(p, c, tt):
        return "poplar_wood" if _h(p[0], p[1], p[2], seed) > 0.1 else "stripped_poplar_wood"
    H = round(r.randint(15, 19) * SC)
    t.wood([(0, -0.5, 0), (0.4, H * 0.5, 0), (0, H, 0.3)], 0.9, 0.5, bark)
    pick = mixed([("yellow_poplar_leaves", 7), ("orange_poplar_leaves", 3)])
    y = 4
    while y <= H + 1:
        f = (y - 4) / (H - 3)
        rad = 1.4 + 2.4 * SC * math.sin(math.pi * min(1, f * 0.95 + 0.1)) ** 0.8
        t.blob((0, y, 0), rad, 2.2, rad, pick, flat=0.6, lumpy=0.5)
        y += 2
    return t.out()


def cherry_pick(h, rr):
    """Les feuilles du cerisier geant : rose, quelques blocs rose vif et blancs dessus, dessous plus mauve."""
    x = rr.random()
    if h < -0.2:
        if x < 0.06:
            return "magenta_terracotta"
        if x < 0.09:
            return "pink_terracotta"
        return L("cherry_leaves")
    if h > 0.4 and x < 0.05:
        return "white_wool"
    if x < 0.06:
        return "pink_wool"
    return L("cherry_leaves")


def grand_cerisier(seed):
    """L'ARBRE CENTRAL (photo de MrMattRanger), a la taille de l'ancien (tronc de rayon 6, ~60 blocs de haut, ~80 de
    large) : un tronc enorme qui se tord (il part d'un cote puis revient au-dessus de la fontaine), des racines
    puissantes qui restent dans l'anneau d'or, 7 grands plateaux roses a des etages differents, avec du vide entre
    eux (on voit les branches), le dessous mauve, quelques petales qui tombent."""
    t = Tree(seed)
    r = t.r
    bark = spiral_bark("stripped_spruce_wood", "mangrove_wood", "dark_oak_wood", twist=0.12, bands=5, seed=seed)
    path = [(0, -1, 0), (3, 12, 2), (9, 24, 0), (8, 34, -5), (2, 44, -6), (-2, 50, -3)]
    t.wood(path, 6.2, 2.2, bark, flare=2.6)
    roots(t, bark, 8, 11.5, 7, 2.6)
    top = path[-1]
    # (point du tronc, direction, longueur, montee, taille du plateau)
    arms = [(0.42, 0.3, 30, 5, 10), (0.5, 2.4, 32, 7, 11), (0.58, 4.3, 31, 10, 10), (0.66, 5.4, 28, 14, 9),
            (0.74, 1.3, 30, 15, 10), (0.82, 3.4, 28, 18, 9), (0.9, 0.0, 22, 16, 8)]
    for tt, ang, ln, rise, size in arms:
        s0 = point_on(path, tt)
        a = ang + r.uniform(-0.15, 0.15)
        mid = (s0[0] + math.cos(a) * ln * 0.5, s0[1] + rise * 0.75, s0[2] + math.sin(a) * ln * 0.5)
        e = (s0[0] + math.cos(a) * ln, s0[1] + rise, s0[2] + math.sin(a) * ln)
        t.wood([s0, mid, e], 2.4, 1.0, bark)
        # une ou deux petites branches qui partent du bras (on les voit sous le plateau)
        for _ in range(2):
            b0 = lerp(s0, e, r.uniform(0.45, 0.75))
            b1 = (b0[0] + r.uniform(-6, 6), b0[1] + r.uniform(2, 5), b0[2] + r.uniform(-6, 6))
            t.wood([b0, b1], 1.0, 0.6, bark)
        t.cluster((round(e[0]), round(e[1]) + 2, round(e[2])), size * r.uniform(0.95, 1.1), cherry_pick, 10, flat=0.3,
                  wide=1.3)
    t.cluster((round(top[0]), round(top[1]) + 4, round(top[2])), 12, cherry_pick, 12, flat=0.3, wide=1.25)
    t.drips(0.05, L("cherry_leaves"), 1, 3)
    return t.out()


KINDS = {"chene_tordu": chene_tordu, "saule": saule, "cerisier": cerisier, "erable": erable, "sapin": sapin,
         "bouleau": bouleau, "peuplier": peuplier}
NAMES = {"chene_tordu": "Chêne tordu", "saule": "Saule pleureur", "cerisier": "Cerisier", "erable": "Érable d'automne",
         "sapin": "Sapin", "bouleau": "Bouleau", "peuplier": "Peuplier doré", "grand_cerisier": "Arbre central"}


def make(kind, seed, scale=1.0):
    global SC
    SC = scale
    try:
        if kind == "grand_cerisier":
            return grand_cerisier(seed)
        return KINDS[kind](seed)
    finally:
        SC = 1.0


def ground(vox, radius, extras=None, seed=0):
    """Un bout de terrain sous l'arbre (pour l'apercu seulement) : herbe, et des petales ou feuilles mortes."""
    r = random.Random(seed)
    out = dict(vox)
    for x in range(-radius, radius + 1):
        for z in range(-radius, radius + 1):
            if x * x + z * z <= radius * radius:
                out.setdefault((x, -1, z), "grass_block")
                out.setdefault((x, -2, z), "dirt")
                if extras and (x, 0, z) not in out and r.random() < extras[1]:
                    out[(x, 0, z)] = extras[0] % r.randint(1, 4)
    return out


if __name__ == "__main__":
    import rendu_blocs
    from PIL import Image, ImageDraw, ImageFont
    folder = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).parent
    font = ImageFont.truetype(r"C:\Windows\Fonts\segoeuib.ttf", 26)
    tiles = []
    decor = {"cerisier": ("pink_petals[facing=north,flower_amount=%d]", 0.18),
             "erable": ("leaf_litter[facing=north,segment_amount=%d]", 0.2)}
    for kind in KINDS:
        vox = make(kind, 7)
        img = rendu_blocs.render(ground(vox, 9, decor.get(kind), 3), block=12)
        d = ImageDraw.Draw(img)
        d.text((14, 8), NAMES[kind], font=font, fill=(255, 255, 255), stroke_width=3, stroke_fill=(20, 24, 40))
        tiles.append(img)
        print(kind, len(vox), "blocs")
    h = max(t.height for t in tiles)
    row1, row2 = tiles[:4], tiles[4:]
    W = max(sum(t.width for t in row1), sum(t.width for t in row2))
    sheet = Image.new("RGB", (W, 2 * h), (88, 146, 218))
    x = 0
    for t in row1:
        sheet.paste(t, (x, h - t.height)); x += t.width
    x = 0
    for t in row2:
        sheet.paste(t, (x, 2 * h - t.height)); x += t.width
    sheet.save(folder / "apercu_arbres_blocs.png")
    big = make("grand_cerisier", 5)
    img = rendu_blocs.render(ground(big, 20, ("pink_petals[facing=north,flower_amount=%d]", 0.25), 4), block=10)
    ImageDraw.Draw(img).text((14, 8), NAMES["grand_cerisier"], font=font, fill=(255, 255, 255), stroke_width=3,
                             stroke_fill=(20, 24, 40))
    img.save(folder / "apercu_arbre_central.png")
    print("grand_cerisier", len(big), "blocs")
