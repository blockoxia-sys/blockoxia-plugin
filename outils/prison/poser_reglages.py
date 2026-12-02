"""Pose les reglages de la nouvelle carte dans un serveur ARRETE : mines, AFK, caisses, Corindon, spawn (les warps : HuskHomes)."""
import json
import re
import shutil
import sys
from pathlib import Path

C = Path(sys.argv[1])            # dossier carte/ (sortie de faire_carte.py)
D = Path(sys.argv[2])            # dossier du serveur de test
P = D / "plugins" / "Blockoxia"
for f in ("prison-mines.yml", "prison-afk.yml", "prison-caisses.yml", "prison-pnj.yml"):
    shutil.copy(C / f, P / f)
info = json.loads((C / "warps-prison.json").read_text(encoding="utf8"))

# les warps sont ceux de HuskHomes (/setwarp en jeu) : on affiche seulement ou les poser
for nom, (x, y, z, yaw, pitch) in info["warps"].items():
    print(f"warp {nom} (HuskHomes, /setwarp {nom}) : x {x}, y {y}, z {z}, yaw {yaw}")

# Multiverse : le spawn du monde prison = devant la rosace du spawn, tourne vers le pont
mv = D / "plugins" / "Multiverse-Core" / "worlds.yml"
t = mv.read_text(encoding="utf8")
i = t.index("minecraft:prison:")
j = t.find("\nminecraft:", i + 5)
j = len(t) if j < 0 else j
x, y, z, yaw, pitch = info["spawn"]
bloc = re.sub(r"spawn-location:\n(    .*\n)+",
              f"spawn-location:\n    ==: MVSpawnLocation\n    x: {x}\n    y: {y}\n    z: {z}\n    pitch: {pitch}\n    yaw: {yaw}\n",
              t[i:j] + "\n", count=1)
bloc = bloc.replace("adjust-spawn: true", "adjust-spawn: false")
mv.write_text(t[:i] + bloc.rstrip("\n") + t[j:], encoding="utf8")
print("ok", info["spawn"], list(info["warps"]))
