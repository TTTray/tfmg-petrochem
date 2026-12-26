package dev.trey.tfmgpetro.unit;

import net.minecraft.world.item.Item;

import javax.annotation.Nullable;

/** How the units that are no towers are built by hand: a foundation, the parts one sees on them, rings of Tower Shell where there are walls, a door and what goes in through it. */
public final class Site {
    /** A part with a place of its own. @param after layers of wall that have to stand first @param box in pixels from the middle of the floor: right, up, front, lower corner and upper */
    public record Piece(String part, int after, double[] box) { public Item item() { return Units.part(part); } }
    /** @param walls layers of shell in a section, 0 for a machine that stands open on a skid */
    public record Kit(int walls, java.util.List<Piece> parts) { public int all() { return (1 << parts.size()) - 1; } }

    private static final java.util.Map<UnitKind, Kit> KITS = new java.util.EnumMap<>(UnitKind.class);
    static {
        try (var in = new java.io.InputStreamReader(java.util.Objects.requireNonNull(Site.class.getResourceAsStream("/tfmgpetro_kits.json")), java.nio.charset.StandardCharsets.UTF_8)) { // made by tools/plant_models.py with the models
            for (var e : com.google.gson.JsonParser.parseReader(in).getAsJsonObject().entrySet()) {
                var o = e.getValue().getAsJsonObject();
                java.util.List<Piece> l = new java.util.ArrayList<>();
                for (var x : o.getAsJsonArray("parts")) {
                    var q = x.getAsJsonObject();
                    double[] b = new double[6];
                    for (int i = 0; i < 6; i++) b[i] = q.getAsJsonArray("box").get(i).getAsDouble();
                    l.add(new Piece(q.get("part").getAsString(), q.get("after").getAsInt(), b));
                }
                KITS.put(UnitKind.valueOf(e.getKey().toUpperCase(java.util.Locale.ROOT)), new Kit(o.get("walls").getAsInt(), java.util.List.copyOf(l)));
            }
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
    private static final Kit NONE = new Kit(0, java.util.List.of());
    /** Empty for what is built like a tower. */
    public static Kit kit(UnitKind k) { return KITS.getOrDefault(k, NONE); }

    /** Where the door is: block to the right, up, side, how many blocks tall, and how many pixels the wall lies behind the edge there. Small machines have a smaller one, moved a few pixels so it sits right. */
    public record Way(int r, int u, UnitPort.Face face, int tall, double inset, double size, double right, double up) {
        Way(int r, int u, UnitPort.Face face, int tall, double inset) { this(r, u, face, tall, inset, 1, 0, 0); }
    }

    /** null for what is built like a tower */
    @Nullable
    public static Way way(UnitKind k) {
        return switch (k) {
            case FURNACE -> new Way(1, 2, UnitPort.Face.FRONT, 2, 2);
            case COOLING -> new Way(1, 0, UnitPort.Face.BEHIND, 2, 3);
            case CHILLER -> new Way(1, 1, UnitPort.Face.FRONT, 1, 6);
            case TRAIN -> new Way(4, 0, UnitPort.Face.FRONT, 1, 4, 0.72, -1.5, 5);
            case EXCHANGER -> new Way(2, 1, UnitPort.Face.FRONT, 1, 2);
            case SEPARATOR -> new Way(1, 1, UnitPort.Face.FRONT, 1, 8, 0.8, -3, 2);
            case EXPANDER -> new Way(1, 1, UnitPort.Face.FRONT, 1, 2, 0.72, -3, 3);
            case VAPORIZER -> new Way(1, 1, UnitPort.Face.FRONT, 1, 2, 0.8, -5, 2);
            case COLDBOX -> new Way(3, 0, UnitPort.Face.FRONT, 2, 4);
            case LNGTANK -> new Way(4, 1, UnitPort.Face.FRONT, 2, 6);
            case TREATMENT -> new Way(1, 1, UnitPort.Face.FRONT, 1, 3, 0.8, -7, 0);
            case ELECTROLYZER -> new Way(3, 1, UnitPort.Face.FRONT, 1, 3, 0.72, -3.5, 0);
            default -> null;
        };
    }

    /** How many pieces go in through the door for every section, 0 for nothing. */
    public static int pieces(UnitKind k) {
        return switch (k) { case COOLING -> 4; case COLDBOX -> 3; case FURNACE, EXCHANGER, SEPARATOR, TREATMENT -> 2; default -> 0; };
    }
    public static Item piece(UnitKind k) { return k == UnitKind.COOLING || k == UnitKind.SEPARATOR || k == UnitKind.TREATMENT ? Units.PACKING.get().asItem() : Units.TUBES.get(); }

    /** Shells for one layer. */
    public static int ring(UnitKind k) { return k.deep <= 2 ? k.wide * k.deep : 2 * (k.wide + k.deep) - 4; }
    static boolean edge(UnitKind k, int r, int b) { return r == 0 || b == 0 || r == k.wide - 1 || b == k.deep - 1; }

    private Site() {}
}
