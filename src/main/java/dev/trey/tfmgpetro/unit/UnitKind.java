package dev.trey.tfmgpetro.unit;

/** The big units. Towers are made of base, shell, head and what stands inside, which decides what they are ({@link TowerBlockEntity}); the others of a foundation and rings of shell ({@link Site}). */
public enum UnitKind {
    COLUMN("distillation_column", null, 3, 3, 3, true, 0, 0),
    QUENCH("quench_tower", null, 5, 5, 3, true, 0, 0),
    FURNACE("cabin_furnace", "row", 3, 3, 11, false, 1, 5),
    /** One section does the work of three small ones. */
    BIG_FURNACE("big_cabin_furnace", "row", 5, 5, 11, false, 1, 3),
    COOLING("cooling_tower", "row", 4, 5, 7, false, 1, 10),
    CHILLER("chiller", null, 4, 2, 2, false, 1, 1),
    TRAIN("chiller_train", "row", 5, 5, 5, false, 1, 3),
    EXCHANGER("heat_exchanger", null, 5, 3, 3, false, 1, 1),
    SEPARATOR("gas_separator", null, 5, 3, 4, false, 1, 1),
    AMINE("amine_tower", null, 3, 3, 3, true, 0, 0),
    GLYCOL("glycol_tower", null, 3, 3, 3, true, 0, 0),
    EXPANDER("turboexpander", null, 4, 2, 3, false, 1, 1),
    COLDBOX("cold_box", null, 5, 5, 8, false, 1, 1),
    VAPORIZER("lng_vaporizer", null, 4, 2, 3, false, 1, 1),
    TREATMENT("water_treatment", null, 4, 2, 3, false, 1, 1),
    ELECTROLYZER("electrolyzer", null, 4, 2, 3, false, 1, 1),
    /** The shaft goes in at the front; what they do is in {@link ElectricBlockEntity}. */
    GENERATOR("generator", null, 7, 9, 7, false, 1, 1),
    SMALL_GENERATOR("small_generator", null, 5, 6, 5, false, 1, 1),
    TRANSFORMER("unit_transformer", null, 3, 3, 3, false, 1, 1),
    BIG_TRANSFORMER("big_transformer", null, 5, 4, 4, false, 1, 1),
    LINE_TRANSFORMER("line_transformer", null, 5, 4, 5, false, 1, 1),
    /** Its shaft comes out at the front. What it does is in the {@link dev.trey.tfmgpetro.motor.MotorBlockEntity} there. */
    BIG_MOTOR("extra_large_motor", null, 5, 7, 5, false, 1, 1);

    public final String id;
    /** "row" for what grows by whole sections, null for what has one size. */
    public final String section;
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

    /** Built like a distillation tower, with a tray, spray ring or packing inside. */
    public boolean walls() { return this == COLUMN || this == QUENCH || this == AMINE || this == GLYCOL; }
    /** Turned by a shaft that goes into the bearing at the front of its foundation, or turning one. */
    public boolean shaft() { return this == COOLING || this == CHILLER || this == TRAIN || this == COLDBOX || this == TREATMENT || this == EXPANDER || drives(); }
    /** Works without a shaft too, but slowly: only what rises and falls by itself. With one its pumps or fans run. */
    public boolean drives() { return walls() || furnace(); }
    public boolean furnace() { return this == FURNACE || this == BIG_FURNACE; }
    /** Small sections it is worth. */
    int fires() { return this == BIG_FURNACE ? 3 : 1; }
    /** Fewest layers inside that it works with. */
    public int layers() { return this == QUENCH ? 6 : this == AMINE ? 5 : this == COLUMN ? 2 : 4; }

    /** What its tag starts with in a control system. */
    public String prefix() { return switch (this) { case COLUMN -> "C"; case QUENCH -> "QT"; case FURNACE, BIG_FURNACE -> "CF"; case COOLING -> "CT"; case CHILLER, TRAIN -> "CH"; case EXCHANGER -> "HX"; case SEPARATOR -> "SEP"; case AMINE -> "AM"; case GLYCOL -> "GD"; case EXPANDER -> "EX"; case COLDBOX -> "CB"; case VAPORIZER -> "LV"; case TREATMENT -> "WT"; case ELECTROLYZER -> "EL"; case GENERATOR, SMALL_GENERATOR -> "G"; case TRANSFORMER, BIG_TRANSFORMER, LINE_TRANSFORMER -> "TR"; case BIG_MOTOR -> "M"; }; }

    /** Leftmost block of the footprint, counted from the foundation block. Towers have that in the middle of the front, rows at the left end. */
    public int left() { return tower || section == null ? -(wide / 2) : 0; }
}
