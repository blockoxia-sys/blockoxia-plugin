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

## À décider à deux

1. L'émeraude : un **vrai objet** dans l'inventaire (comme dans la proposition Survie) ou un **compteur** ?
2. **Une seule économie** Prison + Survie, ou une par mode ? Avec Multiverse, chaque mode a son inventaire : un objet ne passe pas d'un mode à l'autre.
3. « Vendre » les émeraudes : au marchand (contre quoi ?) ou entre joueurs ?
