package fr.blockox.plots;

/** Une parcelle de la grille, reperee par sa case (x ; z). */
record PlotId(int x, int z) {
    @Override
    public String toString() {
        return x + ";" + z;
    }

    static PlotId parse(String text) {
        String[] parts = text.split(";");
        return new PlotId(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()));
    }
}
