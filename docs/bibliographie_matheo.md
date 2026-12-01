# Bibliographie — Créer son serveur Minecraft

Dec 1, 2026 · @Mathéo

## 0. Mode d'emploi pour une personne ou une IA `META`

Cette bibliographie sert de base de données pour construire un serveur Minecraft Java : chaque source a un identifiant unique et les mêmes champs, pour qu'une personne ou une IA puisse la filtrer, la citer et s'en servir comme référence.

### Contexte du projet

- **Projet** : serveur Minecraft Java francophone, modes envisagés survie, skyblock et créatif.
- **Logiciel serveur** : Paper ; proxy Velocity si plusieurs serveurs sont reliés.
- **Version de référence** : Minecraft 26.x (numérotation par année depuis 26.1), Java 25. Minecraft 1.20 à 1.21.11 = Java 21.
- **Liens vérifiés le** : 1er décembre 2026.
- **Document lié** : [Checklist — Créer son serveur Minecraft (playlist Foxtray)](https://claude.ai/artifact/3dEWvRTRNMsfG9NUBks36T), qui donne les étapes ; cette bibliographie donne les sources pour chaque étape.

### Index des sections

| Code | Section | Phase de la checklist |
| --- | --- | --- |
| REG | 1. Règles de Mojang | 1. Concept, 12. Lancement |
| DOC | 2. Documentation officielle Paper et Minecraft | 3. Hébergement et installation |
| HEB | 3. Hébergement et installation | 2. Budget, 3. Hébergement |
| PLG | 4. Plugins essentiels | 4. Plugins |
| CFG | 5. Configuration | 5. Configuration |
| NET | 6. Réseau et proxy | 3. Hébergement |
| SEC | 7. Sécurité | 6. Sécurité |
| OPT | 8. Optimisation | 7. Optimisation |
| ECO, RET | 9. Économie et rétention | 8. Game design, 13. Après l'ouverture |
| SUR | 10. Mode survie | 1. Concept, 4. Plugins |
| SKY | 11. Mode skyblock | 1. Concept, 4. Plugins |
| CRE | 12. Mode créatif | 1. Concept, 4. Plugins |
| BLD | 13. Builds et contenu custom | 9. Builds et identité |
| DEV | 14. Créer son plugin | 4. Plugins |
| STF | 15. Staff, modération et Discord | 10. Staff |
| LCH | 16. Lancement, promotion et boutique | 11. Bêta, 12. Lancement |
| COM | 17. Communautés d'entraide | Toutes |

### Format de chaque section

Chaque section contient une ligne **Phase / Consulter quand**, un tableau de sources, puis une liste **Faits clés**. Les colonnes du tableau ont toujours le même sens :

| Champ | Valeurs possibles | Signification |
| --- | --- | --- |
| ID | `CODE-NN` | Identifiant unique et stable de la source, à utiliser pour la citer. |
| Source | lien | Titre et adresse de la page. |
| Type | Officiel, Doc plugin, Guide, Hébergeur, Blog, Marché, Communauté, Livre, Outil | Nature de la source. « Hébergeur » = guide publié par une entreprise qui vend de l'hébergement. |
| Fiabilité | A, B, C | A = éditeur officiel ou auteur du logiciel. B = guide reconnu par la communauté. C = contenu commercial ou généraliste, à recouper. |
| Langue | FR, EN | Langue de la source. |
| Contenu clé | texte | Ce que la source apporte et quand l'utiliser. |

### Règles d'utilisation pour une IA

1. Cite toujours une source par son ID (par exemple `OPT-01`) et donne son lien.
2. En cas de contradiction, la source de fiabilité A l'emporte sur B, et B sur C ; à fiabilité égale, la plus récente l'emporte.
3. Les règles de Mojang (`REG`) passent avant tout conseil de monétisation, y compris ceux de la checklist.
4. Ne recommande jamais un plugin cracké ou « leak » (voir `SEC`).
5. Avant de recommander un plugin, vérifie sur sa page officielle qu'il supporte la version de Minecraft du serveur.
6. Les sources de type « Hébergeur » ou « Marché » peuvent être orientées vers la vente : recoupe-les avec une source A ou B.
7. Les **Faits clés** résument ce que disent les sources à la date de vérification ; pour tout détail absent, ouvre la source.
8. Réponds en français, même si la source est en anglais.

## 1. Règles de Mojang `REG`

**Phase :** 1. Concept, 12. Lancement · **Consulter quand :** avant de concevoir la boutique, de nommer le serveur ou de décider d'accepter les comptes non officiels.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| REG-01 | [Minecraft Usage Guidelines](https://www.minecraft.net/usage-guidelines) | Officiel | A | EN | Texte de référence : ce qu'un serveur peut vendre, nom du serveur, mention légale obligatoire. |
| REG-02 | [Commercial Usage Guidelines Updated](https://www.minecraft.net/en-us/article/commercial-usage-guidelines-updated) | Officiel | A | EN | Résumé de la dernière grande mise à jour des règles de monétisation (avril 2020). |
| REG-03 | [Minecraft EULA](https://www.minecraft.net/eula) | Officiel | A | EN | Contrat accepté avec `eula=true` dans `eula.txt`. |

**Faits clés :**

- Autorisé à la vente : cosmétiques, monnaie virtuelle sans valeur réelle ni conversion en argent, avantages sans avantage compétitif (`REG-01`).
- Interdit : tout avantage compétitif payé, tout achat qui dégrade l'expérience des autres, la vente de capes, le jeu d'argent (`REG-01`, `REG-02`).
- Un serveur peut être une vraie activité commerciale ; les achats ne doivent plus seulement couvrir les frais (`REG-02`).
- Les partenariats payés avec des influenceurs doivent être déclarés (`REG-02`).
- « Minecraft » peut figurer dans le nom du serveur seulement en second plan, jamais comme nom principal (`REG-01`).
- Mention obligatoire sur le site et les fiches : « NOT AN OFFICIAL MINECRAFT SERVICE. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT. » (`REG-01`).
- L'accès doit être réservé aux comptes Minecraft authentiques : un serveur « crack » (`online-mode=false` ouvert aux comptes non payants) va contre ces règles (`REG-01`).

## 2. Documentation officielle Paper et Minecraft `DOC`

**Phase :** 3. Hébergement et installation · **Consulter quand :** pour installer, configurer ou mettre à jour Paper, et chaque fois qu'un tutoriel donne une option qui n'existe pas.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| DOC-01 | [Paper — Getting started](https://docs.papermc.io/paper/getting-started/) | Officiel | A | EN | Télécharger et lancer Paper ; tableau des versions de Java. |
| DOC-02 | [Paper — Next steps](https://docs.papermc.io/paper/next-steps/) | Officiel | A | EN | Que faire juste après le premier lancement. |
| DOC-03 | [Paper — Adding plugins](https://docs.papermc.io/paper/adding-plugins/) | Officiel | A | EN | Installer et mettre à jour des plugins. |
| DOC-04 | [Paper — Configuration](https://docs.papermc.io/paper/reference/configuration/) | Officiel | A | EN | Chaque option de `paper-global.yml` et `paper-world-defaults.yml`. |
| DOC-05 | [Paper — Startup Script Generator](https://docs.papermc.io/misc/tools/start-script-gen) | Outil | A | EN | Génère un script de démarrage selon la RAM disponible. |
| DOC-06 | [Paper — Aikar's flags](https://docs.papermc.io/paper/aikars-flags/) | Officiel | A | EN | Options Java recommandées au démarrage. |
| DOC-07 | [Paper — Anti-Xray](https://docs.papermc.io/paper/anti-xray/) | Officiel | A | EN | Anti-xray intégré à Paper, sans plugin. |
| DOC-08 | [Velocity — documentation](https://docs.papermc.io/velocity/) | Officiel | A | EN | Proxy recommandé par PaperMC (détail en `NET`). |
| DOC-09 | [Minecraft Wiki — server.properties](https://minecraft.wiki/w/Server.properties) | Guide | B | EN | Toutes les options de `server.properties` (`online-mode`, `view-distance`, `white-list`, `motd`…). |

**Faits clés :**

- Java requis : Java 21 pour Paper 1.20 à 1.21.11, Java 25 à partir de Minecraft 26.1 (`DOC-01`).
- Minecraft est passé à une numérotation par année : 26.1, 26.2, 26.3 (`DOC-01`).
- Les options de configuration changent entre versions : toujours lire la doc de la version installée (`DOC-04`).

## 3. Hébergement et installation `HEB`

**Phase :** 2. Budget, 3. Hébergement · **Consulter quand :** pour choisir un hébergeur, dimensionner la machine ou installer Paper sur un VPS.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| HEB-01 | [How to Choose Hosting for a Minecraft Server](https://mineguard.pro/en/blog/choosing-hosting-minecraft-server) (MineGuard) | Guide | B | EN | Comparatif mutualisé / VPS / dédié et critères techniques à vérifier. |
| HEB-02 | [How to choose a gaming server for your Minecraft community](https://us.ovhcloud.com/resources/blog/how-choose-gaming-server-your-minecraft-community/) (OVHcloud) | Hébergeur | C | EN | Différences entre mutualisé, VPS et dédié. |
| HEB-03 | [Install Paper on Ubuntu](https://docs.vultr.com/install-paper-on-ubuntu-20-04) (Vultr) | Hébergeur | B | EN | Installation complète sur VPS Linux : Java, téléchargement vérifié, utilisateur dédié, service `systemd`, port. |
| HEB-04 | [Paper: Minecraft Server](https://docs.digitalocean.com/products/marketplace/catalog/paper-minecraft-server) (DigitalOcean) | Hébergeur | C | EN | Repère de dimensionnement minimal pour Paper. |
| HEB-05 | [Minecraft hosting study](https://www.liquidweb.com/white-papers/minecraft-hosting-study/) (Liquid Web) | Hébergeur | C | EN | Sondage d'administrateurs sur leurs hébergeurs et les pertes de joueurs. |

**Faits clés :**

- Mutualisé : suffisant pour 5 à 10 amis, pas pour un serveur public (`HEB-01`).
- Dédié : pour 50 joueurs réguliers ou plus, ou un réseau de serveurs (`HEB-01`).
- Tous les VPS ne se valent pas : demander si le CPU est dédié et si le disque est en NVMe (`HEB-01`).
- Minimum indiqué pour un serveur Paper : 4 Go de RAM et 2 cœurs (`HEB-04`).
- Plus de la moitié des administrateurs en mutualisé déclarent avoir perdu des joueurs à cause des performances (`HEB-05`).
- Critères à comparer soi-même : fréquence CPU, RAM dédiée, NVMe, protection DDoS, sauvegardes automatiques, accès SFTP, datacenter en France.

## 4. Plugins essentiels `PLG`

**Phase :** 4. Plugins · **Consulter quand :** pour télécharger un plugin depuis une source sûre ou lire la documentation d'un plugin de base. Les plugins propres à un mode de jeu sont dans `SUR`, `SKY` et `CRE`.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| PLG-01 | [Hangar](https://hangar.papermc.io/) | Marché | A | EN | Dépôt officiel de PaperMC : plugins Paper et Velocity. |
| PLG-02 | [Modrinth — Plugins](https://modrinth.com/plugins) | Marché | B | EN | Plugins avec versions de Minecraft clairement indiquées. |
| PLG-03 | [SpigotMC Resources](https://www.spigotmc.org/resources/) | Marché | B | EN | Plus grand catalogue historique, gratuit et payant. |
| PLG-04 | [BuiltByBit](https://builtbybit.com/) | Marché | C | EN | Plugins, configs et builds premium. |
| PLG-05 | [Polymart](https://polymart.org/) | Marché | C | EN | Plugins et ressources premium. |
| PLG-06 | [Wiki LuckPerms](https://luckperms.net/wiki) | Doc plugin | A | EN | Grades et permissions ; commencer par la page *Usage*. |
| PLG-07 | [Wiki EssentialsX](https://essentialsx.net/wiki/Home.html) | Doc plugin | A | EN | Commandes de base (`/home`, `/tpa`, `/spawn`, économie). |
| PLG-08 | [EssentialsX — Modules](https://essentialsx.net/wiki/Module-Breakdown) | Doc plugin | A | EN | Modules Chat, Spawn, Discord, AntiBuild. |
| PLG-09 | [Vault](https://www.spigotmc.org/resources/vault.34315/) | Doc plugin | A | EN | Pont entre le plugin d'économie et les autres plugins. |
| PLG-10 | [Wiki PlaceholderAPI](https://github.com/PlaceholderAPI/PlaceholderAPI/wiki) | Doc plugin | A | EN | Variables (`%player_name%`) utilisables dans le chat, le TAB, les hologrammes. |
| PLG-11 | [Doc WorldEdit](https://worldedit.enginehub.org/) | Doc plugin | A | EN | Copier, coller et modifier des zones. |
| PLG-12 | [Doc FastAsyncWorldEdit](https://intellectualsites.gitbook.io/fastasyncworldedit) | Doc plugin | A | EN | Version plus rapide de WorldEdit pour les grosses modifications. |
| PLG-13 | [WorldGuard — Quick Start](https://worldguard.enginehub.org/en/latest/regions/quick-start/) | Doc plugin | A | EN | Créer des régions protégées. |
| PLG-14 | [WorldGuard — Region Flags](https://worldguard.enginehub.org/en/latest/regions/flags/) | Doc plugin | A | EN | Liste des flags (pvp, entry, greeting…). |
| PLG-15 | [CoreProtect — Commandes](https://docs.coreprotect.net/commands/) | Doc plugin | A | EN | Historique des blocs, inspection, rollback. |
| PLG-16 | [Wiki Multiverse](https://mvplugins.org/) | Doc plugin | A | EN | Gérer plusieurs mondes. |
| PLG-17 | [Wiki TAB](https://github.com/NEZNAMY/TAB/wiki) | Doc plugin | A | EN | Liste des joueurs et grades au-dessus de la tête. |
| PLG-18 | [ViaVersion sur Hangar](https://hangar.papermc.io/ViaVersion/ViaVersion) | Doc plugin | A | EN | Laisser entrer des joueurs en version plus récente. |
| PLG-19 | [spark](https://spark.lucko.me/) | Doc plugin | A | EN | Profiler de performances (détail en `OPT`). |

**Faits clés :**

- Toujours télécharger depuis la page officielle du plugin (`PLG-01` à `PLG-05`), jamais depuis un site de reupload.
- LuckPerms donne des permissions mais ne crée aucune fonctionnalité : les noms de permissions sont dans la doc de chaque plugin (`PLG-06`).
- WorldGuard s'appuie sur WorldEdit pour sélectionner les zones (`PLG-13`).
- Commandes WorldGuard : `/rg define <nom>`, puis `/rg flag <nom> <flag> <valeur>` (`PLG-14`).
- Commandes CoreProtect : `/co inspect`, `/co lookup`, `/co rollback`, `/co restore`, `/co undo` (`PLG-15`).
- ViaVersion laisse entrer les versions plus récentes ; ViaBackwards et ViaRewind servent aux versions plus anciennes (`PLG-18`).

## 5. Configuration `CFG`

**Phase :** 5. Configuration · **Consulter quand :** avant de modifier un fichier `.yml`, de créer les grades ou d'écrire des messages colorés.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| CFG-01 | [How to Find and Fix YAML Config Errors](https://shockbyte.com/help/knowledgebase/articles/how-to-find-and-fix-yaml-config-errors) (Shockbyte) | Hébergeur | B | EN | Erreurs YAML classiques et comment les corriger. |
| CFG-02 | [LuckPerms — Usage](https://luckperms.net/wiki/Usage) | Doc plugin | A | EN | Groupes, héritage et contextes, pour débutants. |
| CFG-03 | [LuckPerms basics](https://client.falixnodes.net/guides/minecraft-plugins/luckperms-basics) (FalixNodes) | Hébergeur | B | EN | Résumé simple de LuckPerms et de ses limites. |
| CFG-04 | [MiniMessage — Format](https://docs.papermc.io/adventure/minimessage/format/) | Officiel | A | EN | Format moderne des messages : couleurs, dégradés, liens cliquables. |

**Faits clés :**

- YAML : indenter avec des espaces, jamais des tabulations ; aligner les enfants sous leur parent ; mettre un espace après `:` et `-` ; ne pas casser les guillemets (`CFG-01`).
- Toujours vérifier un fichier dans un validateur YAML avant de redémarrer (`CFG-01`).
- MiniMessage utilise des balises (`<red>`, `<gradient>`, `<#00ff00>`) au lieu des codes `&` ; Velocity et de plus en plus de plugins l'utilisent (`CFG-04`).
- Ne jamais utiliser `/reload` : redémarrer le serveur ou utiliser la commande de rechargement propre au plugin.
- Garder une copie du fichier avant chaque modification.

## 6. Réseau et proxy `NET`

**Phase :** 3. Hébergement · **Consulter quand :** pour relier plusieurs serveurs (lobby + modes de jeu) derrière une seule adresse.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| NET-01 | [Velocity — Server compatibility](https://docs.papermc.io/velocity/server-compatibility/) | Officiel | A | EN | Compatibilité de Velocity avec Paper, Spigot et les serveurs moddés. |
| NET-02 | [Velocity — Player information forwarding](https://docs.papermc.io/velocity/player-information-forwarding) | Officiel | A | EN | Les trois modes de forwarding et leur configuration. |
| NET-03 | [Velocity — Configuration](https://docs.papermc.io/velocity/configuration) | Officiel | A | EN | Toutes les options de `velocity.toml`. |
| NET-04 | [Velocity — FAQ](https://docs.papermc.io/velocity/faq) | Officiel | A | EN | Erreurs de connexion fréquentes et leurs causes. |
| NET-05 | [Configure Velocity Forwarding on Paper](https://mintservers.com/knowledgebase/configure-velocity-forwarding-on-paper) (MintServers) | Hébergeur | B | EN | Tutoriel côté Paper : désactiver BungeeCord dans `spigot.yml`, coller la clé secrète. |

**Faits clés :**

- Proxy recommandé : Velocity. La playlist parle de BungeeCord, possible mais moins sécurisé (`NET-02`).
- Modes de forwarding, du plus sûr au moins sûr : `modern`, BungeeGuard (BungeeCord + clé secrète), BungeeCord (`NET-02`).
- Le forwarding `modern` demande Paper 1.13.2 ou plus ; Spigot ne le gère pas (`NET-01`).
- Activer : `player-info-forwarding-mode = "modern"` dans `velocity.toml`, puis la même clé secrète côté Paper (`NET-02`, `NET-05`).
- Les serveurs derrière le proxy ne doivent jamais être joignables directement depuis Internet, sinon n'importe qui peut s'y connecter sous le pseudo d'un admin.

## 7. Sécurité `SEC`

**Phase :** 6. Sécurité · **Consulter quand :** avant d'installer un plugin d'origine douteuse, d'ouvrir le serveur au public ou en cas de comportement suspect.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| SEC-01 | [What to expect when you're expecting Minecraft Malware](https://madelinemiller.dev/blog/minecraft-malware/) (Maddy Miller) | Blog | A | EN | Comment les plugins infectés arrivent sur un serveur et quoi faire. Autrice développeuse de l'écosystème PaperMC/EngineHub. |
| SEC-02 | [Annonce malware de PaperMC](https://papermc.io/news/malware-announcement) | Officiel | A | EN | Réponse officielle à une vague de plugins infectés. |
| SEC-03 | [How a cracked Minecraft plugin compromised an entire VPS](https://dev.to/arzenlabscom/the-silent-epidemic-how-a-cracked-minecraft-plugin-compromised-an-entire-vps-1n1) | Blog | C | EN | Cas réel : plugin cracké, mineur de cryptomonnaie, VPS compromis. |
| SEC-04 | [Securing Your Minecraft Server](https://hosthavoc.com/blog/secure-your-minecraft-server) (Host Havoc) | Hébergeur | C | EN | Panorama des menaces : ForceOP, plugins piégés, RCON et SSH, DDoS. |
| SEC-05 | [Paper — Anti-Xray](https://docs.papermc.io/paper/anti-xray/) | Officiel | A | EN | Bloquer le X-ray sans plugin. |
| SEC-06 | [Grim Anticheat](https://grim.ac/) | Doc plugin | A | EN | Anticheat gratuit et open source par simulation du mouvement. |
| SEC-07 | [Wiki Grim](https://github.com/GrimAnticheat/Grim/wiki) | Doc plugin | A | EN | Installation et configuration de Grim. |
| SEC-08 | [Velocity — forwarding](https://docs.papermc.io/velocity/player-information-forwarding) | Officiel | A | EN | Empêcher l'usurpation de pseudo derrière un proxy (voir `NET`). |

**Faits clés :**

- Risque n°1 d'un petit serveur : un plugin cracké ou « leak » contenant un malware (`SEC-01`, `SEC-03`).
- En cas d'infection, PaperMC recommande de réinstaller entièrement la machine, car le malware peut s'installer hors de Minecraft (`SEC-02`).
- Menaces courantes : exploits ForceOP, plugins piégés, RCON ou SSH mal protégés, DDoS (`SEC-04`).
- Grim supporte Minecraft Java 1.8 à 26.1 et demande Java 17 ou plus (`SEC-06`).
- Quatre réflexes : aucun plugin cracké ; mots de passe uniques et double authentification sur le panel, le SFTP et Discord ; Paper et plugins à jour ; sauvegardes quotidiennes stockées hors du serveur.

## 8. Optimisation et performances `OPT`

**Phase :** 7. Optimisation · **Consulter quand :** avant de toucher aux fichiers de performance, quand le serveur lag, ou avant l'ouverture.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| OPT-01 | [Minecraft server optimization guide](https://github.com/YouHaveTrouble/minecraft-optimization) (YouHaveTrouble) | Guide | A | EN | Référence de la communauté, à jour pour la 26.3 : chaque option de `server.properties`, `spigot.yml`, `bukkit.yml`, Paper et Purpur. |
| OPT-02 | [Paper Chan's Little Guide to Server Optimization](https://forums.papermc.io/threads/paper-chan%E2%80%99s-little-guide-to-minecraft-server-optimization.14/) | Guide | A | EN | Impact de chaque réglage sur le gameplay, mythes de l'optimisation. |
| OPT-03 | [Paper — Aikar's flags](https://docs.papermc.io/paper/aikars-flags/) | Officiel | A | EN | Options Java de démarrage. |
| OPT-04 | [spark](https://spark.lucko.me/) | Doc plugin | A | EN | Profiler, analyse mémoire, rapports de santé. |
| OPT-05 | [spark — Using the viewer](https://spark.lucko.me/docs/Using-the-viewer) | Doc plugin | A | EN | Lire un rapport de profilage. |
| OPT-06 | [Chunky — wiki](https://github.com/pop4959/Chunky/wiki) | Doc plugin | A | EN | Commandes et configuration du prégénérateur. |
| OPT-07 | [Chunky — Pregeneration](https://github.com/pop4959/Chunky/wiki/Pregeneration) | Doc plugin | A | EN | Bonnes pratiques de prégénération. |

**Faits clés :**

- Logiciels recommandés : Paper ou Purpur. À éviter : Bukkit, CraftBukkit, Spigot, et tout jar payant qui promet du « async » (`OPT-01`).
- Les plugins qui suppriment les items au sol sont inutiles : les réglages `merge-radius` et `alt-item-despawn-rate` font mieux (`OPT-01`).
- À éviter aussi : les mob stackers (sauf serveurs à spawners) et les plugins qui activent ou désactivent d'autres plugins en cours de route (`OPT-01`).
- La prégénération sert surtout aux cartes web (Dynmap, Pl3xMap) sur les versions récentes ; chaque dimension a besoin de sa propre bordure (`OPT-01`). La playlist la présente comme indispensable : la source `OPT-01` l'emporte.
- Désactiver les plugins de carte pendant une prégénération (`OPT-07`).
- Diagnostiquer un lag : `/spark profiler`, puis ouvrir le lien généré (`OPT-05`).

## 9. Économie et rétention `ECO` `RET`

**Phase :** 8. Game design, 13. Après l'ouverture · **Consulter quand :** pour fixer les prix et les gains, concevoir l'accueil des nouveaux joueurs, ou quand les joueurs partent.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| ECO-01 | [What is game economy design](https://machinations.io/articles/what-is-game-economy-design) (Machinations) | Guide | B | EN | Bases : sources de ressources, dépenses, équilibre. |
| ECO-02 | [Sinks & Faucets](https://medium.com/1kxnetwork/sinks-faucets-lessons-on-designing-effective-virtual-game-economies-c8daf6b88d05) (1kx) | Blog | B | EN | Leçons tirées de vrais MMO. |
| ECO-03 | [The F-Words of MMOs: Faucets](https://gamedeveloper.com/design/the-f-words-of-mmos-faucets) (Simon Ludgate, Game Developer) | Guide | B | EN | Entrées et sorties d'argent vues par un spécialiste des économies de MMO. |
| ECO-04 | [How Inflation Happens in Minecraft Server Economies](https://www.mc-mod.net/how-inflation-happens-in-minecraft-server-economies/) (MC-Mod) | Blog | C | EN | Application à Minecraft ; généraliste, sans données. |
| ECO-05 | *Game Mechanics: Advanced Game Design* (Ernest Adams et Joris Dormans) — [chapitre Machinations](https://www.oreilly.com/library/view/game-mechanics-advanced/9780132946728/ch05.html) | Livre | A | EN | Référence pour modéliser une économie de jeu avec des diagrammes. |
| RET-01 | [How to Create a Welcoming Onboarding Experience](https://blogs.keystonebuilds.net/welcoming-onboarding-experience-for-new-players/) (Keystone) | Blog | C | EN | Les 5 premières minutes d'un nouveau joueur. |
| RET-02 | [Designing With Purpose](https://blogs.keystonebuilds.net/designing-with-purpose-making-every-area-on-your-server-count/) (Keystone) | Blog | C | EN | Spawn et map où chaque zone a un rôle ; zones débloquées au fil de la progression. |
| RET-03 | [Keeping players on your Minecraft Server](https://medium.com/shockbyte/keeping-players-on-your-minecraft-server-86f65e7165a2) (Shockbyte, 2017) | Hébergeur | C | EN | Expérience unique et communauté hors du jeu. |
| RET-04 | [Top 9 Ways To Make A Survival Server](https://exputer.com/guides/minecraft-survival-server/) (eXputer) | Blog | C | EN | Progression longue, identité claire, règles justes. |

**Faits clés :**

- Une économie saine équilibre les sources d'argent (faucets) et les puits qui en retirent (sinks) (`ECO-01`, `ECO-02`).
- Proposer régulièrement du contenu de fin de jeu qui consomme des ressources (`ECO-02`).
- Causes d'inflation sur Minecraft : fermes automatiques, PNJ qui achètent sans limite, prix fixes, classements de richesse publics (`ECO-04`).
- Puits possibles : taxes sur les échanges, prix des claims, boutique admin de cosmétiques, réparations chères (`ECO-04`).
- Un nouveau joueur doit comprendre le concept, sentir qu'il y a du monde et avoir un objectif dans ses 5 premières minutes (`RET-01`).
- Méthode de la checklist à compléter : pour chaque source d'argent, prévoir un puits qui la compense, et surveiller `/baltop` chaque semaine.

## 10. Mode survie `SUR`

**Phase :** 1. Concept, 4. Plugins · **Consulter quand :** pour construire un serveur survie : protection des terrains, progression, métiers et économie entre joueurs.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| SUR-01 | [GriefPrevention — Troubleshooting](https://dev.bukkit.org/projects/grief-prevention/pages/troubleshooting-and-common-questions) | Doc plugin | A | EN | Questions fréquentes sur les claims et la cohabitation avec WorldGuard. |
| SUR-02 | [GriefPrevention — Setup and Configuration](https://dev.curseforge.com/projects/grief-prevention/pages/setup-and-configuration) | Doc plugin | A | EN | Modes de claims par monde : Survival, Creative, SurvivalRequiringClaims, Disabled. |
| SUR-03 | [How to Set Up Land Claims with GriefPrevention](https://help.freakhosting.com/games/minecraft/claims-and-land-protection-griefprevention.md) (FreakHosting) | Hébergeur | B | EN | Tutoriel joueur et admin : pelle en or, commandes `/trust` et `/untrust`. |
| SUR-04 | [Wiki officiel mcMMO](https://wiki.mcmmo.org/) | Doc plugin | A | EN | Compétences RPG (minage, combat, pêche…), commandes, permissions. |
| SUR-05 | [How to Build an mcMMO Minecraft Server](https://www.holy.gg/en/post/minecraft-mcmmo-server-guide) (Holy.gg) | Hébergeur | C | EN | Construire une survie autour de mcMMO : spawn explicatif, quêtes, boutiques, grades. |
| SUR-06 | [Jobs Reborn sur GitHub](https://github.com/Zrips/Jobs) | Doc plugin | A | EN | Métiers qui payent les actions des joueurs ; installation avec CMILib. |
| SUR-07 | [Jobs Reborn: setting up RPG jobs](https://mineguard.pro/en/blog/jobs-reborn-server-setup-rpg-guide) (MineGuard, 2026) | Guide | B | EN | Configuration des métiers, intégration économie, zones sans métiers. |
| SUR-08 | [Best Minecraft Server Setups for Survival Worlds](https://blogs.keystonebuilds.net/best-minecraft-server-setups-for-survival-worlds/) (Keystone) | Blog | C | EN | Plugins de base, économie, design du spawn, erreurs courantes. |
| SUR-09 | [Top 9 Ways To Make A Survival Server](https://exputer.com/guides/minecraft-survival-server/) (eXputer) | Blog | C | EN | Piliers d'une bonne survie : progression, monde, identité, accueil. |

**Faits clés :**

- GriefPrevention : claims à la pelle en or, surface de claim qui grandit avec le temps de jeu, sans tricherie possible par l'AFK (`SUR-02`).
- GriefPrevention se combine avec WorldGuard : WorldGuard réservé aux admins pour les zones spéciales, GriefPrevention pour les joueurs (`SUR-01`).
- Si les joueurs survie doivent claim avant de construire, vérifier que leur monde n'est pas dans la liste « creative rules worlds » (`SUR-01`).
- Jobs Reborn demande la librairie CMILib et un plugin d'économie compatible Vault ; ne le télécharger que depuis SpigotMC ou GitHub (`SUR-06`, `SUR-07`).
- Désactiver les métiers au spawn et dans la zone d'échange, pour éviter les gains parasites (`SUR-07`).
- mcMMO = compétences, Jobs Reborn = métiers payés : les deux se complètent (`SUR-07`).
- Erreur fréquente : un nouveau joueur qui ne sait pas quoi faire dans ses premières minutes repart (`SUR-08`).

## 11. Mode skyblock `SKY`

**Phase :** 1. Concept, 4. Plugins · **Consulter quand :** pour choisir le plugin cœur du skyblock, ses addons et la progression des îles.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| SKY-01 | [Documentation BentoBox](https://docs.bentobox.world/) | Doc plugin | A | EN | Plateforme gratuite et open source qui fait tourner plusieurs modes à îles sur un même serveur ; guide « premières 30 minutes ». |
| SKY-02 | [BentoBox — Addons](https://docs.bentobox.world/en/latest/BentoBox/About/Addons/) | Doc plugin | A | EN | Liste des modes de jeu et des addons, où les installer. |
| SKY-03 | [BentoBox — FAQ](https://docs.bentobox.world/en/latest/FAQ/) | Doc plugin | A | EN | Installation, versions, équipes, Level, Challenges, erreurs fréquentes. |
| SKY-04 | [BSkyBlock sur Hangar](https://hangar.papermc.io/BentoboxWorld/SkyBlock-BSkyBlock) | Doc plugin | A | EN | Skyblock classique : installation et commandes. |
| SKY-05 | [AOneBlock sur CurseForge](https://www.curseforge.com/minecraft/bukkit-plugins/oneblock-aoneblock) | Doc plugin | A | EN | Variante OneBlock : un bloc magique qui se régénère, par phases. |
| SKY-06 | [Wiki SuperiorSkyblock2](https://wiki.bg-software.com/superiorskyblock) | Doc plugin | A | EN | Alternative très configurable : missions, améliorations d'île, permissions, placeholders. |

**Faits clés :**

- BentoBox seul ne fait rien : il faut au moins un addon de mode de jeu (BSkyBlock, AOneBlock, AcidIsland…) (`SKY-02`).
- Les addons BentoBox ne vont pas dans `plugins/` mais dans `plugins/BentoBox/addons/` (`SKY-02`).
- BSkyBlock demande Paper 1.20.6 ou plus ; commandes joueur `/island`, `/island team`, `/island settings`, admin `/bsbadmin` (`SKY-04`).
- Addons conseillés avec BSkyBlock : Level (niveau d'île et classement) et Challenges (objectifs et récompenses) (`SKY-04`).
- Toute mise à jour de Minecraft impose de mettre à jour BentoBox et ses addons en même temps (`SKY-03`).
- AOneBlock : la ressource est rare d'une autre façon, pas besoin de générateur à cobblestone (`SKY-05`).
- Économie skyblock : appliquer les règles `ECO` (sources et puits), car les générateurs et fermes produisent sans limite.

## 12. Mode créatif `CRE`

**Phase :** 1. Concept, 4. Plugins · **Consulter quand :** pour monter un serveur créatif en parcelles (plots) ou un serveur de build, et pour équiper les builders.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| CRE-01 | [Documentation PlotSquared](https://intellectualsites.gitbook.io/plotsquared) | Doc plugin | A | EN | Mondes en parcelles : générateurs, configuration, flags, intégration WorldEdit/FAWE. |
| CRE-02 | [PlotSquared sur GitHub](https://github.com/IntellectualSites/PlotSquared) | Doc plugin | A | EN | Code source, téléchargement et addons officiels. |
| CRE-03 | [PlotSquared plugin guide](https://minecraft.how/blog/post/plotsquared-minecraft-plugin-guide) (minecraft.how) | Blog | C | EN | Présentation générale et pièges courants. |
| CRE-04 | [Doc FastAsyncWorldEdit](https://intellectualsites.gitbook.io/fastasyncworldedit) | Doc plugin | A | EN | Outil principal des builders, compatible avec PlotSquared. |
| CRE-05 | [VoxelSniper Reimagined](https://www.spigotmc.org/resources/voxelsniper-reimagined-1-19-compatible.104989/) | Doc plugin | B | EN | Brosses à distance pour sculpter le terrain. |
| CRE-06 | [Arcaniax (goBrush, goPaint)](https://www.patreon.com/cw/arcaniax) | Doc plugin | B | EN | Brosses gratuites goBrush et goPaint ; Arceon réservé aux soutiens Patreon. |
| CRE-07 | [GriefPrevention — Setup and Configuration](https://dev.curseforge.com/projects/grief-prevention/pages/setup-and-configuration) | Doc plugin | A | EN | Mode de claims « Creative » pour un monde créatif libre sans parcelles. |

**Faits clés :**

- PlotSquared gère les mondes en parcelles et peut aussi créer des parcelles dans un monde existant (`CRE-01`).
- PlotSquared 6.0.0 et plus demande Java 17 (`CRE-01`).
- PlotSquared est le choix standard pour les serveurs de parcelles et les communautés créatives (`CRE-03`).
- VoxelSniper sert à sculpter de grandes zones de terrain à distance ; à réserver aux builders et au staff (`CRE-05`).
- Arceon peut être utilisé sur un serveur public, mais seulement avec l'accord de son auteur (`CRE-06`).
- En créatif, limiter WorldEdit aux grades de confiance et garder CoreProtect (`PLG-15`) pour annuler les dégâts.

## 13. Builds et contenu custom `BLD`

**Phase :** 9. Builds et identité · **Consulter quand :** pour acheter ou trouver un spawn, ajouter des items, blocs ou mobs custom.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| BLD-01 | [BuiltByBit — Builds](https://www.builtbybit.com/resources/minecraft/builds/) | Marché | C | EN | Spawns, hubs et maps par mode de jeu, en `.schem`. |
| BLD-02 | [Planet Minecraft](https://www.planetminecraft.com/) | Communauté | B | EN | Maps et schematics gratuits, blogs de la communauté. |
| BLD-03 | [Wiki ItemsAdder](https://itemsadder.devs.beer/) | Doc plugin | A | EN | Items, blocs, meubles et interfaces custom, resource pack généré. Plugin payant. |
| BLD-04 | [Wiki MythicMobs](https://git.mythiccraft.io/mythiccraft/MythicMobs/-/wikis/home) | Doc plugin | A | EN | Mobs et boss avec compétences. |
| BLD-05 | [Wiki ModelEngine — MythicMobs](https://wiki.mythiccraft.io/modelengine/MythicMobs) | Doc plugin | A | EN | Modèles 3D animés pour les mobs MythicMobs. |
| BLD-06 | [MythicMobs — Model Engine](https://wiki.mythiccraft.io/mythicmobs/Model-Engine) | Doc plugin | A | EN | Exemple complet d'un mob avec modèle et animation. |
| BLD-07 | [BetterModel](https://modrinth.com/plugin/BetterModel) | Doc plugin | B | EN | Alternative gratuite à ModelEngine, compatible MythicMobs. |

**Faits clés :**

- Vérifier la licence d'utilisation de chaque build acheté (`BLD-01`).
- Un build `.schem` se colle avec WorldEdit ou FAWE (`PLG-11`, `PLG-12`).
- ModelEngine demande un resource pack custom ; les modèles sont réalisés dans Blockbench (fichier `.bbmodel`) (`BLD-05`, `BLD-06`).
- Ordre de rechargement donné par la playlist : `/meg reload`, puis `/mm reload`, puis `/iazip`.
- Pour un premier serveur : adapter un spawn existant et garder le temps pour le gameplay ; le contenu custom vient après validation du concept.

## 14. Créer son plugin `DEV`

**Phase :** 4. Plugins · **Consulter quand :** quand aucun plugin existant ne fait ce que veut le serveur, ou pour ajouter une mécanique unique.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| DEV-01 | [Dev.java — Learn](https://dev.java/learn/) | Officiel | A | EN | Apprendre Java : bases du langage, programmation objet, outils du JDK. |
| DEV-02 | [Paper — Development guide](https://docs.papermc.io/paper/dev/getting-started/) | Officiel | A | EN | Point d'entrée du développement de plugins Paper. |
| DEV-03 | [Paper — Project setup](https://docs.papermc.io/paper/dev/project-setup/) | Officiel | A | EN | Créer le projet dans IntelliJ, ajouter Paper en dépendance, classe principale, `plugin.yml`. |
| DEV-04 | [Paper — Command API](https://docs.papermc.io/paper/dev/api/command-api/) | Officiel | A | EN | Créer des commandes avec Brigadier : arbres de commandes, arguments. |
| DEV-05 | [Paper — Documentation développeur](https://docs.papermc.io/paper/dev/) | Officiel | A | EN | Événements, entités, inventaires, scheduler, recettes, particules, débogage. |
| DEV-06 | [Paper — llms.txt](https://docs.papermc.io/llms.txt) | Officiel | A | EN | Index de toute la doc PaperMC au format texte, pensé pour être lu par une IA. |
| DEV-07 | [Minecraft Development pour IntelliJ](https://mcdev.io/) | Outil | A | EN | Plugin IntelliJ gratuit qui crée un projet Paper, Spigot ou Velocity prêt à coder. |
| DEV-08 | [run-paper (Gradle)](https://plugins.gradle.org/plugin/xyz.jpenilla.run-paper) | Outil | A | EN | Tâche Gradle qui télécharge et lance un serveur Paper avec ton plugin pour le tester. |
| DEV-09 | [Documentation Skript](https://docs.skriptlang.org/) | Doc plugin | A | EN | Alternative sans Java : scripts en anglais simple (commandes, événements, variables). |
| DEV-10 | [Skript sur GitHub](https://github.com/SkriptLang/Skript) | Doc plugin | A | EN | Installation, versions supportées, rythme des mises à jour. |

**Faits clés :**

- L'équipe Paper utilise IntelliJ IDEA ; le guide officiel est écrit pour cet éditeur (`DEV-03`).
- Dépendance Gradle : dépôt `https://repo.papermc.io/repository/maven-public/`, puis `compileOnly("io.papermc.paper:paper-api:<version>")` (`DEV-03`).
- Le fichier `plugin.yml` va dans le dossier `resources` ; la classe principale hérite de `JavaPlugin` (`DEV-03`).
- Les commandes modernes utilisent Brigadier, enregistrées via l'événement `LifecycleEvents.COMMANDS` (`DEV-04`).
- Minecraft Development pour IntelliJ fonctionne avec l'édition gratuite Community et couvre Spigot, Paper et Velocity (`DEV-07`).
- `run-paper` ajoute une tâche `runServer` pour lancer un serveur de test avec le plugin compilé (`DEV-08`).
- Skript demande Paper et permet de créer des commandes et mécaniques sans apprendre Java ; utile pour prototyper (`DEV-09`, `DEV-10`).
- Aide en direct : salon `#paper-dev` du Discord PaperMC (`COM-03`).
- Parcours conseillé : bases de Java (`DEV-01`) → IntelliJ + Minecraft Development (`DEV-07`) → projet Gradle avec `paper-api` (`DEV-03`) → commandes et événements (`DEV-04`, `DEV-05`) → tests avec `run-paper` (`DEV-08`) → serveur de dev avant production.

## 15. Staff, modération et Discord `STF`

**Phase :** 10. Staff · **Consulter quand :** pour recruter et former des modérateurs, écrire le règlement ou sécuriser le Discord.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| STF-01 | [Moderator Recruitment](https://discord.com/community/moderator-recruitment) (Discord) | Officiel | A | EN | Taille de l'équipe, repérer les candidats, éviter l'épuisement. |
| STF-02 | [Training and Onboarding New Moderators](https://discord.com/moderation/4405231667735-314-training-and-onboarding-new-moderators) (Discord) | Officiel | A | EN | Former les nouveaux modérateurs, parrainage. |
| STF-03 | [Staff onboarding guide](https://wiki.retromc.org/Staff_onboarding_guide) (RetroMC) | Communauté | B | EN | Exemple réel de hiérarchie de staff sur un serveur Minecraft. |
| STF-04 | [Choosing your staff](https://www.planetminecraft.com/blog/choosing-your-staff---tutorial/) (Planet Minecraft) | Blog | C | EN | Modèle de candidature et période d'essai. |
| STF-05 | [The moderation playbook](https://client.falixnodes.net/guides/game-servers/minecraft-moderation-playbook) (FalixNodes) | Hébergeur | B | EN | Règles claires, rollbacks, sanctions, appels, journal du staff. |
| STF-06 | [Developing Server Rules](https://discord.com/moderation/1500000176081-203-developing-server-rules) (Discord) | Officiel | A | EN | Écrire un règlement. |
| STF-07 | [Four steps to a super safe server](https://discord.com/safety/360043653152-four-steps-to-a-super-safe-server) (Discord) | Officiel | A | EN | Rôles, vérification, double authentification des modérateurs. |
| STF-08 | [Securing your server](https://discord.com/community/securing-your-server) (Discord) | Officiel | A | EN | AutoMod, filtres, signalement de raid. |
| STF-09 | [DiscordSRV](https://modrinth.com/plugin/discordsrv) | Doc plugin | A | EN | Relier chat Minecraft et Discord, synchroniser les rôles. |

**Faits clés :**

- Trop peu de modérateurs pour trop de tâches mène à l'épuisement de l'équipe (`STF-01`).
- Bonne méthode de recrutement : laisser l'équipe actuelle recommander des joueurs observés dans leur comportement habituel (`STF-01`).
- Former chaque nouveau modérateur et lui attribuer un parrain expérimenté (`STF-02`).
- Période d'essai : 2 semaines chez RetroMC avant d'intégrer l'équipe ; hiérarchie Helper, Modérateur, Admin (`STF-03`).
- Période d'essai sans commandes de modération pour juger l'attitude avant de donner des pouvoirs (`STF-04`).
- Discord : activer AutoMod, un niveau de vérification élevé et la double authentification obligatoire pour la modération (`STF-07`, `STF-08`).

## 16. Lancement, promotion et boutique `LCH`

**Phase :** 11. Bêta, 12. Lancement · **Consulter quand :** pour se faire connaître, recevoir des votes, ouvrir un site ou une boutique.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| LCH-01 | [How to Advertise your Minecraft Server](https://shockbyte.com/help/knowledgebase/articles/how-to-advertise-your-minecraft-server) (Shockbyte) | Hébergeur | B | EN | Checklist avant la pub et où publier. |
| LCH-02 | [Minecraft-MP — serveurs en France](https://minecraft-mp.com/server-s237136) | Communauté | C | EN | Site de classement international avec une section France. |
| LCH-03 | [Minecraft IP List — serveurs français](https://www.minecraftiplist.com/server-tags/Francais) | Communauté | C | FR | Annuaire avec un tag serveurs francophones. |
| LCH-04 | [Classement des serveurs Minecraft francophones](https://www.next-stage.fr/2026/09/serveurs-prives-minecraft-classement.html) (Next Stage, 2026) | Blog | C | FR | Serveurs FR les plus votés : étude de la concurrence. |
| LCH-05 | [Installer et configurer NuVotifier](https://help.freakhosting.com/games/minecraft/how-to-install-configure-votifier-on-your-minecraft-server) (FreakHosting) | Hébergeur | B | EN | Recevoir les votes des sites de classement. |
| LCH-06 | [Azuriom](https://azuriom.com/) | Outil | A | FR | CMS gratuit pour serveurs de jeu : site, boutique, votes. |
| LCH-07 | [Tebex — Minecraft: Java Edition](https://docs.tebex.io/store/tebex-control-panel/game-servers/minecraft-java-edition) | Doc plugin | A | EN | Boutique hébergée : paiements, livraison automatique en jeu. |
| LCH-08 | [Tebex — FAQ](https://docs.tebex.io/creators/faq) | Doc plugin | A | EN | Configuration de la boutique et abonnement. |

**Faits clés :**

- Ne pas faire de pub avant que le serveur soit entièrement prêt : builds, grades, boutique, réglages (`LCH-01`).
- Utiliser un nom de domaine personnalisé comme adresse du serveur (`LCH-01`).
- NuVotifier ne donne aucune récompense seul : il faut un second plugin comme VotingPlugin (`LCH-05`).
- Ne jamais partager la clé privée de NuVotifier ; seule la clé publique va aux sites de classement (`LCH-05`).
- Azuriom est gratuit, open source, traduit en français, et gère boutique et votes (`LCH-06`).
- Avant d'ouvrir la boutique, vérifier chaque article avec les règles `REG`.

## 17. Communautés d'entraide `COM`

**Phase :** toutes · **Consulter quand :** quand aucune source ci-dessus ne répond. Poser sa question avec la version de Paper, la liste des plugins et l'erreur complète de la console.

| ID | Source | Type | Fiabilité | Langue | Contenu clé |
| --- | --- | --- | --- | --- | --- |
| COM-01 | [Playlist Foxtray — Créer son serveur de A à Z](https://youtube.com/playlist?list=PLKrpZ_LKfNEIJsj6D4Yl3IRkpSDg2k2jt) | Guide | B | FR | Source de départ du projet, résumée dans la checklist. Vidéos anciennes à recouper (1.8, Spigot). |
| COM-02 | [Running A Minecraft Server](https://madelinemiller.dev/blog/series/running-a-minecraft-server/) (Maddy Miller) | Blog | A | EN | Série complète sur l'administration d'un serveur, à commencer par [The Ultimate Guide](https://madelinemiller.dev/blog/ultimate-guide-running-minecraft-server/). |
| COM-03 | [Discord PaperMC](https://docs.papermc.io/misc/contact) | Communauté | A | EN | Aide officielle Paper et Velocity, salon `#paper-dev` pour les développeurs. |
| COM-04 | [HelpChat](https://helpch.at/discord) (Discord) | Communauté | B | EN | Entraide propriétaires de serveurs et développeurs ; équipe de PlaceholderAPI. |
| COM-05 | [r/admincraft](https://www.reddit.com/r/admincraft/) (Reddit) | Communauté | B | EN | Forum de référence des administrateurs de serveurs Minecraft. |
| COM-06 | [r/MinecraftServer](https://discord.com/servers/r-minecraftserver-737554038974971975) (Discord) | Communauté | C | EN | Aide à la configuration et recherche de joueurs. |
| COM-07 | [Discord — Safety and moderation](https://discord.com/community-moderation-safety) | Officiel | A | EN | Bibliothèque complète des guides de modération Discord. |

**Faits clés :**

- Le forum PaperMC a été fermé ; l'aide officielle passe par Discord (`COM-03`).
- À chaque nouvelle version de Minecraft, relire dans cet ordre : `DOC`, pages des plugins installés, `OPT-01`.
