package fr.blockox.prison;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Ce que la Prison garde de chaque joueur : ses dollars, son rang, son prestige, ses blocs mines.
 * Fichier : plugins/Blockoxia/prison-joueurs.yml (sauve toutes les minutes et a l'arret, pas a chaque bloc).
 * Les dollars se gagnent SEULEMENT en jouant : jamais vendus contre des euros ni des gemmes (regles de Mojang). */
final class PrisonJoueurs {
    /** Etape 7 : un pet (sorte : Cochon d'or..., rarete : commun..., niveau 1 a 10). */
    static final class Pet {
        final String sorte;
        final String rarete;
        int niveau;

        Pet(String sorte, String rarete, int niveau) {
            this.sorte = sorte;
            this.rarete = rarete;
            this.niveau = niveau;
        }
    }

    /** Un joueur de la Prison. rang = index dans PrisonReglages.rangs (0 = A).
     * tokens = la monnaie des ameliorations de pioche (gagnes en minant) ; essence = pour les pets.
     * Les emeraudes rouges, ce sont les GEMMES de la boutique (GemsModule) : pas ici. */
    static final class Fiche {
        /** A qui est cette fiche. */
        UUID id;
        double dollars;
        long tokens;
        long essence;
        int rang;
        int prestige;
        long blocs;
        /** Les niveaux des ameliorations de pioche (id -> niveau), gardes au prestige (decision n5). */
        final Map<String, Integer> niveaux = new HashMap<>();
        /** Niveau du sac a dos (0 = pas de sac) et ce qu'il contient. */
        int sac;
        final Map<Material, Integer> contenuSac = new EnumMap<>(Material.class);
        // Etape 3 : les reliques se CALCULENT (rang, prestige, quetes finies) : PrisonReglages.relique(...)
        /** Les quetes de relique deja finies (la liste a une fin). */
        final java.util.Set<String> quetes = new java.util.HashSet<>();
        /** Pour les quetes : ce que le joueur a gagne LUI-MEME depuis le debut (pas les dons d'autres joueurs ni du staff ;
         * ne baisse jamais, meme au prestige). */
        double gagnesDollars;
        long gagnesTokens;
        long gagnesEssence;
        long gagnesXp;
        /** Les cles gagnees (type -> nombre), qui s'ouvriront a l'etape 4 (caisses). */
        final Map<String, Integer> cles = new HashMap<>();
        /** Etape 4 : les boosts actifs (dollars, tokens) -> {multiplicateur, fin en millisecondes}. */
        final Map<String, double[]> boosts = new HashMap<>();
        /** Le /storage : les lootbox rangees (lootbox -> nombre). Les cles, elles, sont deja rangees (cles). */
        final Map<String, Long> stockage = new HashMap<>();
        /** Etape 5 : la mise en cours dans la mine PvP (monnaie, montant) ; gardee si le serveur s'arrete (rendue au retour). */
        String miseMonnaie;
        long mise;
        /** Etape 7 : ses pets, et lequel le suit (-1 = aucun). */
        final java.util.List<Pet> pets = new java.util.ArrayList<>();
        int petActif = -1;
        /** Le didacticiel : 0 = pas encore vu, 1 a 3 = objectif en cours, 4 = fini. depart = blocs / dollars au debut. */
        int tuto;
        long tutoBlocs;
        double tutoDollars;

        Pet petActif() {
            return petActif >= 0 && petActif < pets.size() ? pets.get(petActif) : null;
        }

        /** Le multiplicateur d'un boost s'il est encore actif, sinon 1. */
        double boost(String type) {
            double[] b = boosts.get(type);
            return b != null && b[1] > System.currentTimeMillis() ? b[0] : 1;
        }


        int niveau(String id) {
            return niveaux.getOrDefault(id, 0);
        }

        int dansLeSac() {
            int n = 0;
            for (int v : contenuSac.values()) {
                n += v;
            }
            return n;
        }
    }

    private final JavaPlugin plugin;
    private final File file, historique;
    private final Map<UUID, Fiche> fiches = new HashMap<>();
    private boolean dirty;

    PrisonJoueurs(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "prison-joueurs.yml");
        this.historique = new File(plugin.getDataFolder(), "prison-historique.log");
    }

    void charger() {
        YamlConfiguration d = YamlConfiguration.loadConfiguration(file);
        for (String key : d.getKeys(false)) {
            try {
                Fiche f = new Fiche();
                f.dollars = d.getDouble(key + ".dollars");
                f.tokens = d.getLong(key + ".tokens");
                f.essence = d.getLong(key + ".essence");
                f.rang = d.getInt(key + ".rang");
                f.prestige = d.getInt(key + ".prestige");
                f.blocs = d.getLong(key + ".blocs");
                f.sac = d.getInt(key + ".sac");
                ConfigurationSection n = d.getConfigurationSection(key + ".pioche");
                if (n != null) {
                    for (String id : n.getKeys(false)) {
                        f.niveaux.put(id, n.getInt(id));
                    }
                }
                ConfigurationSection c = d.getConfigurationSection(key + ".contenu-sac");
                if (c != null) {
                    for (String id : c.getKeys(false)) {
                        Material m = Material.matchMaterial(id);
                        if (m != null && c.getInt(id) > 0) {
                            f.contenuSac.put(m, c.getInt(id));
                        }
                    }
                }
                f.quetes.addAll(d.getStringList(key + ".quetes"));
                f.gagnesDollars = d.getDouble(key + ".gagnes-dollars");
                f.gagnesTokens = d.getLong(key + ".gagnes-tokens");
                f.gagnesEssence = d.getLong(key + ".gagnes-essence");
                f.gagnesXp = d.getLong(key + ".gagnes-xp");
                ConfigurationSection bo = d.getConfigurationSection(key + ".boosts");
                if (bo != null) {
                    for (String type : bo.getKeys(false)) {
                        f.boosts.put(type, new double[]{bo.getDouble(type + ".multiplicateur"), bo.getDouble(type + ".fin")});
                    }
                }
                for (String ligne : d.getStringList(key + ".pets")) {
                    String[] x = ligne.split(";");
                    if (x.length >= 3) {
                        try {
                            f.pets.add(new Pet(x[0], x[1], Integer.parseInt(x[2])));
                        } catch (NumberFormatException ignored) {
                            // ligne abimee
                        }
                    }
                }
                f.petActif = d.getInt(key + ".pet-actif", -1);
                f.tuto = d.getInt(key + ".didacticiel.etape");
                f.tutoBlocs = d.getLong(key + ".didacticiel.blocs");
                f.tutoDollars = d.getDouble(key + ".didacticiel.dollars");
                f.miseMonnaie = d.getString(key + ".mise.monnaie");
                f.mise = d.getLong(key + ".mise.montant");
                ConfigurationSection st = d.getConfigurationSection(key + ".stockage");
                if (st != null) {
                    for (String type : st.getKeys(false)) {
                        f.stockage.put(type, st.getLong(type));
                    }
                }
                ConfigurationSection k = d.getConfigurationSection(key + ".cles");
                if (k != null) {
                    for (String type : k.getKeys(false)) {
                        f.cles.put(type, k.getInt(type));
                    }
                }
                f.id = UUID.fromString(key);
                fiches.put(f.id, f);
            } catch (IllegalArgumentException ignored) {
                // une ligne abimee a la main : on l'ignore
            }
        }
    }

    void sauver() {
        if (!dirty) {
            return;
        }
        YamlConfiguration d = new YamlConfiguration();
        fiches.forEach((id, f) -> {
            d.set(id + ".dollars", f.dollars);
            d.set(id + ".tokens", f.tokens);
            d.set(id + ".essence", f.essence);
            d.set(id + ".rang", f.rang);
            d.set(id + ".prestige", f.prestige);
            d.set(id + ".blocs", f.blocs);
            d.set(id + ".sac", f.sac);
            f.niveaux.forEach((k, v) -> d.set(id + ".pioche." + k, v));
            f.contenuSac.forEach((k, v) -> d.set(id + ".contenu-sac." + k.name(), v));
            d.set(id + ".quetes", new java.util.ArrayList<>(f.quetes));
            d.set(id + ".gagnes-dollars", f.gagnesDollars);
            d.set(id + ".gagnes-tokens", f.gagnesTokens);
            d.set(id + ".gagnes-essence", f.gagnesEssence);
            d.set(id + ".gagnes-xp", f.gagnesXp);
            f.cles.forEach((k, v) -> d.set(id + ".cles." + k, v));
            f.stockage.forEach((k, v) -> d.set(id + ".stockage." + k, v));
            d.set(id + ".pets", f.pets.stream().map(pt -> pt.sorte + ";" + pt.rarete + ";" + pt.niveau).toList());
            d.set(id + ".pet-actif", f.petActif);
            d.set(id + ".didacticiel.etape", f.tuto);
            d.set(id + ".didacticiel.blocs", f.tutoBlocs);
            d.set(id + ".didacticiel.dollars", f.tutoDollars);
            if (f.mise > 0 && f.miseMonnaie != null) {
                d.set(id + ".mise.monnaie", f.miseMonnaie);
                d.set(id + ".mise.montant", f.mise);
            }
            f.boosts.forEach((k, v) -> {
                if (v[1] > System.currentTimeMillis()) {
                    d.set(id + ".boosts." + k + ".multiplicateur", v[0]);
                    d.set(id + ".boosts." + k + ".fin", v[1]);
                }
            });
        });
        try {
            d.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().warning("prison-joueurs.yml non sauvegarde : " + e.getMessage());
        }
    }

    Fiche de(UUID id) {
        return fiches.computeIfAbsent(id, k -> {
            Fiche f = new Fiche();
            f.id = k;
            return f;
        });
    }

    /** Efface toute la progression Prison d'un joueur (argent, tokens, essence, rang, prestige, pioche, sac).
     * Les gemmes (boutique) ne sont PAS touchees : elles ne sont pas a la Prison. */
    void effacer(UUID id) {
        fiches.remove(id);
        dirty = true;
    }

    /** Toutes les fiches (pour les classements). */
    Map<UUID, Fiche> toutes() {
        return java.util.Collections.unmodifiableMap(fiches);
    }

    /** A appeler apres chaque changement d'une fiche : elle sera sauvee a la prochaine minute. */
    void change() {
        dirty = true;
    }

    /** Les changements faits par le staff vont dans un journal : qui, quoi, pourquoi (pour regler un litige). */
    void journal(OfflinePlayer qui, String quoi) {
        String line = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) + " | " + qui.getUniqueId() + " | "
                + qui.getName() + " | " + quoi + "\n";
        try (FileWriter out = new FileWriter(historique, true)) {
            out.write(line);
        } catch (IOException e) {
            plugin.getLogger().warning("prison-historique.log non ecrit : " + e.getMessage());
        }
    }
}
