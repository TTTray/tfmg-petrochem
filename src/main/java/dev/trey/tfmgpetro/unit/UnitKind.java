package dev.trey.tfmgpetro.unit;

/** The big units. All are a foundation that sections are added to: under the lifted tower, or at the end of the row. */
public enum UnitKind {
    COLUMN("distillation_column", "column_section", 3, 3, 3, true, 4, 24),
    QUENCH("quench_tower", "quench_section", 5, 5, 3, true, 8, 8),
    FURNACE("cabin_furnace", "furnace_section", 3, 3, 11, false, 1, 5),
    COOLING("cooling_tower", "cooling_cell", 4, 5, 7, false, 1, 10),
    CHILLER("chiller", null, 4, 2, 2, false, 1, 1),
    TRAIN("chiller_train", "chiller_section", 5, 5, 5, false, 1, 3),
    EXCHANGER("heat_exchanger", null, 5, 3, 3, false, 1, 1),
    SEPARATOR("gas_separator", null, 5, 3, 4, false, 1, 1),
    AMINE("amine_tower", null, 5, 3, 12, false, 1, 1),
    GLYCOL("glycol_tower", null, 3, 3, 9, false, 1, 1),
    EXPANDER("turboexpander", null, 4, 2, 3, false, 1, 1),
    COLDBOX("cold_box", null, 5, 5, 8, false, 1, 1),
    LNGTANK("lng_tank", "lng_tank_section", 7, 7, 3, true, 1, 8),
    VAPORIZER("lng_vaporizer", null, 4, 2, 3, false, 1, 1),
    BLENDER("frac_blender", null, 4, 2, 3, false, 1, 1),
    FRACPUMP("frac_pump", null, 5, 2, 3, false, 1, 1),
    TREATMENT("water_treatment", null, 4, 2, 3, false, 1, 1);

    public final String id, section;
    /** Blocks of one section to the right, to the back and up. */
    public final int wide, deep, high;
    public final boolean tower;
    /** Fewest sections it works with, and most it takes. */
    public final int least, most;

    UnitKind(String id, String section, int wide, int deep, int high, boolean tower, int least, int most) {
        this.id = id;
        this.section = section;
        this.wide = wide;
        this.deep = deep;
        this.high = high;
        this.tower = tower;
        this.least = least;
        this.most = most;
    }

    /** What its tag starts with in a control system. */
    public String prefix() { return switch (this) { case COLUMN -> "C"; case QUENCH -> "QT"; case FURNACE -> "CF"; case COOLING -> "CT"; case CHILLER, TRAIN -> "CH"; case EXCHANGER -> "HX"; case SEPARATOR -> "SEP"; case AMINE -> "AM"; case GLYCOL -> "GD"; case EXPANDER -> "EX"; case COLDBOX -> "CB"; case LNGTANK -> "LT"; case VAPORIZER -> "LV"; case BLENDER -> "BL"; case FRACPUMP -> "FP"; case TREATMENT -> "WT"; }; }

    /** Leftmost block of the footprint, counted from the foundation block. Towers have that in the middle of the front, rows at the left end. */
    public int left() { return tower || section == null ? -(wide / 2) : 0; }
}
