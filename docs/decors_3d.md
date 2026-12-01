# Les décors 3D du hub

1er décembre 2026 · Meox et Mathéo · les modèles sont faits dans `Blockoxia_Pack/modeles_deco/` (atelier.py et un
script par pack), posés en jeu avec la **baguette du builder** (`/deco outil`), réglés dans `decors.yml` du serveur.

## Comment ça marche

- Un décor = un modèle Minecraft (que des cubes, s'ouvre dans Blockbench), affiché par une entité `item_display` :
  **aucun mod**. Des barrières invisibles dedans pour qu'on ne passe pas au travers.
- On ne marche pas sur un modèle (pas de collision) : pour un pont, on marche sur les blocs, les modèles habillent.
- `decors.yml` : la taille (`echelle`), les morceaux animés (balance, tourne, flotte), les particules, la lumière, les
  portails (le monde où ils envoient).
- Après un nouveau modèle : reconstruire le pack, le mettre en ligne, changer l'adresse du pack du serveur, redémarrer.

## Ce qui est fait

| Pack | Décors |
| --- | --- |
| Marché + végétation (26) | 4 étals à toile, 6 caisses, sacs, tonneau, botte de paille, portant, mannequin, lampadaire, panneau (se balance), fanion (flotte), pot de fleurs, buisson, jardinière, fleurs, herbes, lierre, arbre et cerisier (feuilles qui tombent) |
| Pont (10) | arche d'entrée (grande), borne, arche sous le pont, pilier et pied de pilier (émeraude rouge), chaîne et lanterne, guirlande, rambarde en corde, cristal d'émeraude rouge, lianes |
| Coffres et portails (6) | coffres commun, rare, légendaire ; portails Survie, Créatif, Prison (on entre dedans, on part dans le mode) |

## Les prochains packs (références de Meox, 01/12)

1. **Plantes en pot** : plantes variées dans des pots rayés, jardinières de fleurs, suspensions, lianes fleuries.
2. **Arbres** : palmiers, acacias, arbres parasols, plusieurs thèmes.
3. **Meubles** : tables, chaises, commodes, étagères avec potions et livres (boutiques, maisons du Marché).
4. **Cosmétiques portés** : sacs à dos (les skins de sac à dos de la Prison), ballons, chapeaux. Règle de Mojang : du
   cosmétique seulement.
5. **Armes et armures 3D tenues en main** (épées, bâtons, arcs dorés) : pour la Prison et plus tard la Faction ; se
   gagnent en jouant, jamais en payant.
6. **Coffres de récompense animés** : le couvercle s'ouvre, des étincelles, la récompense sort (le Sanctuaire).
