package dev.trey.tfmgpetro.unit;

import java.util.ArrayList;
import java.util.List;

/**
 * A flange on a unit, the only places where pipes go. Place counted from the lower left front corner: right, up, back.
 * Every one takes small and big pipes alike.
 * @param out for {@link Role#OUT}: which product, lightest last
 */
public record UnitPort(Role role, int r, int u, int b, Face face, int out) {
    /** With the colour of the ring behind the flange. */
    public enum Role {
        FEED(0xE8B23A), COOL(0x3F8FE0), FUEL(0xE8B23A), CHARGE(0xE8B23A), OUT(0x4FBF5B), BACK(0xD9503C);
        public final int color;
        Role(int color) { this.color = color; }
    }
    public enum Face { LEFT, RIGHT, BEHIND, FRONT, TOP }

    private static UnitPort at(Role x, int r, int u, int b, Face f, int out) { return new UnitPort(x, r, u, b, f, out); }

    /** @param outs products it makes now */
    static List<UnitPort> of(UnitKind k, int sections, int outs) {
        List<UnitPort> l = new ArrayList<>();
        int high = sections * k.high, n = Math.max(1, outs);
        switch (k) {
            case GENERATOR, SMALL_GENERATOR, TRANSFORMER, BIG_TRANSFORMER, LINE_TRANSFORMER, BIG_MOTOR -> {} // nothing liquid, see ElectricBlockEntity
            case COLUMN -> {} // has them where pipes are put
            case QUENCH -> {
                if (sections < 3) break;
                l.add(at(Role.FEED, 0, 4, 1, Face.LEFT, 0));
                l.add(at(Role.COOL, 0, 0, 4, Face.BEHIND, 0));
                l.add(at(Role.BACK, 0, 0, 1, Face.LEFT, 0));
                l.add(at(Role.CHARGE, 3, 1, 0, Face.FRONT, 0));
                l.add(at(Role.OUT, 4, high - 3, 1, Face.RIGHT, 0));
                l.add(at(Role.OUT, 3, 0, 4, Face.BEHIND, 0)); // the same gas, brought down to the ground
                l.add(at(Role.OUT, 4, 1, 2, Face.RIGHT, 1));
            }
            case FURNACE, BIG_FURNACE -> {
                int end = sections * k.wide - 1, mid = k.deep / 2;
                l.add(at(Role.FEED, 0, 9, mid, Face.LEFT, 0));
                l.add(at(Role.COOL, 0, 4, mid, Face.LEFT, 0));
                l.add(at(Role.FUEL, end / 2, 0, k.deep - 1, Face.BEHIND, 0));
                l.add(at(Role.OUT, end, 4, mid, Face.RIGHT, 0));
                if (n > 1) l.add(at(Role.OUT, end, 2, mid, Face.RIGHT, 1));
                if (n > 2) l.add(at(Role.OUT, end, 9, mid, Face.RIGHT, 2));
            }
            case COOLING -> {
                l.add(at(Role.FEED, 2, 0, 0, Face.FRONT, 0));
                l.add(at(Role.OUT, sections * k.wide - 1, 0, 2, Face.RIGHT, 0));
            }
            case TRAIN -> {
                l.add(at(Role.FEED, 0, 0, 3, Face.LEFT, 0));
                l.add(at(Role.OUT, sections * k.wide - 1, 0, 3, Face.RIGHT, 0));
                l.add(at(Role.COOL, 0, 0, 0, Face.LEFT, 0));
                l.add(at(Role.BACK, 2, 0, 0, Face.FRONT, 0));
                l.add(at(Role.CHARGE, 2, 4, 2, Face.TOP, 0));
            }
            case EXCHANGER -> {
                l.add(at(Role.FEED, 0, 0, 0, Face.LEFT, 0));
                l.add(at(Role.OUT, 4, 0, 0, Face.RIGHT, 0));
                l.add(at(Role.COOL, 1, 0, 2, Face.BEHIND, 0));
                l.add(at(Role.OUT, 3, 2, 1, Face.TOP, 1));
            }
            case SEPARATOR -> {
                l.add(at(Role.FEED, 0, 1, 1, Face.LEFT, 0));
                l.add(at(Role.OUT, 4, 3, 1, Face.RIGHT, 0));
                l.add(at(Role.OUT, 4, 1, 1, Face.RIGHT, 1));
                l.add(at(Role.OUT, 3, 0, 2, Face.BEHIND, 2));
            }
            case AMINE -> {
                l.add(at(Role.FEED, 0, 1, 1, Face.LEFT, 0));
                l.add(at(Role.OUT, 0, 1, 2, Face.BEHIND, 0)); // the line from the top comes down here
                l.add(at(Role.COOL, 2, 1, 2, Face.BEHIND, 0));
                l.add(at(Role.CHARGE, 0, 1, 0, Face.FRONT, 0));
                l.add(at(Role.OUT, 4, 1, 0, Face.RIGHT, 1));
                l.add(at(Role.OUT, 4, 1, 2, Face.RIGHT, 2));
            }
            case GLYCOL -> {
                l.add(at(Role.FEED, 0, 1, 1, Face.LEFT, 0));
                l.add(at(Role.OUT, 2, 1, 1, Face.RIGHT, 0));
                l.add(at(Role.COOL, 0, 1, 2, Face.BEHIND, 0));
                l.add(at(Role.OUT, 2, 1, 2, Face.BEHIND, 1));
                l.add(at(Role.CHARGE, 0, 1, 0, Face.FRONT, 0));
            }
            case COLDBOX -> {
                l.add(at(Role.FEED, 0, 1, 2, Face.LEFT, 0));
                l.add(at(Role.OUT, 4, 1, 2, Face.RIGHT, 0));
                l.add(at(Role.COOL, 1, 1, 4, Face.BEHIND, 0));
                l.add(at(Role.BACK, 3, 1, 4, Face.BEHIND, 0));
                l.add(at(Role.CHARGE, 1, 1, 0, Face.FRONT, 0));
            }
            case EXPANDER, TREATMENT -> {
                l.add(at(Role.FEED, 0, 1, 1, Face.LEFT, 0));
                l.add(at(Role.OUT, 3, 1, 1, Face.RIGHT, 0));
            }
            case ELECTROLYZER -> {
                l.add(at(Role.FEED, 0, 1, 1, Face.LEFT, 0));
                l.add(at(Role.OUT, 3, 1, 1, Face.RIGHT, 0));
                l.add(at(Role.OUT, 1, 1, 1, Face.BEHIND, 1));
            }
            case VAPORIZER -> {
                l.add(at(Role.FEED, 0, 1, 1, Face.LEFT, 0));
                l.add(at(Role.OUT, 3, 1, 1, Face.RIGHT, 0));
                l.add(at(Role.COOL, 1, 0, 1, Face.BEHIND, 0));
                l.add(at(Role.BACK, 3, 0, 1, Face.BEHIND, 0));
            }
            default -> {
                l.add(at(Role.FEED, 0, 1, 1, Face.LEFT, 0));
                l.add(at(Role.OUT, 3, 1, 1, Face.RIGHT, 0));
                l.add(at(Role.COOL, 1, 0, 1, Face.BEHIND, 0));
                l.add(at(Role.BACK, 3, 0, 1, Face.BEHIND, 0));
                l.add(at(Role.CHARGE, 1, 1, 1, Face.TOP, 0));
            }
        }
        return l;
    }
}
