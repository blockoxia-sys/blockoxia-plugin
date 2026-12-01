"""MET LE VRAI SERVEUR A JOUR DEPUIS GITHUB (Meox, 01/12/2026 : "si Mathéo fait une update, il faut que tout se
synchronise"). La Console Minecraft le lance AVANT chaque demarrage du serveur (reglage "avant_demarrage" de
console.json) : il recupere la derniere version du depot, et si elle a change depuis la derniere pose, il compile et
pose le plugin. Si la compilation echoue, l'ancien plugin reste en place : le serveur demarre quand meme.
Usage a la main : python maj_serveur.py   (le serveur doit etre ARRETE)"""
import subprocess
import sys
from pathlib import Path

sys.stdout.reconfigure(errors="replace")
HERE = Path(__file__).resolve().parent


def run(*cmd):
    r = subprocess.run(cmd, cwd=HERE, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=600)
    return r.returncode, (r.stdout + r.stderr).strip()


code, out = run("git", "pull", "--rebase")
if code != 0:
    print("[maj] Impossible de recuperer la derniere version (on garde celle d'avant) : " + out[-300:])
code, head = run("git", "rev-parse", "--short", "HEAD")
code, subject = run("git", "log", "-1", "--format=%s (%an)")

sys.path.insert(0, str(HERE))
import build  # noqa: E402  (lit serveur_local.txt : le vrai serveur)

marker = build.TARGET / "plugins" / "Blockoxia.version"
if marker.exists() and marker.read_text(encoding="utf-8").strip() == head and "--force" not in sys.argv:
    print("[maj] Plugin deja a jour (" + head + ")")
    sys.exit(0)
print("[maj] Nouvelle version " + head + " : " + subject)
try:
    build.get_jdk()
    build.build()
except SystemExit as e:
    print("[maj] La compilation a echoue : l'ancien plugin reste en place (" + str(e) + ")")
    sys.exit(0)
marker.write_text(head + "\n", encoding="utf-8")
print("[maj] Plugin pose sur le vrai serveur (" + head + ")")
