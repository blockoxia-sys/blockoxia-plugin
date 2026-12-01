# Blockoxia — le plugin (dépôt partagé Meox + Mathéo)

Ce fichier est lu par le Claude de Meox ET par celui de Mathéo : ce sont les règles communes. Le changer = le dire à l'autre.

## Le projet

- **Blockoxia** : serveur Minecraft Java français, Paper **26.3**, Java 25. Adresse : `blockoxia.com`.
- **Équipe** : Meox (pseudo MeOxiis) et Mathéo (pseudo Blood_Mirage). Les décisions de jeu, d'argent et de communication se prennent **à deux** : l'IA propose 2 ou 3 options avec une recommandation, sans trancher.
- **Le vrai serveur tourne chez Meox** (son PC, tunnel playit ; plus tard un hébergeur). Chacun a son **serveur de TEST** sur son PC.
- Modes : un **hub** dans le ciel (portails), la **Survie**, le **Créatif** en parcelles, la **Prison** (à faire : le prochain gros mode), la **Faction** (plus tard, quand il y aura du monde).
- Le reste du projet (site blockoxia.com, launcher, pack de textures, console) vit chez Meox, hors de ce dépôt.

## Ce dépôt : le plugin « Blockoxia »

`src/fr/blockox/` — un dossier par mode ou par sujet, **un module = un rôle** :

| Dossier | Rôle |
| --- | --- |
| `Blockoxia.java` | Démarre les modules, dans l'ordre. Aucune règle de jeu ici. |
| `plots/` | Le Créatif : parcelles 128 × 128, menus, protections, amis, visites. |
| `grades/` | Grades animés (chat, TAB, tête), lus sur les permissions LuckPerms `blockoxia.grade.*`. |
| `gems/` | La monnaie de la boutique (affichée en émeraude rouge). Historique dans `gems-historique.log`. |
| `boutique/` | Le magasin en jeu (`/magasin`) et la récompense du jour (`/recompense`). Réglages : `magasin.yml`. |
| `cosmetics/` | Les cosmétiques de tête (modèles 3D du pack). |
| `hub/` | Tableau, TAB, MOTD, menu des modes, PNJ, jump pad. |
| `survie/` | Kit de départ (avec la pelle en or de GriefPrevention). |
| `staff/` | Outils des devs. |

Plugins du serveur avec lesquels on travaille : LuckPerms (grades : default, fer, or, diamant, premium, dev), Multiverse
(mondes hub, survie, creatif + nether/end ; un inventaire par mode), GriefPrevention (terrains en Survie), HuskHomes
(`/home`, `/tpa`, `/spawn`), Prism (qui a cassé quoi + retour arrière), GrimAC (anti-triche), FAWE, DeluxeHub, Tebex.

## Compiler et tester

1. Une fois par PC : copier `serveur_local.exemple.txt` en `serveur_local.txt` et y mettre ses dossiers.
2. `python build.py --dev` : compile et pose le plugin sur **ton serveur de test** (arrêté). Démarre-le, teste en jeu.
3. Seulement quand c'est bon : `python build.py` (le vrai serveur, chez Meox, serveur arrêté, personne de connecté).
Le JDK 25 se télécharge tout seul la première fois (dossier `jdk/`, hors git).

## Travailler à deux (simple)

- **Synchro automatique (règle pour les deux Claude)** : au début de CHAQUE session, et avant de modifier un fichier,
  faire `git pull --rebase` sans attendre qu'on le demande. Quand une chose marche sur le serveur de test et que ton
  humain est d'accord : `git add`, `git commit` (une phrase en français : ce qui change pour le joueur), `git pull
  --rebase`, `git push`.
- **Le vrai serveur se met à jour tout seul** : à chaque démarrage ou redémarrage, la console de Meox lance
  `maj_serveur.py`, qui récupère la dernière version de `main`, la compile et la pose. Donc **tout ce qui est poussé
  sur `main` doit compiler et avoir été testé sur un serveur de test**. Si la compilation échoue, l'ancien plugin reste.
- Pour les humains, à la main : `1 - Recuperer les changements.bat` avant de commencer, `2 - Envoyer mes changements.bat` quand une chose marche.
- Dire à l'autre sur quoi on travaille (Discord) : **jamais le même fichier en même temps**.
- Un nouveau mode ou une nouvelle fonction = **un nouveau dossier ou fichier** de module, branché dans `Blockoxia.java`.
- Jamais de `git push --force`. En cas de conflit : demander à son Claude de le résoudre en gardant les deux changements.

## Règles de code

- Java 25, API Paper 26.3 (Adventure pour les textes : `Component`). Commentaires en français **sans accents**, qui
  expliquent **pourquoi**. Les textes vus par les joueurs : **en français, avec accents, mots simples** (beaucoup
  d'enfants jouent), phrases courtes.
- Les réglages qui changent souvent (prix, montants, temps) vont dans un fichier `.yml` du plugin, pas en dur.
- Vérifier une API Paper avant de l'utiliser (docs.papermc.io) : ne jamais l'inventer.

## Règles de Mojang (obligatoires)

- Ce qui s'achète avec de l'argent réel (grades, gemmes) ne donne **que du cosmétique** : rien qui rende plus fort.
- L'argent gagné en jeu (pour la Prison, la Faction…) ne se vend **jamais** contre des euros, ni contre des gemmes.
- Pas de caisse ou de « lucky block » payé en argent réel (jeu de hasard) : seulement gagnés en jouant.
- Mention obligatoire sur toute page de vente : « NOT AN OFFICIAL MINECRAFT SERVICE. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT. »

## Secrets : jamais dans git, jamais affichés

`playit.toml`, `console.json`, la clé Tebex, `compte.bin`, le code « BLX1… » de la console, les mots de passe. Les
dossiers des serveurs (mondes, sauvegardes) ne vont **jamais** dans ce dépôt.

## Où en est le projet

Voir `docs/` : le suivi de la feuille de route (statut de chaque étape) et la proposition pour la Survie (5 premières
minutes, argent, règlement). Prochaine grosse étape décidée : **la Prison** (miner, gagner, monter de rang, prestige).
