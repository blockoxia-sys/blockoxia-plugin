package fr.blockox;

/** L'adresse du site, ecrite UNE seule fois : le Tab, le tableau du hub, les messages et les liens de l'Echap la lisent
 * ici. Changer d'adresse (le jour du nom de domaine) = changer cette ligne. */
public final class Site {
    /** Ce que le joueur lit (sans https://). */
    public static final String NAME = "blockoxia.com";
    /** L'adresse complete, avec la barre finale. */
    public static final String URL = "https://" + NAME + "/";

    private Site() {
    }
}
