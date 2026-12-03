"""Evalue une proposition de deplacement des iles : contacts (3D) entre chaque paire, et avec le reste du hub."""
import json, sys
import numpy as np
import vue_spawn as vs

ids = np.load(vs.R / "hubL.npy")
names = (vs.R / "hubL.names.txt").read_text(encoding="utf-8").split("\n")
base = [vs.short(n) for n in names]
see = np.array([b not in vs.SEE_THROUGH and b not in vs.CLOUD for b in base])
moves = json.loads(sys.argv[1])
masks = {k: vs.island_mask(ids, names, k) for k in moves}
static = see[ids].copy()
for m in masks.values():
    static &= ~m
static[:20] = False


def shifted(m, d):
    out = np.zeros_like(m)
    y, z, x = np.nonzero(m)
    ny, nz, nx = y + d[1], z + d[2], x + d[0]
    ok = (ny >= 0) & (ny < m.shape[0]) & (nz >= 0) & (nz < m.shape[1]) & (nx >= 0) & (nx < m.shape[2])
    out[ny[ok], nz[ok], nx[ok]] = True
    return out


def grow(m, r):
    """Le masque grossi de r blocs a l'horizontale (pour mesurer un ecart minimum)."""
    out = m.copy()
    for dz in range(-r, r + 1):
        for dx in range(-r, r + 1):
            if dx * dx + dz * dz <= r * r:
                out |= np.roll(np.roll(m, dz, 1), dx, 2)
    return out


S = {k: shifted(m, moves[k]) for k, m in masks.items()}
GAP = int(sys.argv[2]) if len(sys.argv) > 2 else 6
for k, m in S.items():
    g = grow(m, GAP)
    print("%-10s reste du hub : %5d contacts (< %d blocs)" % (k, int((g & static).sum()), GAP), end="")
    for k2, m2 in S.items():
        if k2 > k:
            c = int((g & m2).sum())
            if c:
                print(" | avec %s : %d" % (k2, c), end="")
    print()
