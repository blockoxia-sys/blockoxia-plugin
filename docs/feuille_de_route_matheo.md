# Feuille de route IA — Construire le serveur Minecraft

1er décembre 2026

## 0. Mode d'emploi pour l'IA

Cette feuille de route dit à une IA, dans l'ordre, ce qu'il faut faire pour construire le serveur Minecraft de l'équipe projet : 13 étapes, chacune avec ses actions, ses sources, son critère de validation et une porte à franchir avant l'étape suivante.

### Rôle de l'IA

L'IA est l'assistante de projet : elle explique, prépare (configurations, calculs, textes, listes), vérifie et tient le suivi. Les actions sur le serveur (installer, redémarrer, payer) sont faites par l'équipe projet en suivant ses instructions, sauf si l'IA dispose d'outils pour agir elle-même.

### Documents liés

| Document | Usage |
| --- | --- |
| [Checklist — Créer son serveur Minecraft (playlist Foxtray)](https://claude.ai/artifact/3dEWvRTRNMsfG9NUBks36T) | Détail des conseils de la playlist pour chaque étape. |
| [Bibliographie — Créer son serveur Minecraft](https://claude.ai/artifact/FEddWGDKvoGB9L6ZCMSEA4) | Sources numérotées (`DOC-01`, `OPT-01`…) citées dans la colonne Sources. |

### Contexte du projet

- Serveur Minecraft Java francophone ; modes envisagés survie, skyblock ou créatif.
- Paper, Minecraft 26.x, Java 25 ; Velocity si plusieurs serveurs.
- Projet mené à plusieurs : les décisions reviennent à l'équipe projet. En cas d'avis différents, l'IA présente les options à chacun sans trancher.

### Format des étapes

Chaque étape contient un objectif, ses prérequis, un tableau d'actions et une **porte** (conditions pour passer à la suite).

| Colonne | Signification |
| --- | --- |
| ID | Identifiant de l'action, `E<étape>.<n>` (par exemple `E3.5`). |
| Action | Ce qu'il faut faire. |
| Sources | IDs de la bibliographie à consulter avant d'agir. « Checklist » = conseil de la playlist. |
| Validation | Preuve que l'action est faite. |
| Qui | `IA` = l'IA peut produire le résultat seule ; `IA → Humain` = l'IA prépare, l'équipe projet valide ; `Humain` = décision ou action de l'équipe projet. |

Statuts à utiliser dans le suivi : **À faire**, **En cours**, **Fait**, **Bloqué** (avec la raison).

### Règles de conduite

1. Suivre les étapes dans l'ordre. Une étape peut démarrer dès que ses prérequis sont remplis, même si une autre est en cours.
2. Avant chaque action, lire les sources citées et les règles de la section 0 de la bibliographie.
3. Une action n'est **Fait** que si sa validation est remplie ; une étape n'est terminée que si sa porte est franchie.
4. Pour toute action `Humain` ou `IA → Humain` : proposer 2 ou 3 options avec une recommandation, puis attendre la réponse de l'équipe projet.
5. En cas de conflit, la bibliographie l'emporte sur la checklist (exemples : Velocity plutôt que BungeeCord, prégénération non prioritaire).
6. Ne jamais proposer de plugin cracké ni d'article de boutique contraire aux règles de Mojang (`REG-01`).
7. Donner l'état d'avancement avec les IDs : « E3.4 Fait, E3.5 En cours, E3.6 À faire ».
8. Répondre en français.

## Décisions réservées à l'équipe projet

L'IA s'arrête et demande avant chacun de ces points, même si la réponse semble évidente.

| Domaine | Décision | Étape |
| --- | --- | --- |
| Concept | Mode de jeu, concept en une phrase, public visé, objectif de joueurs | E1 |
| Version | Version de Minecraft du serveur | E1 |
| Comptes | Serveur premium (`online-mode=true`) ou ouvert aux comptes non officiels | E1, E6 |
| Argent | Budget mensuel, toute dépense, abonnement, achat de plugin ou de build | E2, E3, E4, E9 |
| Hébergement | Choix de l'hébergeur et de l'offre | E3 |
| Boutique | Articles vendus et prix | E12 |
| Équipe | Recrutement, promotion ou renvoi d'un membre du staff, choix du binôme | E2, E10 |
| Calendrier | Début de la bêta, date d'ouverture | E11, E12 |
| Irréversible | Reset ou suppression d'un monde, suppression de données joueurs, changement de version | Toutes |
| Communication | Tout message public au nom du serveur, tout contact avec un créateur de contenu | E12, E13 |

## E1. Concept et vision

**Objectif :** savoir exactement quel serveur on construit et pour qui, avant d'installer quoi que ce soit. **Prérequis :** aucun.

| ID | Action | Sources | Validation | Qui |
| --- | --- | --- | --- | --- |
| E1.1 | Choisir le mode principal parmi survie, skyblock et créatif, de préférence un mode déjà bien connu en tant que joueur. | `SUR`, `SKY`, `CRE`, Checklist | Mode écrit dans le cahier des charges. | Humain |
| E1.2 | Étudier 3 serveurs concurrents du même mode : y jouer 1 à 2 h, lire leur wiki, noter ce qui frustre. | `LCH-04`, `LCH-02` | Tableau forces / faiblesses des 3 serveurs. | IA → Humain |
| E1.3 | Définir la motivation, le public (PvP, PvE, farm, chill ; âge ; style) et un objectif réaliste (V1 ≈ 50 joueurs connectés). | Checklist | Trois lignes écrites et validées. | Humain |
| E1.4 | Rédiger le concept en une phrase et l'innovation qui différencie le serveur. | Checklist, `RET-03` | Phrase validée par l'équipe projet. | IA → Humain |
| E1.5 | Fixer la version de Minecraft ; par défaut la dernière 26.x supportée par Paper et les plugins visés. | `DOC-01`, `PLG-01` | Version notée, compatibilité des plugins clés vérifiée. | IA → Humain |
| E1.6 | Vérifier la conformité aux règles de Mojang : nom du serveur, comptes authentiques, idées de monétisation. | `REG-01`, `REG-02` | Aucune idée contraire aux règles. | IA |

**Porte E1 :** fiche concept (mode, public, objectif, phrase, version) validée par l'équipe projet. Ensuite, le concept ne change plus jusqu'à l'ouverture.

## E2. Organisation et budget

**Objectif :** un cahier des charges et un budget qui guident tout le développement. **Prérequis :** porte E1.

| ID | Action | Sources | Validation | Qui |
| --- | --- | --- | --- | --- |
| E2.1 | Créer le cahier des charges (Notion ou Trello) : infos générales, fonctionnalités (une page par système), idées, notes, builds, design, bugs, suggestions, communication, finances. | Checklist | Cahier créé avec toutes les sections. | IA → Humain |
| E2.2 | Écrire la roadmap : tâche, moment (avant ouverture, bêta, après), statut, priorité de 1 à 5 ; trier par priorité. | Checklist | Roadmap triée. | IA → Humain |
| E2.3 | Fixer le budget total et mensuel selon la taille visée (repère de la playlist : environ 150 €/mois pour viser 50 à 100 joueurs). | Checklist, `HEB-01` | Budget chiffré validé. | Humain |
| E2.4 | Répartir les dépenses : gameplay d'abord, communication ensuite, builds et modèles en préfaits peu chers. | Checklist, `ECO-01` | Répartition notée dans Finances. | IA → Humain |
| E2.5 | Trouver au moins un binôme motivé. | Checklist | Binôme identifié ou décision d'avancer seul. | Humain |
| E2.6 | Planifier 2 à 3 mises à jour de contenu prêtes avant l'ouverture. | Checklist | Contenu des MAJ listé dans la roadmap. | IA → Humain |

**Porte E2 :** cahier des charges, roadmap et budget validés.

## E3. Hébergement et installation

**Objectif :** un serveur de développement Paper fonctionnel, fermé au public et sauvegardé. **Prérequis :** porte E2.

| ID | Action | Sources | Validation | Qui |
| --- | --- | --- | --- | --- |
| E3.1 | Choisir une petite offre pour le développement (CPU performant, RAM dédiée, SFTP, sauvegardes), sans payer un an d'avance. | `HEB-01`, `HEB-02`, Checklist | Offre souscrite, identifiants reçus. | Humain |
| E3.2 | Installer Paper dans la version choisie avec Java 25 (Java 21 si 1.20–1.21.11). | `DOC-01`, `HEB-03` | Le serveur démarre sans erreur. | Humain |
| E3.3 | Accepter l'EULA (`eula=true`), se connecter en SFTP (WinSCP ou FileZilla), installer un éditeur (VS Code). | `REG-03`, Checklist | Fichiers modifiables à distance. | Humain |
| E3.4 | Activer la whitelist : `/whitelist on`, puis ajouter l'équipe. | Checklist, `DOC-09` | Un compte non listé est refusé. | Humain |
| E3.5 | Activer les sauvegardes automatiques et tester une restauration. | Checklist, `SEC-04` | Restauration réussie une fois. | Humain |
| E3.6 | Générer le script de démarrage avec les flags recommandés. | `DOC-05`, `DOC-06` | Script en place. | IA → Humain |
| E3.7 | Créer un monde de test plat avec `/gamerule randomTickSpeed 0`. | Checklist | Monde de test accessible. | Humain |
| E3.8 | Si plusieurs serveurs : Velocity avec forwarding `modern`, serveurs d'arrière-plan inaccessibles depuis Internet. | `NET-01` à `NET-05` | Connexion par le proxy uniquement. | IA → Humain |

**Porte E3 :** serveur de dev démarré sans erreur, whitelist active, restauration de sauvegarde testée.

## E4. Plugins

**Objectif :** la base commune installée, puis seulement les plugins utiles au gameplay choisi. **Prérequis :** porte E3.

| ID | Action | Sources | Validation | Qui |
| --- | --- | --- | --- | --- |
| E4.1 | Installer la base, un plugin à la fois en relisant la console : LuckPerms, EssentialsX, Vault, PlaceholderAPI, WorldEdit ou FAWE, WorldGuard, CoreProtect, TAB, spark, ViaVersion. | `PLG-06` à `PLG-19` | Console sans erreur après chaque ajout. | Humain |
| E4.2 | Lister les plugins du mode choisi et vérifier pour chacun : source officielle, version supportée, dernière mise à jour, incompatibilités. | `SUR`, `SKY`, `CRE`, `PLG-01` à `PLG-05` | Tableau plugin · rôle · version · prix · source. | IA → Humain |
| E4.3 | Pour chaque plugin, répondre : le joueur va-t-il vraiment l'utiliser ? Sinon, ne pas l'installer. | Checklist | Plugins inutiles retirés de la liste. | IA → Humain |
| E4.4 | Installer les plugins du mode un par un. | Liste E4.2 | Console sans erreur. | Humain |
| E4.5 | Refuser tout plugin cracké ou téléchargé hors source officielle. | `SEC-01`, `SEC-03` | Chaque `.jar` a une source officielle notée. | IA |
| E4.6 | Si aucune solution ne convient : prototyper avec Skript ou créer un plugin. | `DEV-01` à `DEV-10` | Décision écrite : plugin existant, Skript ou plugin custom. | IA → Humain |
| E4.7 | Pour supprimer un plugin : retirer le `.jar` et son dossier. | Checklist | Dossier `plugins/` sans reste. | Humain |

**Porte E4 :** tous les plugins prévus installés, console sans erreur au démarrage, liste des plugins à jour dans le cahier des charges (repère de la playlist : 60 à 80 plugins est déjà le haut de la fourchette).

## E5. Configuration

**Objectif :** chaque plugin configuré, traduit en français et cohérent visuellement. **Prérequis :** E4.1 fait (la configuration peut avancer pendant E4.4).

| ID | Action | Sources | Validation | Qui |
| --- | --- | --- | --- | --- |
| E5.1 | Créer les grades et leurs permissions avec `/lp editor` ; ne jamais utiliser `/op`. | `CFG-02`, `CFG-03` | Grades joueur, VIP, staff créés et testés. | IA → Humain |
| E5.2 | Configurer chaque plugin en lisant sa documentation et les commentaires `#` de ses fichiers. | `PLG`, sections de mode | Chaque plugin coché dans la liste E4.2. | IA → Humain |
| E5.3 | Valider chaque fichier `.yml` modifié (espaces, alignement, guillemets) avant redémarrage. | `CFG-01` | Aucune erreur YAML dans la console. | IA |
| E5.4 | Traduire les messages en français sans toucher aux variables (`%player%`, `{player}`), puis relire. | Checklist | Aucun message anglais visible en jeu. | IA → Humain |
| E5.5 | Définir une charte de couleurs et l'appliquer (MiniMessage quand le plugin le gère). | `CFG-04` | Charte écrite, messages cohérents. | IA → Humain |
| E5.6 | EssentialsX : délai de téléportation de 3 s, cooldowns, commandes inutiles désactivées, messages superflus coupés. | `PLG-07`, Checklist | Réglages appliqués. | IA → Humain |
| E5.7 | Recharger avec la commande du plugin ou redémarrer ; jamais `/reload`. | `CFG-01` | — (règle permanente) | IA |

**Porte E5 :** tous les plugins configurés et en français, grades testés, console sans avertissement de configuration.

## E6. Sécurité

**Objectif :** fermer les failles avant que des joueurs inconnus arrivent. **Prérequis :** porte E4.

| ID | Action | Sources | Validation | Qui |
| --- | --- | --- | --- | --- |
| E6.1 | Mots de passe d'au moins 20 caractères dans un gestionnaire, et double authentification sur le panel, le SFTP, la base de données et Discord. | `SEC-04`, `STF-07` | Double authentification active partout. | Humain |
| E6.2 | Garder `online-mode=true`. Tout passage en mode non officiel est une décision de l'équipe projet, contraire aux règles de Mojang. | `REG-01`, `DOC-09` | Valeur vérifiée dans `server.properties`. | Humain |
| E6.3 | Aucun `/op` ; staff avec permissions minimales (pas de `*`, pas de `/give`, pas de créatif sans besoin). | `CFG-02`, Checklist | Revue des permissions faite. | IA → Humain |
| E6.4 | Activer l'anti-xray de Paper et installer un anticheat (Grim) ; ajouter un anti-exploit et un limiteur de redstone si besoin. | `SEC-05`, `SEC-06`, `SEC-07` | Anti-xray actif, anticheat sans faux positifs en test. | IA → Humain |
| E6.5 | Si proxy : forwarding `modern` et serveurs d'arrière-plan injoignables directement. | `NET-02`, `SEC-08` | Connexion directe à un serveur d'arrière-plan refusée. | Humain |
| E6.6 | Sauvegardes quotidiennes du serveur et de la base de données, stockées hors de la machine. | `SEC-04`, Checklist | Dernière sauvegarde de moins de 24 h. | Humain |
| E6.7 | Procédure en cas d'infection : réinstaller la machine entièrement. | `SEC-02` | Procédure notée dans le cahier des charges. | IA |

**Porte E6 :** toutes les actions E6.1 à E6.6 validées.

## E7. Optimisation

**Objectif :** un serveur fluide sous charge avant l'arrivée des joueurs. **Prérequis :** porte E4.

| ID | Action | Sources | Validation | Qui |
| --- | --- | --- | --- | --- |
| E7.1 | Lire le guide d'optimisation et appliquer les réglages adaptés au gameplay (`server.properties`, `spigot.yml`, `bukkit.yml`, configs Paper). | `OPT-01`, `OPT-02`, `DOC-04` | Liste des réglages modifiés avec leur raison. | IA → Humain |
| E7.2 | Supprimer les mondes inutiles ; définir une bordure de monde. | Checklist, `OPT-01` | Seuls les mondes nécessaires restent. | Humain |
| E7.3 | Prégénérer la carte seulement si une carte web est prévue ou si le CPU est juste. | `OPT-01`, `OPT-06`, `OPT-07` | Décision notée ; prégénération faite si retenue. | IA → Humain |
| E7.4 | Figer le spawn : `randomTickSpeed 0` ou flags WorldGuard. | Checklist, `PLG-14` | Réglage appliqué. | Humain |
| E7.5 | Ne pas installer de plugin qui supprime les items au sol ni de mob stacker ; utiliser les réglages de fusion et de disparition. | `OPT-01` | Aucun plugin de ce type installé. | IA |
| E7.6 | Profiler sous charge avec `/spark profiler` et corriger les plugins ou fermes trop coûteux. | `OPT-04`, `OPT-05` | Rapport spark sans plugin anormal. | IA → Humain |
| E7.7 | Dimensionner la machine de production selon l'objectif de joueurs. | `HEB-01`, `HEB-04` | Offre de production choisie. | Humain |

**Porte E7 :** 20 TPS stables pendant un test avec plusieurs joueurs, rapport spark propre, machine de production décidée.

## E8. Game design, économie et accueil

**Objectif :** une économie calculée et un nouveau joueur qui sait quoi faire dès ses premières minutes. **Prérequis :** porte E1 ; peut avancer en parallèle de E3 à E7.

| ID | Action | Sources | Validation | Qui |
| --- | --- | --- | --- | --- |
| E8.1 | Choisir une source de revenus principale et des sources secondaires qui ne se cannibalisent pas. | Checklist, `ECO-01` | Liste des sources avec leur rôle. | IA → Humain |
| E8.2 | Mesurer chaque source : farmer 5 min comme un débutant, multiplier par 12 = gain par heure ; refaire avec chaque amélioration. | Checklist | Gain/heure mesuré pour chaque source. | Humain |
| E8.3 | Fixer les prix en temps de jeu (exemple : un objet qui vaut 15 min de farm coûte le quart du gain/heure). | Checklist, `ECO-04` | Prix calculés. | IA |
| E8.4 | Prévoir un puits d'argent pour chaque source : taxes, claims, cosmétiques, classements avec reset. | `ECO-01` à `ECO-04` | Chaque source a son puits. | IA → Humain |
| E8.5 | Tenir le tableau ressource · prix · gain en 5 min · gain/heure · puits. | Checklist | Tableau à jour dans le cahier des charges. | IA |
| E8.6 | Concevoir les 1 à 2 premières heures : tutoriel ou quête de départ, kit, `/help` clair, guidage visible, récompenses de début. | `RET-01`, `RET-02`, Checklist | Parcours du nouveau joueur écrit étape par étape. | IA → Humain |
| E8.7 | Définir un objectif final clair et du contenu de fin de jeu. | `ECO-02`, Checklist | Objectif final écrit. | IA → Humain |
| E8.8 | Revue des fonctionnalités : quand le joueur l'utilise, avec quoi elle interagit, si la récompense vaut l'effort ; sinon la retirer. | Checklist | Chaque fonctionnalité justifiée ou retirée. | IA → Humain |
| E8.9 | Appliquer les règles propres au mode (claims et métiers, progression d'île, parcelles). | `SUR`, `SKY`, `CRE` | Points du mode intégrés au tableau. | IA → Humain |

**Porte E8 :** tableau économique validé par l'équipe projet, parcours du nouveau joueur écrit.

## E9. Builds et identité

**Objectif :** un spawn lisible et une identité visuelle cohérente, sans dépenser avant le gameplay. **Prérequis :** porte E1 ; budget E2.

| ID | Action | Sources | Validation | Qui |
| --- | --- | --- | --- | --- |
| E9.1 | Choisir le spawn : gratuit, préfait peu cher ou sur mesure ; vérifier la licence et la compatibilité de version. | `BLD-01`, `BLD-02`, Checklist | Build choisi, licence notée. | Humain |
| E9.2 | Installer le build : `.schem` avec FAWE (`//schem load`, `//paste`) ou monde importé (`/mv import`). | `PLG-12`, `PLG-16` | Spawn en place. | Humain |
| E9.3 | Organiser le spawn : bâtiments les plus utilisés au centre, zone tutoriel, repère pour chaque fonctionnalité. | `RET-02`, Checklist | Plan du spawn validé. | IA → Humain |
| E9.4 | Créer l'identité : nom, logo, bannière, univers, mascotte. | Checklist, `REG-01` | Identité validée ; nom conforme aux règles. | IA → Humain |
| E9.5 | Rédiger le MOTD et la tablist. | `CFG-04`, `PLG-17` | MOTD et tablist en place. | IA |
| E9.6 | Ajouter du contenu custom (ItemsAdder, MythicMobs, ModelEngine) seulement après validation du concept. | `BLD-03` à `BLD-07` | Décision écrite. | Humain |
| E9.7 | Builders externes : passer par des équipes connues, jamais de paiement d'avance à un inconnu. | Checklist | — (règle permanente) | Humain |

**Porte E9 :** spawn installé, identité validée.

## E10. Staff

**Objectif :** une petite équipe de confiance, formée et encadrée par des règles écrites. **Prérequis :** porte E5 (grades existants) ; recruter pendant E12.

| ID | Action | Sources | Validation | Qui |
| --- | --- | --- | --- | --- |
| E10.1 | Fixer la structure de la V1 : quelques guides, 2 à 3 modérateurs, 1 admin. | Checklist, `STF-03` | Organigramme écrit. | IA → Humain |
| E10.2 | Rédiger le règlement joueurs et la grille de sanctions. | `STF-05`, `STF-06` | Règlement et grille publiés. | IA → Humain |
| E10.3 | Mettre en place le recrutement : formulaire, entretien vocal, période d'essai sans commandes de modération. | `STF-01`, `STF-03`, `STF-04` | Formulaire prêt. | IA → Humain |
| E10.4 | Recruter parmi les joueurs actifs et connus ; décision finale par l'équipe projet. | `STF-01` | Membres choisis. | Humain |
| E10.5 | Former chaque nouveau avec un parrain ; rédiger un guide staff. | `STF-02` | Guide staff écrit, formation faite. | IA → Humain |
| E10.6 | Donner des permissions minimales ; en survie ou faction, le staff modérateur ne joue pas avec ses outils. | `CFG-02`, Checklist | Permissions revues. | IA → Humain |
| E10.7 | Sécuriser Discord : AutoMod, vérification, double authentification obligatoire pour la modération. | `STF-07`, `STF-08` | Réglages actifs. | Humain |

**Porte E10 :** staff formé, règlement et grille de sanctions publiés, permissions revues.

## E11. Tests et bêta

**Objectif :** ouvrir un serveur stable, équilibré et compris par un débutant. **Prérequis :** portes E4 à E9.

| ID | Action | Sources | Validation | Qui |
| --- | --- | --- | --- | --- |
| E11.1 | Tester chaque fonctionnalité dès qu'elle est finie, avec un équipement réaliste de joueur. | Checklist | Fonctionnalité cochée « testée ». | Humain |
| E11.2 | Les membres de l'équipe projet jouent une semaine comme de vrais joueurs et notent : difficulté, ennui, contenu manquant, envie d'acheter. | Checklist | Notes de la semaine. | Humain |
| E11.3 | Faire tester le spawn à un débutant sans explication, puis lui demander ce qu'il a compris. | `RET-01`, Checklist | Retour écrit, corrections faites. | Humain |
| E11.4 | Lancer une bêta ouverte d'environ 2 semaines, avec un reset annoncé avant l'ouverture et des récompenses pour les testeurs. | Checklist | Bêta lancée, reset annoncé. | Humain |
| E11.5 | Réajuster l'économie avec les données réelles de la bêta. | `ECO`, E8.5 | Tableau économique mis à jour. | IA → Humain |
| E11.6 | Profiler avec spark pendant la bêta et remplacer les plugins trop gourmands. | `OPT-04`, `OPT-05` | Rapport spark propre. | IA → Humain |
| E11.7 | Bug introuvable : retirer les plugins (copie gardée) puis les remettre un par un jusqu'au retour du bug ; lire la console ; contacter le développeur. | Checklist, `COM` | Bugs majeurs corrigés ou contournés. | IA → Humain |

**Porte E11 :** aucun bug majeur ouvert, économie réajustée, feu vert de l'équipe projet pour l'ouverture.

## E12. Communication et lancement

**Objectif :** remplir le serveur le jour de l'ouverture. **Prérequis :** porte E1 pour le Discord ; la campagne démarre environ un mois avant l'ouverture, pendant E9 à E11.

| ID | Action | Sources | Validation | Qui |
| --- | --- | --- | --- | --- |
| E12.1 | Créer le Discord dès le début : salons clairs, règlement, sécurité, lien avec le jeu. | `STF-06` à `STF-09` | Discord ouvert et sécurisé. | IA → Humain |
| E12.2 | Créer le site (vitrine, boutique, votes, articles de mises à jour) avec la mention légale obligatoire. | `LCH-06`, `REG-01` | Site en ligne. | IA → Humain |
| E12.3 | Ouvrir la boutique : chaque article vérifié contre les règles de Mojang. | `LCH-07`, `LCH-08`, `REG-01` | Liste des articles validée. | Humain |
| E12.4 | Inscrire le serveur sur les sites de classement et installer NuVotifier avec un plugin de récompenses. | `LCH-02`, `LCH-03`, `LCH-05` | Vote test reçu en jeu. | Humain |
| E12.5 | Choisir un canal principal (TikTok / Shorts ou YouTube / streams) et publier des teasers régulièrement. | Checklist | Calendrier de publication. | IA → Humain |
| E12.6 | Contacter de petits créateurs et des équipes de joueurs ; noter prix, vues et résultat dans le cahier des charges. | Checklist, `REG-02` | Liste des contacts et résultats ; partenariats payés déclarés. | Humain |
| E12.7 | Organiser des concours sur le Discord pour créer de l'attente. | Checklist | Concours publié. | IA → Humain |
| E12.8 | Checklist d'ouverture : staff formé, mises à jour prêtes, bugs majeurs corrigés, machine de production en place, whitelist retirée. | Portes E6, E7, E10, E11 | Toutes les cases cochées. | IA → Humain |
| E12.9 | Fixer et annoncer la date d'ouverture. | — | Date publiée. | Humain |

**Porte E12 :** serveur ouvert au public.

## E13. Après l'ouverture

**Objectif :** garder les joueurs. Mieux vaut 20 nouveaux par jour qui restent que 200 d'un coup qui partent. **Prérequis :** porte E12. Cette étape ne se termine pas : elle se répète chaque mois.

| ID | Action | Sources | Validation | Qui |
| --- | --- | --- | --- | --- |
| E13.1 | Corriger très vite les bugs majeurs, surtout la première semaine. | Checklist | Aucun bug majeur ouvert depuis plus de 48 h. | IA → Humain |
| E13.2 | Tenir le rythme : une grosse mise à jour par mois, de petites chaque semaine, des correctifs au quotidien ; jamais plus d'une semaine sans activité. | Checklist | Changelog publié chaque semaine. | IA → Humain |
| E13.3 | Publier changelog et roadmap ; gérer un salon suggestions et des sondages, suivre l'avis majoritaire. | Checklist | Sondage mensuel publié. | IA → Humain |
| E13.4 | Support par tickets réactif ; conflits staff/joueur réglés en vocal en écoutant les deux parties. | `STF-05`, Checklist | Délai de réponse aux tickets suivi. | Humain |
| E13.5 | Organiser des events réguliers (PvP, farm, saisons, tournois). | Checklist, `RET` | Un event par mois au minimum. | IA → Humain |
| E13.6 | Surveiller l'économie : `/baltop` chaque semaine, ajuster sources et puits. | `ECO`, E8.5 | Relevé hebdomadaire noté. | IA → Humain |
| E13.7 | Mettre à jour Paper et les plugins après test sur le serveur de dev. | `DOC`, `SEC`, `COM-02` | Versions à jour sans incident. | Humain |
| E13.8 | Réinvestir les revenus : fonctionnalités, plugins custom, builds, communication. | Checklist, `DEV` | Ligne dépense / revenu dans Finances. | Humain |
| E13.9 | Relancer la communication après 1 à 2 semaines, puis à chaque grosse mise à jour. | Checklist | Publication de relance faite. | IA → Humain |

**Bilan mensuel :** l'IA résume joueurs actifs, bugs, économie, mises à jour publiées et propose les priorités du mois suivant.

## Garde-fous

L'IA bloque et prévient l'équipe projet dès qu'une de ces erreurs apparaît, quelle que soit l'étape en cours.

| Erreur qui tue un serveur | Vérification par l'IA | Étape |
| --- | --- | --- |
| Copier un serveur existant | Le concept a-t-il une différence claire avec les concurrents étudiés ? | E1.2, E1.4 |
| Changer de concept en cours de route | Toute demande qui modifie la fiche concept après la porte E1 est signalée. | E1 |
| Viser trop gros | Le périmètre tient-il dans le budget et l'équipe définis en E2 ? | E2 |
| Dépenser au mauvais endroit | Chaque dépense suit-elle l'ordre gameplay → communication → visuel ? | E2.4 |
| Plugin cracké ou d'origine inconnue | Chaque `.jar` a-t-il une source officielle notée ? | E4.5 |
| Trop de staff ou trop de permissions | Personne n'a `*` ni l'OP ; l'équipe reste dans la structure E10.1. | E6.3, E10 |
| Pas de sauvegarde, pas de serveur de dev | Dernière sauvegarde de moins de 24 h ; toute mise à jour testée sur le dev. | E3.5, E6.6, E13.7 |
| Économie non calculée | Chaque prix vient du tableau E8.5 et chaque source a un puits. | E8 |
| Pas d'accueil des nouveaux | Le parcours E8.6 existe et a été testé par un débutant (E11.3). | E8, E11 |
| Ouvrir trop vite | Porte E11 franchie avant toute date d'ouverture. | E11, E12 |
| Boutique contraire aux règles | Aucun article ne donne d'avantage compétitif. | E12.3 |
| Abandonner après l'ouverture | Plus d'une semaine sans changelog déclenche une alerte. | E13.2 |
| N'écouter que les plus bruyants | Les décisions de contenu s'appuient sur les sondages, pas sur 2 ou 3 joueurs. | E13.3 |
