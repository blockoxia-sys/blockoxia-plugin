"""Rend plusieurs propositions de deplacement des iles (vue du spawn) : hubrender/vue_spawn_<nom>.png + planche."""
import json, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont
import vue_spawn as vs

ids = np.load(vs.R / "hubL.npy")
names = (vs.R / "hubL.names.txt").read_text(encoding="utf-8").split("\n")
VAR = json.loads(open(sys.argv[1], encoding="utf-8").read())
shots = [("actuel", vs.render(ids, names))]
for nom, moves in VAR.items():
    new, ov = vs.move(ids, names, moves)
    print(nom, ov)
    shots.append((nom, vs.render(new, names)))
f = ImageFont.truetype(r"C:\Windows\Fonts\segoeuib.ttf", 22)
sheet = Image.new("RGB", (860, 366 * len(shots)), (20, 20, 26))
for i, (nom, im) in enumerate(shots):
    sheet.paste(im, (0, i * 366))
    ImageDraw.Draw(sheet).text((10, i * 366 + 6), nom, font=f, fill=(255, 230, 80), stroke_width=2, stroke_fill=(0, 0, 0))
sheet.save(vs.R / "vue_spawn_variantes.png")
