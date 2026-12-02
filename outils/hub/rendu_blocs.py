"""APERCU EN BLOCS (vue de 3/4, comme une photo de build) : dessine un ensemble de blocs avec les VRAIES textures du
jeu (lues dans le client 26.3), pour valider un arbre ou une construction AVANT de la poser sur le serveur.
En module : render(voxels, block=10) -> image PIL. voxels = {(x, y, z): "oak_leaves[persistent=true]", ...}.
Lecture seule : ne touche a aucun monde."""
import io
import json
import zipfile
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image

JAR = Path.home() / "AppData" / "Roaming" / ".minecraft" / "versions" / "26.3" / "26.3.jar"
_jar = None

# les couleurs de teinte du jeu (biome plaines : le hub est en plaines)
FOLIAGE = (0x77, 0xAB, 0x2F)
GRASS = (0x91, 0xBD, 0x59)
TINTED = {"oak_leaves": FOLIAGE, "jungle_leaves": FOLIAGE, "acacia_leaves": FOLIAGE, "dark_oak_leaves": FOLIAGE,
          "vine": FOLIAGE, "spruce_leaves": (0x61, 0x99, 0x61), "birch_leaves": (0x80, 0xA7, 0x55),
          "mangrove_leaves": (0x92, 0xC6, 0x48), "fern": GRASS, "large_fern": GRASS, "bush": GRASS,
          "short_grass": GRASS, "tall_grass": GRASS, "leaf_litter": (170, 120, 70)}
CROSS = {"cave_vines", "cave_vines_plant", "fern", "bush", "short_grass", "firefly_bush", "poppy", "dandelion",
         "allium", "cornflower", "oxeye_daisy", "azure_bluet", "lily_of_the_valley", "pink_tulip", "orange_tulip",
         "red_tulip", "white_tulip", "torchflower", "sweet_berry_bush", "hanging_roots", "weeping_vines",
         "weeping_vines_plant", "twisting_vines", "twisting_vines_plant", "pale_hanging_moss", "spore_blossom",
         "dead_bush", "tall_grass", "large_fern", "rose_bush", "lilac", "peony", "sunflower"}
FLAT = {"pink_petals": "pink_petals", "leaf_litter": "leaf_litter", "wildflowers": "wildflowers",
        "moss_carpet": "moss_block", "pale_moss_carpet": "pale_moss_block"}
CARPET_SUFFIX = "_carpet"


def jar():
    global _jar
    if _jar is None:
        _jar = zipfile.ZipFile(JAR)
    return _jar


@lru_cache(maxsize=None)
def texture(name, tint=None):
    """Une texture 16 x 16 du jeu (1re image si animee), teintee comme le jeu le fait."""
    try:
        img = Image.open(io.BytesIO(jar().read("assets/minecraft/textures/block/%s.png" % name))).convert("RGBA")
    except KeyError:
        img = Image.new("RGBA", (16, 16), (255, 0, 255, 255))
    img = img.crop((0, 0, 16, 16))
    a = np.array(img, dtype=np.float64)
    if tint:
        a[..., :3] = a[..., :3] * np.array(tint) / 255.0
    return a


def base(state):
    return state.split("[")[0].replace("minecraft:", "")


def props(state):
    if "[" not in state:
        return {}
    return dict(kv.split("=") for kv in state[state.index("[") + 1:-1].split(","))


def faces(state):
    """(dessus, cote) : les textures d'un bloc plein."""
    b = base(state)
    p = props(state)
    if b.endswith("_wood") or b.endswith("_hyphae"):
        t = texture(b.replace("_wood", "_log").replace("_hyphae", "_stem"))
        return t, t
    if b.endswith("_log"):
        if p.get("axis", "y") == "y":
            return texture(b + "_top"), texture(b)
        return texture(b), texture(b)
    if b == "grass_block":
        side = texture("dirt").copy()
        over = texture("grass_block_side_overlay", GRASS)
        m = over[..., 3:4] / 255.0
        side[..., :3] = side[..., :3] * (1 - m) + over[..., :3] * m
        return texture("grass_block_top", GRASS), side
    if b.endswith(CARPET_SUFFIX) and b.replace(CARPET_SUFFIX, "_wool") != b:
        t = texture(b.replace(CARPET_SUFFIX, "_wool"))
        return t, t
    if b in ("mud_bricks", "packed_mud", "dirt", "coarse_dirt", "rooted_dirt", "moss_block", "podzol"):
        if b == "podzol":
            return texture("podzol_top"), texture("podzol_side")
        t = texture(b)
        return t, t
    if b == "water":
        t = texture("water_still", (63, 118, 228))
        return t, t
    if jar_has("assets/minecraft/textures/block/%s.png" % b):
        t = texture(b, TINTED.get(b))
        return t, t
    top, side = model_textures(b)
    return texture(top, TINTED.get(b)), texture(side, TINTED.get(b))


def jar_has(path):
    try:
        jar().getinfo(path)
        return True
    except KeyError:
        return False


@lru_cache(maxsize=None)
def model_textures(b):
    """Les textures du dessus et du cote d'un bloc, lues dans son modele du jeu (dalles, murets, escaliers...)."""
    try:
        bs = json.loads(jar().read("assets/minecraft/blockstates/%s.json" % b))
        v = bs.get("variants")
        first = list(v.values())[0] if v else bs["multipart"][0]["apply"]
        if isinstance(first, list):
            first = first[0]
        model = first["model"].split(":")[-1]
        tex = {}
        while model:
            mj = json.loads(jar().read("assets/minecraft/models/%s.json" % model))
            for k, val in mj.get("textures", {}).items():
                tex.setdefault(k, val)
            model = (mj.get("parent") or "").split(":")[-1] or None
            if model and model.startswith("builtin"):
                break

        def res(key):
            val = tex.get(key)
            for _ in range(5):
                if val and val.startswith("#"):
                    val = tex.get(val[1:])
            return val.split(":")[-1].replace("block/", "") if val else None
        top = res("top") or res("end") or res("all") or res("texture") or res("wall") or res("side") or res("particle")
        side = res("side") or res("all") or res("texture") or res("wall") or res("particle") or top
        return top or b, side or b
    except (KeyError, IndexError, ValueError):
        return b, b


# ---------- la projection : x vers la droite-bas, z vers la gauche-bas, y vers le haut ----------
def _sprite_cube(top, side, a, h, shade_top=1.0, shade_l=0.80, shade_r=0.62):
    """Un cube dessine : losange du dessus + face sud (gauche) + face est (droite)."""
    W, H = 2 * a, a + h
    out = np.zeros((H, W, 4))
    ys, xs = np.mgrid[0:H, 0:W] + 0.5
    # dessus : coins (a,0) (2a,a/2) (a,a) (0,a/2) ; u le long de +x, v le long de +z
    # point = (a,0) + u*(a, a/2) + v*(-a, a/2)  -> u = (x - a)/(2a) + y/a, v = y/a - (x - a)/(2a)
    u = (xs - a) / (2 * a) + ys / a
    v = ys / a - (xs - a) / (2 * a)
    m = (u >= 0) & (u < 1) & (v >= 0) & (v < 1)
    _paint(out, m, top, u, v, shade_top)
    # face est (+x), a droite : de (a, a) vers (2a, a/2) en z... coins : haut (a,a)->(2a,a/2), puis vers le bas de h
    # point = (2a, a/2) + s*(-a, a/2) + t*(0, h) ; s = z (0 au nord), t = vers le bas
    s = (2 * a - xs) / a
    t = (ys - (a / 2 + s * a / 2)) / h
    m = (s >= 0) & (s < 1) & (t >= 0) & (t < 1)
    _paint(out, m, side, s, t, shade_r)
    # face sud (+z), a gauche : point = (0, a/2) + s*(a, a/2) + t*(0, h) ; s = x
    s = xs / a
    t = (ys - (a / 2 + s * a / 2)) / h
    m = (s >= 0) & (s < 1) & (t >= 0) & (t < 1)
    _paint(out, m, side, s, t, shade_l)
    return out


def _paint(out, m, tex, u, v, shade):
    tu = (u[m] * 16).astype(int).clip(0, 15)
    tv = (v[m] * 16).astype(int).clip(0, 15)
    px = tex[tv, tu].copy()
    px[:, :3] *= shade
    solid = px[:, 3] > 20
    idx = np.argwhere(m)[solid]
    out[idx[:, 0], idx[:, 1]] = px[solid]
    out[idx[:, 0], idx[:, 1], 3] = 255


def _sprite_cross(tex, a, h):
    """Une plante (croix) : la texture debout, de face, au milieu de la case."""
    W, H = 2 * a, a + h
    out = np.zeros((H, W, 4))
    size = int(round(h * 1.0))
    img = Image.fromarray(tex.astype(np.uint8), "RGBA").resize((size, size), Image.NEAREST)
    arr = np.array(img, dtype=np.float64)
    x0, y0 = a - size // 2, int(a / 2 + h - size + a / 4)
    sub = out[max(0, y0):y0 + size, x0:x0 + size]
    src = arr[:sub.shape[0], :sub.shape[1]]
    msk = src[..., 3] > 20
    sub[msk] = src[msk]
    return out


def _sprite_flat(tex, a, h):
    """Un tapis (petales, feuilles mortes) : seulement le dessus, pose au ras du sol."""
    spr = _sprite_cube(tex, np.zeros((16, 16, 4)), a, h, 1.0)
    out = np.zeros_like(spr)
    out[h - 1:] = spr[:spr.shape[0] - h + 1]
    return out


@lru_cache(maxsize=None)
def sprite(state, a, h, level):
    b = base(state)
    p = props(state)
    k = 1.0 - level * 0.07
    if b in CROSS:
        name = b
        if b in ("cave_vines", "cave_vines_plant") and p.get("berries") == "true":
            name = b + "_lit"
        if b in ("large_fern", "tall_grass", "rose_bush", "lilac", "peony", "sunflower"):
            name = b + ("_top" if p.get("half") == "upper" else "_bottom")
        spr = _sprite_cross(texture(name, TINTED.get(b)), a, h)
    elif b in FLAT:
        spr = _sprite_flat(texture(FLAT[b], TINTED.get(b)), a, h)
    else:
        top, side = faces(state)
        spr = _sprite_cube(top, side, a, h)
    spr = spr.copy()
    spr[..., :3] *= k
    return spr


def render(voxels, block=10, bg=(118, 168, 222), sky=True, margin=30):
    """voxels : {(x, y, z): etat}. block : largeur d'un bloc en pixels a l'ecran."""
    a = block // 2
    h = int(round(block * 0.62))
    if not voxels:
        return Image.new("RGB", (100, 100), bg)
    keys = np.array(list(voxels.keys()))
    xs, ys, zs = keys[:, 0], keys[:, 1], keys[:, 2]
    sx = (xs - zs) * a
    sy = (xs + zs) * (a / 2) - ys * h
    W = int(sx.max() - sx.min()) + 2 * a + 2 * margin
    H = int(sy.max() - sy.min()) + a + h + 2 * margin
    ox, oy = -sx.min() + margin, -sy.min() + margin
    canvas = np.zeros((H, W, 3))
    if sky:
        g = np.linspace(0, 1, H)[:, None]
        top, bot = np.array((88, 146, 218)), np.array((190, 220, 246))
        canvas[:] = (top * (1 - g) + bot * g)[:, None, :]
    else:
        canvas[:] = bg
    # l'ombre douce : combien de blocs pleins au-dessus (les dessous des feuillages sont plus sombres)
    solid = {k for k, s in voxels.items() if base(s) not in CROSS and base(s) not in FLAT}
    order = sorted(voxels.keys(), key=lambda k: (k[0] + k[1] + k[2], k[1]))
    full = solid
    for (x, y, z) in order:
        st = voxels[(x, y, z)]
        b = base(st)
        if (x, y, z) in full and (x + 1, y, z) in full and (x, y + 1, z) in full and (x, y, z + 1) in full \
                and "leaves" not in b:
            continue                                        # cache par ses voisins
        above = sum(1 for d in range(1, 9) if (x, y + d, z) in full)
        level = min(6, above)
        spr = sprite(st, a, h, level)
        px = int(round((x - z) * a + ox)) - a
        py = int(round((x + z) * (a / 2) - y * h + oy))
        H2, W2 = spr.shape[:2]
        y0, x0 = max(0, py), max(0, px)
        y1, x1 = min(H, py + H2), min(W, px + W2)
        if y1 <= y0 or x1 <= x0:
            continue
        sub = spr[y0 - py:y1 - py, x0 - px:x1 - px]
        m = sub[..., 3] > 0
        canvas[y0:y1, x0:x1][m] = sub[..., :3][m]
    return Image.fromarray(canvas.clip(0, 255).astype(np.uint8))
