package fr.blockox.prison;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/** ETAPE 5 : /payer, /baltop, /classement (decisions Q35, Q36, Q38).
 * - /payer : des DOLLARS seulement, avec une taxe (5 %) qui disparait du jeu. Ce qu'on recoit ne compte pas pour les
 *   quetes de relique (seul ce qu'on gagne soi-meme compte).
 * - /baltop : les 10 plus riches en dollars. /classement : les 10 meilleurs en prestige, ou en blocs mines. */
final class PrisonSocial {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x55E08A, RED = 0xFF6A6A;

    private final PrisonReglages reglages;
    private final PrisonJoueurs joueurs;

    PrisonSocial(PrisonReglages reglages, PrisonJoueurs joueurs) {
        this.reglages = reglages;
        this.joueurs = joueurs;
    }

    private static Component c(String s, int color) {
        return Component.text(s, TextColor.color(color));
    }

    private static String nom(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n == null ? "?" : n;
    }

    /** /payer <joueur> <montant> */
    void payer(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage(c("/payer <joueur> <montant>  (taxe : " + Math.round(reglages.taxePayer * 100) + " %)", GRAY));
            return;
        }
        OfflinePlayer o = Bukkit.getOfflinePlayerIfCached(args[0]);
        if (o == null || o.getUniqueId().equals(p.getUniqueId()) || !joueurs.toutes().containsKey(o.getUniqueId())) {
            p.sendMessage(c(o != null && o.getUniqueId().equals(p.getUniqueId()) ? "Tu ne peux pas te payer toi-même."
                    : "Ce joueur n'est jamais venu dans la Prison.", RED));
            return;
        }
        double montant;
        try {
            montant = Math.floor(Double.parseDouble(args[1].replace(",", ".").replace(" ", "")));
        } catch (NumberFormatException e) {
            p.sendMessage(c("Le montant n'est pas un nombre.", RED));
            return;
        }
        PrisonJoueurs.Fiche moi = joueurs.de(p.getUniqueId());
        if (montant < reglages.minimumPayer || Double.isNaN(montant) || Double.isInfinite(montant)) {
            p.sendMessage(c("Le minimum est " + reglages.argent(reglages.minimumPayer) + ".", RED));
            return;
        }
        if (moi.dollars < montant) {
            p.sendMessage(c("Tu n'as que " + reglages.argent(moi.dollars) + ".", RED));
            return;
        }
        double recu = montant * (1 - reglages.taxePayer);
        PrisonJoueurs.Fiche lui = joueurs.de(o.getUniqueId());
        moi.dollars -= montant;
        // PAS dans gagnesDollars : un don ne compte pas pour les quetes de relique (Matheo, 01/12)
        lui.dollars += recu;
        joueurs.change();
        joueurs.journal(p, "payer " + o.getName() + " " + montant + " (recu " + recu + ")");
        p.sendMessage(c("Tu as donné " + reglages.argent(montant) + " à " + o.getName() + " (il reçoit " + reglages.argent(recu)
                + ", taxe " + Math.round(reglages.taxePayer * 100) + " %).", GREEN));
        Player en = o.getPlayer();
        if (en != null) {
            en.sendMessage(c(p.getName() + " t'a donné " + reglages.argent(recu) + " !", GREEN));
            en.playSound(en.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
        }
    }

    /** /baltop : les 10 plus riches en dollars (Q38). */
    void baltop(Player p) {
        List<Map.Entry<UUID, PrisonJoueurs.Fiche>> l = new ArrayList<>(joueurs.toutes().entrySet());
        l.sort(Comparator.comparingDouble((Map.Entry<UUID, PrisonJoueurs.Fiche> e) -> e.getValue().dollars).reversed());
        p.sendMessage(c("— Les plus riches de la Prison —", GOLD));
        for (int i = 0; i < Math.min(10, l.size()); i++) {
            p.sendMessage(c((i + 1) + ". ", GRAY).append(c(nom(l.get(i).getKey()), WHITE))
                    .append(c("  " + reglages.argent(l.get(i).getValue().dollars), GREEN)));
        }
    }

    /** /classement [prestige|blocs] */
    void classement(Player p, String[] args) {
        boolean blocs = args.length > 0 && args[0].toLowerCase().startsWith("bloc");
        List<Map.Entry<UUID, PrisonJoueurs.Fiche>> l = new ArrayList<>(joueurs.toutes().entrySet());
        if (blocs) {
            l.sort(Comparator.comparingLong((Map.Entry<UUID, PrisonJoueurs.Fiche> e) -> e.getValue().blocs).reversed());
        } else {
            // d'abord le prestige, puis le rang
            l.sort(Comparator.comparingInt((Map.Entry<UUID, PrisonJoueurs.Fiche> e) -> e.getValue().prestige * 1000
                    + e.getValue().rang).reversed());
        }
        p.sendMessage(c(blocs ? "— Les plus gros mineurs —" : "— Les meilleurs prisonniers —", GOLD));
        for (int i = 0; i < Math.min(10, l.size()); i++) {
            PrisonJoueurs.Fiche f = l.get(i).getValue();
            String valeur = blocs ? PrisonReglages.nombre(f.blocs) + " blocs"
                    : (f.prestige > 0 ? "[P" + f.prestige + "]" : "") + "[" + reglages.rangs.get(Math.min(f.rang,
                    reglages.rangs.size() - 1)).lettre() + "]";
            p.sendMessage(c((i + 1) + ". ", GRAY).append(c(nom(l.get(i).getKey()), WHITE)).append(c("  " + valeur, GREEN)));
        }
        p.sendMessage(c(blocs ? "Voir les rangs : /classement prestige" : "Voir les blocs minés : /classement blocs", GRAY));
    }
}
