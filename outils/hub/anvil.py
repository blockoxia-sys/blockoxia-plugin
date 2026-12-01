"""Lit le VRAI monde (fichiers region .mca, format 26.x) dans une boite : renvoie les blocs en tableau numpy [y, z, x] et la
liste des noms. Lecture seule. Usage en module : load_box(dossier_region, x0, x1, z0, z1, y0, y1)."""
import struct
import zlib
from pathlib import Path

import numpy as np

import nbt_schem as ns


def _chunk(raw):
    r = ns.R(raw)
    t = r.u("b")
    r.take(r.u("H"))
    return ns.payload(r, t)


def _name(entry):
    if isinstance(entry, dict) and set(entry) == {""}:  # 26.x : liste mixte, chaque element enveloppe sous la cle ""
        entry = entry[""]
    if isinstance(entry, str):  # 26.x : un bloc sans proprietes est range comme un simple texte
        return entry
    props = entry.get("Properties") or entry.get("properties")   # 26.x : "id" et "properties" en minuscules
    base = entry.get("Name") or entry["id"]
    if props:
        return base + "[" + ",".join("%s=%s" % (k, props[k]) for k in sorted(props)) + "]"
    return base


def load_box(region_dir, x0, x1, z0, z1, y0, y1):
    W, L, H = x1 - x0 + 1, z1 - z0 + 1, y1 - y0 + 1
    ids = np.zeros((H, L, W), dtype=np.int32)          # 0 = air
    names = ["minecraft:air"]
    index = {"minecraft:air": 0}
    for cx in range(x0 >> 4, (x1 >> 4) + 1):
        for cz in range(z0 >> 4, (z1 >> 4) + 1):
            path = Path(region_dir) / ("r.%d.%d.mca" % (cx >> 5, cz >> 5))
            if not path.exists():
                continue
            with open(path, "rb") as f:
                head = f.read(4096)
                loc = struct.unpack(">I", head[4 * ((cx & 31) + 32 * (cz & 31)): 4 * ((cx & 31) + 32 * (cz & 31)) + 4])[0]
                if not loc:
                    continue
                f.seek((loc >> 8) * 4096)
                length, comp = struct.unpack(">IB", f.read(5))
                data = f.read(length - 1)
            data = zlib.decompress(data) if comp == 2 else data
            root = _chunk(data)
            for sec in root.get("sections", []):
                sy = sec["Y"]
                if sy * 16 + 15 < y0 or sy * 16 > y1 or "block_states" not in sec:
                    continue
                bs = sec["block_states"]
                for e in bs["palette"]:
                    n = _name(e)
                    if n not in index:
                        index[n] = len(names)
                        names.append(n)
                pal = np.array([index[_name(e)] for e in bs["palette"]], dtype=np.int32)
                if "data" not in bs:
                    vals = np.zeros(4096, dtype=np.int64)
                else:
                    longs = np.asarray(bs["data"], dtype=np.int64).view(np.uint64)
                    bits = max(4, int(np.ceil(np.log2(len(pal)))))
                    per = 64 // bits
                    i = np.arange(4096)
                    vals = ((longs[i // per] >> ((i % per) * bits).astype(np.uint64)) & np.uint64((1 << bits) - 1)).astype(np.int64)
                block = pal[vals].reshape(16, 16, 16)           # [y, z, x] dans la section
                for ly in range(16):
                    y = sy * 16 + ly
                    if y < y0 or y > y1:
                        continue
                    zs, xs = cz * 16, cx * 16
                    za, zb = max(z0, zs), min(z1, zs + 15)
                    xa, xb = max(x0, xs), min(x1, xs + 15)
                    if za > zb or xa > xb:
                        continue
                    ids[y - y0, za - z0:zb - z0 + 1, xa - x0:xb - x0 + 1] = block[ly, za - zs:zb - zs + 1, xa - xs:xb - xs + 1]
    return ids, names
