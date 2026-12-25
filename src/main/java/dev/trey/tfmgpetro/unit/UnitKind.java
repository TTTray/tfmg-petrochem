package dev.trey.tfmgpetro.unit;

/** The big units. All are a foundation that sections are added to: under the lifted tower, or at the end of the row. */
public enum UnitKind {
    COLUMN("distillation_column", "column_section", 3, 3, 3, true, 4, 24),
    QUENCH("quench_tower", "quench_section", 5, 5, 3, true, 8, 8),
    FURNACE("cabin_furnace", "furnace_section", 3, 3, 11, false, 1, 5),
    COOLING("cooling_tower", "cooling_cell", 4, 5, 7, false, 1, 10),
    CHILLER("chiller", null, 4, 2, 2, false, 1, 1),
    TRAIN("chiller_train", "chiller_section", 5, 5, 5, false, 1, 3),
    EXCHANGER("heat_exchanger", null, 5, 3, 3, false, 1, 1);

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
    public String prefix() { return switch (this) { case COLUMN -> "C"; case QUENCH -> "QT"; case FURNACE -> "CF"; case COOLING -> "CT"; case CHILLER, TRAIN -> "CH"; case EXCHANGER -> "HX"; }; }

    /** Leftmost block of the footprint, counted from the foundation block. Towers have that in the middle of the front, rows at the left end. */
    public int left() { return tower || section == null ? -(wide / 2) : 0; }
}
