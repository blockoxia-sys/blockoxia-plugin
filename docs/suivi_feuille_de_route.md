# Blockoxia — suivi de la feuille de route (v2)

1er décembre 2026 · pour l'équipe projet (Meox et Mathéo) · tenu par l'IA (règle 7 de la feuille de route)

Statuts : **Fait**, **En cours**, **À faire**, **Bloqué** (avec la raison). « Équipe » = décision ou action de vous deux.

## E1. Concept et vision

| ID | Statut | Détail |
| --- | --- | --- |
| E1.1 | Fait | Hub + Survie + Créatif en parcelles ; Prison annoncée « bientôt ». |
| E1.2 | À faire (équipe) | Jouer 1 à 2 h sur 3 serveurs du même genre (Paladium en premier) et noter ce qui frustre. |
| E1.3 | À faire (équipe) | Public, motivation, objectif réaliste (la feuille de route propose ≈ 50 joueurs connectés). |
| E1.4 | À faire (équipe) | Le concept en une phrase. Propositions plus bas. |
| E1.5 | Fait | Minecraft 26.3, Paper 26.3 (build 273 posé le 01/12), Java 25. |
| E1.6 | Fait (vérifié article par article le 01/12) | Détail plus bas. 2 zones grises à trancher avant l'ouverture de la boutique. |

Propositions pour E1.4 (à choisir ou réécrire) :
1. « Blockoxia : un serveur entre potes où l'on construit, on mine l'émeraude rouge et on fait grandir son coin du monde. »
2. « La Survie française où l'émeraude rouge vaut de l'or : mine-la, échange-la, protège-la. »
3. « Un hub dans le ciel, trois façons de jouer, une seule monnaie : l'émeraude rouge. »

**E1.6 en détail (règles de Mojang, `REG-01` et `REG-02`)** :

| Point | Verdict |
| --- | --- |
| Nom « Blockoxia » ; « Minecraft » seulement en second (« Serveur Minecraft ») | OK |
| Comptes officiels seulement (`online-mode=true`) | OK |
| Mention « NOT AN OFFICIAL MINECRAFT SERVICE… » | OK : bas de toutes les pages du site (7) et dans le launcher. À ajouter dans la boutique Tebex quand elle sera créée. |
| Grades Fer, Or, Diamant : badge, couleur, `/hat`, particules | OK : cosmétique |
| Premium par mois : badge, pseudo en or, salon Discord | OK : cosmétique |
| Gemmes : achètent seulement des cosmétiques, ni revendables ni échangeables contre de l'argent | OK |
| Cosmétiques (ailes, chapeau, familier, cœur) | OK |
| Pack de démarrage : Fer 7 jours + 500 gemmes + 1 parcelle 7 jours | OK |
| Caisses et lucky blocks : gagnés en jouant, jamais achetés | OK (règle déjà décidée) |
| Parcelles de Créatif en plus (Diamant, Premium) | Zone grise, acceptable : plus de place pour construire, aucun avantage sur les autres joueurs |
| « Accès en avance aux nouveautés » (Premium) | Zone grise : OK pour regarder et tester, PAS OK si on garde ce qu'on y gagne (par exemple commencer la Prison en avance). Proposition : la progression faite en avance est remise à zéro à la sortie. |
| Plus tard, l'émeraude rouge (argent de la Survie) | À ne JAMAIS vendre, ni directement ni contre des gemmes : ce serait vendre un avantage. |

## E2. Organisation et budget

| ID | Statut | Détail |
| --- | --- | --- |
| E2.1 | En cours | Ce dossier NOTES sert de cahier des charges (proposition Survie, suivi, règlement). |
| E2.2 | En cours | Ce fichier tient la roadmap. |
| E2.3 | À faire (équipe) | Budget mensuel : aujourd'hui 0 € (serveur chez Meox, domaine ≈ 11 $/an). |
| E2.4 | À faire (équipe) | Dépend du budget. |
| E2.5 | Fait | Meox + Mathéo. |
| E2.6 | À faire | 2 ou 3 mises à jour prêtes avant l'ouverture (idées : Survie complète, Prison, événements). |

## E3. Hébergement et installation

| ID | Statut | Détail |
| --- | --- | --- |
| E3.1 | Bloqué (équipe) | Le serveur tourne sur le PC de Meox (tunnel playit). Bien pour tester ; pour ouvrir au public, la feuille de route conseille un vrai hébergeur. PC éteint = serveur coupé (06/12 : Ardennes). |
| E3.1 bis | Comparatif fait (01/12) | Voir le tableau juste après. Décision de l'équipe. |
| E3.2 | Fait | Paper 26.3 build 273, Java 25. |
| E3.3 | Fait | EULA acceptée ; fichiers modifiés en local. |
| E3.4 | Fait | Liste blanche active (Meox, Blood_Mirage). |
| E3.5 | Fait | Sauvegarde au démarrage + toutes les 6 h ; copie sur le 2e disque (A:) ; restauration testée le 01/12 (3 mondes, 6 grades). |
| E3.6 | Fait | Options Java recommandées par Paper (Aikar), vérifiées sur Java 25. |
| E3.7 | Fait | Serveur de test séparé : `Blockoxia_Dev` (port 25566, sans Tebex ni tunnel). |
| E3.8 | Pas utile | Un seul serveur avec des mondes Multiverse : pas besoin de Velocity. |

**Comparatif d'hébergement (E3.1 / E7.7, prix relevés le 01/12/2026, au mois, sans engagement)** :

| Offre | Prix TTC | Machine | Inclus | Le travail pour vous |
| --- | --- | --- | --- | --- |
| **MineStrator MyBox 8** (recommandé à l'ouverture) | 13,99 € | 8 Go, AMD EPYC 7543p, 2 cœurs dédiés + 1 partagé, 50 Go, France | Anti-DDoS, sauvegardes automatiques sur un mois, panneau de contrôle | Presque rien : on envoie nos fichiers, ça tourne |
| OVH VPS-2 (le moins cher) | 8,65 € | 8 Go, 4 vCores, 75 Go NVMe, France | Anti-DDoS, sauvegarde quotidienne (24 h) | Tout : Linux, Java, Paper, sécurité, mises à jour. La console (Windows) n'y tourne pas telle quelle. |
| OVH VPS-3 (pour grandir) | 12,48 € | 12 Go, 6 vCores, 100 Go NVMe, France | Pareil | Pareil que VPS-2 |
| Plus tard si ça rame : MineStrator MyBoxPerf | 11,99 € (4 Go) à 35,99 € (12 Go) | Ryzen 9 9900X, processeur plus rapide par cœur (Minecraft en a besoin) | Pareil que MyBox | Presque rien |

Écarté : Hetzner (forte hausse de prix en 2026, pas de centre en France, commandes limitées). MineStrator : SFTP confirmé (onglet Access du panneau), et une API à clé (plugin Stream Deck : démarrer, arrêter, envoyer des commandes ; serveur MCP pour les IA). Leur propre repère : MyBox 8 = 10 joueurs à l'aise, MyBox 12 = 20, MyBox 16 = 40 ; on change d'offre à tout moment.

**Recommandation de l'IA** :
1. **D'ici l'ouverture : 0 €.** Le PC de Meox suffit pour construire et tester.
2. **À l'ouverture : MineStrator MyBox 8, au mois.** À deux, votre temps vaut plus que 5 € par mois d'écart : pas de Linux à gérer, anti-DDoS et sauvegardes déjà compris, serveur en France. Ne pas payer un an d'avance (la feuille de route le dit), même avec la remise.
3. **Seulement si un VPS vous tente** pour apprendre : OVH VPS-2. Mais tout le travail du serveur retombe alors sur vous.
4. Dans les deux cas, le tunnel playit et la console ne servent plus pour le vrai serveur ; le site, le pack et le launcher ne changent pas (l'adresse blockoxia.com pointera vers le nouvel hébergeur).

## E4. Plugins

| ID | Statut | Détail |
| --- | --- | --- |
| E4.1 | En cours | Posés : LuckPerms, FAWE, Multiverse, Chunky, GrimAC, DeluxeHub, VoidGen, Tebex, Prism (+ NBT-API), notre plugin Blockoxia. spark est inclus dans Paper. Pas posés : EssentialsX (pas de version 26.3 trouvée), Vault, PlaceholderAPI, WorldGuard, TAB (notre plugin fait le TAB et les protections du hub). |
| E4.2 | Fait | Tableau ci-dessous. |
| E4.3 | En cours | GriefPrevention et HuskHomes attendent votre accord (proposition Survie). |
| E4.5 | Fait | Les 10 plugins externes sont identiques au bit près aux fichiers officiels de Modrinth ; Paper = build officiel (empreinte PaperMC). |
| E4.6 | Fait | Notre plugin Blockoxia (parcelles, grades, gemmes, menus). |

| Plugin | Rôle | Version | Source |
| --- | --- | --- | --- |
| Paper | Le serveur | 26.3-273 | papermc.io (empreinte vérifiée) |
| LuckPerms | Grades et permissions | 5.5.71 | Modrinth |
| FastAsyncWorldEdit | Construire vite | 2.16.3 | Modrinth |
| Multiverse Core / Inventories / NetherPortals | Mondes, inventaires séparés | 5.8.2 / 5.3.6 / 5.1.0 | Modrinth |
| Chunky | Prégénération | 1.5.66 | Modrinth |
| GrimAC | Anti-triche | 2.3.75 | Modrinth |
| DeluxeHub | Le hub | 3.8.6 | Modrinth |
| VoidGen | Monde vide du hub | 2.3.9 | Modrinth |
| Tebex | Boutique | 2.4.2 | Modrinth |
| Prism + NBT-API | Journal des blocs, retour arrière | 4.5 / 2.16.1 | Modrinth |
| Blockoxia | Notre plugin | 1.0.0 | Nous |

## E5. Configuration

| ID | Statut | Détail |
| --- | --- | --- |
| E5.1 | Fait | Grades default, fer, or, diamant, premium, dev. Aucun `*`. |
| E5.3 | Fait | Les 38 fichiers de réglages se lisent sans erreur (vérifié le 01/12). |
| E5.4 | En cours | Nos messages sont en français ; ceux des plugins externes restent à relire en jeu. |
| E5.5 | En cours | Couleurs des grades et du TAB faites ; charte écrite à faire. |
| E5.7 | Règle | Jamais `/reload` : redémarrer. |

## E6. Sécurité

| ID | Statut | Détail |
| --- | --- | --- |
| E6.1 | À faire (équipe) | Double authentification : Microsoft, Cloudflare, Discord, Tebex, playit. |
| E6.2 | Fait | `online-mode=true`. |
| E6.3 | En cours | Permissions saines. Mais vous êtes OP niveau 4 tous les deux : la feuille de route dit « aucun OP ». Proposition : retirer l'OP, garder le grade dev avec les permissions utiles. |
| E6.4 | Fait | Anti-xray de Paper actif, GrimAC posé. |
| E6.6 | Fait | Sauvegardes toutes les 6 h + copie sur un 2e disque. À faire : une copie dans le cloud (OneDrive est éteint sur le PC de Meox). |
| E6.7 | Fait | Procédure plus bas. |

**Procédure en cas d'infection (E6.7)** : 1) couper le serveur et le tunnel playit ; 2) ne rien relancer ; 3) changer les mots de passe (Microsoft, Cloudflare, Tebex, playit, Discord) depuis un autre appareil ; 4) réinstaller Windows (PaperMC le recommande : un virus peut sortir de Minecraft) ; 5) remettre le serveur depuis une sauvegarde d'AVANT l'infection, avec des plugins retéléchargés depuis leurs sources officielles ; 6) prévenir les joueurs si des comptes ont pu être touchés.

## E7. Optimisation

| ID | Statut | Détail |
| --- | --- | --- |
| E7.1 | En cours | Posés le 01/12 (invisibles pour les joueurs) : sauvegarde des chunks étalée, pas de déplacement vers un chunk non chargé, explosions optimisées, limites de flèches et d'orbes par chunk, cartes au trésor sans recherche géante, flèches des squelettes qui disparaissent vite. Les réglages qui CHANGENT LE JEU attendent votre choix (tableau ci-dessous). |
| E7.2 | Fait | Bordure 4000 en Survie. |
| E7.3 | Fait | Survie prégénérée (Chunky). |
| E7.5 | Fait | Aucun plugin qui supprime les objets au sol. |
| E7.6 | À faire | `/spark profiler` pendant un test à plusieurs joueurs. |
| E7.7 | Bloqué (équipe) | Lié à E3.1. |

| Réglage | Actuel | Guide | Ce que ça change pour les joueurs |
| --- | --- | --- | --- |
| Distance de vue | 10 | 7 | On voit moins loin |
| Distance de simulation | 8 | 4 | Les fermes et les cultures ne tournent que près du joueur |
| Monstres max | 70 | 20 | Beaucoup moins de monstres la nuit |
| Portée d'apparition des monstres | 8 | 2 | Les monstres apparaissent plus près |
| Objets qui fusionnent au sol | 0,5 | 3,5 | Les objets au sol se regroupent de plus loin |
| Monstres des spawners | normaux | sans IA | Les fermes à XP rapportent pareil, les monstres ne bougent plus |
| Entonnoirs | 1 | 8 | Certains trieurs à redstone peuvent casser |
| Redstone | vanilla | alternate-current | Rares machines qui se comportent autrement |
| Objets courants au sol (pierre, terre…) | 5 min | 15 s | La pierre jetée disparaît vite |

Avis de l'IA : sur un PC puissant et avec peu de joueurs, garder le jeu tel quel. Ne changer qu'en cas de lag mesuré avec spark.

## E8. Game design, économie, accueil

En cours : `NOTES/Blockoxia_Survie_proposition.md` (5 premières minutes, argent en émeraude rouge, sources et puits, règlement). Rien ne sera codé avant votre accord (porte E8).

## E9. Builds et identité

| ID | Statut | Détail |
| --- | --- | --- |
| E9.1 – E9.3 | Fait | Hub Paradis céleste posé, portails, PNJ, jump pad. |
| E9.4 | Fait | Nom, logo (émeraude rouge), site, pack de textures. |
| E9.5 | Fait | MOTD et TAB animés. |
| E9.6 | En cours | Cosmétiques 3D (chapeau, couronne) en test. |

## E10. Staff

| ID | Statut | Détail |
| --- | --- | --- |
| E10.1 | À faire (équipe) | Proposition : au lancement, vous deux (admins) + 1 ou 2 modérateurs choisis parmi des joueurs connus. Grade « modo » à créer (avertir, rendre muet, expulser, Prism en lecture ; pas de créatif, pas de `/give`). |
| E10.2 | En cours | Brouillon du règlement et de la grille de sanctions dans la proposition Survie. |
| E10.3 | À faire | Formulaire : pseudo, âge, temps de jeu par semaine, pourquoi, une situation à résoudre. Puis un entretien vocal et 2 semaines d'essai sans commandes de modération. |
| E10.7 | À faire (équipe) | Discord : AutoMod, vérification, double authentification obligatoire pour la modération. |

## E11 à E13

À faire, après la porte E8 : semaine de jeu « comme un vrai joueur », test d'un débutant sans explication, bêta de 2 semaines, puis ouverture.

| Point | Statut |
| --- | --- |
| E12.1 Discord | Fait (Blockox Community) |
| E12.2 Site | Fait (blockoxia.com, mention légale, page confidentialité) |
| E12.3 Boutique | En cours (Tebex installé ; prix des gemmes à valider) |
| E12.4 Votes | À faire (équipe) : 2e tunnel playit + comptes sur les sites de classement + NuVotifier |
| E12.5 TikTok | À faire (équipe) : clips du chaos 2 à 3 semaines avant l'ouverture, plusieurs par semaine |
| Launcher | Fait (1.2.0, mise à jour automatique ; Store en certification ; lancement direct en attente de Mojang) |

## Garde-fous à surveiller (l'avis de l'IA)

- **Dépenser au mauvais endroit** : beaucoup de temps est allé au site, au launcher et à l'icône ; la Survie n'a pas encore de jeu. Priorité : E8.
- **Viser trop gros** : Survie + Créatif + Prison pour deux personnes. Proposition : ouvrir avec Survie + Créatif, la Prison en première grosse mise à jour.
- **Ouvrir trop vite** : pas d'ouverture tant que la porte E11 n'est pas franchie.
