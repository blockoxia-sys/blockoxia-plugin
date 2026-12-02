package fr.blockox.hub;

import fr.blockox.grades.Glyphs;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** La fenetre "Choisis ton mode" (la boussole du hub, /modes) : une vraie fenetre du jeu, avec les 3 cartes dessinees
 * par le pack au-dessus de 3 boutons. Remplace le petit coffre de DeluxeHub. */
public final class ModesMenu implements CommandExecutor {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6;
    /** La largeur d'une carte (100 pixels) = celle d'un bouton : chaque carte tombe au-dessus de son bouton. */
    private static final int CARD_WIDTH = 100;
    private final JavaPlugin plugin;

    public ModesMenu(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    private static int count(String prefix) {
        int n = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld().getName().startsWith(prefix)) {
                n++;
            }
        }
        return n;
    }

    private static Component text(String s, int color) {
        return Component.text(s, TextColor.color(color));
    }

    private ActionButton play(String label, int color, String world, int players, String tip) {
        return ActionButton.builder(text("▶ " + label, color).decorate(TextDecoration.BOLD))
                .tooltip(text(tip, WHITE).append(Component.newline())
                        .append(text(players + (players > 1 ? " joueurs" : " joueur") + " en ce moment", GRAY)))
                .width(CARD_WIDTH)
                .action(DialogAction.customClick((response, audience) -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            p.closeDialog();
                            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.2f);
                            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "mvtp " + p.getName() + " " + world);
                        });
                    }
                }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build()))
                .build();
    }

    private Dialog build() {
        // les 3 cartes en image, cote a cote ; les 6 lignes vides au-dessus leur font la place (elles debordent vers le haut)
        TextComponent.Builder cards = Component.text();
        for (int i = 0; i < 6; i++) {
            cards.append(Component.newline());
        }
        cards.append(Glyphs.modeCards());
        ActionButton survie = play("SURVIE", 0x6BE38A, "survie", count("survie"), "La vraie survie, entre potes.");
        ActionButton creatif = play("CRÉATIF", 0xB9A6FF, "creatif", count("creatif"), "Ta parcelle, sans limite. Tu reviens là où tu étais.");
        // (02/12) : le bouton lance /prison : les testeurs et les devs y entrent, les autres lisent "bientot"
        ActionButton prison = ActionButton.builder(text("BIENTÔT", GRAY))
                .tooltip(text("Mine, vends, monte de rang : la Prison arrive bientôt.", WHITE))
                .width(CARD_WIDTH)
                .action(DialogAction.customClick((response, audience) -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            p.closeDialog();
                            p.performCommand("prison");
                        });
                    }
                }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build()))
                .build();
        DialogBase base = DialogBase.builder(text("CHOISIS TON MODE", GOLD).decorate(TextDecoration.BOLD))
                .canCloseWithEscape(true)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                // largeur large : si la ligne des cartes depasse, le jeu la coupe et le bout de la carte PRISON (le
                // cube a barreaux) passe a la ligne, centre, par-dessus la carte CREATIF (vu le 01/12). La ligne est
                // centree, donc la marge ne decale rien.
                .body(List.of(DialogBody.plainMessage(cards.build(), 3 * CARD_WIDTH + 100),
                        DialogBody.plainMessage(text("Clique sur un mode pour y aller. Tu reviens au hub avec /hub.", GRAY))))
                .build();
        return Dialog.create(b -> b.empty().base(base).type(DialogType.multiAction(List.of(survie, creatif, prison))
                .columns(3)
                .exitAction(ActionButton.builder(text("Fermer", WHITE)).width(CARD_WIDTH).build())
                .build()));
    }

    public void open(Player p) {
        p.showDialog(build());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player p) {
            open(p);
        } else {
            sender.sendMessage("Seul un joueur peut ouvrir ce menu.");
        }
        return true;
    }
}
