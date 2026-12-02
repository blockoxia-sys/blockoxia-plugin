package fr.blockox.prison;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.Sign;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.block.sign.Side;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** ETAPE 6 : LES CELLULES (decisions Q66 et n10 de l'equipe).
 * - /cellule : la 1re fois, on recoit SA cellule (gratuite, une par joueur) ; ensuite on y retourne.
 *   /cellule <joueur> : visiter (c'est le « warp » du joueur). /cellule ajouter|retirer <joueur> : ses amis.
 * - On y construit ce qu'on veut (avec ses blocs mines). Personne d'autre n'y casse, n'y pose, n'y ouvre un coffre.
 *   L'eau, la lave, les pistons, le feu et les explosions ne sortent pas d'une cellule.
 * - BOUTIQUES : un panneau [Vente] pose SUR un coffre de sa cellule ; ligne 2 = la quantite, ligne 3 = le prix.
 *   Un visiteur clique le panneau : il recoit les objets, le vendeur les dollars (moins la taxe, comme /payer).
 *   Un achat entre joueurs ne compte pas pour les quetes de relique (seul ce qu'on gagne soi-meme compte).
 * - Les cellules sont dans le monde de la Prison (meme inventaire, pas de faim ni de degats), loin des mines. */
final class PrisonCellules implements Listener {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x55E08A, RED = 0xFF6A6A;
    private static final String VENTE = "[Vente]";
    private static final PlainTextComponentSerializer TEXTE = PlainTextComponentSerializer.plainText();

    /** Une cellule : son numero (sa place dans la grille), son proprietaire, ses amis. */
    static final class Cellule {
        final int numero;
        final UUID proprio;
        final Set<UUID> amis = new LinkedHashSet<>();

        Cellule(int numero, UUID proprio) {
            this.numero = numero;
            this.proprio = proprio;
        }
    }

    private final JavaPlugin plugin;
    private final PrisonReglages reglages;
    private final PrisonJoueurs joueurs;
    private final File file;
    private final Map<UUID, Cellule> parJoueur = new HashMap<>();
    private final Map<Integer, Cellule> parNumero = new HashMap<>();

    PrisonCellules(JavaPlugin plugin, PrisonReglages reglages, PrisonJoueurs joueurs) {
        this.plugin = plugin;
        this.reglages = reglages;
        this.joueurs = joueurs;
        this.file = new File(plugin.getDataFolder(), "prison-cellules.yml");
    }

    void enable() {
        YamlConfiguration d = YamlConfiguration.loadConfiguration(file);
        for (String k : d.getKeys(false)) {
            ConfigurationSection s = d.getConfigurationSection(k);
            try {
                Cellule c = new Cellule(s.getInt("numero"), UUID.fromString(k));
                for (String a : s.getStringList("amis")) {
                    c.amis.add(UUID.fromString(a));
                }
                parJoueur.put(c.proprio, c);
                parNumero.put(c.numero, c);
            } catch (IllegalArgumentException | NullPointerException ignored) {
                // une ligne abimee a la main
            }
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private void sauver() {
        YamlConfiguration d = new YamlConfiguration();
        for (Cellule c : parJoueur.values()) {
            d.set(c.proprio + ".numero", c.numero);
            d.set(c.proprio + ".amis", c.amis.stream().map(UUID::toString).toList());
        }
        try {
            d.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("prison-cellules.yml non sauvegarde : " + e.getMessage());
        }
    }

    private static Component t(String s, int color) {
        return Component.text(s, TextColor.color(color)).decoration(TextDecoration.ITALIC, false);
    }

    // ---------- la grille ----------
    /** Le coin (x, z) de la cellule n. */
    private int[] coin(int n) {
        return new int[]{reglages.celX + (n % reglages.celParLigne) * reglages.celEcart,
                reglages.celZ + (n / reglages.celParLigne) * reglages.celEcart};
    }

    /** La cellule ou se trouve ce bloc (au-dessus du sol, dans la hauteur permise), ou null (allee, vide...). */
    Cellule celluleDe(Block b) {
        if (!b.getWorld().getName().equals(reglages.monde) || b.getY() <= reglages.celY
                || b.getY() > reglages.celY + reglages.celHauteur) {
            return null;
        }
        int dx = b.getX() - reglages.celX, dz = b.getZ() - reglages.celZ;
        if (dx < 0 || dz < 0) {
            return null;
        }
        int gx = dx / reglages.celEcart, gz = dz / reglages.celEcart;
        if (gx >= reglages.celParLigne || dx % reglages.celEcart >= reglages.celTaille || dz % reglages.celEcart >= reglages.celTaille) {
            return null;
        }
        return parNumero.get(gz * reglages.celParLigne + gx);
    }

    /** Dans la zone des cellules (pour garder l'eau, les pistons... dedans). */
    private boolean zoneCellules(Block b) {
        return b.getWorld().getName().equals(reglages.monde) && b.getZ() >= reglages.celZ - reglages.celEcart
                && b.getX() >= reglages.celX - reglages.celEcart && b.getY() >= reglages.celY - 5;
    }

    private static boolean staff(Player p) {
        return p.hasPermission(PrisonMines.ADMIN) && p.getGameMode() == GameMode.CREATIVE;
    }

    /** Ce joueur peut-il construire ici ? (sa cellule, ou celle d'un ami qui l'a ajoute) */
    boolean peutConstruire(Player p, Block b) {
        Cellule c = celluleDe(b);
        return c != null && (c.proprio.equals(p.getUniqueId()) || c.amis.contains(p.getUniqueId()));
    }

    /** Le point d'arrivee : au milieu de la cellule, sur le sol. */
    private Location arrivee(Cellule c) {
        World w = Bukkit.getWorld(reglages.monde);
        int[] k = coin(c.numero);
        return w == null ? null : new Location(w, k[0] + reglages.celTaille / 2.0, reglages.celY + 1, k[1] + reglages.celTaille / 2.0);
    }

    /** Construit le sol de la cellule et l'allee autour (chunks charges en arriere-plan d'abord : pas de blocage). */
    private void construire(Cellule c, World w, Runnable apres) {
        int[] k = coin(c.numero);
        int marge = (reglages.celEcart - reglages.celTaille) / 2;
        int x1 = k[0] - marge, z1 = k[1] - marge, x2 = k[0] + reglages.celTaille - 1 + marge, z2 = k[1] + reglages.celTaille - 1 + marge;
        List<CompletableFuture<Chunk>> attente = new ArrayList<>();
        for (int cx = x1 >> 4; cx <= x2 >> 4; cx++) {
            for (int cz = z1 >> 4; cz <= z2 >> 4; cz++) {
                attente.add(w.getChunkAtAsync(cx, cz));
            }
        }
        CompletableFuture.allOf(attente.toArray(new CompletableFuture[0])).whenComplete((ok, err) -> Bukkit.getScheduler().runTask(plugin, () -> {
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    boolean dedans = x >= k[0] && x < k[0] + reglages.celTaille && z >= k[1] && z < k[1] + reglages.celTaille;
                    w.getBlockAt(x, reglages.celY, z).setType(dedans ? reglages.celSol : reglages.celAllee, false);
                }
            }
            apres.run();
        }));
    }

    // ---------- la commande ----------
    void commande(Player p, String[] args) {
        World w = Bukkit.getWorld(reglages.monde);
        if (w == null) {
            p.sendMessage(t("Le monde de la Prison n'est pas chargé.", RED));
            return;
        }
        String a = args.length > 0 ? args[0].toLowerCase() : "";
        Cellule moi = parJoueur.get(p.getUniqueId());
        if (a.equals("ajouter") || a.equals("retirer")) {
            OfflinePlayer o = args.length > 1 ? Bukkit.getOfflinePlayerIfCached(args[1]) : null;
            if (moi == null || o == null || o.getUniqueId().equals(p.getUniqueId())) {
                p.sendMessage(t(moi == null ? "Tu n'as pas encore de cellule : /cellule" : "/cellule " + a + " <joueur>", GRAY));
                return;
            }
            if (a.equals("ajouter")) {
                if (moi.amis.size() >= reglages.celAmisMax) {
                    p.sendMessage(t("Tu as déjà " + reglages.celAmisMax + " amis dans ta cellule.", RED));
                    return;
                }
                moi.amis.add(o.getUniqueId());
                p.sendMessage(t(o.getName() + " peut maintenant construire dans ta cellule.", GREEN));
            } else {
                moi.amis.remove(o.getUniqueId());
                p.sendMessage(t(o.getName() + " ne peut plus construire dans ta cellule.", GREEN));
            }
            sauver();
            return;
        }
        if (a.equals("info")) {
            if (moi == null) {
                p.sendMessage(t("Tu n'as pas encore de cellule : /cellule", GRAY));
                return;
            }
            List<String> noms = moi.amis.stream().map(id -> Bukkit.getOfflinePlayer(id).getName()).toList();
            p.sendMessage(t("Ta cellule n°" + (moi.numero + 1) + " · amis : " + (noms.isEmpty() ? "aucun" : String.join(", ", noms)), GOLD));
            p.sendMessage(t("Vends ton butin : un panneau [Vente] SUR un coffre (ligne 2 : quantité, ligne 3 : prix).", GRAY));
            return;
        }
        if (!a.isEmpty()) {
            // /cellule <joueur> : visiter
            OfflinePlayer o = Bukkit.getOfflinePlayerIfCached(args[0]);
            Cellule c = o == null ? null : parJoueur.get(o.getUniqueId());
            Location l = c == null ? null : arrivee(c);
            if (l == null) {
                p.sendMessage(t(args[0] + " n'a pas de cellule.", RED));
                return;
            }
            p.teleport(l);
            p.sendMessage(t("Bienvenue dans la cellule de " + o.getName() + " !", GOLD));
            return;
        }
        if (moi == null) {
            // la 1re fois : une cellule neuve, gratuite
            int n = 0;
            while (parNumero.containsKey(n)) {
                n++;
            }
            Cellule c = new Cellule(n, p.getUniqueId());
            parJoueur.put(p.getUniqueId(), c);
            parNumero.put(n, c);
            sauver();
            p.sendMessage(t("Voici ta cellule ! Construis ce que tu veux et vends ton butin avec des panneaux [Vente].", GOLD));
            construire(c, w, () -> {
                Location l = arrivee(c);
                if (l != null && p.isOnline()) {
                    p.teleport(l);
                    p.playSound(l, Sound.BLOCK_IRON_DOOR_OPEN, 0.8f, 1f);
                }
            });
            return;
        }
        Location l = arrivee(moi);
        if (l != null) {
            p.teleport(l);
            p.playSound(l, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.3f);
        }
    }

    List<String> nomsProprios() {
        return parJoueur.keySet().stream().map(id -> Bukkit.getOfflinePlayer(id).getName()).filter(n -> n != null).toList();
    }

    // ---------- les protections ----------
    /** Ouvrir un coffre, un four... dans la cellule d'un autre : non. Les panneaux [Vente], eux, se cliquent. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteragir(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null || e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
            return;
        }
        Cellule c = celluleDe(b);
        if (c == null) {
            return;
        }
        Player p = e.getPlayer();
        if (b.getState() instanceof Sign s && VENTE.equalsIgnoreCase(TEXTE.serialize(s.getSide(Side.FRONT).line(0)).trim())) {
            e.setCancelled(true);
            acheter(p, b, s, c);
            return;
        }
        if (!peutConstruire(p, b) && !staff(p) && (b.getState() instanceof Container || b.getType().isInteractable())) {
            e.setCancelled(true);
            p.sendActionBar(t("Ce n'est pas ta cellule.", RED));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSeau(PlayerBucketEmptyEvent e) {
        Block b = e.getBlockClicked().getRelative(e.getBlockFace());
        if (b.getWorld().getName().equals(reglages.monde) && !peutConstruire(e.getPlayer(), b) && !staff(e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntite(PlayerInteractEntityEvent e) {
        Block b = e.getRightClicked().getLocation().getBlock();
        if (celluleDe(b) != null && !peutConstruire(e.getPlayer(), b) && !staff(e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCadre(HangingBreakByEntityEvent e) {
        Block b = e.getEntity().getLocation().getBlock();
        if (celluleDe(b) != null && !(e.getRemover() instanceof Player p && (peutConstruire(p, b) || staff(p)))) {
            e.setCancelled(true);
        }
    }

    /** L'eau et la lave ne coulent pas hors de leur cellule (ni d'une cellule a l'autre). */
    @EventHandler(ignoreCancelled = true)
    public void onCouler(BlockFromToEvent e) {
        if (zoneCellules(e.getBlock()) && celluleDe(e.getBlock()) != celluleDe(e.getToBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonPousse(BlockPistonExtendEvent e) {
        Cellule c = celluleDe(e.getBlock());
        if (!zoneCellules(e.getBlock())) {
            return;
        }
        for (Block b : e.getBlocks()) {
            if (c == null || celluleDe(b.getRelative(e.getDirection())) != c) {
                e.setCancelled(true);
                return;
            }
        }
        if (c == null || celluleDe(e.getBlock().getRelative(e.getDirection())) != c) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonTire(BlockPistonRetractEvent e) {
        Cellule c = celluleDe(e.getBlock());
        if (!zoneCellules(e.getBlock())) {
            return;
        }
        for (Block b : e.getBlocks()) {
            if (c == null || celluleDe(b) != c) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFeu(BlockSpreadEvent e) {
        if (zoneCellules(e.getBlock()) && e.getSource().getType() == Material.FIRE) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBrule(BlockBurnEvent e) {
        if (zoneCellules(e.getBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplosion(EntityExplodeEvent e) {
        if (e.getLocation().getWorld() != null && e.getLocation().getWorld().getName().equals(reglages.monde)) {
            // dans la Prison, une explosion (TNT...) ne casse aucun bloc
            e.blockList().clear();
        }
    }

    // ---------- les boutiques a panneau ----------
    /** Le coffre d'une boutique : celui sur lequel le panneau est pose (ou juste en dessous). */
    private static Container coffre(Block panneau) {
        Block derriere = panneau.getBlockData() instanceof WallSign ws ? panneau.getRelative(ws.getFacing().getOppositeFace())
                : panneau.getRelative(BlockFace.DOWN);
        return derriere.getState() instanceof Container c ? c : null;
    }

    @EventHandler(ignoreCancelled = true)
    public void onPanneau(SignChangeEvent e) {
        if (!VENTE.equalsIgnoreCase(TEXTE.serialize(e.line(0)).trim())) {
            return;
        }
        Player p = e.getPlayer();
        Cellule c = celluleDe(e.getBlock());
        if (c == null || !c.proprio.equals(p.getUniqueId())) {
            p.sendMessage(t("Une boutique [Vente] se pose dans TA cellule.", RED));
            e.line(0, Component.text("[Interdit]"));
            return;
        }
        if (coffre(e.getBlock()) == null) {
            p.sendMessage(t("Pose le panneau SUR un coffre (ou juste au-dessus).", RED));
            e.line(0, Component.text("[Sans coffre]"));
            return;
        }
        int quantite;
        double prix;
        try {
            quantite = Integer.parseInt(TEXTE.serialize(e.line(1)).replaceAll("[^0-9]", ""));
            prix = Double.parseDouble(TEXTE.serialize(e.line(2)).replaceAll("[^0-9.]", ""));
        } catch (NumberFormatException ex) {
            p.sendMessage(t("Ligne 2 : la quantité (ex. 64). Ligne 3 : le prix (ex. 500).", RED));
            e.line(0, Component.text("[Erreur]"));
            return;
        }
        if (quantite < 1 || quantite > 2304 || prix <= 0) {
            p.sendMessage(t("Quantité entre 1 et 2304, prix plus grand que 0.", RED));
            e.line(0, Component.text("[Erreur]"));
            return;
        }
        e.line(0, Component.text(VENTE, TextColor.color(GREEN)).decorate(TextDecoration.BOLD));
        e.line(1, Component.text("x" + quantite, TextColor.color(WHITE)));
        e.line(2, Component.text(reglages.argent(prix), TextColor.color(GOLD)));
        e.line(3, Component.text(p.getName(), TextColor.color(GRAY)));
        p.sendMessage(t("Boutique créée ! Mets dans le coffre ce que tu veux vendre.", GREEN));
    }

    private void acheter(Player p, Block panneau, Sign s, Cellule c) {
        Container co = coffre(panneau);
        int quantite;
        double prix;
        try {
            quantite = Integer.parseInt(TEXTE.serialize(s.getSide(Side.FRONT).line(1)).replaceAll("[^0-9]", ""));
            prix = Double.parseDouble(TEXTE.serialize(s.getSide(Side.FRONT).line(2)).replaceAll("[^0-9,]", "").replace(",", "."));
        } catch (NumberFormatException ex) {
            p.sendMessage(t("Cette boutique est cassée.", RED));
            return;
        }
        if (co == null) {
            p.sendMessage(t("Cette boutique n'a plus de coffre.", RED));
            return;
        }
        Inventory stock = co.getInventory();
        ItemStack modele = null;
        for (ItemStack it : stock.getContents()) {
            if (it != null && !it.getType().isAir()) {
                modele = it;
                break;
            }
        }
        if (c.proprio.equals(p.getUniqueId())) {
            p.sendMessage(t("Ta boutique : x" + quantite + " " + (modele == null ? "(coffre vide)" : modele.getType().name().toLowerCase())
                    + " pour " + reglages.argent(prix) + ".", GOLD));
            return;
        }
        int dispo = 0;
        if (modele != null) {
            for (ItemStack it : stock.getContents()) {
                if (it != null && it.isSimilar(modele)) {
                    dispo += it.getAmount();
                }
            }
        }
        if (modele == null || dispo < quantite) {
            p.sendMessage(t("Cette boutique est vide.", RED));
            return;
        }
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        if (f.dollars < prix) {
            p.sendMessage(t("Il te manque " + reglages.argent(prix - f.dollars) + ".", RED));
            return;
        }
        // la place dans l'inventaire de l'acheteur, AVANT de payer
        int place = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) {
            if (it == null || it.getType().isAir()) {
                place += modele.getMaxStackSize();
            } else if (it.isSimilar(modele)) {
                place += modele.getMaxStackSize() - it.getAmount();
            }
        }
        if (place < quantite) {
            p.sendMessage(t("Fais de la place dans ton inventaire.", RED));
            return;
        }
        ItemStack lot = modele.clone();
        int reste = quantite;
        for (int i = 0; i < stock.getSize() && reste > 0; i++) {
            ItemStack it = stock.getItem(i);
            if (it != null && it.isSimilar(modele)) {
                int pris = Math.min(reste, it.getAmount());
                it.setAmount(it.getAmount() - pris);
                stock.setItem(i, it.getAmount() <= 0 ? null : it);
                reste -= pris;
            }
        }
        int donne = quantite;
        while (donne > 0) {
            ItemStack paquet = lot.clone();
            paquet.setAmount(Math.min(donne, lot.getMaxStackSize()));
            donne -= paquet.getAmount();
            p.getInventory().addItem(paquet);
        }
        double recu = prix * (1 - reglages.celTaxe);
        f.dollars -= prix;
        // PAS dans gagnesDollars : un achat entre joueurs ne compte pas pour les quetes de relique
        joueurs.de(c.proprio).dollars += recu;
        joueurs.change();
        joueurs.journal(p, "achat boutique de " + Bukkit.getOfflinePlayer(c.proprio).getName() + " : x" + quantite + " "
                + lot.getType() + " pour " + prix);
        p.sendMessage(t("Tu as acheté x" + quantite + " pour " + reglages.argent(prix) + ".", GREEN));
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 0.7f, 1.2f);
        Player vendeur = Bukkit.getPlayer(c.proprio);
        if (vendeur != null) {
            vendeur.sendMessage(t(p.getName() + " a acheté x" + quantite + " dans ta boutique : +" + reglages.argent(recu), GREEN));
        }
    }
}
