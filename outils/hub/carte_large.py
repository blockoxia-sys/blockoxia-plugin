"""La carte du hub en PLUS LARGE (x -340..320) pour les iles du bord (village, ile chinoise) : hubrender/hubL.npy (int16)."""
import sys
import numpy as np
import anvil
from pathlib import Path
OUT = Path(__file__).parent.parent / "hubrender"
X0, X1, Z0, Z1, Y0, Y1 = -340, 320, -230, 270, 0, 230
ids, names = anvil.load_box(sys.argv[1], X0, X1, Z0, Z1, Y0, Y1)
np.save(OUT / "hubL.npy", ids.astype(np.int16))
(OUT / "hubL.names.txt").write_text("\n".join(names), encoding="utf-8")
print(ids.shape, len(names))
