"""LES ILES VOLANTES SCULPTEES (Meox, 03/12 : "rapproche les iles" (variante B), puis "arrondis les bords des iles pour
qu'on voie que ce n'est pas TROP PLAT", "fais quelque chose de BEAU").
Sur une copie du hub en memoire (hubrender/hubL.npy, lu par carte_large.py) :
1. deplace les iles (vue_spawn.move) ;
2. SCULPTE chaque ile deplacee : son dessous devient un DOME qui se resserre vers le centre (au lieu des murs droits
   de 50 blocs), avec un leger bruit pour que ce soit naturel ; la roche mise a nu prend une texture (pierre, andesite,
   tuf, pierre moussue) ; des STALACTITES de roche pendent dessous ; des LIANES lumineuses (glow berries) pendent du
   rebord et du dessous ; le bord du haut est adouci (la derniere rangee d'herbe descend d'un bloc).
   On ne touche QU'AUX blocs naturels (pierre, roche moussue, terre, lianes) : jamais une maison, un chemin, l'eau.
   Les colonnes autour de l'eau (cascade du village) restent intactes.
3. rend la vue du spawn et une vue de 3/4 de chaque ile (hubrender/sculpt_*.png) ; garde le resultat
   (hubrender/hubL_sculpte.npy) pour ecrire ensuite ce qu'il faut poser.
Usage : python sculpter_iles.py"""
import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import vue_spawn as vs

R = vs.R
MOVES = {"centrale": (0, 6, -8), "chinoise": (-30, 26, 26), "village": (30, 26, 30)}
NATURE = {"stone", "mossy_cobblestone", "cobblestone", "dirt", "coarse_dirt", "rooted_dirt", "calcite", "diorite",
          "andesite", "granite", "tuff", "moss_block", "gravel", "cave_vines", "cave_vines_plant", "hanging_roots",
          "glow_lichen", "vine", "pale_hanging_moss"}
TOP_SOFT = {"grass_block", "dirt", "coarse_dirt", "moss_block", "podzol"}
PLANTS = {"short_grass", "tall_grass", "fern", "large_fern", "dandelion", "poppy", "pink_petals", "leaf_litter",
          "azure_bluet", "oxeye_daisy", "cornflower", "allium", "moss_carpet", "wildflowers"}
RNG = np.random.default_rng(20261203)


def smooth_noise(h, w, cell, rng):
    """Un bruit doux entre -1 et 1 (une grille grossiere aleatoire, interpolee)."""
    gh, gw = h // cell + 2, w // cell + 2
    g = rng.uniform(-1, 1, (gh, gw))
    img = Image.fromarray(((g + 1) * 127.5).astype(np.uint8)).resize((gw * cell, gh * cell), Image.BICUBIC)
    return (np.array(img)[:h, :w].astype(float) / 127.5) - 1


def edge_distance(foot, max_d=60):
    """La distance (en blocs) de chaque colonne au bord de l'ile, par erosions successives (4 puis 8 voisins)."""
    d = np.zeros(foot.shape, float)
    cur = foot.copy()
    for i in range(max_d):
        if not cur.any():
            break
        d += cur
        n = cur.copy()
        n[1:] &= cur[:-1]
        n[:-1] &= cur[1:]
        n[:, 1:] &= cur[:, :-1]
        n[:, :-1] &= cur[:, 1:]
        if i % 2:
            n[1:, 1:] &= cur[:-1, :-1]
            n[:-1, :-1] &= cur[1:, 1:]
            n[1:, :-1] &= cur[:-1, 1:]
            n[:-1, 1:] &= cur[1:, :-1]
        cur = n
    return d


def sculpt(new, names, mask, name):
    """Sculpte l'ile 'mask' (ses blocs a sa NOUVELLE place) dans le tableau 'new'. Rend des statistiques."""
    base = [vs.short(n) for n in names]
    idx = {}

    def bid(n):
        full = "minecraft:" + n
        if full not in idx:
            if full not in names:
                names.append(full)
            idx[full] = names.index(full)
        return idx[full]

    nature = np.array([b in NATURE for b in base] + [False] * 64)
    soft = np.array([b in TOP_SOFT for b in base] + [False] * 64)
    plant = np.array([b in PLANTS for b in base] + [False] * 64)
    water = np.array([b in ("water", "bubble_column") for b in base] + [False] * 64)
    ys, zs, xs = np.nonzero(mask)
    z0, z1, x0, x1 = zs.min(), zs.max() + 1, xs.min(), xs.max() + 1
    y0, y1 = ys.min(), ys.max() + 1
    sub = new[y0:y1, z0:z1, x0:x1]
    m = mask[y0:y1, z0:z1, x0:x1]
    H, L, W = m.shape
    foot = m.any(0)
    d = edge_distance(foot)
    # le sol de l'ile : la hauteur du dessus la plus frequente (herbe, terre)
    top = np.where(foot, H - 1 - np.argmax(m[::-1], 0), -1)
    vals, cnt = np.unique(top[foot], return_counts=True)
    g = int(vals[np.argmax(cnt)])
    bottom = np.where(foot, np.argmax(m, 0), H)
    deepest = int(bottom[foot].min())
    D = g - deepest
    Rr = max(14.0, 0.5 * d.max())
    t = np.clip(d / Rr, 0, 1)
    n1 = smooth_noise(L, W, 9, RNG)
    # le profil du dessous : 2 blocs de roche au bord, puis une courbe en BOL qui plonge de plus en plus vite vers le
    # centre (t^1,5) : le bord n'est plus un mur droit mais un ventre arrondi (Meox : "pas trop plat")
    depth = 2 + (D - 2) * t ** 1.5 + 3.5 * n1 * np.clip(t * 2, 0, 1)
    target = np.where(foot, g - depth, H)
    # on ne touche pas aux colonnes de l'eau (la cascade) ni a leurs voisines
    wet = water[sub].any(0)
    for _ in range(3):
        w2 = wet.copy()
        w2[1:] |= wet[:-1]; w2[:-1] |= wet[1:]; w2[:, 1:] |= wet[:, :-1]; w2[:, :-1] |= wet[:, 1:]
        wet = w2
    yy = np.arange(H)[:, None, None]
    carve = m & nature[sub] & (yy < target[None]) & ~wet[None]
    removed = int(carve.sum())
    air = bid("air")
    sub[carve] = air
    m &= ~carve
    # la roche mise a nu (un bloc d'ile avec de l'air dessous) : une texture de roche variee
    solid_n = m & nature[sub]
    below_air = np.zeros_like(m)
    below_air[1:] = ~m[:-1]
    below_air[0] = True
    skin = solid_n & below_air & (yy < g - 1)
    r = RNG.random(skin.sum())
    pal = np.array([bid("stone"), bid("andesite"), bid("tuff"), bid("mossy_cobblestone"), bid("cobblestone")])
    choice = np.searchsorted(np.cumsum([0.42, 0.2, 0.12, 0.18, 0.08]), r)
    sub[skin] = pal[np.minimum(choice, 4)]
    # les stalactites : des cones de roche sous le dome, plus longs vers le centre
    new_bottom = np.where(m.any(0), np.argmax(m, 0), H)
    cand = np.argwhere(foot & (d >= 4) & (new_bottom < H) & ~wet)
    n_drip = max(6, len(cand) // 260)
    picks = cand[RNG.choice(len(cand), size=min(n_drip, len(cand)), replace=False)]
    drips = 0
    for (cz, cx) in picks:
        by = new_bottom[cz, cx]
        Ld = int(RNG.integers(4, 7) + 10 * t[cz, cx] * RNG.random())
        r0 = 1.2 + 1.6 * RNG.random() + 1.2 * t[cz, cx]
        for i in range(Ld):
            y = by - 1 - i
            if y < 1:
                break
            rad = r0 * (1 - i / Ld) ** 0.9
            ri = int(math.ceil(rad))
            for dz in range(-ri, ri + 1):
                for dx in range(-ri, ri + 1):
                    if dz * dz + dx * dx <= rad * rad + 0.3:
                        z, x = cz + dz, cx + dx
                        if 0 <= z < L and 0 <= x < W and sub[y, z, x] in (air,) or (
                                0 <= z < L and 0 <= x < W and base[sub[y, z, x]] in ("air", "white_wool", "snow_block")
                                if sub[y, z, x] < len(base) else False):
                            sub[y, z, x] = pal[0] if RNG.random() < 0.55 else pal[int(RNG.integers(1, 4))]
                            drips += 1
    # des lianes lumineuses (glow berries) qui pendent du dessous et du bord
    vine_plant, vine_tip = bid("cave_vines_plant[berries=false]"), bid("cave_vines[berries=true,age=25]")
    hang = np.argwhere(np.where(m.any(0), True, False) & (RNG.random((L, W)) < 0.035) & ~wet)
    vines = 0
    for (cz, cx) in hang:
        by = np.argmax(m[:, cz, cx]) if m[:, cz, cx].any() else -1
        if by <= 2:
            continue
        ln = int(RNG.integers(2, 7))
        for i in range(ln):
            y = by - 1 - i
            if y < 1 or sub[y, cz, cx] != air:
                break
            sub[y, cz, cx] = vine_tip if i == ln - 1 else vine_plant
            vines += 1
    # les RIDEAUX de lianes, comme avant (Meox les aimait) : du bord de l'ile, des lianes longues qui pendent dans le vide
    # le long du ventre arrondi, avec des baies lumineuses ici et la
    vine_berry = bid("cave_vines_plant[berries=true]")
    curtains = 0
    for (cz, cx) in np.argwhere(foot & (d <= 2.5) & ~wet & (RNG.random((L, W)) < 0.24)):
        col = m[:, cz, cx]
        if not col.any():
            continue
        by = int(np.argmax(col))
        ln = int(6 + RNG.random() ** 0.7 * 20)
        for i in range(ln):
            y = by - 1 - i
            if y < 1 or sub[y, cz, cx] != air:
                break
            sub[y, cz, cx] = vine_tip if i == ln - 1 else (vine_berry if RNG.random() < 0.12 else vine_plant)
            curtains += 1
    # le bord du haut adouci : sur la rangee la plus au bord, l'herbe descend d'un bloc (seulement si rien n'est
    # construit dessus : de l'air ou une petite plante)
    rim = foot & (d <= 1)
    softened = 0
    for (cz, cx) in np.argwhere(rim):
        ty = top[cz, cx]
        if ty < 2 or ty + 1 >= H:
            continue
        if soft[sub[ty, cz, cx]] and (sub[ty + 1, cz, cx] == air or plant[sub[ty + 1, cz, cx]]):
            sub[ty + 1, cz, cx] = air if plant[sub[ty + 1, cz, cx]] else sub[ty + 1, cz, cx]
            sub[ty, cz, cx] = air
            if soft[sub[ty - 1, cz, cx]] or nature[sub[ty - 1, cz, cx]]:
                sub[ty - 1, cz, cx] = bid("grass_block[snowy=false]")
            softened += 1
    new[y0:y1, z0:z1, x0:x1] = sub
    return {"ile": name, "sol": g, "profondeur": D, "rayon_dome": round(Rr), "roche_retiree": removed,
            "stalactites": len(picks), "blocs_stalactites": drips, "lianes": vines, "rideaux": curtains,
            "bord_adouci": softened}


def shifted(m, d):
    out = np.zeros_like(m)
    y, z, x = np.nonzero(m)
    ny, nz, nx = y + d[1], z + d[2], x + d[0]
    ok = (ny >= 0) & (ny < m.shape[0]) & (nz >= 0) & (nz < m.shape[1]) & (nx >= 0) & (nx < m.shape[2])
    out[ny[ok], nz[ok], nx[ok]] = True
    return out


if __name__ == "__main__":
    ids = np.load(R / "hubL.npy")
    names = (R / "hubL.names.txt").read_text(encoding="utf-8").split("\n")
    masks = {k: vs.island_mask(ids, names, k) for k in MOVES}
    new, ov = vs.move(ids, names, MOVES)
    print("chevauchements :", ov)
    moved = new.copy()
    for k, mv in MOVES.items():
        print(sculpt(new, names, shifted(masks[k], mv), k))
    np.save(R / "hubL_deplace.npy", moved)
    np.save(R / "hubL_sculpte.npy", new)
    (R / "hubL_sculpte.names.txt").write_text("\n".join(names), encoding="utf-8")
    f = ImageFont.truetype(r"C:\Windows\Fonts\segoeuib.ttf", 22)
    shots = [("actuel", vs.render(ids, names)), ("B deplacees", vs.render(moved, names)),
             ("B sculptees", vs.render(new, names))]
    sheet = Image.new("RGB", (860, 366 * len(shots)), (20, 20, 26))
    for i, (nom, im) in enumerate(shots):
        sheet.paste(im, (0, i * 366))
        ImageDraw.Draw(sheet).text((10, i * 366 + 6), nom, font=f, fill=(255, 230, 80), stroke_width=2, stroke_fill=(0, 0, 0))
    sheet.save(R / "sculpt_vue_spawn.png")
    # chaque ile de pres, vue d'en dessous (de cote, vers le spawn)
    close = []
    for k, mv in MOVES.items():
        ys, zs, xs = np.nonzero(shifted(masks[k], mv))
        cx, cz, gy = (xs.min() + xs.max()) / 2 + vs.X0, (zs.min() + zs.max()) / 2 + vs.Z0, 100 + mv[1]
        ex, ez = cx + (0.5 - cx) * 0.45, cz + (-143.5 - cz) * 0.45
        dx, dz = cx - ex, cz - ez
        yaw = math.degrees(math.atan2(-dx, dz))
        eye = (ex, gy - 28, ez)
        for nom, arr in (("avant", moved), ("apres", new)):
            close.append((k + " " + nom, vs.render(arr, names, size=(640, 360), vfov=70, yaw=yaw, pitch=22, eye=eye)))
    sheet = Image.new("RGB", (1280, 366 * len(MOVES)), (20, 20, 26))
    for i, (nom, im) in enumerate(close):
        sheet.paste(im, ((i % 2) * 640, (i // 2) * 366))
        ImageDraw.Draw(sheet).text(((i % 2) * 640 + 10, (i // 2) * 366 + 6), nom, font=f, fill=(255, 230, 80),
                                   stroke_width=2, stroke_fill=(0, 0, 0))
    sheet.save(R / "sculpt_iles_dessous.png")
