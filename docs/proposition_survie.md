# Blockoxia — la Survie : proposition à valider

1er décembre 2026 · pour Meox et Mathéo · rien n'est installé ni codé avant votre accord

## 1. Ce qu'il y a aujourd'hui (vérifié sur le serveur)

- **Il y a** : un kit à la première arrivée, un monde de 4000 × 4000 déjà généré, le Nether et l'End, un inventaire à part du hub et du Créatif.
- **Il manque** : la protection des terrains (n'importe qui peut casser ta maison), `/home`, `/tpa`, `/spawn`, de l'argent, un objectif. Après 10 minutes, un joueur ne sait plus quoi faire.
- **Et aucun retour arrière après un saccage** (CoreProtect n'existe pas en 26.3). Son remplaçant, Prism, est prêt à installer.

## 2. L'émotion visée

**Fierté et entraide** : ma base, mon coffre d'émeraudes rouges, ce qu'on a construit à plusieurs. La **peur de tout perdre** casse ça : la protection des terrains passe donc avant tout le reste.

## 3. Les 5 premières minutes d'un nouveau joueur

| Moment | Ce qu'il fait | Ce qu'il reçoit |
| --- | --- | --- |
| 0:00 | Portail SURVIE au hub | Il arrive au spawn de la Survie, un PNJ « Commence ici » |
| 0:30 | Objectif 1 : couper 16 bûches | Son + message + petite récompense |
| 2:00 | Objectif 2 : protéger son terrain (pelle en or donnée dans le kit) | Son terrain est à lui, personne n'y touche |
| 4:00 | Objectif 3 : miner sa première émeraude rouge | Ses premières pièces, `/sethome` expliqué |
| 5:00 | Il a une base protégée, un home et de l'argent | La suite : le marchand et les objectifs du jour |

Les 3 objectifs s'affichent en permanence (barre du haut ou tableau sur le côté) tant qu'ils ne sont pas faits.

## 4. L'argent : deux choix

**A (recommandé) : l'émeraude rouge EST l'argent, un vrai objet.** On la mine (minerai rare), on la fait cuire au four (ton idée), on l'échange entre joueurs, on la dépense chez le marchand du spawn. C'est l'histoire du serveur, comme le paladium chez Paladium. On la voit, on la stocke, on peut se la faire voler : ça crée de l'enjeu.

**B : une monnaie virtuelle (`/money`)**, plus classique, mais sans caractère et invisible.

Dans les deux cas, **les Gemmes de la boutique restent séparées** : elles n'achètent que des cosmétiques (règles de Mojang).

### D'où vient l'argent, où il repart

Les prix se **mesurent** en jeu, ils ne s'inventent pas : jouer 5 min comme un débutant, multiplier par 12 = gain par heure.

| Source (l'argent entre) | Puits (l'argent sort) |
| --- | --- |
| Minerai d'émeraude rouge | Agrandir sa protection de terrain |
| Vente au marchand (blé, bois, objets de monstres), avec une limite par jour | `/home` en plus du premier |
| Objectifs de départ et objectifs du jour | Objets rares du marchand (en quantité limitée) |
| Plus tard : métiers | Petite taxe sur les échanges entre joueurs |

## 5. Les plugins à ajouter (tous existent en 26.3)

| Plugin | Rôle |
| --- | --- |
| **GriefPrevention** 16.18.8 | Protection des terrains à la pelle en or ; la surface grandit avec le temps de jeu |
| **HuskHomes** 4.11.1 | `/home`, `/sethome`, `/tpa`, `/spawn` |
| **Prism** 4.5 (+ NBT-API) | Qui a cassé quoi, et retour arrière après un saccage |

Les objectifs de départ, le marchand et l'émeraude-monnaie, on les code dans notre plugin Blockoxia.

## 6. Règlement (brouillon)

1. Respecte tout le monde : pas d'insultes, pas de racisme, pas de harcèlement.
2. Pas de triche : ni client modifié, ni X-ray, ni bug exploité.
3. Pas de vol ni de destruction chez les autres.
4. Pas de spam ni de pub pour un autre serveur.
5. Pas d'arnaque dans les échanges.
6. Un pseudo et un skin corrects.
7. Le staff a le dernier mot ; une sanction se conteste sur le Discord, calmement.

### Grille de sanctions

| Faute | 1re fois | 2e fois | 3e fois |
| --- | --- | --- | --- |
| Insulte, spam | Avertissement | Muet 1 h | Muet 1 jour |
| Vol, destruction | Retour arrière + avertissement | Banni 1 jour | Banni 7 jours |
| Arnaque | Remboursement + banni 1 jour | Banni 7 jours | Banni pour toujours |
| Triche, X-ray | Banni 7 jours | Banni pour toujours | — |
| Racisme, harcèlement | Banni 7 jours | Banni pour toujours | — |

## 7. À décider à deux

1. L'argent : émeraude-objet (A) ou monnaie virtuelle (B) ?
2. On installe GriefPrevention, HuskHomes et Prism ?
3. Combien de `/home` gratuits (1 proposé) ?
4. Le règlement et la grille : OK, à changer ? Qui sanctionne ?
