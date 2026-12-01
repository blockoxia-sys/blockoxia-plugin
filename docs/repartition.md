# Qui fait quoi (Meox + Mathéo)

1er décembre 2026 · Règle : jamais le même fichier en même temps. Un mode = un dossier.

## Proposition A (conseillée) : un mode chacun

| Qui | Quoi | Dossiers |
| --- | --- | --- |
| Meox | La Prison : miner, gagner, monter de rang, prestige | `src/fr/blockox/prison/` (nouveau) |
| Mathéo | La Survie : les 5 premières minutes, l'argent (émeraude rouge), le règlement | `src/fr/blockox/survie/` |
| Les deux | `Blockoxia.java` (brancher son module) : une ligne chacun, on se prévient sur Discord | |

Pourquoi : deux dossiers séparés = zéro conflit. Et la Survie n'a pas encore de vrai jeu (voir le suivi).

## Proposition B : le code d'un côté, le serveur de l'autre

| Qui | Quoi |
| --- | --- |
| Meox | Tout le code du plugin (Prison, puis Survie) |
| Mathéo | Réglages des plugins (GriefPrevention, HuskHomes, LuckPerms), règlement, grade modo, tests en jeu |

## Test de la synchro

- [x] Meox envoie ce fichier sur GitHub.
- [ ] Mathéo : « 1 - Recuperer les changements », il voit ce fichier.
- [ ] Mathéo coche sa proposition ici (A ou B), puis « 2 - Envoyer mes changements ».
- [ ] Meox récupère : il voit le choix de Mathéo.
- [ ] Au prochain redémarrage du vrai serveur, la console affiche « [maj] Nouvelle version … ».

Choix de Mathéo : ☐ A  ☐ B  ☐ autre : …
