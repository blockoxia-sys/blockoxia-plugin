package fr.blockox.prison;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Les reglages de la Prison, lus dans plugins/Blockoxia/prison.yml (ecrit au 1er demarrage depuis PrisonDefauts).
 * Tout ce qui change souvent (prix, temps, textes) est la, pas dans le code (regle du depot). */
final class PrisonReglages {
    /** Un rang : sa lettre, son titre (« Prisonnier »), sa zone de l'histoire, sa couleur, le prix pour passer au suivant. */
    record Rang(String lettre, String titre, String zone, int couleur, double prix, double minutes) {
    }

    /** Le modele d'une mine : ses blocs (poids pour mille), sa taille de test, quand elle se remplit. */
    record TypeMine(String lettre, Map<Material, Integer> blocs, int largeur, int longueur, int profondeur, double minutes,
                    double seuil) {
    }

    /** Une amelioration de pioche. chance, taille, profondeur : [niveau 1, niveau max de base] ; vides si sans objet. */
    record Amelioration(String id, String nom, Material icone, int max, double prix, double multiplicateur, int parPrestige,
                        double parNiveau, double[] chance, double[] taille, double[] profondeur, double gain, boolean bientot,
                        String texte) {
        /** Le niveau max a ce prestige (chaque prestige debloque des niveaux en plus, decision n5). */
        int maxAu(int prestige) {
            return max + parPrestige * Math.max(0, prestige);
        }

        /** Le prix pour passer du niveau n au niveau n+1, en tokens. */
        long prixNiveau(int n) {
            return Math.max(1, Math.round(prix * Math.pow(multiplicateur, n)));
        }

        /** Une valeur [niveau 1, niveau max] au niveau donne, en ligne droite (et au-dela pour les niveaux de prestige). */
        static double au(double[] v, int niveau, int max) {
            if (v == null || v.length == 0 || niveau <= 0) {
                return 0;
            }
            if (v.length == 1 || max <= 1) {
                return v[0];
            }
            return v[0] + (v[1] - v[0]) * (niveau - 1) / (double) (max - 1);
        }

        double chanceAu(int niveau) {
            return au(chance, niveau, max);
        }

        double tailleAu(int niveau) {
            return au(taille, niveau, max);
        }

        double profondeurAu(int niveau) {
            return au(profondeur, niveau, max);
        }
    }

    /** Une quete de relique : objectif (blocs, rang, prestige, dollars, tokens) et cible ; la relique qu'elle donne. */
    record Quete(String id, String texte, String objectif, double cible, String type, double bonus) {
    }

    /** Un type de relique : dollars, tokens, essence. */
    record TypeRelique(String id, String nom, int couleur) {
    }

    /** Une relique : son type (dollars, xp, tokens, essence, ou « tout ») et son bonus en %. */
    record Relique(String type, double bonus) {
        boolean donne(String t) {
            return type.equals(t) || type.equals("tout");
        }
    }

    /** Un lot de caisse : dollars (minutes de gains au rang), tokens, essence, boost, cle. chance en %. */
    record Lot(String type, double nombre, double minutes, String sur, double multiplicateur, String caisse, double chance) {
    }

    /** Une caisse (type « caisse » : posee au /warp caisses, ouverte avec une cle) ou une lootbox (type « lootbox » : un
     * objet trouve en minant, ouvert d'un clic droit). bientot = pas encore ouvrable. */
    record Caisse(String id, String type, Material objet, String nom, int couleur, List<Lot> lots, boolean bientot) {
        boolean lootbox() {
            return type.equals("lootbox");
        }
    }

    /** Etape 7. Une rarete de pet (commun...) et une sorte de pet (Cochon d'or : bonus dollars...). */
    record RaretePet(String id, String nom, int couleur, double bonus, double parNiveau, double chance) {
    }

    record SortePet(String id, String nom, String bonus, Material objet) {
    }

    // etape 7 : pets, zone AFK, didacticiel
    final Map<String, RaretePet> raretesPet = new LinkedHashMap<>();
    final Map<String, SortePet> sortesPet = new LinkedHashMap<>();
    int petNiveauMax = 10;
    double petPrix = 50, petMultiplicateur = 1.5;
    double afkPart = 0.10, afkTokens = 0.3, afkEssence = 0.1;
    long tutoRecompense = 10;
    final List<String> tutoHistoire = new ArrayList<>();
    final List<String> tutoObjectifs = new ArrayList<>();
    String tutoFin = "";

    /** Le bonus (en fraction) du pet ACTIF d'un joueur pour ce type (dollars, xp, tokens, essence, lootbox). */
    double bonusPet(PrisonJoueurs.Fiche f, String type) {
        PrisonJoueurs.Pet p = f.petActif();
        if (p == null) {
            return 0;
        }
        SortePet s = sortesPet.get(p.sorte);
        RaretePet r = raretesPet.get(p.rarete);
        if (s == null || r == null || !s.bonus().equals(type)) {
            return 0;
        }
        return (r.bonus() + r.parNiveau() * (p.niveau - 1)) / 100.0;
    }

    // etape 6 : les cellules
    int celX = 0, celY = 150, celZ = 1000, celTaille = 32, celEcart = 40, celParLigne = 50, celHauteur = 40, celAmisMax = 5;
    Material celSol = Material.GRASS_BLOCK, celAllee = Material.POLISHED_BLACKSTONE_BRICKS;
    double celTaxe = 0.05;

    // etape 5 : jouer ensemble
    double taxePayer = 0.05, minimumPayer = 1;
    double miseMin = 0.05, penalitePvp = 2;
    int combatSecondes = 30;
    final List<String> monnaiesPvp = new ArrayList<>();
    /** La lettre de la mine PvP (elle n'a pas de rang : tout le monde y entre, des le rang A). */
    static final String MINE_PVP = "PVP";

    // etape 4 : cles et caisses
    final Map<String, Caisse> caisses = new LinkedHashMap<>();
    /** Chance par bloc mine de trouver chaque lootbox (avant le Chercheur de lootbox). */
    final Map<String, Double> lootboxMinage = new LinkedHashMap<>();
    Material blocChanceux = Material.SPONGE;
    double chanceChanceux = 0.001;
    /** Le bloc chanceux donne une lootbox : lootbox -> poids. */
    final Map<String, Integer> lootboxChanceux = new LinkedHashMap<>();

    // etape 3 : prestige et reliques (Matheo, 01/12)
    int prestigeMax = 10;
    final List<String> nomsPrestige = new ArrayList<>();
    boolean clesPrestige = true;
    final Map<String, TypeRelique> typesRelique = new LinkedHashMap<>();
    double rangPremier = 0.5, rangAutres = 1, rangDernier = 1, rangParPrestige = 0.1;
    final List<String> rangOrdre = new ArrayList<>();
    final List<Relique> reliquesPrestige = new ArrayList<>();
    final Map<String, Quete> quetes = new LinkedHashMap<>();
    /** Le total des reliques d'un joueur change rarement (rang, prestige, quete) : on le garde en memoire. */
    private final Map<java.util.UUID, Object[]> cacheReliques = new java.util.HashMap<>();

    /** La relique du rang n (0 = A) au passage cycle (0 = avant le 1er prestige, 1 = apres le P1...). */
    Relique reliqueDeRang(int n, int cycle) {
        double plus = rangParPrestige * cycle;
        if (n == 0) {
            return new Relique("tout", rangPremier + plus);
        }
        if (n >= rangs.size() - 1) {
            return new Relique("tout", rangDernier + plus);
        }
        return new Relique(rangOrdre.get((n - 1) % rangOrdre.size()), rangAutres + plus);
    }

    /** La relique du prestige k (1 = P1), ou null. */
    Relique reliqueDePrestige(int k) {
        return k >= 1 && k <= reliquesPrestige.size() ? reliquesPrestige.get(k - 1) : null;
    }

    /** Les bonus de reliques d'un joueur, en % par type : [rang, prestige, quetes] pour chaque type.
     * Tout se CALCULE (rang et prestige atteints, quetes finies) : rien a sauvegarder, jamais faux. */
    private Map<String, double[]> calculer(PrisonJoueurs.Fiche f) {
        Map<String, double[]> out = new java.util.HashMap<>();
        for (String t : typesRelique.keySet()) {
            out.put(t, new double[3]);
        }
        for (int cycle = 0; cycle <= f.prestige; cycle++) {
            int jusqua = cycle < f.prestige ? rangs.size() - 1 : f.rang;
            for (int n = 0; n <= jusqua; n++) {
                Relique r = reliqueDeRang(n, cycle);
                out.forEach((t, v) -> v[0] += r.donne(t) ? r.bonus() : 0);
            }
        }
        for (int k = 1; k <= f.prestige; k++) {
            Relique r = reliqueDePrestige(k);
            if (r != null) {
                out.forEach((t, v) -> v[1] += r.donne(t) ? r.bonus() : 0);
            }
        }
        for (String id : f.quetes) {
            Quete q = quetes.get(id);
            if (q != null && out.containsKey(q.type())) {
                out.get(q.type())[2] += q.bonus();
            }
        }
        return out;
    }

    /** Les 3 parts (rang, prestige, quetes) d'un type, en %. */
    @SuppressWarnings("unchecked")
    double[] parts(java.util.UUID id, PrisonJoueurs.Fiche f, String type) {
        String cle = f.rang + "/" + f.prestige + "/" + f.quetes.size();
        Object[] c = cacheReliques.get(id);
        if (c == null || !cle.equals(c[0])) {
            c = new Object[]{cle, calculer(f)};
            cacheReliques.put(id, c);
        }
        double[] v = ((Map<String, double[]>) c[1]).get(type);
        return v == null ? new double[3] : v;
    }

    /** Le bonus total d'un type (dollars, xp, tokens, essence), en fraction : 12 % -> 0,12. */
    double relique(java.util.UUID id, PrisonJoueurs.Fiche f, String type) {
        double[] v = parts(id, f, type);
        return (v[0] + v[1] + v[2]) / 100.0;
    }

    private final JavaPlugin plugin;
    private final File file;
    final Map<String, Amelioration> ameliorations = new LinkedHashMap<>();
    Material blocEmeraude = Material.RAW_IRON_BLOCK;
    /** Chance qu'un bloc pose dans une mine soit un minerai d'emeraude rouge (ultra rare). */
    double chanceEmeraude = 0.0002;
    /** Chance qu'un bloc mine donne 1 token (avant le Chercheur de tokens). */
    double chanceToken = 0.005;
    final List<Integer> sacCapacite = new ArrayList<>();
    final List<Long> sacPrix = new ArrayList<>();
    /** Tous les blocs qui peuvent etre dans une mine : la pioche est « le bon outil » pour eux (meme en bois). */
    final java.util.Set<Material> blocsDesMines = new java.util.HashSet<>();
    String monde = "prison";
    boolean ouverte;
    String monnaie = "dollars", symbole = "$";
    int compteARebours = 5;
    final List<Rang> rangs = new ArrayList<>();
    final List<Double> multiplicateurs = new ArrayList<>();
    final Map<Material, Double> prix = new HashMap<>();
    final Map<String, TypeMine> types = new LinkedHashMap<>();
    private final Map<String, String> textes = new HashMap<>();

    PrisonReglages(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "prison.yml");
    }

    /** Relit prison.yml. Une ligne fausse (un bloc qui n'existe pas) est signalee dans la console et ignoree. */
    void charger() {
        YamlConfiguration defauts = new YamlConfiguration();
        try {
            defauts.loadFromString(PrisonDefauts.YML + PrisonDefauts.YML_PIOCHE + PrisonDefauts.YML_PRESTIGE
                    + PrisonDefauts.YML_CAISSES + PrisonDefauts.YML_SOCIAL + PrisonDefauts.YML_CELLULES + PrisonDefauts.YML_FIN);
        } catch (InvalidConfigurationException e) {
            throw new IllegalStateException("PrisonDefauts.YML est abime : " + e.getMessage(), e);
        }
        try {
            plugin.getDataFolder().mkdirs();
            if (!file.exists()) {
                // on garde les commentaires du fichier de depart : on l'ecrit tel quel
                Files.writeString(file.toPath(), PrisonDefauts.YML + PrisonDefauts.YML_PIOCHE + PrisonDefauts.YML_PRESTIGE
                        + PrisonDefauts.YML_CAISSES + PrisonDefauts.YML_SOCIAL + PrisonDefauts.YML_CELLULES + PrisonDefauts.YML_FIN,
                        StandardCharsets.UTF_8);
            } else {
                String texte = Files.readString(file.toPath(), StandardCharsets.UTF_8);
                int debut = texte.indexOf("# ---------- Etape 2");
                if (!texte.contains("\nameliorations:")) {
                    // un prison.yml de l'etape 1 : on ajoute la partie pioche a la fin, sans toucher au reste
                    Files.writeString(file.toPath(), PrisonDefauts.YML_PIOCHE, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
                } else if (texte.contains("aimant-emeraudes:") && debut > 0) {
                    // la 1re version de l'etape 2 (ameliorations payees en emeraudes rouges, 01/12) : on remplace cette partie
                    Files.writeString(file.toPath(), texte.substring(0, debut).stripTrailing() + "\n" + PrisonDefauts.YML_PIOCHE,
                            StandardCharsets.UTF_8);
                    plugin.getLogger().info("prison.yml : partie pioche mise a jour (tokens)");
                }
                String t3 = Files.readString(file.toPath(), StandardCharsets.UTF_8);
                int d3 = t3.indexOf("# ---------- Etape 3");
                if (t3.contains("rang: {bonus: 1, types:") && d3 > 0) {
                    // la 1re version de l'etape 3 (reliques au hasard, 01/12) : on remplace cette partie
                    Files.writeString(file.toPath(), t3.substring(0, d3).stripTrailing() + "\n" + PrisonDefauts.YML_PRESTIGE,
                            StandardCharsets.UTF_8);
                    plugin.getLogger().info("prison.yml : partie reliques mise a jour (rang, prestige, quetes)");
                } else if (!t3.contains("\nreliques:")) {
                    // etape 3 : on ajoute la partie prestige et reliques a la fin
                    Files.writeString(file.toPath(), PrisonDefauts.YML_PRESTIGE, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
                    plugin.getLogger().info("prison.yml : partie prestige et reliques ajoutee");
                }
                String t4 = Files.readString(file.toPath(), StandardCharsets.UTF_8);
                // etape 4 (Matheo, 01/12) : le Chercheur de cles devient le Chercheur de lootbox
                if (t4.contains("\n  keyfinder:")) {
                    t4 = t4.replaceAll("(?m)^  keyfinder:.*$", "  boxfinder: {nom: \"Chercheur de lootbox\", icone: CHEST, max: 25, prix: 5, "
                            + "multiplicateur: 1.12, par-prestige: 5, par-niveau: 0.2, texte: \"Trouve plus de lootbox en minant\"}");
                    Files.writeString(file.toPath(), t4, StandardCharsets.UTF_8);
                }
                // la 1re version de l'etape 4 (cles trouvees en minant) : on remplace cette partie
                int d4 = t4.indexOf("# ---------- Etape 4");
                if (t4.contains("\ncles-minage:") && d4 > 0) {
                    t4 = t4.substring(0, d4).stripTrailing() + "\n" + PrisonDefauts.YML_CAISSES;
                    Files.writeString(file.toPath(), t4, StandardCharsets.UTF_8);
                    plugin.getLogger().info("prison.yml : partie caisses mise a jour (lootbox)");
                }
                if (!t4.contains("\ncaisses:")) {
                    Files.writeString(file.toPath(), PrisonDefauts.YML_CAISSES, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
                    plugin.getLogger().info("prison.yml : partie cles et caisses ajoutee");
                }
                if (!Files.readString(file.toPath(), StandardCharsets.UTF_8).contains("\npvp:")) {
                    // etape 5 : jouer ensemble
                    Files.writeString(file.toPath(), PrisonDefauts.YML_SOCIAL, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
                    plugin.getLogger().info("prison.yml : partie jouer ensemble ajoutee");
                }
                if (!Files.readString(file.toPath(), StandardCharsets.UTF_8).contains("\ncellules:")) {
                    // etape 6 : les cellules
                    Files.writeString(file.toPath(), PrisonDefauts.YML_CELLULES, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
                    plugin.getLogger().info("prison.yml : partie cellules ajoutee");
                }
                String t7 = Files.readString(file.toPath(), StandardCharsets.UTF_8);
                // etape 7 : la lootbox de pets n'est plus « bientot », et elle se trouve en minant
                String petsAvant = "pets: {type: lootbox, objet: MAGENTA_SHULKER_BOX, nom: \"Lootbox de pets\", couleur: \"#C08BFF\", bientot: true, lots: []}";
                if (t7.contains(petsAvant)) {
                    t7 = t7.replace(petsAvant, "pets:\n    type: lootbox\n    objet: MAGENTA_SHULKER_BOX\n    nom: \"Lootbox de pets\"\n"
                            + "    couleur: \"#C08BFF\"\n    lots:\n      - {lot: pet, rarete: commun, chance: 60}\n"
                            + "      - {lot: pet, rarete: rare, chance: 30}\n      - {lot: pet, rarete: epic, chance: 9}\n"
                            + "      - {lot: pet, rarete: legendaire, chance: 1}");
                    if (!t7.contains("\n  pets: 0.0")) {
                        t7 = t7.replace("\n  ultime: 0.000001\n", "\n  ultime: 0.000001\n  pets: 0.000007\n");
                    }
                    Files.writeString(file.toPath(), t7, StandardCharsets.UTF_8);
                    plugin.getLogger().info("prison.yml : lootbox de pets activee");
                }
                if (!t7.contains("\npets:\n")) {
                    Files.writeString(file.toPath(), PrisonDefauts.YML_FIN, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
                    plugin.getLogger().info("prison.yml : partie pets, AFK et didacticiel ajoutee");
                }
            }
        } catch (IOException e) {
            plugin.getLogger().warning("prison.yml non ecrit : " + e.getMessage());
        }
        YamlConfiguration s = YamlConfiguration.loadConfiguration(file);
        s.setDefaults(defauts);
        monde = s.getString("monde", "prison");
        ouverte = s.getBoolean("ouverte", false);
        monnaie = s.getString("monnaie.nom", "dollars");
        symbole = s.getString("monnaie.symbole", "$");
        compteARebours = Math.max(0, s.getInt("compte-a-rebours", 5));

        rangs.clear();
        ConfigurationSection r = s.getConfigurationSection("rangs");
        for (String lettre : r.getKeys(false)) {
            ConfigurationSection x = r.getConfigurationSection(lettre);
            if (x != null) {
                rangs.add(new Rang(lettre.toUpperCase(Locale.ROOT), x.getString("titre", "?"), x.getString("zone", ""),
                        hex(x.getString("couleur", "#FFB320")), x.getDouble("prix"), x.getDouble("minutes", 5)));
            }
        }
        multiplicateurs.clear();
        for (Object o : s.getList("prestige.multiplicateur-prix", List.of())) {
            if (o instanceof Number n) {
                multiplicateurs.add(n.doubleValue());
            }
        }
        prix.clear();
        ConfigurationSection p = s.getConfigurationSection("prix");
        for (String id : p.getKeys(false)) {
            Material m = Material.matchMaterial(id);
            if (m == null) {
                plugin.getLogger().warning("prison.yml : objet inconnu dans prix : " + id);
            } else {
                prix.put(m, p.getDouble(id));
            }
        }
        Material em = Material.matchMaterial(s.getString("speciaux.emeraude-rouge.bloc", "RAW_IRON_BLOCK"));
        blocEmeraude = em != null && em.isBlock() ? em : Material.RAW_IRON_BLOCK;
        chanceEmeraude = Math.max(0, Math.min(1, s.getDouble("speciaux.emeraude-rouge.chance", 0.0002)));
        chanceToken = Math.max(0, s.getDouble("tokens.chance", 0.005));
        ameliorations.clear();
        ConfigurationSection am = s.getConfigurationSection("ameliorations");
        if (am != null) {
            for (String id : am.getKeys(false)) {
                ConfigurationSection x = am.getConfigurationSection(id);
                if (x == null) {
                    continue;
                }
                Material icone = Material.matchMaterial(x.getString("icone", "STONE"));
                ameliorations.put(id, new Amelioration(id, x.getString("nom", id), icone == null ? Material.STONE : icone,
                        Math.max(1, x.getInt("max", 1)), x.getDouble("prix", 1), x.getDouble("multiplicateur", 1),
                        x.getInt("par-prestige", 0), x.getDouble("par-niveau", 0), tableau(x, "chance"), tableau(x, "taille"),
                        tableau(x, "profondeur"), x.getDouble("gain", 1), x.getBoolean("bientot", false), x.getString("texte", "")));
            }
        }
        chargerCaisses(s);
        prestigeMax = Math.max(0, s.getInt("prestiges.max", 10));
        nomsPrestige.clear();
        nomsPrestige.addAll(s.getStringList("prestiges.noms"));
        clesPrestige = s.getBoolean("prestiges.cles", true);
        typesRelique.clear();
        ConfigurationSection tr = s.getConfigurationSection("reliques.types");
        if (tr != null) {
            for (String id : tr.getKeys(false)) {
                int couleur = 0xFFB320;
                try {
                    couleur = Integer.parseInt(tr.getString(id + ".couleur", "#FFB320").replace("#", ""), 16);
                } catch (NumberFormatException ignored) {
                    // couleur mal ecrite : or par defaut
                }
                typesRelique.put(id, new TypeRelique(id, tr.getString(id + ".nom", id), couleur));
            }
        }
        rangPremier = s.getDouble("reliques.rang.premier", 0.5);
        rangAutres = s.getDouble("reliques.rang.autres", 1);
        rangDernier = s.getDouble("reliques.rang.dernier", 1);
        rangParPrestige = s.getDouble("reliques.rang.par-prestige", 0.1);
        rangOrdre.clear();
        rangOrdre.addAll(s.getStringList("reliques.rang.ordre"));
        if (rangOrdre.isEmpty()) {
            rangOrdre.addAll(List.of("dollars", "xp", "tokens", "essence"));
        }
        reliquesPrestige.clear();
        for (Map<?, ?> m : s.getMapList("reliques.prestige")) {
            Object type = m.get("type"), bonus = m.get("bonus");
            reliquesPrestige.add(new Relique(type == null ? "tout" : type.toString(),
                    bonus instanceof Number n ? n.doubleValue() : 0));
        }
        quetes.clear();
        ConfigurationSection q = s.getConfigurationSection("reliques.quetes");
        if (q != null) {
            for (String id : q.getKeys(false)) {
                ConfigurationSection x = q.getConfigurationSection(id);
                if (x == null) {
                    continue;
                }
                // la relique d'une quete est du type de ce qu'elle demande (Matheo, 01/12)
                String objectif = x.getString("objectif", "dollars");
                quetes.put(id, new Quete(id, x.getString("texte", id), objectif, x.getDouble("cible"),
                        x.getString("type", objectif), x.getDouble("bonus", 1)));
            }
        }
        cacheReliques.clear();
        sacCapacite.clear();
        sacCapacite.addAll(s.getIntegerList("sac.capacite"));
        sacPrix.clear();
        for (Object o : s.getList("sac.prix", List.of())) {
            if (o instanceof Number n) {
                sacPrix.add(n.longValue());
            }
        }
        types.clear();
        blocsDesMines.clear();
        blocsDesMines.add(blocEmeraude);
        blocsDesMines.add(blocChanceux);
        ConfigurationSection mines = s.getConfigurationSection("mines");
        for (String lettre : mines.getKeys(false)) {
            ConfigurationSection x = mines.getConfigurationSection(lettre);
            if (x == null) {
                continue;
            }
            Map<Material, Integer> blocs = new LinkedHashMap<>();
            ConfigurationSection b = x.getConfigurationSection("blocs");
            if (b != null) {
                for (String id : b.getKeys(false)) {
                    Material m = Material.matchMaterial(id);
                    if (m == null || !m.isBlock()) {
                        plugin.getLogger().warning("prison.yml : bloc inconnu dans la mine " + lettre + " : " + id);
                    } else if (b.getInt(id) > 0) {
                        blocs.put(m, b.getInt(id));
                    }
                }
            }
            if (blocs.isEmpty()) {
                blocs.put(Material.STONE, 1);
            }
            blocsDesMines.addAll(blocs.keySet());
            List<Integer> t = x.getIntegerList("taille");
            String l = lettre.toUpperCase(Locale.ROOT);
            types.put(l, new TypeMine(l, blocs, t.size() > 0 ? t.get(0) : 20, t.size() > 1 ? t.get(1) : 20,
                    t.size() > 2 ? t.get(2) : 15, x.getDouble("remplissage-minutes", 10), x.getDouble("remplissage-seuil", 0.5)));
        }
        // etape 7
        raretesPet.clear();
        ConfigurationSection rp = s.getConfigurationSection("pets.raretes");
        if (rp != null) {
            for (String id : rp.getKeys(false)) {
                raretesPet.put(id, new RaretePet(id, rp.getString(id + ".nom", id), hex(rp.getString(id + ".couleur", "#FFFFFF")),
                        rp.getDouble(id + ".bonus"), rp.getDouble(id + ".par-niveau"), rp.getDouble(id + ".chance")));
            }
        }
        sortesPet.clear();
        ConfigurationSection sp = s.getConfigurationSection("pets.sortes");
        if (sp != null) {
            for (String id : sp.getKeys(false)) {
                Material m = Material.matchMaterial(sp.getString(id + ".objet", "STONE"));
                sortesPet.put(id, new SortePet(id, sp.getString(id + ".nom", id), sp.getString(id + ".bonus", "dollars"),
                        m == null ? Material.STONE : m));
            }
        }
        petNiveauMax = Math.max(1, s.getInt("pets.niveau-max", 10));
        petPrix = Math.max(1, s.getDouble("pets.prix-niveau", 50));
        petMultiplicateur = Math.max(1, s.getDouble("pets.multiplicateur", 1.5));
        afkPart = Math.max(0, s.getDouble("afk.part", 0.10));
        afkTokens = Math.max(0, s.getDouble("afk.tokens-par-minute", 0.3));
        afkEssence = Math.max(0, s.getDouble("afk.essence-par-minute", 0.1));
        tutoRecompense = Math.max(0, s.getLong("didacticiel.recompense-tokens", 10));
        tutoHistoire.clear();
        tutoHistoire.addAll(s.getStringList("didacticiel.histoire"));
        tutoObjectifs.clear();
        tutoObjectifs.addAll(s.getStringList("didacticiel.objectifs"));
        tutoFin = s.getString("didacticiel.fin", "");
        // etape 6
        List<Integer> deb = s.getIntegerList("cellules.debut");
        celX = deb.size() > 0 ? deb.get(0) : 0;
        celY = deb.size() > 1 ? deb.get(1) : 150;
        celZ = deb.size() > 2 ? deb.get(2) : 1000;
        celTaille = Math.max(8, s.getInt("cellules.taille", 32));
        celEcart = Math.max(celTaille + 2, s.getInt("cellules.ecart", 40));
        celParLigne = Math.max(1, s.getInt("cellules.par-ligne", 50));
        celHauteur = Math.max(4, s.getInt("cellules.hauteur", 40));
        celAmisMax = Math.max(0, s.getInt("cellules.amis-max", 5));
        celTaxe = Math.max(0, Math.min(0.9, s.getDouble("cellules.taxe", 0.05)));
        Material sol = Material.matchMaterial(s.getString("cellules.sol", "GRASS_BLOCK"));
        celSol = sol != null && sol.isBlock() ? sol : Material.GRASS_BLOCK;
        Material allee = Material.matchMaterial(s.getString("cellules.allee", "POLISHED_BLACKSTONE_BRICKS"));
        celAllee = allee != null && allee.isBlock() ? allee : Material.POLISHED_BLACKSTONE_BRICKS;
        // etape 5
        taxePayer = Math.max(0, Math.min(0.9, s.getDouble("payer.taxe", 0.05)));
        minimumPayer = Math.max(0, s.getDouble("payer.minimum", 1));
        miseMin = Math.max(0, Math.min(1, s.getDouble("pvp.mise-min", 0.05)));
        penalitePvp = Math.max(0, s.getDouble("pvp.penalite", 2));
        combatSecondes = Math.max(1, s.getInt("pvp.combat-secondes", 30));
        monnaiesPvp.clear();
        monnaiesPvp.addAll(s.getStringList("pvp.monnaies"));
        ConfigurationSection pm = s.getConfigurationSection("pvp.mine");
        if (pm != null) {
            Map<Material, Integer> blocs = new LinkedHashMap<>();
            ConfigurationSection b = pm.getConfigurationSection("blocs");
            if (b != null) {
                for (String id : b.getKeys(false)) {
                    Material m = Material.matchMaterial(id);
                    if (m != null && m.isBlock() && b.getInt(id) > 0) {
                        blocs.put(m, b.getInt(id));
                    }
                }
            }
            if (blocs.isEmpty()) {
                blocs.put(Material.STONE, 1);
            }
            blocsDesMines.addAll(blocs.keySet());
            List<Integer> t = pm.getIntegerList("taille");
            types.put(MINE_PVP, new TypeMine(MINE_PVP, blocs, t.size() > 0 ? t.get(0) : 30, t.size() > 1 ? t.get(1) : 30,
                    t.size() > 2 ? t.get(2) : 15, pm.getDouble("remplissage-minutes", 10), pm.getDouble("remplissage-seuil", 0.5)));
        }
        textes.clear();
        ConfigurationSection t = s.getConfigurationSection("textes");
        for (String k : t.getKeys(false)) {
            textes.put(k, t.getString(k, ""));
        }
    }

    private void chargerCaisses(YamlConfiguration s) {
        lootboxMinage.clear();
        ConfigurationSection cm = s.getConfigurationSection("lootbox-minage");
        if (cm != null) {
            for (String id : cm.getKeys(false)) {
                lootboxMinage.put(id, cm.getDouble(id));
            }
        }
        Material bc = Material.matchMaterial(s.getString("bloc-chanceux.bloc", "SPONGE"));
        blocChanceux = bc != null && bc.isBlock() ? bc : Material.SPONGE;
        chanceChanceux = Math.max(0, Math.min(1, s.getDouble("bloc-chanceux.chance", 0.001)));
        lootboxChanceux.clear();
        ConfigurationSection cc = s.getConfigurationSection("bloc-chanceux.lootbox");
        if (cc != null) {
            for (String id : cc.getKeys(false)) {
                lootboxChanceux.put(id, cc.getInt(id));
            }
        }
        blocsDesMines.add(blocChanceux);
        caisses.clear();
        ConfigurationSection c = s.getConfigurationSection("caisses");
        if (c == null) {
            return;
        }
        for (String id : c.getKeys(false)) {
            ConfigurationSection x = c.getConfigurationSection(id);
            if (x == null) {
                continue;
            }
            List<Lot> lots = new ArrayList<>();
            for (Map<?, ?> m : x.getMapList("lots")) {
                lots.add(new Lot(str(m, "lot", "dollars"), num(m, "nombre", 1), num(m, "minutes", 0), str(m, "sur", "dollars"),
                        num(m, "multiplicateur", 2), str(m, "caisse", str(m, "rarete", "commun")), num(m, "chance", 0)));
            }
            Material objet = Material.matchMaterial(x.getString("objet", "CHEST"));
            caisses.put(id, new Caisse(id, x.getString("type", "caisse"), objet == null ? Material.CHEST : objet,
                    x.getString("nom", id), hex(x.getString("couleur", "#FFB320")), lots,
                    x.getBoolean("bientot", false) || lots.isEmpty()));
        }
    }

    private static String str(Map<?, ?> m, String k, String d) {
        Object o = m.get(k);
        return o == null ? d : o.toString();
    }

    private static double num(Map<?, ?> m, String k, double d) {
        return m.get(k) instanceof Number n ? n.doubleValue() : d;
    }

    /** Ce qu'un joueur gagne en dollars par minute a son rang (prix du rang / minutes visees) : pour les lots. */
    double gainParMinute(int rang, int prestige) {
        if (rang < 0 || rang >= rangs.size()) {
            return 0;
        }
        return prixRang(rang, prestige) / Math.max(0.5, rangs.get(rang).minutes());
    }

    /** « #FDE2E4 » -> la couleur ; or si c'est mal ecrit. */
    static int hex(String s) {
        try {
            return Integer.parseInt(s.replace("#", "").replace("&", "").trim(), 16);
        } catch (NumberFormatException e) {
            return 0xFFB320;
        }
    }

    private static double[] tableau(ConfigurationSection x, String cle) {
        List<Double> l = x.getDoubleList(cle);
        double[] out = new double[l.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = l.get(i);
        }
        return out;
    }

    /** Un texte de prison.yml, avec ses {trous} remplis : texte("vendu", "objets", "12", "gain", "30 $"). */
    String texte(String cle, String... trous) {
        String s = textes.getOrDefault(cle, cle);
        for (int i = 0; i + 1 < trous.length; i += 2) {
            s = s.replace("{" + trous[i] + "}", trous[i + 1]);
        }
        return s;
    }

    /** Le prix pour passer du rang n au suivant, au prestige donne (prestige 0 = prix de base). */
    double prixRang(int rang, int prestige) {
        if (rang < 0 || rang >= rangs.size()) {
            return Double.MAX_VALUE;
        }
        double m = prestige <= 0 || multiplicateurs.isEmpty() ? 1
                : multiplicateurs.get(Math.min(prestige, multiplicateurs.size()) - 1);
        return rangs.get(rang).prix() * m;
    }

    /** Le nom du prestige n (1 = « Évadé ») ; « P12 » s'il n'a pas de nom. */
    String nomPrestige(int n) {
        return n >= 1 && n <= nomsPrestige.size() ? nomsPrestige.get(n - 1) : "P" + n;
    }

    /** « [C] Prisonnier » */
    String nomRang(int rang) {
        if (rang < 0 || rang >= rangs.size()) {
            return "?";
        }
        Rang r = rangs.get(rang);
        return "[" + r.lettre() + "] " + r.titre();
    }

    /** « [1C] Prisonnier » : la lettre avec le numero du passage devant (Matheo : 1A a 1Z apres le P1). */
    String nomRang(int rang, int prestige) {
        if (rang < 0 || rang >= rangs.size()) {
            return "?";
        }
        Rang r = rangs.get(rang);
        return "[" + (prestige > 0 ? String.valueOf(prestige) : "") + r.lettre() + "] " + r.titre();
    }

    int couleurRang(int rang) {
        return rang >= 0 && rang < rangs.size() ? rangs.get(rang).couleur() : 0xFFB320;
    }

    int indexRang(String lettre) {
        for (int i = 0; i < rangs.size(); i++) {
            if (rangs.get(i).lettre().equalsIgnoreCase(lettre)) {
                return i;
            }
        }
        return -1;
    }

    /** 1 234 567 (pour les tokens et l'essence, qui se comptent a l'unite). */
    static String nombre(long n) {
        return String.format(Locale.FRANCE, "%,d", n).replace(' ', ' ').replace(' ', ' ');
    }

    /** 1 234 567 $ (sans centimes au-dela de 100, comme un compteur de jeu). */
    String argent(double n) {
        String s = n < 100 ? String.format(Locale.FRANCE, "%,.1f", n).replace(",0", "")
                : String.format(Locale.FRANCE, "%,.0f", Math.floor(n));
        // Java met des espaces speciales (U+202F, U+00A0) entre les milliers : la police du jeu ne les a pas toutes
        return s.replace(' ', ' ').replace(' ', ' ') + " " + symbole;
    }
}
