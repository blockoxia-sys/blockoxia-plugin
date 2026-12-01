"""Verifie qu'un chantier du hub est bien pose : relit une SAUVEGARDE faite apres la pose et compare chaque bloc ecrit
par les fonctions part_N du datapack (les reglages par defaut d'un bloc ne comptent pas : le monde ne les ecrit pas).
Usage : python verifier_datapack.py <dossier du datapack> <dossier region de la sauvegarde d'apres>"""
import re
import sys
from collections import Counter
from pathlib import Path

import anvil

PACK, REGION = Path(sys.argv[1]), sys.argv[2]
cmds = []
for f in sorted(PACK.rglob("part_*.mcfunction")):
    for line in f.read_text(encoding="utf-8").splitlines():
        m = re.match(r"setblock (-?\d+) (-?\d+) (-?\d+) (\S+)", line)
        if m:
            cmds.append((int(m[1]), int(m[2]), int(m[3]), m[4]))
xs, ys, zs = [c[0] for c in cmds], [c[1] for c in cmds], [c[2] for c in cmds]
x0, z0, y0 = min(xs), min(zs), min(ys)
ids, names = anvil.load_box(REGION, x0, max(xs), z0, max(zs), y0, max(ys))


def same(a, b):
    return a.split("[")[0] == b.split("[")[0] and (a == b or "[" not in a or "[" not in b)


bad = [(x, y, z, want, names[ids[y - y0, z - z0, x - x0]]) for x, y, z, want in cmds
       if not same(want, names[ids[y - y0, z - z0, x - x0]])]
print("%s : %d blocs, %d bien poses" % (PACK.name, len(cmds), len(cmds) - len(bad)))
print(Counter((w.split("[")[0], r.split("[")[0]) for _, _, _, w, r in bad).most_common(6))
