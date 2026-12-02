package fr.blockox.prison;

/** Le prison.yml de depart, ecrit au premier demarrage. FABRIQUE a partir de docs/prison_a_remplir.xlsx : on change les
 * chiffres dans plugins/Blockoxia/prison.yml (sur le serveur), pas ici.
 * YML_PIOCHE (etape 2) est ajoute a la fin d'un prison.yml qui ne l'a pas encore. */
final class PrisonDefauts {
    private PrisonDefauts() {
    }

    /** Etape 2 : la pioche (onglet Pioches de l'Excel, revu par Matheo le 01/12), les tokens, le sac a dos. Prix en TOKENS.
     * prix = niveau 1 ; chaque niveau coute (multiplicateur x le precedent). par-prestige = niveaux max en plus par prestige.
     * chance / taille / profondeur : [niveau 1, niveau max] (entre les deux : en ligne droite). */
    static final String YML_PIOCHE = """

            # ---------- Etape 2 : la pioche ----------
            # Les TOKENS : la monnaie des ameliorations de pioche et du sac. Chaque bloc mine a cette chance d'en donner 1
            # (le Chercheur de tokens l'augmente).
            tokens:
              chance: 0.005
            # Le minerai d'emeraude rouge : ULTRA RARE (Matheo, 01/12). Chaque bloc pose dans une mine a cette chance d'en etre un.
            # Bloc PROVISOIRE : a remplacer par le bloc du pack quand Meox l'aura ajoute.
            speciaux:
              emeraude-rouge: {bloc: RAW_IRON_BLOCK, chance: 0.0002}
            # Les ameliorations de la pioche (/pioche ou Maj + clic droit avec la pioche). Prix en tokens.
            ameliorations:
              efficacite: {nom: "Efficacité", icone: GOLDEN_PICKAXE, max: 10, prix: 5, multiplicateur: 1.4, par-prestige: 0, texte: "Mine plus vite"}
              fortune: {nom: "Fortune", icone: DIAMOND, max: 50, prix: 3, multiplicateur: 1.08, par-prestige: 10, par-niveau: 0.5, texte: "Plus d'objets par bloc"}
              hate: {nom: "Hâte", icone: SUGAR, max: 3, prix: 50, multiplicateur: 2, par-prestige: 0, texte: "Effet Hâte quand tu tiens ta pioche"}
              # Explosion : a CHAQUE coup, casse des blocs AU HASARD dans une boule de rayon 3 : 1 bloc au niveau 1,
              # toute la boule au niveau max. 178 niveaux = les 178 blocs de la boule (niveau N = N blocs).
              explosion: {nom: "Explosion", icone: TNT, max: 178, prix: 5, multiplicateur: 1.02, par-prestige: 0, chance: [1, 1], taille: [3, 3], texte: "Casse des blocs au hasard autour (rayon 3)"}
              foreuse: {nom: "Foreuse", icone: HOPPER, max: 20, prix: 20, multiplicateur: 1.2, par-prestige: 2, chance: [0.001, 0.02], texte: "Parfois, casse toute la couche de la mine"}
              boxfinder: {nom: "Chercheur de lootbox", icone: CHEST, max: 25, prix: 5, multiplicateur: 1.12, par-prestige: 5, par-niveau: 0.2, texte: "Trouve plus de lootbox en minant"}
              vente-auto: {nom: "Vente auto", icone: GOLD_INGOT, max: 1, prix: 150, multiplicateur: 1, par-prestige: 0, texte: "Les blocs sont vendus dès que tu les casses"}
              marchand: {nom: "Marchand", icone: EMERALD, max: 20, prix: 10, multiplicateur: 1.2, par-prestige: 4, par-niveau: 0.025, texte: "Tes ventes rapportent plus"}
              vision-nocturne: {nom: "Vision nocturne", icone: ENDER_EYE, max: 1, prix: 25, multiplicateur: 1, par-prestige: 0, texte: "Tu vois dans le noir"}
              token-finder: {nom: "Chercheur de tokens", icone: SUNFLOWER, max: 25, prix: 10, multiplicateur: 1.15, par-prestige: 5, par-niveau: 0.04, texte: "Plus de tokens en minant"}
              # Excavation : a CHAQUE coup, mine un carre plat autour du bloc : 2x2 au niveau 1, 3x3 au 2... 7x7 au 6.
              excavation: {nom: "Excavation", icone: IRON_SHOVEL, max: 6, prix: 50, multiplicateur: 1.35, par-prestige: 0, chance: [1, 1], taille: [2, 7], texte: "Mine un carré à chaque coup"}
              loto: {nom: "Loto", icone: GOLD_NUGGET, max: 20, prix: 15, multiplicateur: 1.2, par-prestige: 4, chance: [0.001, 0.02], gain: 10, texte: "Parfois, un bloc vaut 10 fois plus"}
              aimant-essence: {nom: "Aimant à essence", icone: AMETHYST_SHARD, max: 25, prix: 10, multiplicateur: 1.15, par-prestige: 5, chance: [0.002, 0.05], texte: "Parfois, tu gagnes de l'essence"}
              casseur-de-mine: {nom: "Casseur de mine", icone: NETHER_STAR, max: 3, prix: 400, multiplicateur: 2.5, par-prestige: 1, chance: [0.000005, 0.00002], texte: "Très rarement, casse toute la mine d'un coup"}
              auto-cuisson: {nom: "Auto-cuisson", icone: FURNACE, max: 1, prix: 100, multiplicateur: 1, par-prestige: 0, texte: "Les minerais sortent déjà cuits"}
            # Le sac a dos (prix en tokens) : quand l'inventaire est plein, les objets vont dedans ; /vendre le vide aussi.
            # Niveau 1 presque gratuit (on l'achete dans sa 1re heure), puis de plus en plus cher (idee de Meox, docs/prison.md).
            sac:
              capacite: [500, 1000, 2000, 4000, 8000, 16000, 32000, 64000, 128000, 256000]
              prix: [2, 4, 7, 13, 24, 43, 77, 139, 250, 450]
            """;

    static final String YML = """
            # Les reglages de la Prison (Les Mines Rouges). Fabrique a partir de docs/prison_a_remplir.xlsx (valide par Matheo et Meox).
            # Changer un chiffre ici puis /prisonadmin recharger (ou redemarrer). Les textes vus par les joueurs : en francais, mots simples.
            monde: prison
            # false = seuls les testeurs (permission blockoxia.prison.test) peuvent entrer. A mettre a true le jour de l'ouverture.
            ouverte: false
            monnaie:
              nom: dollars
              symbole: "$"
            # Les 26 rangs, dans l'ordre. prix = ce que coute le passage au rang SUIVANT (le Z mene au prestige).
            # minutes = le temps de jeu vise pour passer ce rang (pour info, sert a regler les prix).
            rangs:
              A: {titre: "Prisonnier", zone: "La Fosse", couleur: "#FF4755", prix: 1000, minutes: 2.5}
              B: {titre: "Prisonnier", zone: "La Fosse", couleur: "#FF478C", prix: 1740, minutes: 3.5}
              C: {titre: "Prisonnier", zone: "La Fosse", couleur: "#FF9A47", prix: 3020, minutes: 4.5}
              D: {titre: "Prisonnier", zone: "La Fosse", couleur: "#FFA347", prix: 5250, minutes: 5.5}
              E: {titre: "Mineur", zone: "Les Galeries", couleur: "#FF9E47", prix: 9120, minutes: 6.5}
              F: {titre: "Mineur", zone: "Les Galeries", couleur: "#FFDB47", prix: 15850, minutes: 8}
              G: {titre: "Mineur", zone: "Les Galeries", couleur: "#FFDB47", prix: 27540, minutes: 9.5}
              H: {titre: "Mineur", zone: "Les Galeries", couleur: "#FFF047", prix: 47860, minutes: 11}
              I: {titre: "Tailleur", zone: "La Carrière", couleur: "#CAFF47", prix: 83180, minutes: 12.5}
              J: {titre: "Tailleur", zone: "La Carrière", couleur: "#47FF63", prix: 144540, minutes: 14}
              K: {titre: "Tailleur", zone: "La Carrière", couleur: "#47FFBF", prix: 251190, minutes: 16}
              L: {titre: "Tailleur", zone: "La Carrière", couleur: "#47FFA7", prix: 436520, minutes: 18}
              M: {titre: "Tailleur", zone: "La Carrière", couleur: "#47FFFF", prix: 758580, minutes: 20}
              N: {titre: "Fondeur", zone: "La Fournaise", couleur: "#47DDFF", prix: 1318260, minutes: 22}
              O: {titre: "Fondeur", zone: "La Fournaise", couleur: "#47BAFF", prix: 2290870, minutes: 24}
              P: {titre: "Fondeur", zone: "La Fournaise", couleur: "#4799FF", prix: 3981070, minutes: 26.5}
              Q: {titre: "Fondeur", zone: "La Fournaise", couleur: "#475EFF", prix: 6918310, minutes: 29}
              R: {titre: "Chef de mine", zone: "Le Cœur rouge", couleur: "#4771FF", prix: 12022640, minutes: 31.5}
              S: {titre: "Chef de mine", zone: "Le Cœur rouge", couleur: "#7547FF", prix: 20892960, minutes: 34}
              T: {titre: "Chef de mine", zone: "Le Cœur rouge", couleur: "#9447FF", prix: 36307810, minutes: 36.5}
              U: {titre: "Chef de mine", zone: "Le Cœur rouge", couleur: "#AF47FF", prix: 63095730, minutes: 39}
              V: {titre: "Chef de mine", zone: "Le Cœur rouge", couleur: "#B647FF", prix: 109647820, minutes: 41.5}
              W: {titre: "Libéré", zone: "La Veine royale", couleur: "#FF47E4", prix: 190546070, minutes: 43.5}
              X: {titre: "Libéré", zone: "La Veine royale", couleur: "#FF47C6", prix: 331131120, minutes: 45.5}
              Y: {titre: "Libéré", zone: "La Veine royale", couleur: "#FF47A1", prix: 575439940, minutes: 47}
              Z: {titre: "Libéré", zone: "La Veine royale", couleur: "#FF4785", prix: 1000000000, minutes: 48.5}
            # Le prix des rangs est multiplie par ce nombre selon le prestige (P1, P2, ...). Formule de l'equipe : le jeu doit etre long.
            prestige:
              multiplicateur-prix: [1.25, 1.5625, 2.4414, 3.8147, 5.9605, 9.3132, 14.5519, 22.7374, 35.5271, 55.5112]
            # Le prix de vente de chaque objet (en dollars). Un objet absent ne se vend pas.
            prix:
              COBBLESTONE: 8.8
              ANDESITE: 9.4
              DIORITE: 11
              GRANITE: 13
              TUFF: 19
              CALCITE: 21
              DRIPSTONE_BLOCK: 28
              COBBLED_DEEPSLATE: 35
              SANDSTONE: 43
              RED_SANDSTONE: 60
              TERRACOTTA: 86
              MOSSY_COBBLESTONE: 110
              BRICKS: 140
              NETHERRACK: 170
              BASALT: 240
              BLACKSTONE: 350
              MAGMA_BLOCK: 450
              RED_TERRACOTTA: 540
              RED_NETHER_BRICKS: 740
              NETHER_WART_BLOCK: 1200
              OBSIDIAN: 1700
              CRYING_OBSIDIAN: 2000
              END_STONE: 2600
              PURPUR_BLOCK: 3200
              QUARTZ_BLOCK: 4600
              AMETHYST_BLOCK: 7500
              COAL: 33
              RAW_COPPER: 39
              COPPER_INGOT: 49
              RAW_IRON: 47
              IRON_INGOT: 59
              LAPIS_LAZULI: 69
              RAW_GOLD: 84
              GOLD_INGOT: 100
              REDSTONE: 140
              DIAMOND: 290
              QUARTZ: 510
              ANCIENT_DEBRIS: 1200
              NETHERITE_SCRAP: 1500
              EMERALD: 1600
              IRON_BLOCK: 5600
              GOLD_BLOCK: 7700
              DIAMOND_BLOCK: 11000
              EMERALD_BLOCK: 15000
            # Les mines : taille (pour les mines de test), remplissage (minutes, ou des que ce % est mine), blocs avec leur poids (pour mille).
            mines:
              A:
                taille: [20, 20, 15]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {STONE: 804, COAL_ORE: 190}
              B:
                taille: [20, 20, 15]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {ANDESITE: 804, COAL_ORE: 190}
              C:
                taille: [20, 20, 15]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {DIORITE: 804, COAL_ORE: 120, COPPER_ORE: 70}
              D:
                taille: [20, 20, 15]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {GRANITE: 804, COPPER_ORE: 120, IRON_ORE: 70}
              E:
                taille: [25, 25, 18]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {TUFF: 804, COPPER_ORE: 120, IRON_ORE: 70}
              F:
                taille: [25, 25, 18]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {CALCITE: 804, IRON_ORE: 120, LAPIS_ORE: 70}
              G:
                taille: [25, 25, 18]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {DRIPSTONE_BLOCK: 804, IRON_ORE: 120, GOLD_ORE: 70}
              H:
                taille: [25, 25, 18]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {DEEPSLATE: 804, LAPIS_ORE: 120, GOLD_ORE: 70}
              I:
                taille: [30, 30, 20]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {SANDSTONE: 804, GOLD_ORE: 120, REDSTONE_ORE: 70}
              J:
                taille: [30, 30, 20]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {RED_SANDSTONE: 804, REDSTONE_ORE: 120, GOLD_ORE: 70}
              K:
                taille: [30, 30, 20]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {TERRACOTTA: 804, REDSTONE_ORE: 120, LAPIS_ORE: 70}
              L:
                taille: [30, 30, 20]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {MOSSY_COBBLESTONE: 804, GOLD_ORE: 120, DIAMOND_ORE: 70}
              M:
                taille: [30, 30, 20]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {BRICKS: 804, DIAMOND_ORE: 120, REDSTONE_ORE: 70}
              N:
                taille: [32, 32, 22]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {NETHERRACK: 804, NETHER_QUARTZ_ORE: 120, GOLD_ORE: 70}
              O:
                taille: [32, 32, 22]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {BASALT: 804, NETHER_QUARTZ_ORE: 120, DIAMOND_ORE: 70}
              P:
                taille: [32, 32, 22]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {BLACKSTONE: 804, NETHER_QUARTZ_ORE: 120, DIAMOND_ORE: 70}
              Q:
                taille: [32, 32, 22]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {MAGMA_BLOCK: 804, DIAMOND_ORE: 120, ANCIENT_DEBRIS: 70}
              R:
                taille: [35, 35, 24]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {RED_TERRACOTTA: 804, EMERALD_ORE: 120, DIAMOND_ORE: 70}
              S:
                taille: [35, 35, 24]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {RED_NETHER_BRICKS: 804, EMERALD_ORE: 120, ANCIENT_DEBRIS: 70}
              T:
                taille: [35, 35, 24]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {NETHER_WART_BLOCK: 804, EMERALD_ORE: 120, DIAMOND_ORE: 70}
              U:
                taille: [35, 35, 24]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {OBSIDIAN: 804, ANCIENT_DEBRIS: 120, EMERALD_ORE: 70}
              V:
                taille: [35, 35, 24]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {CRYING_OBSIDIAN: 804, EMERALD_ORE: 120, IRON_BLOCK: 70}
              W:
                taille: [40, 40, 25]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {END_STONE: 804, GOLD_BLOCK: 120, EMERALD_ORE: 70}
              X:
                taille: [40, 40, 25]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {PURPUR_BLOCK: 804, GOLD_BLOCK: 120, DIAMOND_BLOCK: 70}
              Y:
                taille: [40, 40, 25]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {QUARTZ_BLOCK: 804, DIAMOND_BLOCK: 120, EMERALD_BLOCK: 70}
              Z:
                taille: [40, 40, 25]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {AMETHYST_BLOCK: 804, EMERALD_BLOCK: 120, DIAMOND_BLOCK: 70}
            # Le compte a rebours avant le remplissage d'une mine (secondes).
            compte-a-rebours: 5
            # Les textes. {joueur}, {rang}, {prix}... sont remplaces par le jeu.
            textes:
              corindon: "Bienvenue aux Mines Rouges, voleur ! Enfin… c'est le Directeur Corindon qui le dit. Prends ta pioche, mine, vends tes pierres avec /vendre, et rachète ta liberté !"
              bientot: "La Prison arrive bientôt ! Suis les nouveautés sur le Discord."
              arrivee: "Bienvenue aux Mines Rouges ! Mine, vends avec /vendre, monte de rang avec /rankup."
              vendu: "Tu as vendu {objets} objets pour {gain}."
              rien-a-vendre: "Tu n'as rien à vendre."
              sac-plein: "Ton inventaire est plein ! Vends avec /vendre."
              rang-trop-bas: "Il te faut le rang {rang} pour miner ici."
              pas-assez: "Il te manque {manque} pour passer au rang {rang}."
              rankup: "Tu passes au rang {rang} ! La mine {lettre} est ouverte."
              rankup-annonce: "{joueur} passe au rang {rang} !"
              dernier-rang: "Tu es au dernier rang ! Fais /prestige pour t'évader."
              remplissage: "La mine {lettre} se remplit !"
              mine-fermee: "Cette mine n'est pas encore construite."
              interdit: "Ici, on ne casse que dans les mines."
            """;

    /** Etape 3 : le prestige et les reliques (Matheo, 01/12). Ajoute a la fin d'un prison.yml qui ne l'a pas. */
    static final String YML_PRESTIGE = """

            # ---------- Etape 3 : le prestige et les reliques ----------
            # Le prestige : au rang Z, /prestige. On perd son rang (retour en A), ses dollars et ce qu'on a a vendre ;
            # on garde la pioche, les tokens, l'essence. Le prix des rangs : prestige.multiplicateur-prix.
            prestiges:
              max: 10
              # le nom de chaque prestige (P1, P2...), affiche en jeu
              noms: ["Évadé", "Fugitif", "Hors-la-loi", "Contrebandier", "Prospecteur", "Chercheur de veines", "Maître mineur", "Seigneur des mines", "Légende rouge", "Roi des Mines Rouges"]
              # cles de prestige donnees : autant que le numero du prestige (P3 = 3 cles). Elles s'ouvriront a l'etape 4.
              cles: true
            # Les reliques : des bonus pour toujours, qui s'additionnent. 4 types : dollars, xp, tokens, essence.
            # « tout » = les 4 a la fois. Les bonus sont en %.
            reliques:
              types:
                dollars: {nom: "argent", couleur: "#55E08A"}
                xp: {nom: "XP", couleur: "#9BE84A"}
                tokens: {nom: "tokens", couleur: "#FFD84A"}
                essence: {nom: "essence", couleur: "#C08BFF"}
              # RELIQUES DE RANG : une par rang, a chaque passage (A a Z, puis 1A a 1Z... jusqu'a 10A a 10Z).
              # rang A : +premier sur tout ; B a Y : +autres, chacun son type a tour de role (ordre) ; Z : +dernier sur tout.
              # Chaque relique de rang vaut +par-prestige de plus par prestige passe.
              rang:
                premier: 0.5
                autres: 1
                dernier: 1
                ordre: [dollars, xp, tokens, essence]
                par-prestige: 0.1
              # RELIQUES DE PRESTIGE : P1, P2... P10 (dans l'ordre).
              prestige:
                - {type: dollars, bonus: 5}
                - {type: xp, bonus: 5}
                - {type: tokens, bonus: 5}
                - {type: essence, bonus: 5}
                - {type: tout, bonus: 5}
                - {type: dollars, bonus: 10}
                - {type: xp, bonus: 10}
                - {type: tokens, bonus: 10}
                - {type: essence, bonus: 10}
                - {type: tout, bonus: 10}
              # RELIQUES DE QUETE : une liste qui a une FIN ; chacune donne +bonus % du type qu'elle demande.
              # objectif : dollars, tokens, essence ou xp GAGNES par le joueur lui-meme (les dons ne comptent pas).
              quetes:
                argent-1: {texte: "Récolte 1 000 000 $", objectif: dollars, cible: 1000000, bonus: 1}
                argent-2: {texte: "Récolte 100 000 000 $", objectif: dollars, cible: 100000000, bonus: 1}
                argent-3: {texte: "Récolte 1 milliard de $", objectif: dollars, cible: 1000000000, bonus: 1}
                argent-4: {texte: "Récolte 100 milliards de $", objectif: dollars, cible: 100000000000, bonus: 1}
                argent-5: {texte: "Récolte 10 000 milliards de $", objectif: dollars, cible: 10000000000000, bonus: 1}
                tokens-1: {texte: "Trouve 500 tokens", objectif: tokens, cible: 500, bonus: 1}
                tokens-2: {texte: "Trouve 5 000 tokens", objectif: tokens, cible: 5000, bonus: 1}
                tokens-3: {texte: "Trouve 25 000 tokens", objectif: tokens, cible: 25000, bonus: 1}
                tokens-4: {texte: "Trouve 100 000 tokens", objectif: tokens, cible: 100000, bonus: 1}
                tokens-5: {texte: "Trouve 500 000 tokens", objectif: tokens, cible: 500000, bonus: 1}
                essence-1: {texte: "Trouve 100 essences", objectif: essence, cible: 100, bonus: 1}
                essence-2: {texte: "Trouve 1 000 essences", objectif: essence, cible: 1000, bonus: 1}
                essence-3: {texte: "Trouve 5 000 essences", objectif: essence, cible: 5000, bonus: 1}
                essence-4: {texte: "Trouve 20 000 essences", objectif: essence, cible: 20000, bonus: 1}
                essence-5: {texte: "Trouve 100 000 essences", objectif: essence, cible: 100000, bonus: 1}
                xp-1: {texte: "Gagne 1 000 points d'XP", objectif: xp, cible: 1000, bonus: 1}
                xp-2: {texte: "Gagne 10 000 points d'XP", objectif: xp, cible: 10000, bonus: 1}
                xp-3: {texte: "Gagne 50 000 points d'XP", objectif: xp, cible: 50000, bonus: 1}
                xp-4: {texte: "Gagne 200 000 points d'XP", objectif: xp, cible: 200000, bonus: 1}
                xp-5: {texte: "Gagne 1 000 000 de points d'XP", objectif: xp, cible: 1000000, bonus: 1}
            """;

    /** Etape 4 : les caisses (au /warp caisses, ouvertes avec une cle) et les lootbox (trouvees en minant).
     * AUCUNE caisse ni lootbox ne s'achete (ni euros, ni gemmes, ni coins) : tout se gagne en jouant (Mojang, decision n15). */
    static final String YML_CAISSES = """

            # ---------- Etape 4 : les caisses et les lootbox ----------
            # AUCUNE caisse ni lootbox ne s'achete (ni euros, ni gemmes) : tout se gagne en jouant (regles de Mojang).
            # LES LOOTBOX (commun, rare, epic, legendaire, ultime) : des objets trouves EN MINANT, ouverts d'un clic droit.
            # Chaque bloc mine a cette chance d'en donner une (x (1 + 0,2 par niveau du Chercheur de lootbox)).
            lootbox-minage:
              commun: 0.0005
              rare: 0.0001
              epic: 0.00002
              legendaire: 0.000004
              ultime: 0.000001
              pets: 0.000007
            # Le bloc chanceux : pose dans les mines avec cette chance ; le casser donne une lootbox (poids ci-dessous).
            # Bloc PROVISOIRE : a remplacer par le bloc du pack quand Meox l'aura ajoute.
            bloc-chanceux: {bloc: SPONGE, chance: 0.001, lootbox: {commun: 70, rare: 25, epic: 5}}
            # type: caisse = posee au /warp caisses, s'ouvre avec une CLE (clic droit). type: lootbox = un objet (clic droit).
            # Lots : dollars (minutes de gains a TON rang), tokens, essence, boost (x multiplicateur sur dollars ou tokens
            # pendant des minutes), cle (une cle de caisse) ou lootbox (une lootbox). chance = en %, le total fait 100.
            caisses:
              vote:
                type: caisse
                nom: "Caisse de vote"
                couleur: "#55E08A"
                lots:
                  - {lot: dollars, minutes: 10, chance: 40}
                  - {lot: tokens, nombre: 5, chance: 25}
                  - {lot: boost, sur: dollars, multiplicateur: 2, minutes: 15, chance: 20}
                  - {lot: lootbox, caisse: commun, nombre: 1, chance: 10}
                  - {lot: essence, nombre: 20, chance: 5}
              voteparty:
                type: caisse
                nom: "Caisse de vote party"
                couleur: "#4FF3E6"
                lots:
                  - {lot: dollars, minutes: 30, chance: 30}
                  - {lot: tokens, nombre: 25, chance: 30}
                  - {lot: boost, sur: dollars, multiplicateur: 2, minutes: 30, chance: 25}
                  - {lot: lootbox, caisse: rare, nombre: 1, chance: 10}
                  - {lot: essence, nombre: 50, chance: 5}
              rankup:
                type: caisse
                nom: "Caisse de rang"
                couleur: "#B0B0C0"
                lots:
                  - {lot: dollars, minutes: 5, chance: 35}
                  - {lot: tokens, nombre: 3, chance: 35}
                  - {lot: lootbox, caisse: commun, nombre: 1, chance: 15}
                  - {lot: boost, sur: dollars, multiplicateur: 2, minutes: 10, chance: 10}
                  - {lot: essence, nombre: 10, chance: 5}
              prestige:
                type: caisse
                nom: "Caisse de prestige"
                couleur: "#FFB320"
                lots:
                  - {lot: tokens, nombre: 50, chance: 30}
                  - {lot: boost, sur: dollars, multiplicateur: 2, minutes: 60, chance: 25}
                  - {lot: lootbox, caisse: epic, nombre: 1, chance: 20}
                  - {lot: essence, nombre: 100, chance: 15}
                  - {lot: boost, sur: tokens, multiplicateur: 2, minutes: 30, chance: 10}
              # GAGNEE en jouant (jamais achetee) ; ses lots (les cosmetiques de Meox) arrivent bientot
              cosmetique: {type: caisse, nom: "Caisse cosmétique", couleur: "#FF47E4", bientot: true, lots: []}
              commun:
                type: lootbox
                objet: WHITE_SHULKER_BOX
                nom: "Lootbox commune"
                couleur: "#F2F2F6"
                lots:
                  - {lot: dollars, minutes: 2, chance: 50}
                  - {lot: tokens, nombre: 2, chance: 30}
                  - {lot: boost, sur: dollars, multiplicateur: 2, minutes: 10, chance: 15}
                  - {lot: lootbox, caisse: rare, nombre: 1, chance: 5}
              rare:
                type: lootbox
                objet: BLUE_SHULKER_BOX
                nom: "Lootbox rare"
                couleur: "#4799FF"
                lots:
                  - {lot: dollars, minutes: 10, chance: 40}
                  - {lot: tokens, nombre: 10, chance: 30}
                  - {lot: boost, sur: dollars, multiplicateur: 2, minutes: 20, chance: 15}
                  - {lot: essence, nombre: 30, chance: 10}
                  - {lot: lootbox, caisse: epic, nombre: 1, chance: 5}
              epic:
                type: lootbox
                objet: PURPLE_SHULKER_BOX
                nom: "Lootbox épique"
                couleur: "#B647FF"
                lots:
                  - {lot: tokens, nombre: 40, chance: 35}
                  - {lot: dollars, minutes: 30, chance: 30}
                  - {lot: boost, sur: dollars, multiplicateur: 2, minutes: 45, chance: 20}
                  - {lot: essence, nombre: 80, chance: 10}
                  - {lot: lootbox, caisse: legendaire, nombre: 1, chance: 5}
              legendaire:
                type: lootbox
                objet: ORANGE_SHULKER_BOX
                nom: "Lootbox légendaire"
                couleur: "#FF9A47"
                lots:
                  - {lot: tokens, nombre: 150, chance: 35}
                  - {lot: boost, sur: dollars, multiplicateur: 3, minutes: 60, chance: 25}
                  - {lot: essence, nombre: 200, chance: 20}
                  - {lot: dollars, minutes: 60, chance: 15}
                  - {lot: lootbox, caisse: ultime, nombre: 1, chance: 5}
              ultime:
                type: lootbox
                objet: RED_SHULKER_BOX
                nom: "Lootbox ultime"
                couleur: "#FF4755"
                lots:
                  - {lot: tokens, nombre: 500, chance: 40}
                  - {lot: boost, sur: dollars, multiplicateur: 3, minutes: 120, chance: 25}
                  - {lot: essence, nombre: 500, chance: 20}
                  - {lot: dollars, minutes: 180, chance: 15}
              # les pets (etape 7) : toujours GAGNEE en jouant (trouvee en minant), jamais achetee.
              pets:
                type: lootbox
                objet: MAGENTA_SHULKER_BOX
                nom: "Lootbox de pets"
                couleur: "#C08BFF"
                lots:
                  - {lot: pet, rarete: commun, chance: 60}
                  - {lot: pet, rarete: rare, chance: 30}
                  - {lot: pet, rarete: epic, chance: 9}
                  - {lot: pet, rarete: legendaire, chance: 1}
            """;

    /** Etape 5 : jouer ensemble (payer, echanger, mine PvP). Ajoute a la fin d'un prison.yml qui ne l'a pas. */
    static final String YML_SOCIAL = """

            # ---------- Etape 5 : jouer ensemble ----------
            # /payer : des DOLLARS seulement, avec une petite taxe (l'argent qui disparait freine l'inflation).
            # Ce qu'on recoit d'un autre joueur ne compte PAS pour les quetes de relique.
            payer: {taxe: 0.05, minimum: 1}
            # La mine PvP (/pvp) : des le rang A. On mise au moins mise-min de ses tokens ou de son essence ; celui qui
            # te tue prend ta mise. En combat pendant combat-secondes apres chaque coup. Se deconnecter, /hub ou se
            # teleporter en combat : le dernier qui t'a tape prend ta mise, et tu perds penalite x ta mise EN PLUS.
            # On ne perd jamais ses objets. La mine PvP se pose comme les autres : /prisonadmin mine creer PVP.
            pvp:
              mise-min: 0.05
              monnaies: [tokens, essence]
              combat-secondes: 30
              penalite: 2
              mine:
                taille: [30, 30, 15]
                remplissage-minutes: 10
                remplissage-seuil: 0.5
                blocs: {STONE: 600, GOLD_ORE: 150, DIAMOND_ORE: 150, EMERALD_ORE: 100}
            """;

    /** Etape 6 : les cellules (Q66 et n10). Ajoute a la fin d'un prison.yml qui ne l'a pas. */
    static final String YML_CELLULES = """

            # ---------- Etape 6 : les cellules ----------
            # Une cellule par joueur (/cellule), gratuite, dans le monde de la Prison, loin des mines : on y construit ce
            # qu'on veut et on y vend son butin avec des panneaux [Vente] poses SUR un coffre. /cellule <joueur> : visiter.
            # debut : le coin de la 1re cellule ; taille : le cote ; ecart : d'une cellule a la suivante (le reste = allee) ;
            # par-ligne : combien de cellules cote a cote ; hauteur : jusqu'ou on construit au-dessus du sol.
            cellules:
              debut: [0, 150, 1000]
              taille: 32
              ecart: 40
              par-ligne: 50
              hauteur: 40
              sol: GRASS_BLOCK
              allee: POLISHED_BLACKSTONE_BRICKS
              amis-max: 5
              # la taxe d'une vente par panneau (comme /payer)
              taxe: 0.05
            """;

    /** Etape 7 : les pets, la zone AFK, le didacticiel du Directeur Corindon. Ajoute a la fin d'un prison.yml qui ne l'a pas. */
    static final String YML_FIN = """

            # ---------- Etape 7 : les pets, la zone AFK, le didacticiel ----------
            # LES PETS : ils te suivent et donnent un bonus (dollars, xp, tokens, essence ou lootbox). On en a un seul a la
            # fois (/pets). Ils se GAGNENT en jouant (lootbox de pets, trouvee en minant) : jamais achetes (regles de Mojang).
            # Bonus en % = bonus de la rarete + par-niveau x (niveau - 1). Monter de niveau coute de l'essence.
            pets:
              niveau-max: 10
              prix-niveau: 50
              multiplicateur: 1.5
              raretes:
                commun: {nom: "commun", couleur: "#F2F2F6", bonus: 2, par-niveau: 0.5, chance: 60}
                rare: {nom: "rare", couleur: "#4799FF", bonus: 4, par-niveau: 1, chance: 30}
                epic: {nom: "épique", couleur: "#B647FF", bonus: 7, par-niveau: 1.5, chance: 9}
                legendaire: {nom: "légendaire", couleur: "#FF9A47", bonus: 12, par-niveau: 2.5, chance: 1}
              sortes:
                cochon-dor: {nom: "Cochon d'or", bonus: dollars, objet: GOLD_BLOCK}
                fiole: {nom: "Fiole d'XP", bonus: xp, objet: EXPERIENCE_BOTTLE}
                tournesol: {nom: "Tournesol", bonus: tokens, objet: SUNFLOWER}
                cristal: {nom: "Cristal d'essence", bonus: essence, objet: AMETHYST_CLUSTER}
                coffret: {nom: "Petit coffret", bonus: lootbox, objet: CHEST}
            # LA ZONE AFK (/afk) : on y gagne comme en minant, mais beaucoup moins (part des dollars de son rang par minute).
            # Ces gains ne comptent PAS pour les quetes de relique (sinon on les finirait sans jouer).
            afk:
              part: 0.10
              tokens-par-minute: 0.3
              essence-par-minute: 0.1
            # LE DIDACTICIEL : a la 1re arrivee, le Directeur Corindon raconte l'histoire, puis 3 objectifs.
            didacticiel:
              recompense-tokens: 10
              histoire:
                - "Les îles de Blockoxia flottent grâce aux émeraudes rouges…"
                - "Et quelqu'un en a volé une au marché du hub !"
                - "Le Directeur Corindon est sûr que c'est toi. Tu jures que non…"
                - "Bienvenue aux Mines Rouges, voleur ! Enfin… c'est le Directeur Corindon qui le dit."
                - "Prends ta pioche, mine, vends tes pierres avec /vendre, et rachète ta liberté !"
              objectifs:
                - "Mine 64 blocs dans la mine A (/mine a)"
                - "Vends ce que tu as miné : /vendre"
                - "Passe au rang B : /rankup"
              fin: "Pas mal, pour un voleur… Continue comme ça, et un jour tu seras libre. — Le Directeur Corindon"
            """;
}
