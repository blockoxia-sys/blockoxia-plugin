# La Prison : à quoi elle sert

1er décembre 2026 · idée de Meox, à valider avec Mathéo.

## L'idée (IMPORTANT)

La Prison sert à **récolter des minerais et des émeraudes** (rouges avec notre pack).
L'émeraude est le cœur du mode : le joueur la gagne en minant, puis il la **vend** ou la **dépense** :

- des **enchantements** ;
- des **potions** ;
- des **cosmétiques** ;
- et d'autres choses à trouver.

La boucle : miner → émeraudes → acheter (une pioche enchantée mine plus vite) → monter de rang → prestige.

## Règles de Mojang (ça passe si on les tient)

- Émeraudes **gagnées en jouant** → enchantements, potions : OK.
- **Jamais** d'émeraudes contre des euros ou contre des gemmes. **Jamais** de gemmes contre des émeraudes.
- Les gemmes (payées en vrai argent) n'achètent **que** du cosmétique.

## Problème à régler avant de coder

Les **gemmes** (payées) s'affichent déjà avec l'icône de l'**émeraude rouge** (`GemsModule.GLYPH`, `construire_pack.py`).
Si l'émeraude de la Prison est rouge aussi, les joueurs (souvent des enfants) vont confondre les deux monnaies :
« j'achète des émeraudes sur le site pour avoir des enchantements ». C'est exactement ce que Mojang interdit.
Proposition : donner une autre icône aux gemmes (par exemple une gemme violette, leur couleur dans le texte).

## Le sac à dos (pour l'Excel de Mathéo)

**Interdit : le vendre en vrai argent** (euros ou gemmes), même à 1 €. Un sac plus grand = on mine plus longtemps
avant d'aller vendre = on gagne plus vite. Ça rend plus fort, donc Mojang l'interdit (et peut bloquer le serveur).

Le système proposé :

- **Le sac s'achète en émeraudes** (gagnées en minant), par niveaux. Le niveau 1 coûte presque rien : tout le monde
  l'achète dans sa première heure. Les niveaux suivants coûtent de plus en plus cher : ça retire des émeraudes du jeu.
- **Le moment clé** : « Sac plein ! » avec un son et un petit effet. Le joueur a envie du niveau suivant.
- **Ce qui se paie en vrai argent, c'est son LOOK** : des sacs à dos en 3D sur le dos (modélisés comme le chapeau et
  la couronne), à 1 à 3 € en gemmes. Comme les sacs à dos de Fortnite : du pur cosmétique, et ça se vend très bien.
- Dans l'Excel : le prix de chaque niveau en **minutes de minage** (gain réel par minute × minutes), pas au hasard.

Option B : le sac se débloque en montant de rang (au lieu d'être acheté en émeraudes). Les looks restent payants.

## Les « skip » de temps (idée de Meox, comme Clash of Clans)

L'achat réflexe à petit prix (« oh, que 4 émeraudes, j'achète ») : oui, mais **payé en émeraudes gagnées en jeu**,
jamais en gemmes ni en euros (sur Minecraft, vendre de la progression est interdit, contrairement à Roblox).
Exemple : « Ta mine se recharge dans 3:00. Recharger maintenant : 4 émeraudes. »
Le même réflexe en vrai argent marche sur les cosmétiques pas chers (petits packs de gemmes).

## À décider à deux

1. L'émeraude : un **vrai objet** dans l'inventaire (comme dans la proposition Survie) ou un **compteur** ?
2. **Une seule économie** Prison + Survie, ou une par mode ? Avec Multiverse, chaque mode a son inventaire : un objet ne passe pas d'un mode à l'autre.
3. « Vendre » les émeraudes : au marchand (contre quoi ?) ou entre joueurs ?
