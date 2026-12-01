package fr.blockox;

import fr.blockox.boutique.BoutiqueModule;
import fr.blockox.cosmetics.CosmeticsModule;
import fr.blockox.gems.GemsModule;
import fr.blockox.grades.GradesModule;
import fr.blockox.hub.HubBoard;
import fr.blockox.hub.HubNpcs;
import fr.blockox.hub.HubPad;
import fr.blockox.hub.ModesMenu;
import fr.blockox.hub.TabList;
import fr.blockox.plots.PlotGenerator;
import fr.blockox.plots.PlotsModule;
import fr.blockox.quetes.QuetesModule;
import fr.blockox.staff.DecoTool;
import fr.blockox.staff.DevCreatif;
import fr.blockox.survie.StarterKit;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;

/** Le coeur de Blockoxia : chaque mode du serveur est un module (les parcelles du Creatif, les grades). */
public final class Blockoxia extends JavaPlugin {
    private PlotsModule plots;
    private GradesModule grades;
    private QuetesModule quetes;

    @Override
    public void onEnable() {
        plots = new PlotsModule(this);
        plots.enable();
        grades = new GradesModule(this);
        grades.enable();
        GemsModule gems = new GemsModule(this);
        gems.enable();
        new HubBoard(this, grades, gems).enable();
        new TabList(this).enable();
        ModesMenu modes = new ModesMenu(this);
        if (getCommand("modes") != null) {
            getCommand("modes").setExecutor(modes);
        }
        new StarterKit(this).enable();
        CosmeticsModule cosmetics = new CosmeticsModule(this);
        cosmetics.enable();
        new BoutiqueModule(this, gems, cosmetics).enable();
        new DevCreatif(this).enable();
        new DecoTool(this).enable();
        new HubPad(this).enable();
        new HubNpcs(this, gems).enable();
        // module tout neuf (01/12) : s'il plante au demarrage, il ne doit pas eteindre le reste du plugin
        try {
            quetes = new QuetesModule(this, gems);
            quetes.enable();
        } catch (RuntimeException e) {
            quetes = null;
            getLogger().severe("Quetes du jour : le module n'a pas demarre : " + e);
        }
    }

    @Override
    public void onDisable() {
        if (plots != null) {
            plots.disable();
        }
        if (quetes != null) {
            quetes.disable();
        }
    }

    /** Multiverse demande le generateur ainsi : mv create creatif normal -g Blockoxia */
    @Override
    public ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
        return new PlotGenerator();
    }
}
