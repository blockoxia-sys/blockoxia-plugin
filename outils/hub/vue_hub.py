"""Vue de DESSUS du hub avec les vraies couleurs des blocs (le bloc le plus haut de chaque colonne, assombri par
la hauteur), pour reperer les batiments et montrer un apercu avant / apres. Lecture seule.
En module : topview(ids, names, y0) -> image numpy [z, x, 3]. Les nuages (laine blanche) peuvent etre caches."""
import numpy as np

# couleurs a la main des blocs du hub (le reste : gris moyen)
COLORS = {
    "stone": (125, 125, 125), "white_wool": (235, 238, 242), "mossy_cobblestone": (105, 125, 90),
    "calcite": (222, 223, 218), "quartz_bricks": (232, 226, 216), "dirt": (134, 96, 67), "snow_block": (248, 252, 252),
    "cherry_leaves": (240, 170, 205), "smooth_quartz": (236, 230, 222), "gold_block": (250, 205, 40),
    "chiseled_quartz_block": (228, 222, 210), "diorite": (200, 200, 200), "grass_block": (110, 170, 70),
    "water": (60, 110, 220), "quartz_pillar": (232, 228, 218), "pale_hanging_moss": (170, 180, 165),
    "yellow_stained_glass": (240, 230, 90), "amethyst_block": (150, 100, 200), "birch_wood": (215, 215, 205),
    "white_terracotta": (210, 180, 160), "waxed_oxidized_copper": (80, 165, 130), "stripped_dark_oak_wood": (95, 70, 45),
    "birch_planks": (195, 180, 125), "flowering_azalea_leaves": (110, 150, 70), "smooth_sandstone": (225, 205, 150),
    "azalea_leaves": (95, 135, 55), "bookshelf": (120, 90, 55), "smooth_quartz_slab": (236, 230, 222),
    "white_concrete": (210, 215, 215), "red_wool": (170, 40, 40), "sand": (220, 205, 155), "cherry_wood": (60, 35, 45),
    "purpur_block": (170, 125, 170), "waxed_oxidized_cut_copper_slab": (80, 165, 130), "diorite_wall": (200, 200, 200),
    "cobblestone": (120, 120, 120), "raw_gold_block": (220, 165, 50), "blue_terracotta": (75, 60, 95),
    "short_grass": (110, 170, 70), "waxed_weathered_copper": (100, 150, 110), "bricks": (150, 90, 75),
    "sea_lantern": (200, 230, 225), "oak_wood": (110, 85, 50), "pink_tulip": (240, 150, 200),
    "deepslate_tiles": (55, 55, 60), "pink_petals": (240, 170, 205), "smooth_sandstone_slab": (225, 205, 150),
    "hay_block": (200, 170, 40), "lantern": (255, 190, 90), "farmland": (100, 70, 45), "wheat": (210, 190, 80),
    "red_terracotta": (145, 60, 45), "iron_block": (220, 220, 220), "purple_stained_glass": (130, 60, 180),
    "glass": (190, 230, 255), "light_blue_stained_glass": (120, 180, 230), "lily_pad": (40, 120, 40),
}


def short(n):
    return n.split("[")[0].replace("minecraft:", "")


def topview(ids, names, hide=("white_wool", "snow_block"), hide_below=None):
    """Bloc visible le plus haut de chaque colonne. hide : blocs ignores (les nuages). hide_below : on ignore
    aussi tout ce qui est sous cette hauteur (indice du tableau), pour ne pas voir la mer de nuages au fond."""
    base = [short(n) for n in names]
    see = np.array([b not in ("air", "cave_air", "light", "barrier", "structure_void") and b not in hide for b in base])
    sol = see[ids]
    if hide_below is not None:
        sol[:hide_below] = False
    H, L, W = ids.shape
    has = sol.any(0)
    top = np.where(has, H - 1 - np.argmax(sol[::-1], axis=0), 0)
    blk = ids[top, np.arange(L)[:, None], np.arange(W)[None, :]]
    pal = np.array([COLORS.get(b, (150, 150, 150)) for b in base], dtype=float)
    img = pal[blk]
    shade = 0.55 + 0.45 * (top / max(H - 1, 1))
    img = img * shade[..., None]
    img[~has] = (22, 26, 38)
    return img.clip(0, 255).astype(np.uint8), top, has
