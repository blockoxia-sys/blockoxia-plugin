"""Compile le plugin Blockoxia contre l'API de Paper d'un serveur, et le pose dans son dossier plugins. Le serveur doit
etre ARRETE : on ne remplace pas un plugin charge.

    python build.py          -> le vrai serveur (chez Meox)
    python build.py --dev    -> le serveur de TEST (on essaie toujours la d'abord)

Chacun a ses dossiers sur son PC : ils se reglent dans serveur_local.txt (pas dans git), deux lignes :
    serveur=C:\\...\\Blockoxia_Serveur
    test=C:\\...\\Blockoxia_Dev
Mathéo, qui n'a pas le vrai serveur, met son serveur de test sur les deux lignes.
Le JDK (Eclipse Temurin 25, officiel) est telecharge une fois dans ./jdk, verifie par son empreinte."""
import hashlib
import json
import shutil
import subprocess
import sys
import urllib.request
import zipfile
from pathlib import Path

HERE = Path(__file__).parent


def local_paths():
    """Les dossiers des serveurs sur CE PC (serveur_local.txt), sinon ceux de Meox."""
    paths = {"serveur": r"C:\Users\UTILISATEUR\Documents\PROJETS\Blockoxia_Serveur",
             "test": r"C:\Users\UTILISATEUR\Documents\PROJETS\Blockoxia_Dev"}
    f = HERE / "serveur_local.txt"
    if f.exists():
        for line in f.read_text(encoding="utf-8").splitlines():
            if "=" in line and not line.strip().startswith("#"):
                k, v = line.split("=", 1)
                paths[k.strip()] = v.strip()
    return Path(paths["serveur"]), Path(paths["test"])


SERVER, DEV = local_paths()
# --dev : pose le plugin sur le SERVEUR DE TEST pour l'essayer avant les joueurs (doc de Matheo, E13.7). Ne pas faire
# tourner les deux serveurs en meme temps (memoire du PC).
TARGET = DEV if "--dev" in sys.argv else SERVER
if not (SERVER / "libraries").exists():
    SERVER = DEV  # pas de vrai serveur sur ce PC (Matheo) : on compile contre le serveur de test
if not (TARGET / "plugins").exists():
    sys.exit("Dossier serveur introuvable : %s (regle-le dans serveur_local.txt)" % TARGET)
JDK = HERE / "jdk"
UA = {"User-Agent": "console-minecraft/1.0"}


def get_jdk():
    if (JDK / "bin" / "javac.exe").exists():
        return
    info = json.load(urllib.request.urlopen(urllib.request.Request(
        "https://api.adoptium.net/v3/assets/latest/25/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse", headers=UA)))
    pkg = info[0]["binary"]["package"]
    archive = HERE / "jdk.zip"
    print("telechargement du JDK :", pkg["name"], flush=True)
    with urllib.request.urlopen(urllib.request.Request(pkg["link"], headers=UA), timeout=600) as r, open(archive, "wb") as f:
        shutil.copyfileobj(r, f)
    if hashlib.sha256(archive.read_bytes()).hexdigest() != pkg["checksum"]:
        archive.unlink()
        sys.exit("empreinte du JDK fausse : fichier supprime")
    tmp = HERE / "jdk_tmp"
    shutil.rmtree(tmp, ignore_errors=True)
    with zipfile.ZipFile(archive) as z:
        z.extractall(tmp)
    shutil.move(str(next(p for p in tmp.iterdir() if p.is_dir())), str(JDK))
    shutil.rmtree(tmp, ignore_errors=True)
    archive.unlink()


def build():
    classpath = [str(p) for p in (SERVER / "libraries").rglob("*.jar")]
    classpath += [str(p) for p in (SERVER / "versions").rglob("*.jar")]
    sources = [str(p) for p in (HERE / "src").rglob("*.java")]
    out = HERE / "build"
    shutil.rmtree(out, ignore_errors=True)
    out.mkdir()
    cmd = [str(JDK / "bin" / "javac.exe"), "--release", "25", "-encoding", "UTF-8", "-nowarn", "-cp", ";".join(classpath),
           "-d", str(out)] + sources
    result = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if result.returncode != 0:
        print(result.stdout[-6000:], result.stderr[-6000:])
        sys.exit("la compilation a echoue")
    jar = HERE / "Blockoxia.jar"
    with zipfile.ZipFile(jar, "w", zipfile.ZIP_DEFLATED) as z:
        z.write(HERE / "plugin.yml", "plugin.yml")
        for cls in out.rglob("*.class"):
            z.write(cls, cls.relative_to(out).as_posix())
        # les fichiers poses a cote du code (ex. staff/gobelins_anim.json, les animations des gobelins) : le plugin
        # les lit dans son propre jar, au meme chemin
        for res in (HERE / "src").rglob("*"):
            if res.is_file() and res.suffix != ".java":
                z.write(res, res.relative_to(HERE / "src").as_posix())
    if "--sans-pose" in sys.argv:
        print("plugin compile :", jar)
        return
    shutil.copy2(jar, TARGET / "plugins" / jar.name)
    print("plugin compile et pose :", TARGET / "plugins" / jar.name)


if __name__ == "__main__":
    get_jdk()
    build()
