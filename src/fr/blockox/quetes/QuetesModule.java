package fr.blockox.quetes;

import fr.blockox.gems.GemsModule;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** LES QUETES DU JOUR (Meox, 01/12 : "le joueur se connecte, il a la boussole... et il fait quoi apres ? il faut un
 * interet de revenir le lendemain"). Chaque jour, chaque joueur recoit 3 petites quetes tirees au hasard (les memes
 * toute la journee), valables dans les modes (Survie, Creatif...). Chaque quete finie rapporte des gemmes ; les 3
 * finies font monter la SERIE (des jours d'affilee), et le bonus grossit : on revient demain pour ne pas la perdre.
 * - Les quetes et les recompenses sont dans quetes.yml (ajouter une quete = quelques lignes, sans toucher au code).
 * - LE GUIDE : un mannequin devant le spawn du hub ; un clic ouvre la fenetre des quetes (/quetes aussi).
 * - Regles de Mojang : les gemmes gagnees ici n'achetent que du cosmetique (comme la recompense du jour). */
public final class QuetesModule implements Listener, CommandExecutor {
    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x6FE07A, VIOLET = 0xB9A6FF;
    private static final UUID GUIDE_SKIN = UUID.fromString("5e0b5f7c-1c3a-4c5e-9a10-0000000000e9");
    /** (02/12 au soir) : au repos, Leon regarde le POINT D'APPARITION du hub (il accueille ceux qui arrivent). */
    private float guideRestYaw = 180f;

    private record Quest(String id, String type, String world, Set<Material> blocks, int goal, long gems, Material icon,
                         String text) {
        String label() {
            return text.replace("#", String.valueOf(goal));
        }
    }

    /** Les quetes d'un joueur pour UN jour. */
    private static final class Day {
        LocalDate date;
        List<String> ids = new ArrayList<>();
        int[] progress;
        boolean[] done;
        int streak;
        LocalDate lastFull;
    }

    private final JavaPlugin plugin;
    private final GemsModule gems;
    private fr.blockox.niveaux.NiveauxModule niveaux;          // l'XP Blockoxia des quetes (facultatif)
    private final File settingsFile;
    private final File dataFile;
    private final NamespacedKey guideKey;
    private final NamespacedKey guideBagKey;
    private final Map<String, Quest> pool = new LinkedHashMap<>();
    private final List<Long> streakBonus = new ArrayList<>();
    private final Map<UUID, Day> days = new HashMap<>();
    private final Map<UUID, Long> lastBar = new HashMap<>();
    private int perDay = 3;
    private String guideWorld;
    private double guideX, guideY, guideZ;
    private Mannequin guide;
    private org.bukkit.entity.ItemDisplay guideBag;      // son sac a dos (02/12)
    private boolean dirty;

    public QuetesModule(JavaPlugin plugin, GemsModule gems) {
        this.plugin = plugin;
        this.gems = gems;
        this.settingsFile = new File(plugin.getDataFolder(), "quetes.yml");
        this.dataFile = new File(plugin.getDataFolder(), "quetes-joueurs.yml");
        this.guideKey = new NamespacedKey(plugin, "guide");
        this.guideBagKey = new NamespacedKey(plugin, "guide_sac");
    }

    public void enable() {
        loadSettings();
        loadData();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        if (plugin.getCommand("quetes") != null) {
            plugin.getCommand("quetes").setExecutor(this);
        }
        // les quetes "temps" : une minute de plus chaque minute passee dans le bon monde
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                progress(p, "temps", p.getWorld(), null, 1);
            }
        }, 1200L, 1200L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (dirty) {
                save();
            }
        }, 1200L, 1200L);
        Bukkit.getScheduler().runTaskLater(plugin, this::spawnGuide, 60L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::guideLooks, 80L, 4L);
    }

    public void disable() {
        if (dirty) {
            save();
        }
    }

    /** Les quetes donnent aussi de l'XP Blockoxia (le niveau du joueur). */
    public void setNiveaux(fr.blockox.niveaux.NiveauxModule niveaux) {
        this.niveaux = niveaux;
    }

    private static Component text(String s, int color) {
        return Component.text(s, TextColor.color(color));
    }

    // ---------- les reglages ----------

    private void loadSettings() {
        if (!settingsFile.exists()) {
            try {
                Files.createDirectories(settingsFile.getParentFile().toPath());
                Files.writeString(settingsFile.toPath(), DEFAULTS, StandardCharsets.UTF_8);
            } catch (IOException e) {
                plugin.getLogger().warning("quetes.yml non cree : " + e.getMessage());
            }
        }
        YamlConfiguration s = YamlConfiguration.loadConfiguration(settingsFile);
        perDay = Math.max(1, s.getInt("par-jour", 3));
        for (Object o : s.getList("bonus-serie", List.of(10))) {
            streakBonus.add(((Number) o).longValue());
        }
        ConfigurationSection q = s.getConfigurationSection("quetes");
        if (q != null) {
            for (String id : q.getKeys(false)) {
                ConfigurationSection c = q.getConfigurationSection(id);
                if (c == null) {
                    continue;
                }
                Set<Material> blocks = EnumSet.noneOf(Material.class);
                for (String b : c.getStringList("blocs")) {
                    Material m = Material.matchMaterial(b);
                    if (m == null) {
                        plugin.getLogger().warning("quetes.yml : bloc inconnu " + b + " (quete " + id + ")");
                    } else {
                        blocks.add(m);
                    }
                }
                Material icon = Material.matchMaterial(c.getString("icone", "PAPER"));
                pool.put(id, new Quest(id, c.getString("type", "casser"), c.getString("monde", ""), blocks,
                        Math.max(1, c.getInt("objectif", 1)), c.getLong("gemmes", 5), icon == null ? Material.PAPER : icon,
                        c.getString("texte", id)));
            }
        }
        // le monde n'est pas encore charge quand le plugin demarre (load: STARTUP) : on le cherche au moment de poser
        ConfigurationSection g = s.getConfigurationSection("guide");
        if (g != null) {
            guideWorld = g.getString("monde", "hub");
            guideX = g.getDouble("x");
            guideY = g.getDouble("y");
            guideZ = g.getDouble("z");
        }
        plugin.getLogger().info("Quetes du jour : " + pool.size() + " quetes, " + perDay + " par jour");
    }

    private void loadData() {
        YamlConfiguration d = YamlConfiguration.loadConfiguration(dataFile);
        for (String key : d.getKeys(false)) {
            try {
                Day day = new Day();
                day.date = LocalDate.parse(d.getString(key + ".jour", "2000-01-01"));
                day.ids = new ArrayList<>(d.getStringList(key + ".quetes"));
                List<Integer> pr = d.getIntegerList(key + ".progres");
                List<Boolean> dn = d.getBooleanList(key + ".faites");
                day.progress = new int[day.ids.size()];
                day.done = new boolean[day.ids.size()];
                for (int i = 0; i < day.ids.size(); i++) {
                    day.progress[i] = i < pr.size() ? pr.get(i) : 0;
                    day.done[i] = i < dn.size() && dn.get(i);
                }
                day.streak = d.getInt(key + ".serie", 0);
                String lf = d.getString(key + ".derniere-serie");
                day.lastFull = lf == null ? null : LocalDate.parse(lf);
                days.put(UUID.fromString(key), day);
            } catch (RuntimeException e) {
                plugin.getLogger().warning("quetes-joueurs.yml : ligne illisible " + key);
            }
        }
    }

    private void save() {
        YamlConfiguration d = new YamlConfiguration();
        for (Map.Entry<UUID, Day> e : days.entrySet()) {
            Day day = e.getValue();
            String k = e.getKey().toString();
            d.set(k + ".jour", day.date.toString());
            d.set(k + ".quetes", day.ids);
            List<Integer> pr = new ArrayList<>();
            List<Boolean> dn = new ArrayList<>();
            for (int i = 0; i < day.ids.size(); i++) {
                pr.add(day.progress[i]);
                dn.add(day.done[i]);
            }
            d.set(k + ".progres", pr);
            d.set(k + ".faites", dn);
            d.set(k + ".serie", day.streak);
            d.set(k + ".derniere-serie", day.lastFull == null ? null : day.lastFull.toString());
        }
        try {
            d.save(dataFile);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().warning("quetes-joueurs.yml non sauvegarde : " + e.getMessage());
        }
    }

    // ---------- les quetes du jour d'un joueur ----------

    private static LocalDate today() {
        return LocalDate.now(PARIS);
    }

    /** Les quetes du jour du joueur ; a minuit, il en recoit de nouvelles (la serie, elle, est gardee). */
    private Day day(UUID id) {
        Day day = days.computeIfAbsent(id, k -> new Day());
        LocalDate now = today();
        if (now.equals(day.date) && !day.ids.isEmpty()) {
            return day;
        }
        day.date = now;
        List<String> ids = new ArrayList<>(pool.keySet());
        Random r = new Random(now.toEpochDay() * 1_000_003L ^ id.getMostSignificantBits() ^ id.getLeastSignificantBits());
        day.ids = new ArrayList<>();
        while (!ids.isEmpty() && day.ids.size() < perDay) {
            day.ids.add(ids.remove(r.nextInt(ids.size())));
        }
        day.progress = new int[day.ids.size()];
        day.done = new boolean[day.ids.size()];
        if (day.lastFull != null && day.lastFull.isBefore(now.minusDays(1))) {
            day.streak = 0;                              // un jour rate : la serie repart de zero
        }
        dirty = true;
        return day;
    }

    private void progress(Player p, String type, World world, Block block, int amount) {
        if (pool.isEmpty()) {
            return;
        }
        Day day = day(p.getUniqueId());
        for (int i = 0; i < day.ids.size(); i++) {
            Quest q = pool.get(day.ids.get(i));
            if (q == null || day.done[i] || !q.type().equals(type)) {
                continue;
            }
            if (!q.world().isEmpty() && !world.getName().startsWith(q.world())) {
                continue;
            }
            if (block != null && !q.blocks().isEmpty() && !q.blocks().contains(block.getType())) {
                continue;
            }
            day.progress[i] = Math.min(q.goal(), day.progress[i] + amount);
            dirty = true;
            if (day.progress[i] >= q.goal()) {
                finish(p, day, i, q);
            } else {
                long now = System.currentTimeMillis();
                Long before = lastBar.get(p.getUniqueId());
                if (before == null || now - before > 400) {
                    lastBar.put(p.getUniqueId(), now);
                    fr.blockox.niveaux.NiveauHud.pause(p, 2500);
                    p.sendActionBar(text("Quête : ", GOLD).append(text(q.label(), WHITE))
                            .append(text("  " + day.progress[i] + " / " + q.goal(), GREEN)));
                }
            }
        }
    }

    private void finish(Player p, Day day, int i, Quest q) {
        day.done[i] = true;
        gems.change(p, q.gems(), "quete du jour " + q.id());
        if (niveaux != null) {
            niveaux.questDone(p);
        }
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.3f);
        p.sendMessage(text("✔ Quête réussie : ", GREEN).append(text(q.label(), WHITE))
                .append(text("  +" + q.gems() + " gemmes", VIOLET)));
        int left = 0;
        for (boolean b : day.done) {
            left += b ? 0 : 1;
        }
        if (left > 0) {
            p.sendMessage(text("Encore " + left + (left > 1 ? " quêtes" : " quête") + " aujourd'hui. ", GRAY)
                    .append(text("[Voir]", GOLD).clickEvent(ClickEvent.runCommand("/quetes"))));
            return;
        }
        // les 3 finies : la serie monte (ou repart a 1 si hier a ete rate)
        LocalDate now = today();
        day.streak = now.minusDays(1).equals(day.lastFull) ? day.streak + 1 : 1;
        day.lastFull = now;
        long bonus = streakBonus.isEmpty() ? 0 : streakBonus.get(Math.min(day.streak, streakBonus.size()) - 1);
        gems.change(p, bonus, "serie de quetes " + day.streak);
        if (niveaux != null) {
            niveaux.streakDone(p);
        }
        p.showTitle(Title.title(text("SÉRIE : " + day.streak + (day.streak > 1 ? " JOURS" : " JOUR"), GOLD)
                        .decorate(TextDecoration.BOLD), text("Toutes tes quêtes sont finies ! +" + bonus + " gemmes", WHITE),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(600))));
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.0f);
        long next = streakBonus.isEmpty() ? 0 : streakBonus.get(Math.min(day.streak + 1, streakBonus.size()) - 1);
        p.sendMessage(text("Reviens demain pour garder ta série (bonus de demain : +" + next + " gemmes).", GRAY));
    }

    // ---------- ce qui fait avancer les quetes ----------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (b.getBlockData() instanceof Ageable a && a.getAge() < a.getMaximumAge()) {
            return;                                     // une culture pas mure ne compte pas
        }
        progress(e.getPlayer(), "casser", b.getWorld(), b, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        progress(e.getPlayer(), "poser", e.getBlock().getWorld(), e.getBlock(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer != null && e.getEntity() instanceof Enemy) {
            progress(killer, "tuer", e.getEntity().getWorld(), null, 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        if (e.getState() == PlayerFishEvent.State.CAUGHT_FISH) {
            progress(e.getPlayer(), "pecher", e.getPlayer().getWorld(), null, 1);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || pool.isEmpty()) {
                return;
            }
            Day day = day(p.getUniqueId());
            int left = 0;
            for (boolean b : day.done) {
                left += b ? 0 : 1;
            }
            if (left == 0) {
                return;
            }
            p.sendMessage(text("» Le Guide : ", GOLD).append(text("tu as " + left + (left > 1 ? " quêtes" : " quête")
                    + " du jour ! ", WHITE)).append(text("[Voir mes quêtes]", GREEN).decorate(TextDecoration.BOLD)
                    .clickEvent(ClickEvent.runCommand("/quetes"))));
        }, 60L);
    }

    // ---------- la fenetre des quetes ----------

    private static String bar(int value, int goal) {
        int full = (int) Math.round(10.0 * value / goal);
        return "■".repeat(full) + "□".repeat(10 - full);
    }

    public void open(Player p) {
        if (pool.isEmpty()) {
            p.sendMessage(text("Pas de quêtes pour l'instant.", GRAY));
            return;
        }
        Day day = day(p.getUniqueId());
        List<DialogBody> body = new ArrayList<>();
        for (int i = 0; i < day.ids.size(); i++) {
            Quest q = pool.get(day.ids.get(i));
            if (q == null) {
                continue;
            }
            Component line = day.done[i]
                    ? text("✔ " + q.label(), GREEN).append(text("   Faite !", GRAY))
                    : text(q.label(), WHITE).append(Component.newline())
                            .append(text(bar(day.progress[i], q.goal()) + "  " + day.progress[i] + " / " + q.goal(), GREEN))
                            .append(text("   +" + q.gems() + " gemmes", VIOLET));
            body.add(DialogBody.item(new ItemStack(q.icon())).description(DialogBody.plainMessage(line, 220))
                    .showTooltip(false).build());
        }
        long bonus = streakBonus.isEmpty() ? 0
                : streakBonus.get(Math.min(Math.max(1, nextStreak(day)), streakBonus.size()) - 1);
        ZonedDateTime now = ZonedDateTime.now(PARIS);
        Duration left = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(PARIS));
        body.add(DialogBody.plainMessage(text("Série : " + day.streak + (day.streak > 1 ? " jours" : " jour"), GOLD)
                .append(text("  ·  finis les " + day.ids.size() + " : +" + bonus + " gemmes en bonus", WHITE)), 300));
        body.add(DialogBody.plainMessage(text("Nouvelles quêtes dans " + left.toHours() + " h "
                + left.toMinutesPart() + " min.", GRAY), 300));
        DialogBase base = DialogBase.builder(text("QUÊTES DU JOUR", GOLD).decorate(TextDecoration.BOLD))
                .canCloseWithEscape(true)
                .body(body)
                .build();
        p.showDialog(Dialog.create(b -> b.empty().base(base)
                .type(DialogType.notice(ActionButton.builder(text("C'est parti !", WHITE)).width(150).build()))));
    }

    /** La serie qu'on aura si on finit tout aujourd'hui. */
    private int nextStreak(Day day) {
        LocalDate now = today();
        if (now.equals(day.lastFull)) {
            return day.streak;
        }
        return now.minusDays(1).equals(day.lastFull) ? day.streak + 1 : 1;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player p) {
            open(p);
        } else {
            sender.sendMessage("Seul un joueur peut voir ses quêtes.");
        }
        return true;
    }

    // ---------- le Guide, devant le spawn du hub ----------

    private void spawnGuide() {
        World w = guideWorld == null ? null : Bukkit.getWorld(guideWorld);
        if (w == null) {
            plugin.getLogger().warning("Quetes : pas de place pour le Guide (quetes.yml, guide : monde " + guideWorld + ")");
            return;
        }
        // tourne vers le NORD (yaw 180) : vers le spawn du hub, d'ou arrivent les joueurs (Meox, 02/12 : les PNJ
        // tournaient le dos aux joueurs)
        Location sp = w.getSpawnLocation();
        guideRestYaw = (float) Math.toDegrees(Math.atan2(-(sp.getX() - (guideX + 0.5)), sp.getZ() - (guideZ + 0.5)));
        Location guideAt = new Location(w, guideX + 0.5, guideY, guideZ + 0.5, guideRestYaw, 0f);
        w.addPluginChunkTicket(guideAt.getBlockX() >> 4, guideAt.getBlockZ() >> 4, plugin);
        for (Entity old : w.getChunkAt(guideAt.getBlockX() >> 4, guideAt.getBlockZ() >> 4).getEntities()) {
            if (old.getPersistentDataContainer().has(guideKey, PersistentDataType.BYTE)
                    || old.getPersistentDataContainer().has(guideBagKey, PersistentDataType.STRING)) {
                old.remove();
            }
        }
        guide = w.spawn(guideAt, Mannequin.class, m -> {
            m.setPersistent(false);
            m.setInvulnerable(true);
            m.setSilent(true);
            m.setImmovable(true);
            m.setRemoveWhenFarAway(false);
            m.setProfile(fr.blockox.hub.PnjTenue.profile(GUIDE_SKIN, "guide"));        // Leon (outils/personnages)
            m.customName(text("LE GUIDE", GOLD).decorate(TextDecoration.BOLD));
            m.setCustomNameVisible(true);
            m.setDescription(text("Léon · ", WHITE).append(text("Clic : tes quêtes du jour", GRAY)));
            m.getEquipment().setItemInMainHand(new ItemStack(Material.WRITABLE_BOOK));
            m.getPersistentDataContainer().set(guideKey, PersistentDataType.BYTE, (byte) 1);
        });
        guide.setBodyYaw(guideRestYaw);
        // son gros sac a dos d'aventurier, dans le dos (Meox, 02/12) ; meme marque : retire avec lui au redemarrage
        guideBag = fr.blockox.hub.PnjTenue.backpack(guide, guideBagKey, "sac");
    }

    /** Le Guide tourne la tete vers le joueur le plus proche (a moins de 10 blocs), sinon regarde le spawn. */
    private void guideLooks() {
        if (guide == null || !guide.isValid()) {
            return;
        }
        Player near = null;
        double best = 100;
        for (Player p : guide.getWorld().getPlayers()) {
            double d = p.getLocation().distanceSquared(guide.getLocation());
            if (d < best) {
                best = d;
                near = p;
            }
        }
        if (near != null) {
            Location e = near.getEyeLocation();
            Location me = guide.getEyeLocation();
            double dx = e.getX() - me.getX(), dy = e.getY() - me.getY(), dz = e.getZ() - me.getZ();
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            guide.setRotation(yaw, (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
            guide.setBodyYaw(yaw);                          // le corps suit la tete (sinon il reste de travers)
        } else if (Math.abs(guide.getLocation().getYaw() - guideRestYaw) > 0.5f
                || Math.abs(guide.getBodyYaw() - guideRestYaw) > 0.5f) {
            guide.setRotation(guideRestYaw, 0f);          // personne autour : il revient face au spawn
            guide.setBodyYaw(guideRestYaw);
        }
        fr.blockox.hub.PnjTenue.follow(guideBag, guide);    // le sac suit le corps
    }

    private boolean isGuide(Entity e) {
        return e.getPersistentDataContainer().has(guideKey, PersistentDataType.BYTE);
    }

    @EventHandler
    public void onGuideClick(PlayerInteractEntityEvent e) {
        if (isGuide(e.getRightClicked())) {
            e.setCancelled(true);
            if (e.getHand() == EquipmentSlot.HAND) {
                open(e.getPlayer());
            }
        }
    }

    @EventHandler
    public void onGuideHit(EntityDamageByEntityEvent e) {
        if (isGuide(e.getEntity())) {
            e.setCancelled(true);
            if (e.getDamager() instanceof Player p) {
                open(p);
            }
        }
    }

    // Les quetes de depart (01/12). Les objectifs sont faits pour 5 a 15 minutes de jeu chacun.
    private static final String DEFAULTS = """
            # Les QUETES DU JOUR de Blockoxia. Chaque jour (heure de Paris), chaque joueur en tire "par-jour" au hasard,
            # les memes toute la journee. Chaque quete finie rapporte ses gemmes ; les finir toutes fait monter la SERIE.
            # type : casser, poser, tuer (monstres), pecher, temps (minutes passees dans le monde).
            # monde : le debut du nom du monde (survie, creatif) ; "" = partout.
            # blocs : (facultatif) seulement ces blocs. texte : ce que lit le joueur, # = l'objectif.
            # Apres un changement : redemarrer le serveur (jamais /reload).
            par-jour: 3
            # le bonus quand toutes les quetes du jour sont finies : jour 1 de la serie, jour 2, ... (puis le dernier)
            bonus-serie: [10, 15, 20, 25, 30, 40, 50]
            # le Guide : un mannequin devant le spawn du hub (pos = ou sont ses pieds)
            guide:
              monde: hub
              x: -2
              y: 104
              z: -184
            quetes:
              bois:
                type: casser
                monde: survie
                blocs: [OAK_LOG, BIRCH_LOG, SPRUCE_LOG, JUNGLE_LOG, ACACIA_LOG, DARK_OAK_LOG, MANGROVE_LOG, CHERRY_LOG, PALE_OAK_LOG]
                objectif: 32
                gemmes: 5
                icone: OAK_LOG
                texte: "Coupe # bûches en Survie"
              pierre:
                type: casser
                monde: survie
                blocs: [STONE, DEEPSLATE, COBBLESTONE, ANDESITE, DIORITE, GRANITE, TUFF]
                objectif: 128
                gemmes: 5
                icone: STONE_PICKAXE
                texte: "Mine # blocs de pierre en Survie"
              minerais:
                type: casser
                monde: survie
                blocs: [COAL_ORE, DEEPSLATE_COAL_ORE, IRON_ORE, DEEPSLATE_IRON_ORE, COPPER_ORE, DEEPSLATE_COPPER_ORE, GOLD_ORE, DEEPSLATE_GOLD_ORE, REDSTONE_ORE, DEEPSLATE_REDSTONE_ORE, LAPIS_ORE, DEEPSLATE_LAPIS_ORE, DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE, EMERALD_ORE, DEEPSLATE_EMERALD_ORE]
                objectif: 16
                gemmes: 8
                icone: IRON_ORE
                texte: "Trouve # minerais en Survie"
              cultures:
                type: casser
                monde: survie
                blocs: [WHEAT, CARROTS, POTATOES, BEETROOTS]
                objectif: 32
                gemmes: 5
                icone: WHEAT
                texte: "Récolte # cultures mûres en Survie"
              monstres:
                type: tuer
                monde: survie
                objectif: 10
                gemmes: 8
                icone: IRON_SWORD
                texte: "Bats # monstres en Survie"
              peche:
                type: pecher
                monde: ""
                objectif: 5
                gemmes: 6
                icone: FISHING_ROD
                texte: "Pêche # poissons"
              construire:
                type: poser
                monde: creatif
                objectif: 200
                gemmes: 5
                icone: BRICKS
                texte: "Pose # blocs sur ta parcelle"
              survie_temps:
                type: temps
                monde: survie
                objectif: 15
                gemmes: 5
                icone: CLOCK
                texte: "Joue # minutes en Survie"
              creatif_temps:
                type: temps
                monde: creatif
                objectif: 10
                gemmes: 5
                icone: PAINTING
                texte: "Construis # minutes en Créatif"
            """;
}
