"""Lit un .schem (Sponge v2 / v3, NBT gzip) sans dependance : dimensions, palette, blocs en tableau numpy [y, z, x]."""
import gzip
import struct

import numpy as np


class R:
    def __init__(self, b):
        self.b, self.i = b, 0

    def take(self, n):
        v = self.b[self.i:self.i + n]
        self.i += n
        return v

    def u(self, fmt):
        n = struct.calcsize(fmt)
        return struct.unpack(">" + fmt, self.take(n))[0]


def payload(r, t):
    if t == 1: return r.u("b")
    if t == 2: return r.u("h")
    if t == 3: return r.u("i")
    if t == 4: return r.u("q")
    if t == 5: return r.u("f")
    if t == 6: return r.u("d")
    if t == 7:
        n = r.u("i")
        return np.frombuffer(r.take(n), dtype=np.int8)
    if t == 8:
        n = r.u("H")
        return r.take(n).decode("utf-8", "replace")
    if t == 9:
        et, n = r.u("b"), r.u("i")
        return [payload(r, et) for _ in range(n)]
    if t == 10:
        out = {}
        while True:
            tt = r.u("b")
            if tt == 0:
                return out
            name = r.take(r.u("H")).decode("utf-8", "replace")
            out[name] = payload(r, tt)
    if t == 11:
        n = r.u("i")
        return np.frombuffer(r.take(4 * n), dtype=">i4")
    if t == 12:
        n = r.u("i")
        return np.frombuffer(r.take(8 * n), dtype=">i8")
    raise ValueError("tag inconnu %d" % t)


def read_nbt(path):
    data = open(path, "rb").read()
    if data[:2] == b"\x1f\x8b":
        data = gzip.decompress(data)
    r = R(data)
    t = r.u("b")
    r.take(r.u("H"))
    return payload(r, t)


def varints(buf, count):
    b = buf.view(np.uint8).astype(np.int64)
    if b.max() < 128:
        return b[:count].astype(np.int32)
    ends = np.flatnonzero(b < 128)[:count]
    b = b[:ends[-1] + 1]
    starts = np.r_[0, ends[:-1] + 1]
    group = np.repeat(np.arange(len(ends)), ends - starts + 1)
    k = np.arange(len(b)) - starts[group]
    return np.bincount(group, weights=((b & 0x7F) << (7 * k)).astype(np.float64)).astype(np.int32)


def load(path):
    root = read_nbt(path)
    if "Schematic" in root:
        root = root["Schematic"]
    W, H, L = root["Width"] & 0xFFFF, root["Height"] & 0xFFFF, root["Length"] & 0xFFFF
    if "Blocks" in root:  # v3
        pal, data = root["Blocks"]["Palette"], root["Blocks"]["Data"]
        version = 3
    else:  # v2
        pal, data = root["Palette"], root["BlockData"]
        version = 2
    names = [None] * (max(pal.values()) + 1)
    for k, v in pal.items():
        names[v] = k
    ids = varints(np.asarray(data), W * H * L).reshape(H, L, W)
    return {"W": W, "H": H, "L": L, "names": names, "ids": ids, "version": version,
            "data_version": root.get("DataVersion"), "offset": root.get("Offset"), "meta": root.get("Metadata")}
