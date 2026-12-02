"""La CARTE du hub lue dans une sauvegarde (lecture seule) : le tableau des blocs (hubrender/hub.npy + hub.names.txt)
et une vue de dessus quadrillee tous les 20 blocs (hubrender/carte_hub.png), pour placer les chantiers (panneau,
chaines, ponts en bois du 02/12).
Usage : python carte_hub.py <dossier region de la sauvegarde>"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import anvil
from vue_hub import topview

HERE = Path(__file__).parent
OUT = HERE.parent / "hubrender"
X0, X1, Z0, Z1, Y0, Y1 = -260, 240, -230, 270, 0, 220

if __name__ == "__main__":
    ids, names = anvil.load_box(sys.argv[1], X0, X1, Z0, Z1, Y0, Y1)
    np.save(OUT / "hub.npy", ids)
    (OUT / "hub.names.txt").write_text("\n".join(names), encoding="utf-8")
    img = Image.fromarray(topview(ids, names)[0]).resize(((X1 - X0) * 3, (Z1 - Z0) * 3), Image.NEAREST)
    d = ImageDraw.Draw(img)
    font = ImageFont.truetype(r"C:\Windows\Fonts\segoeuib.ttf", 14)
    for x in range(X0 - X0 % 20 + 20, X1, 20):
        d.line([((x - X0) * 3, 0), ((x - X0) * 3, img.height)], fill=(255, 0, 0) if x == 0 else (90, 90, 90), width=1)
        d.text(((x - X0) * 3 + 2, 2), str(x), font=font, fill=(255, 60, 60))
    for z in range(Z0 - Z0 % 20 + 20, Z1, 20):
        d.line([(0, (z - Z0) * 3), (img.width, (z - Z0) * 3)], fill=(255, 0, 0) if z == 0 else (90, 90, 90), width=1)
        d.text((2, (z - Z0) * 3 + 2), str(z), font=font, fill=(255, 60, 60))
    img.save(OUT / "carte_hub.png")
    print(ids.shape, len(names), "blocs differents")
