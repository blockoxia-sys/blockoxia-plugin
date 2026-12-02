"""PDF de la Prison, version 2, mis en page comme le plan du hub : couverture, plan, une page par zone
(L'IDEE / ELEMENTS CLES / BLOCS / ASTUCE + dimensions), une page palette et ambiance."""
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont, ImageEnhance

R = Path(sys.argv[1])
OUT = Path(sys.argv[2])
W, IH, BANDE = 1920, 1080, 470
F = Path("C:/Windows/Fonts")
def f(nom, t): return ImageFont.truetype(str(F / nom), t)
TITRE, SOUS, TXT, PETIT, ETQ = f("georgiab.ttf", 56), f("georgia.ttf", 28), f("segoeui.ttf", 25), f("segoeui.ttf", 21), f("segoeuib.ttf", 21)
FOND, CARTE, ENCRE, MUET, ROUGE, BLEU, OR = (11, 16, 24), (20, 27, 39), (233, 237, 243), (150, 165, 186), (255, 59, 78), (89, 216, 255), (232, 196, 90)

ZONES = [
    (7, "", "Le plan, vu du dessus", "Environ 520 × 780 blocs · 16 zones · 26 mines de A à Z",
     "Toute la prison d'un coup d'œil. Les mines sont sur les plateaux, en haut des deux falaises. Elles montent de la Grande Porte (A) jusqu'à la citadelle (Z) : plus on monte de rang, plus on se rapproche du Directeur.",
     ["Ouest : la Fosse, les Galeries, la Carrière (A à M)", "Est : la Fournaise, le Cœur rouge, la Veine royale (N à Z)", "Au centre : la porte, la route, la citadelle", "Au sud : le pont, l'île du spawn, le Jardin AFK"],
     ["Chaque zone de mines a ses propres blocs de décor (voir ses pages)"],
     "Les vraies mines (/mines) peuvent être ces fosses-là : les tailles sont celles de prison.yml. Il suffit de régler les coins avec /prisonadmin mine coin1 / coin2."),
    (0, "", "Vue d'ensemble", "De la mer (couche 20) au sommet de la flèche (couche 288)",
     "Un canyon de pierre fermé par des montagnes. On arrive par la mer sur l'île des Mains, on traverse le Pont des statues jusqu'à la Grande Porte, puis on monte vers la citadelle. Les mines sont en haut des falaises.",
     ["L'île des Mains (spawn) et le Jardin AFK", "Le Pont des statues", "La Grande Porte et la Cour des Caisses", "La route en lacets et la Citadelle", "26 mines sur les plateaux", "L'Arène PvP"],
     ["Pierre, andésite, tuf (falaises)", "Pierre noire polie (prison)", "Cuivre oxydé (mains)", "Lianes, mousse"],
     "Construire d'abord le relief (falaises, piton, île) avec FAWE, puis les bâtiments, puis les mines. Les falaises font 150 à 230 de haut."),
    (3, "", "Les Mains enchaînées : le spawn", "Île de 300 × 116 blocs · deux mains de 95 de haut, à 116 blocs l'une de l'autre",
     "Deux mains géantes de machine sortent de l'île, ouvertes vers le ciel, prises dans des menottes. Au centre, le minerai d'émeraude rouge. Le Directeur Corindon accueille les nouveaux (le didacticiel).",
     ["Avant-bras en plaques rivetées", "Tuyaux en spirale, menottes noires", "Une grosse chaîne entre les mains", "Le spawn (rosace) + Corindon", "Arbres morts, foule de prisonniers"],
     ["Cuivre oxydé + exposé", "Mousse, lianes, rouille", "Bloc de fer (rivets)", "Pierre noire (menottes)", "Émeraude rouge (pack)"],
     "Mélanger deux ou trois sortes de cuivre avec un peu de mousse : une seule couleur fait « plastique ». Le spawn est entre les deux mains, face au pont."),
    (16, "", "Le Jardin AFK", "Dôme de verre de 41 blocs de large et 20 de haut, sur l'île du spawn",
     "La zone pour les joueurs absents (/afk). Un jardin calme sous un dôme : on y gagne un peu, comme en minant, mais moins. Il est à côté du spawn pour qu'on le trouve tout de suite.",
     ["Dôme de verre, cercles d'or", "Fontaine au milieu", "Bancs, petits arbres, lanternes", "Un petit champ de minerais (le gain AFK)", "Le texte flottant de /afk à l'entrée"],
     ["Verre (ou verre teinté clair)", "Bloc d'or (cercles)", "Mousse, tuiles d'ardoise", "Chêne noir, feuilles", "Eau"],
     "Mettre la zone /afk (les 2 coins) juste à l'intérieur du dôme. Pas de PvP, pas de dégâts : on doit pouvoir y rester sans danger."),
    (2, "", "Le Pont des statues", "220 blocs de long · 15 de large · posé à la couche 46 · une arche tous les 22 blocs",
     "Le long pont que les nouveaux prisonniers traversent. Six colosses couronnés, enchaînés au pont, les regardent passer. De nuit, une bougie brille sur chaque pilier.",
     ["6 statues (3 de chaque côté)", "Une chaîne de chaque épée vers le pont", "Pilier + bougie tous les 8 blocs", "Arcades en ogive sous le pont", "La citadelle et la lune au bout"],
     ["Pierre noire polie (sol)", "Briques de pierre (arcades)", "Bougies", "Chaînes"],
     "Le pont est tout droit et centré sur la porte : depuis l'île, on voit la porte puis la citadelle derrière. Ne rien construire qui coupe cette ligne de vue."),
    (8, "", "Les statues enchaînées (zoom)", "Environ 22 × 18 blocs au sol · 70 de haut (de la mer à la couronne)",
     "Des gardiens de pierre, en robe à grands plis, la tête sous un capuchon et une couronne d'or. Chacun tient une épée pointée vers le bas, reliée au pont par une chaîne.",
     ["Socle à gradins dans l'eau", "Robe à plis", "Épaules larges, capuchon", "Couronne d'or à créneaux", "Épée de 36 blocs, garde d'or"],
     ["Ardoise des abîmes", "Pierre des abîmes taillée", "Bloc d'or", "Fer / quartz (lame)", "Lianes"],
     "Faire une statue, la copier avec FAWE (//copy, //paste) puis la retourner (//rotate 180) pour l'autre côté. Ajouter des lianes au hasard."),
    (1, "", "La Grande Porte", "Façade 50 × 40 blocs · arche 17 × 24 · deux tours de 19 de large et 52 de haut",
     "La porte de la prison : briques de pierre, herse de fer, arc de runes bleues. Sur le parvis, le podium du classement (/classement). À gauche, le passage vers la Cour des Caisses.",
     ["Herse en barreaux de fer", "Arc de runes (lanternes des âmes)", "Bannières rouges, fenêtres en ogive", "Gardes sur le chemin de ronde", "Podium : or, fer, cuivre"],
     ["Briques de pierre (+ moussues)", "Pierre noire polie (tours)", "Lanterne des âmes", "Barreaux de fer", "Bannière rouge"],
     "L'arc de runes alterne 2 blocs lumineux et 1 bloc sombre : c'est ce rythme qui fait « runes ». Les 3 joueurs du podium peuvent être des PNJ mis à jour par /classement."),
    (15, "", "La Cour des Caisses", "Place ronde de 52 blocs de large · posée à la couche 46, à côté du parvis",
     "La place de /warp caisses. Cinq autels en demi-cercle, chacun avec sa couleur : vote, vote party, rang, prestige et cosmétique. Au milieu, une grande clé d'or.",
     ["5 autels : la caisse + 4 piliers lumineux", "Un cristal qui flotte au-dessus", "Colonnade ouverte vers le parvis", "La grande clé d'or au centre", "Un pont de 12 blocs vers le parvis"],
     ["Pierre noire polie", "Tuiles d'ardoise des abîmes", "Coffre (ou bloc du pack)", "Bloc d'or (clé)", "Lumières : vert, violet, or, rouge, bleu"],
     "Une couleur par caisse, la même que celle de sa clé : les enfants reconnaissent la bonne caisse sans lire. Seule la caisse cosmétique s'achète (rien de payant ne rend plus fort)."),
    (5, "", "La route en lacets", "7 blocs de large · environ 600 blocs de long · de la couche 47 à la couche 111",
     "Une route pavée qui grimpe en zigzag sur la montagne, de la Grande Porte jusqu'à la citadelle. Bordée de murets et de lampadaires.",
     ["8 lacets taillés dans la pente", "Murets de chaque côté", "Lampadaire tous les 40 blocs", "Murs de soutien dans les virages", "Vue sur les cellules et les cages"],
     ["Pavé, gravier", "Briques de pierre", "Chêne noir + lanterne", "Mousse, herbe"],
     "Pente douce (environ 1 bloc de montée pour 10 de route) : on ne doit jamais avoir à sauter. Mettre des dalles ou des escaliers aux endroits plus raides."),
    (6, "", "Les cages et les Cellules", "6 bâtiments de cellules (21 × 56 blocs) · 9 cages suspendues sur la falaise ouest",
     "Sur la falaise ouest, le quartier des cellules, accroché à la roche, avec ses fenêtres éclairées. Plus au sud, des cages pendent à de longues chaînes au-dessus de l'eau.",
     ["Cellules sur 7 étages, balcons", "Cages rondes à toit pointu", "Poutres plantées dans la roche", "Une lanterne et un prisonnier par cage", "Cascades"],
     ["Briques de pierre", "Planches + chêne noir", "Barreaux de fer, chaînes", "Lanternes", "Eau"],
     "Les cellules du jeu (/cellule) sont dans un monde à part : ici, c'est le décor. Les cages peuvent cacher des récompenses ou des petits parcours."),
    (4, "", "La Citadelle du Directeur Corindon", "Enceinte de 80 blocs · 8 tours · donjon 36 × 32 · flèche jusqu'à la couche 288",
     "La maison du Directeur, tout en haut du piton. C'est là qu'on passe son prestige. Une enceinte à huit tours, un donjon aux fenêtres bleues, une très haute flèche avec un cristal rouge.",
     ["8 tours rondes à toit pointu", "Donjon + 4 tours d'angle", "Tour centrale + flèche dorée", "Fenêtres en ogive (âmes)", "2 ponts suspendus avec cages"],
     ["Pierre noire polie", "Pierre noire", "Lanterne des âmes", "Bloc d'or (flèche)", "Bloc rouge lumineux"],
     "La flèche monte à la couche 288 (la limite est 320). Garder les fenêtres bleues sur toutes les faces : la citadelle doit briller de partout la nuit."),
    (9, "", "La Fosse : mines A à D", "4 mines de 20 × 20 · 15 de profondeur · plateau ouest, près de la Grande Porte",
     "Les premières mines, pour les nouveaux. Une vieille mine en bois : rebord en planches, muret en épicéa, wagonnets pleins de charbon et un échafaudage. Lumière orange.",
     ["Une arche par mine avec sa lettre", "Wagonnets, tonneaux, échafaudage", "Torches sur le muret", "Des trous déjà creusés dans la fosse", "Une rue avec lampadaires entre les rangées"],
     ["A : roche + charbon", "B : andésite + charbon", "C : diorite + charbon + cuivre", "D : granite + cuivre + fer", "Décor : planches, épicéa, chemin"],
     "Toutes les mines ont la même forme : la fosse, 3 blocs de rebord, un muret ouvert au sud, une arche avec la lettre. Seul le décor change d'une zone à l'autre."),
    (10, "", "Les Galeries : mines E à H", "4 mines de 25 × 25 · 18 de profondeur · plateau ouest",
     "On descend plus profond. Des cadres en bois passent au-dessus de chaque fosse, comme dans une galerie, avec des lanternes qui pendent. Lumière dorée.",
     ["Cadres de bois tous les 8 blocs", "Lanternes au bout de chaînes", "Tas de gravier et de minerai", "Rebord en briques de pierre", "Lettre dorée sur l'arche"],
     ["E : tuf + cuivre + fer", "F : calcite + fer + lapis", "G : spéléothème + fer + or", "H : ardoise des abîmes + lapis + or", "Décor : chêne noir, gravier"],
     "Les cadres de bois sont assez hauts (9 blocs) pour ne pas gêner les joueurs qui sautent dans la mine."),
    (11, "", "La Carrière : mines I à M", "5 mines de 30 × 30 · 20 de profondeur · plateau ouest, vers la citadelle",
     "Une carrière à ciel ouvert. Une grue en bois passe au-dessus de chaque fosse avec un bloc qui pend. Des blocs taillés sont empilés autour. Lumière bleue.",
     ["Une grue de 27 blocs par mine", "Un bloc de grès au bout de la chaîne", "Piles de blocs taillés", "Rebord en pierre taillée", "Lettre bleue (2 fois plus grande)"],
     ["I : grès + or + redstone", "J : grès rouge + redstone + or", "K : terre cuite + redstone + lapis", "L : pierres moussues + or + diamant", "M : briques + diamant + redstone"],
     "À partir de I, la lettre est 2 fois plus grande : les grandes mines se voient de loin."),
    (12, "", "La Fournaise : mines N à Q", "4 mines de 32 × 32 · 22 de profondeur · plateau est, près de la porte",
     "On passe de l'autre côté du canyon, dans le feu. Un fossé de magma entoure chaque mine, deux cheminées crachent du feu, une forge fume près de l'entrée.",
     ["Fossé de magma autour de la fosse", "2 cheminées de 20 blocs avec du feu", "Une forge et une enclume", "Rebord en pierre noire", "Lumière orange"],
     ["N : netherrack + quartz + or", "O : basalte + quartz + diamant", "P : pierre noire + quartz + diamant", "Q : magma + diamant + débris", "Décor : pierre noire, magma"],
     "Le magma brûle les pieds : le mettre sous une dalle de verre, ou le garder hors du chemin des joueurs (comme ici, il s'arrête devant l'entrée)."),
    (13, "", "Le Cœur rouge : mines R à V", "5 mines de 35 × 35 · 24 de profondeur · plateau est",
     "Le cœur de la prison, là où pousse l'émeraude. Des cristaux rouges sortent du sol tout autour des mines, et des obélisques d'obsidienne gardent les coins.",
     ["Cristaux rouges lumineux", "Obélisques d'obsidienne", "Rebord en obsidienne", "Lettre rouge sur fond noir", "La nuit, tout brille en rouge"],
     ["R : terre cuite rouge + émeraude", "S : briques du Nether rouges", "T : verrues du Nether + émeraude", "U : obsidienne + débris", "V : obsidienne pleureuse"],
     "C'est la seule zone de mines rouge : le rouge reste rare dans la prison, il veut dire « émeraude rouge »."),
    (14, "", "La Veine royale : mines W à Z", "4 mines de 40 × 40 · 25 de profondeur · plateau est, juste sous la citadelle",
     "Les dernières mines, les plus riches, au pied de la citadelle. Des colonnes de quartz à chapiteau d'or, des bannières et des grappes d'améthyste.",
     ["Colonnes de quartz + or", "Bannières sur les arches", "Grappes d'améthyste lumineuses", "Rebord en or", "Lettre dorée sur fond violet"],
     ["W : pierre de l'End + or", "X : purpur + or + diamant", "Y : quartz + diamant + émeraude", "Z : améthyste + émeraude + diamant", "Décor : quartz, or, purpur"],
     "La plus belle zone doit se mériter : elle se voit depuis la route en lacets, pour donner envie aux joueurs qui débutent."),
    (17, "", "L'Arène PvP", "64 blocs de large · 5 rangées de gradins · 4 tours · la mine PvP au milieu",
     "La mine PvP (/pvp), au bout de la falaise est. Au milieu, une mine où l'on se bat. Autour, des gradins pour regarder, et quatre tours avec des bannières.",
     ["La mine PvP au centre", "Bordure rouge = zone de combat", "Gradins de spectateurs", "4 tours à feu", "Bannières rouges"],
     ["Pierre noire polie", "Tuiles d'ardoise des abîmes", "Briques du Nether rouges", "Mine : roche, charbon, fer"],
     "Dans prison.yml, la mine PvP fait 30 × 30 × 15. Les gradins sont hors de la zone PvP : on peut regarder sans risque."),
]

PALETTE = [
    ("Pierre noire polie (briques)", (58, 52, 64)), ("Pierre noire", (45, 41, 50)), ("Tuiles d'ardoise des abîmes", (63, 61, 70)),
    ("Briques de pierre", (122, 122, 122)), ("Briques de pierre moussues", (104, 118, 84)), ("Pierre / andésite / tuf", (128, 126, 120)),
    ("Cuivre oxydé", (79, 138, 119)), ("Cuivre exposé", (110, 138, 106)), ("Rouille (terre cuite)", (123, 74, 46)),
    ("Lanterne des âmes", (89, 216, 255)), ("Lanterne / bougie", (255, 210, 122)), ("Émeraude rouge (pack)", (255, 59, 78)),
    ("Bloc d'or", (201, 166, 58)), ("Bannière rouge", (142, 27, 27)), ("Mousse / lianes", (93, 123, 46)), ("Chêne noir", (58, 42, 24)),
]


def lignes(d, texte, font, larg):
    out, cur = [], ""
    for m in texte.split():
        e = (cur + " " + m).strip()
        if d.textlength(e, font=font) <= larg: cur = e
        else: out.append(cur); cur = m
    if cur: out.append(cur)
    return out


def paragraphe(d, x, y, texte, font, larg, couleur, inter=33):
    for i, l in enumerate(lignes(d, texte, font, larg)):
        d.text((x, y + i * inter), l, font=font, fill=couleur)
    return y + len(lignes(d, texte, font, larg)) * inter


def pied(d, n, total):
    d.text((60, IH + BANDE - 38), f"Blockoxia · la Prison « Les Mines Rouges » · rendu de principe pour l'équipe build · {n}/{total}", font=PETIT, fill=MUET)


TOTAL = len(ZONES) + 2
pages = []

# couverture
img = ImageEnhance.Brightness(Image.open(R / "v2_2.png").convert("RGB")).enhance(0.5)
p = Image.new("RGB", (W, IH + BANDE), FOND); p.paste(img, (0, 0)); d = ImageDraw.Draw(p)
gros = f("georgiab.ttf", 130)
d.text((90, 330), "Les Mines", font=gros, fill=ENCRE)
d.text((90 + d.textlength("Les Mines ", font=gros), 330), "Rouges", font=gros, fill=ROUGE)
d.text((96, 500), "La Prison de Blockoxia : le plan du décor", font=f("georgia.ttf", 46), fill=ENCRE)
d.text((96, 570), "Version 3 · 26 mines, toutes les zones · environ 520 × 780 blocs", font=SOUS, fill=MUET)
y = IH + 40
d.text((60, y), "Ce qu'il y a dans ce document", font=f("georgiab.ttf", 36), fill=OR)
items = [z[2] for z in ZONES] + ["Palette et ambiance"]
for i, t in enumerate(items):
    col, row = i % 3, i // 3
    d.text((60 + col * 620, y + 66 + row * 44), f"{i + 1:>2}.  {t}", font=TXT, fill=ENCRE)
pied(d, 1, TOTAL); pages.append(p)

# une page par zone
for k, (vue, num, titre, dims, idee, cles, blocs, astuce) in enumerate(ZONES, start=2):
    num = str(k - 1)
    img = Image.open(R / f"v2_{vue}.png").convert("RGB").resize((W, IH))
    p = Image.new("RGB", (W, IH + BANDE), FOND); p.paste(img, (0, 0)); d = ImageDraw.Draw(p)
    # le numero et le titre en haut a gauche, sur un cartouche
    lt = d.textlength(titre, font=TITRE)
    d.rounded_rectangle([40, 36, 40 + 110 + lt + 40, 126], 16, fill=(10, 14, 22))
    d.ellipse([56, 50, 118, 112], fill=ROUGE); d.text((87, 81), num, font=f("georgiab.ttf", 38), fill=ENCRE, anchor="mm")
    d.text((136, 81), titre, font=TITRE, fill=ENCRE, anchor="lm")
    # la bande : dimensions puis 4 colonnes
    d.rectangle([0, IH, W, IH + 58], fill=CARTE)
    d.text((60, IH + 29), "DIMENSIONS", font=ETQ, fill=BLEU, anchor="lm")
    d.text((60 + d.textlength("DIMENSIONS", font=ETQ) + 24, IH + 29), dims, font=TXT, fill=ENCRE, anchor="lm")
    cols = [(60, 520, "L'IDÉE"), (620, 400, "ÉLÉMENTS CLÉS"), (1060, 420, "BLOCS"), (1520, 360, "ASTUCE")]
    yb = IH + 86
    for x, larg, nom in cols:
        d.text((x, yb), nom, font=ETQ, fill=OR if nom != "ASTUCE" else ROUGE)
        d.line([x, yb + 32, x + 60, yb + 32], fill=OR if nom != "ASTUCE" else ROUGE, width=3)
    paragraphe(d, 60, yb + 46, idee, TXT, 520, ENCRE)
    yy = yb + 46
    for c in cles:
        yy = paragraphe(d, 620, yy, "• " + c, TXT, 400, ENCRE, 31) + 2
    yy = yb + 46
    for b in blocs:
        yy = paragraphe(d, 1060, yy, "▪ " + b, TXT, 420, ENCRE, 31) + 2
    paragraphe(d, 1520, yb + 46, astuce, PETIT, 360, MUET, 28)
    pied(d, k, TOTAL); pages.append(p)

# palette et ambiance
p = Image.new("RGB", (W, IH + BANDE), FOND); d = ImageDraw.Draw(p)
d.text((60, 50), "Palette et ambiance", font=TITRE, fill=ENCRE)
d.text((60, 125), "Les blocs principaux et les trois lumières qui font l'ambiance : bleu (âmes), orange (lanternes), rouge (émeraude rouge).", font=TXT, fill=MUET)
for i, (nom, c) in enumerate(PALETTE):
    col, row = i % 4, i // 4
    x, y = 60 + col * 460, 200 + row * 130
    d.rounded_rectangle([x, y, x + 96, y + 96], 10, fill=c, outline=(60, 70, 86), width=2)
    for j in range(0, 96, 12):  # un petit grain facon texture Minecraft
        for i2 in range(0, 96, 12):
            if (i2 * 7 + j * 13 + i) % 5 == 0:
                d.rectangle([x + i2, y + j, x + i2 + 11, y + j + 11], fill=tuple(max(0, v - 18) for v in c))
    paragraphe(d, x + 116, y + 18, nom, TXT, 320, ENCRE)
y = 760
d.text((60, y), "Les ambiances", font=f("georgiab.ttf", 36), fill=OR)
amb = [("Le jour : crépuscule", "Ciel orange, brume rose au ras de l'eau. C'est l'heure de l'arrivée sur l'île."),
       ("La nuit : bleu et lune", "Les fenêtres de la citadelle et les runes brillent en bleu. Bougies sur le pont."),
       ("Le rouge = l'émeraude rouge", "Seuls le spawn, le cristal de la flèche et la zone du Cœur rouge sont rouges : on garde le rouge rare.")]
for i, (t, s) in enumerate(amb):
    x = 60 + i * 610
    d.rounded_rectangle([x, y + 60, x + 580, y + 260], 14, fill=CARTE)
    d.text((x + 24, y + 80), t, font=f("georgiab.ttf", 30), fill=ENCRE)
    paragraphe(d, x + 24, y + 130, s, TXT, 530, MUET)
for i, v in enumerate([0, 2, 4]):
    th = Image.open(R / f"v2_{v}.png").convert("RGB").resize((580, 326))
    p.paste(th, (60 + i * 610, 1090))
pied(d, TOTAL, TOTAL); pages.append(p)

pages[0].save(OUT, "PDF", save_all=True, append_images=pages[1:], resolution=150, quality=90)
for i in (0, 1, 14, 18):
    pages[i].resize((960, 775)).save(R / f"apercu2_{i}.png")
print("ok", OUT, OUT.stat().st_size // 1024, "Ko,", len(pages), "pages")
