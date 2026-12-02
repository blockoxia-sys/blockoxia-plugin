"""LES PERSONNAGES DE BLOCKOXIA (Meox, 02/12 : "invente-moi des personnages, fais-les-moi voir dans le navigateur, ne
les importe pas en jeu"). Chaque personnage part d'un skin OFFICIEL du jeu (Steve, Alex, Kai...) : ses habits sont
recolores (la peau et le visage ne bougent pas) et il porte des pieces d'ARMURE du jeu (le cuir teint, la maille, le
fer, l'or) collees sur la 2e couche du skin. Pas de pixel art dessine de zero (lecon du 30/11 : c'est moche).
Sortie : skins/<id>.png (des skins 64 x 64 normaux, utilisables tels quels sur un PNJ) et personnages.html (les
personnages en 3D qui tournent et marchent, skinview3d).
Usage : python faire_persos.py   puis ouvrir personnages.html dans Chrome."""
import base64
import colorsys
import io
import zipfile
from pathlib import Path

from PIL import Image

HERE = Path(__file__).parent
JAR = zipfile.ZipFile(Path.home() / "AppData" / "Roaming" / ".minecraft" / "versions" / "26.3" / "26.3.jar")


def tex(path):
    return Image.open(io.BytesIO(JAR.read("assets/minecraft/textures/" + path))).convert("RGBA")


# ---------- les zones du skin 64 x 64 ----------
BODY = [(16, 16, 40, 32), (40, 16, 56, 32), (32, 48, 48, 64)]           # torse, bras droit, bras gauche
LEGS = [(0, 16, 16, 32), (16, 48, 32, 64)]                                # jambe droite, jambe gauche
# couche 2 (par-dessus) : chapeau, veste, manches, pantalon
OUT_HEAD, OUT_BODY = (32, 0, 64, 16), (16, 32, 40, 48)
OUT_RARM, OUT_LARM = (40, 32, 56, 48), (48, 48, 64, 64)
OUT_RLEG, OUT_LLEG = (0, 32, 16, 48), (0, 48, 16, 64)


def is_skin(c):
    """Un pixel de peau (on ne le recolore pas) : orange-rose, assez sature, pas trop sombre."""
    r, g, b = [v / 255 for v in c[:3]]
    h, l, s = colorsys.rgb_to_hls(r, g, b)
    return 0.0 <= h <= 0.12 and 0.12 < s and 0.25 < l < 0.93 and r > g > b


def recolor(img, boxes, hue_rgb, keep_skin=True, strength=1.0):
    """Les habits dans ces zones prennent la couleur voulue, en gardant leurs ombres (la clarte du pixel)."""
    th, tl, ts = colorsys.rgb_to_hls(*[v / 255 for v in hue_rgb])
    px = img.load()
    for x0, y0, x1, y1 in boxes:
        for y in range(y0, y1):
            for x in range(x0, x1):
                c = px[x, y]
                if c[3] == 0 or (keep_skin and is_skin(c)):
                    continue
                h, l, s = colorsys.rgb_to_hls(*[v / 255 for v in c[:3]])
                # la clarte d'origine, recentree sur celle de la couleur voulue (ombres et reflets gardes)
                nl = max(0.04, min(0.96, tl + (l - 0.45) * 0.9))
                r, g, b = colorsys.hls_to_rgb(th, nl, ts * strength + s * (1 - strength))
                px[x, y] = (int(r * 255), int(g * 255), int(b * 255), c[3])


def dye(img, rgb):
    """Le cuir teint, comme le jeu : la texture grise multipliee par la couleur."""
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            c = px[x, y]
            if c[3]:
                px[x, y] = (c[0] * rgb[0] // 255, c[1] * rgb[1] // 255, c[2] * rgb[2] // 255, c[3])
    return out


def armor(material, rgb=None):
    """La texture d'armure (64 x 32) et celle des jambieres ; le cuir est teint, son "overlay" (non teint) par-dessus."""
    a = tex("entity/equipment/humanoid/%s.png" % material)
    lg = tex("entity/equipment/humanoid_leggings/%s.png" % material)
    if material == "leather":
        a = dye(a, rgb)
        a.alpha_composite(tex("entity/equipment/humanoid/leather_overlay.png"))
        lg = dye(lg, rgb)
        lg.alpha_composite(tex("entity/equipment/humanoid_leggings/leather_overlay.png"))
    return a, lg


def wear(skin, piece, material, rgb=None):
    """Colle une piece d'armure sur la 2e couche du skin (meme decoupage que la peau : tete, torse, bras, jambes)."""
    a, lg = armor(material, rgb)

    def paste(src, box, dst):
        part = src.crop(box)
        skin.alpha_composite(part, (dst[0], dst[1]))
    if piece == "casque":
        paste(a, (0, 0, 32, 16), OUT_HEAD)
    elif piece == "couronne":
        # une couronne : seulement le haut des cotes du casque d'or (3 rangees), avec des pointes ; rien sur le dessus
        band = Image.new("RGBA", (32, 16), (0, 0, 0, 0))
        band.paste(a.crop((0, 8, 32, 11)), (0, 8))
        px = band.load()
        for x in range(0, 32, 2):                                     # les pointes, une colonne sur deux
            px[x, 7] = a.getpixel((x, 9))
        skin.alpha_composite(band, (OUT_HEAD[0], OUT_HEAD[1]))
    elif piece == "plastron":
        paste(a, (16, 16, 40, 32), OUT_BODY)
        paste(a, (40, 16, 56, 32), OUT_RARM)
        paste(a, (40, 16, 56, 32), OUT_LARM)
    elif piece == "jambieres":
        paste(lg, (0, 16, 16, 32), OUT_RLEG)
        paste(lg, (0, 16, 16, 32), OUT_LLEG)
        paste(lg, (16, 16, 40, 32), OUT_BODY) if False else None
    elif piece == "bottes":
        boots = a.crop((0, 16, 16, 32))
        bx = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        bx.paste(boots.crop((0, 8, 16, 16)), (0, 8))                       # seulement le bas (les pieds)
        for dst in (OUT_RLEG, OUT_LLEG):
            skin.alpha_composite(bx, (dst[0], dst[1]))


# ---------- les personnages ----------
# (id, nom, role, skin de depart, couleur des habits, couleur du pantalon, armures, couleur d'accent pour la page)
PERSOS = [
    dict(id="guide", nom="Léon le Guide", role="Hub · les quêtes du jour", base="wide/steve", haut=(38, 84, 190),
         bas=(92, 62, 40), armure=[("casque", "leather", (120, 80, 48)), ("bottes", "leather", (90, 60, 36))],
         c="#ffb320", texte="Il t'accueille au spawn, te donne tes quêtes du jour et connaît tous les secrets du hub."),
    dict(id="mineur", nom="Gaston le Mineur", role="Prison · les mines", base="wide/kai", haut=(70, 70, 78),
         bas=(110, 74, 40), armure=[("casque", "leather", (240, 196, 40)), ("bottes", "leather", (80, 54, 32))],
         c="#ff5d6c", texte="Casque jaune vissé sur la tête, il connaît chaque filon des Mines Rouges."),
    dict(id="gardien", nom="Brutus le Gardien", role="Prison · la sécurité", base="wide/efe", haut=(34, 38, 56),
         bas=(30, 30, 38), armure=[("casque", "iron"), ("plastron", "leather", (150, 24, 36)), ("jambieres", "chainmail"), ("bottes", "iron")],
         c="#ff5d6c", texte="Il surveille les cellules. Personne ne sort sans son accord… sauf en montant de rang."),
    dict(id="chevalier", nom="Sire Arthus", role="Faction · le chevalier", base="wide/steve", haut=(236, 120, 30),
         bas=(60, 60, 70), armure=[("casque", "iron"), ("plastron", "leather", (236, 120, 30)), ("jambieres", "iron"),
                                   ("bottes", "iron")],
         c="#ff9a3c", texte="Le chevalier de la Faction. Il entraîne ceux qui veulent bâtir leur base et la défendre."),
    dict(id="architecte", nom="Iris l'Architecte", role="Créatif · les parcelles", base="wide/ari", haut=(40, 190, 210), torse=True,
         bas=(236, 236, 240), armure=[("casque", "leather", (40, 190, 210))],
         c="#22d3ee", texte="Elle trace les parcelles du Créatif et adore les constructions folles."),
    dict(id="marchande", nom="Rubis la Marchande", role="Boutique · les gemmes", base="wide/noor", haut=(226, 30, 62),
         bas=(50, 30, 40), armure=[("couronne", "gold"), ("bottes", "gold")],
         c="#e21e3e", texte="Couronne d'or et robe d'émeraude rouge : c'est elle qui tient la boutique des cosmétiques."),
    dict(id="jardiniere", nom="Mila la Jardinière", role="Survie · la nature", base="wide/alex", haut=(80, 160, 64),
         bas=(120, 90, 56), armure=[("casque", "leather", (226, 196, 120)), ("bottes", "leather", (100, 70, 40))],
         c="#7cc242", texte="Chapeau de paille et mains vertes : elle fait pousser tous les arbres du hub."),
]


def build(p):
    skin = tex("entity/player/%s.png" % p["base"])
    recolor(skin, BODY, p["haut"])
    if p.get("torse"):                                   # un haut couleur peau (orange) : le torse entier change
        recolor(skin, [BODY[0], OUT_BODY], p["haut"], keep_skin=False)
    recolor(skin, LEGS, p["bas"])
    # la 2e couche du skin de depart (veste, manches, pantalon) prend aussi les couleurs
    recolor(skin, [OUT_BODY, OUT_RARM, OUT_LARM], p["haut"])
    recolor(skin, [OUT_RLEG, OUT_LLEG], p["bas"])
    for piece in p["armure"]:
        wear(skin, piece[0], piece[1], piece[2] if len(piece) > 2 else None)
    return skin


if __name__ == "__main__":
    (HERE / "skins").mkdir(exist_ok=True)
    cards = []
    for p in PERSOS:
        skin = build(p)
        skin.save(HERE / "skins" / ("%s.png" % p["id"]))
        buf = io.BytesIO()
        skin.save(buf, "PNG")
        p["data"] = "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()
    page = (HERE / "modele_page.html").read_text(encoding="utf-8")
    import json
    page = page.replace("/*PERSOS*/", json.dumps([{k: p[k] for k in ("id", "nom", "role", "c", "texte", "data")}
                                                   for p in PERSOS], ensure_ascii=False))
    (HERE / "personnages.html").write_text(page, encoding="utf-8")
    print("ok :", len(PERSOS), "personnages ->", HERE / "personnages.html")
