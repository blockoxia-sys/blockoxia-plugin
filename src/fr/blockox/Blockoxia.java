package fr.blockox;

import fr.blockox.boutique.BoutiqueModule;
import fr.blockox.cosmetics.CosmeticsModule;
import fr.blockox.gems.GemsModule;
import fr.blockox.grades.GradesModule;
import fr.blockox.hub.HubBoard;
import fr.blockox.hub.HubExplosions;
import fr.blockox.hub.HubNpcs;
import fr.blockox.hub.HubPad;
import fr.blockox.hub.ModesMenu;
import fr.blockox.hub.TabList;
import fr.blockox.niveaux.NiveauxModule;
import fr.blockox.plots.PlotGenerator;
import fr.blockox.plots.PlotsModule;
import fr.blockox.prison.PrisonModule;
import fr.blockox.quetes.QuetesModule;
import fr.blockox.staff.DecoTool;
import fr.blockox.staff.PerfFile;
import fr.blockox.staff.RubisKit;
import fr.blockox.staff.UiTest;
import fr.blockox.staff.DevCreatif;
import fr.blockox.survie.StarterKit;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;

/** Le coeur de Blockoxia : chaque mode du serveur est un module (les parcelles du Creatif, les grades). */
public final class Blockoxia extends JavaPlugin {
    private PlotsModule plots;
    private GradesModule grades;
    private QuetesModule quetes;
    private fr.blockox.guide.GuideModule guide;
    private NiveauxModule niveaux;
    private PrisonModule prison;
    private fr.blockox.vote.VoteModule vote;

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
        new fr.blockox.calendrier.CalendrierModule(this, gems).enable();   // le calendrier de l'Avent (03/12)
        new DevCreatif(this).enable();
        new DecoTool(this).enable();
        new fr.blockox.staff.VitrineSacs(this).enable();   // les 10 sacs de la Prison sur des PNJ (02/12)
        new UiTest(this).enable();
        new RubisKit(this).enable();
        new PerfFile(this).enable();      // TPS / MSPT pour la Console (perf.json)
        new HubPad(this).enable();
        new HubExplosions(this).enable();
        new HubNpcs(this, gems).enable();
        new fr.blockox.hub.ReglesMondes(this).enable();   // la barre de localisation coupee partout (02/12)
        new fr.blockox.hub.HubInventaire(this).enable();  // les objets du hub ne se dupliquent plus (02/12)
        new fr.blockox.hub.HubLimite(this).enable();      // l'ile du spawn : les autres iles sont du decor (02/12)
        new fr.blockox.nouveautes.NouveautesModule(this).enable();   // le panneau des nouveautes a l'arrivee (03/12)
        // modules tout neufs (01/12) : s'ils plantent au demarrage, ils ne doivent pas eteindre le reste du plugin
        try {
            niveaux = new NiveauxModule(this, gems);
            niveaux.enable();
        } catch (RuntimeException e) {
            niveaux = null;
            getLogger().severe("Niveaux : le module n'a pas demarre : " + e);
        }
        try {
            quetes = new QuetesModule(this, gems);
            quetes.setNiveaux(niveaux);
            quetes.enable();
        } catch (RuntimeException e) {
            quetes = null;
            getLogger().severe("Quetes du jour : le module n'a pas demarre : " + e);
        }
        guide = new fr.blockox.guide.GuideModule(this);   // Leon parle dans une bulle (03/12)
        guide.enable();
        // les votes (02/12) : recoit les votes des sites de classement (NuVotifier), recompense, compte, vote party
        try {
            vote = new fr.blockox.vote.VoteModule(this);
            vote.enable();
        } catch (RuntimeException e) {
            vote = null;
            getLogger().severe("Votes : le module n'a pas demarre : " + e);
        }
        // la Prison (Matheo, 01/12) : module tout neuf, meme protection
        try {
            prison = new PrisonModule(this, grades, gems);
            prison.enable();
            // la boussole en case 1, la carte des mines en case 5 (Meox, 02/12 : aller vite dans sa mine)
            new fr.blockox.prison.PrisonBarre(this, "prison").enable();
        } catch (RuntimeException e) {
            prison = null;
            getLogger().severe("Prison : le module n'a pas demarre : " + e);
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
        if (guide != null) {
            guide.disable();
        }
        if (niveaux != null) {
            niveaux.disable();
        }
        if (prison != null) {
            prison.disable();
        }
        if (vote != null) {
            vote.disable();
        }
    }

    /** Multiverse demande le generateur ainsi : mv create creatif normal -g Blockoxia (les parcelles)
     *  ou mv create prison normal -g Blockoxia:prison (la mer de la Prison). */
    @Override
    public ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
        if ("prison".equalsIgnoreCase(id)) {
            return new fr.blockox.prison.PrisonGenerateur();
        }
        return new PlotGenerator();
    }
}
