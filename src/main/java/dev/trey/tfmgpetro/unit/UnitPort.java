package dev.trey.tfmgpetro.unit;

import java.util.ArrayList;
import java.util.List;

/**
 * A flange on a unit, the only places where pipes go. Place counted from the lower left front corner: right, up, back.
 * Big ones only where more flows than an ordinary pipe carries, about 100 mB per tick.
 * @param big for a big pipe: covers two by two blocks, this one and the next to the right (or back) and up
 * @param out for {@link Role#OUT}: which product, lightest last
 */
public record UnitPort(Role role, boolean big, int r, int u, int b, Face face, int out) {
    /** With the colour of the ring behind the flange. */
    public enum Role {
        FEED(0xE8B23A), COOL(0x3F8FE0), FUEL(0xE8B23A), CHARGE(0xE8B23A), OUT(0x4FBF5B), BACK(0xD9503C);
        public final int color;
        Role(int color) { this.color = color; }
    }
    public enum Face { LEFT, RIGHT, BEHIND, FRONT, TOP }

    private static UnitPort small(Role x, int r, int u, int b, Face f, int out) { return new UnitPort(x, false, r, u, b, f, out); }
    private static UnitPort big(Role x, int r, int u, int b, Face f, int out) { return new UnitPort(x, true, r, u, b, f, out); }

    /** @param outs products it makes now */
    static List<UnitPort> of(UnitKind k, int sections, int outs) {
        List<UnitPort> l = new ArrayList<>();
        int high = sections * k.high, n = Math.max(1, outs);
        switch (k) {
            case COLUMN -> {
                if (sections == 0) break;
                if (high > 4) l.add(small(Role.FEED, 0, 4, 1, Face.LEFT, 0));
                l.add(small(Role.COOL, 0, 2 % high, 2, Face.BEHIND, 0));
                l.add(small(Role.BACK, 2, 2 % high, 2, Face.BEHIND, 0));
                for (int i = 0; i < n; i++) l.add(small(Role.OUT, 2, n == 1 ? high - 2 : 1 + i * (high - 3) / (n - 1), 1, Face.RIGHT, i));
                l.add(small(Role.OUT, 1, 3 % high, 2, Face.BEHIND, n - 1)); // the line from the top comes down here
            }
            case QUENCH -> {
                if (sections < 3) break;
                l.add(big(Role.FEED, 0, 4, 1, Face.LEFT, 0));
                l.add(big(Role.COOL, 0, 0, 4, Face.BEHIND, 0));
                l.add(big(Role.BACK, 0, 0, 1, Face.LEFT, 0));
                l.add(small(Role.CHARGE, 3, 1, 0, Face.FRONT, 0));
                l.add(big(Role.OUT, 4, high - 3, 1, Face.RIGHT, 0));
                l.add(big(Role.OUT, 3, 0, 4, Face.BEHIND, 0)); // the same gas, brought down to the ground
                l.add(small(Role.OUT, 4, 1, 2, Face.RIGHT, 1));
            }
            case FURNACE -> {
                int end = sections * k.wide - 1;
                l.add(small(Role.FEED, 0, 9, 1, Face.LEFT, 0));
                l.add(small(Role.COOL, 0, 4, 1, Face.LEFT, 0));
                l.add(small(Role.FUEL, end / 2, 0, 2, Face.BEHIND, 0));
                l.add(small(Role.OUT, end, 4, 1, Face.RIGHT, 0));
                if (n > 1) l.add(small(Role.OUT, end, 2, 1, Face.RIGHT, 1));
                if (n > 2) l.add(small(Role.OUT, end, 9, 1, Face.RIGHT, 2));
            }
            case COOLING -> {
                l.add(big(Role.FEED, 2, 0, 0, Face.FRONT, 0));
                l.add(big(Role.OUT, sections * k.wide - 1, 0, 2, Face.RIGHT, 0));
            }
            case TRAIN -> {
                l.add(big(Role.FEED, 0, 0, 3, Face.LEFT, 0));
                l.add(big(Role.OUT, sections * k.wide - 1, 0, 3, Face.RIGHT, 0));
                l.add(big(Role.COOL, 0, 0, 0, Face.LEFT, 0));
                l.add(big(Role.BACK, 2, 0, 0, Face.FRONT, 0));
                l.add(small(Role.CHARGE, 2, 4, 2, Face.TOP, 0));
            }
            case EXCHANGER -> {
                l.add(big(Role.FEED, 0, 0, 0, Face.LEFT, 0));
                l.add(big(Role.OUT, 4, 0, 0, Face.RIGHT, 0));
                l.add(small(Role.COOL, 1, 0, 2, Face.BEHIND, 0));
                l.add(small(Role.OUT, 3, 2, 1, Face.TOP, 1));
            }
            case SEPARATOR -> {
                l.add(small(Role.FEED, 0, 1, 1, Face.LEFT, 0));
                l.add(small(Role.OUT, 4, 3, 1, Face.RIGHT, 0));
                l.add(small(Role.OUT, 4, 1, 1, Face.RIGHT, 1));
                l.add(small(Role.OUT, 3, 0, 2, Face.BEHIND, 2));
            }
            case AMINE -> {
                l.add(small(Role.FEED, 0, 1, 1, Face.LEFT, 0));
                l.add(small(Role.OUT, 0, 1, 2, Face.BEHIND, 0)); // the line from the top comes down here
                l.add(small(Role.COOL, 2, 1, 2, Face.BEHIND, 0));
                l.add(small(Role.CHARGE, 0, 1, 0, Face.FRONT, 0));
                l.add(small(Role.OUT, 4, 1, 0, Face.RIGHT, 1));
                l.add(small(Role.OUT, 4, 1, 2, Face.RIGHT, 2));
            }
            case GLYCOL -> {
                l.add(small(Role.FEED, 0, 1, 1, Face.LEFT, 0));
                l.add(small(Role.OUT, 2, 1, 1, Face.RIGHT, 0));
                l.add(small(Role.COOL, 0, 1, 2, Face.BEHIND, 0));
                l.add(small(Role.OUT, 2, 1, 2, Face.BEHIND, 1));
                l.add(small(Role.CHARGE, 0, 1, 0, Face.FRONT, 0));
            }
            case COLDBOX -> {
                l.add(small(Role.FEED, 0, 1, 2, Face.LEFT, 0));
                l.add(small(Role.OUT, 4, 1, 2, Face.RIGHT, 0));
                l.add(small(Role.COOL, 0, 1, 4, Face.BEHIND, 0));
                l.add(small(Role.BACK, 4, 1, 4, Face.BEHIND, 0));
                l.add(small(Role.CHARGE, 4, 1, 0, Face.FRONT, 0));
            }
            case LNGTANK -> {
                if (sections == 0) break;
                l.add(small(Role.FEED, 0, 1, 3, Face.LEFT, 0));
                l.add(small(Role.OUT, 6, 1, 3, Face.RIGHT, 0));
                l.add(small(Role.OUT, 3, 1, 6, Face.BEHIND, 1)); // boil-off
            }
            case EXPANDER, TREATMENT -> {
                l.add(small(Role.FEED, 0, 1, 1, Face.LEFT, 0));
                l.add(small(Role.OUT, 3, 1, 1, Face.RIGHT, 0));
            }
            case VAPORIZER -> {
                l.add(small(Role.FEED, 0, 1, 1, Face.LEFT, 0));
                l.add(small(Role.OUT, 3, 1, 1, Face.RIGHT, 0));
                l.add(small(Role.COOL, 1, 0, 1, Face.BEHIND, 0));
                l.add(small(Role.BACK, 3, 0, 1, Face.BEHIND, 0));
            }
            case BLENDER -> {
                l.add(small(Role.FEED, 0, 0, 1, Face.LEFT, 0));
                l.add(small(Role.OUT, 3, 0, 1, Face.RIGHT, 0));
                l.add(small(Role.CHARGE, 3, 1, 1, Face.BEHIND, 0));
            }
            case FRACPUMP -> {
                l.add(small(Role.FEED, 0, 0, 1, Face.LEFT, 0));
                l.add(small(Role.OUT, 4, 0, 1, Face.RIGHT, 0));
            }
            default -> {
                l.add(small(Role.FEED, 0, 1, 1, Face.LEFT, 0));
                l.add(small(Role.OUT, 3, 1, 1, Face.RIGHT, 0));
                l.add(small(Role.COOL, 1, 0, 1, Face.BEHIND, 0));
                l.add(small(Role.BACK, 3, 0, 1, Face.BEHIND, 0));
                l.add(small(Role.CHARGE, 1, 1, 1, Face.TOP, 0));
            }
        }
        return l;
    }
}
