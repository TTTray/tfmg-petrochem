package dev.trey.tfmgpetro.power;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.motor.MotorKind;
import dev.trey.tfmgpetro.motor.Motors;
import dev.trey.tfmgpetro.unit.UnitKind;
import dev.trey.tfmgpetro.unit.Units;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.config.ModConfigs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What rotation, the watts of Power Grid and FE are worth in each other, for our machines and those of the mods next to us. Always out of the settings as they are now. */
public final class Worth {
    /** What a machine takes and gives. One of rotation, watts and FE each. */
    public enum Kind { SU, WATT, FE }

    /** @param rate how much of what it gives for one of what it takes */
    public record Way(ItemStack machine, Kind from, Kind to, double rate) {}

    /** One machine at full work. Two lines go in if it can live on either. */
    public record Machine(ItemStack item, List<String> in, List<String> out, String note) {}

    /** Without the other mod, or before its settings are there, what they are as delivered. */
    private static double other(String mod, String path, double usual) {
        try {
            for (var c : ModConfigs.getModConfigs(mod)) if (c.getLoadedConfig() != null && c.getLoadedConfig().config().get(path) instanceof Number n) return n.doubleValue();
        } catch (RuntimeException e) { return usual; }
        return usual;
    }

    private static ItemStack item(String id) {
        var i = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        return i == Items.AIR ? ItemStack.EMPTY : i.getDefaultInstance();
    }

    public static double suPerWatt() { return Wires.ON ? 1 / dev.trey.tfmgpetro.wire.Wiring.wattPerSu() : 0; }
    public static double fePerWatt() { return Wires.ON ? dev.trey.tfmgpetro.wire.Wiring.fePerWatt() : 0; }

    /** Every way there is from one to another. */
    public static List<Way> ways() {
        List<Way> l = new ArrayList<>();
        double ca = other("createaddition", "general.fe_at_max_rpm", 480) / Math.max(1, other("createaddition", "general.max_stress", 16384)), na = other("create_new_age", "suToEnergy", 0.029296875);
        add(l, item("createaddition:alternator"), Kind.SU, Kind.FE, ca * other("createaddition", "alternator.generator_efficiency", 0.75));
        add(l, item("create_massive_turbines:industrial_alternator_core"), Kind.SU, Kind.FE, other("create_massive_turbines", "alternator.fePerSu", 1));
        for (UnitKind k : new UnitKind[]{UnitKind.GENERATOR, UnitKind.SMALL_GENERATOR}) add(l, Units.of(k).item().toStack(), Kind.SU, Kind.FE, Config.generatorFePerSu());
        add(l, item("create_new_age:generator_coil"), Kind.SU, Kind.FE, na);
        for (MotorKind k : MotorKind.values()) add(l, new ItemStack(Motors.of(k).item().get()), Kind.FE, Kind.SU, Config.motorSuPerFe());
        add(l, item("createaddition:electric_motor"), Kind.FE, Kind.SU, 1 / ca);
        for (String s : new String[]{"basic", "advanced", "reinforced"}) add(l, item("create_new_age:" + s + "_motor"), Kind.FE, Kind.SU, 1 / Math.max(1e-6, na));
        if (!Wires.ON) return l;
        double su = suPerWatt(), fe = fePerWatt();
        add(l, item("powergrid:generator_commutator"), Kind.SU, Kind.WATT, 1 / su);
        for (MotorKind k : MotorKind.values()) add(l, new ItemStack(Motors.of(k).item().get()), Kind.WATT, Kind.SU, su * Config.wireEfficiency());
        add(l, item("powergrid:electric_motor"), Kind.WATT, Kind.SU, su);
        add(l, item("powergrid:constant_speed_motor"), Kind.WATT, Kind.SU, su);
        for (ItemStack s : new ItemStack[]{new ItemStack(Power.BATTERY.get()), new ItemStack(Power.PYLON.get())}) { add(l, s, Kind.WATT, Kind.FE, fe); add(l, s, Kind.FE, Kind.WATT, 1 / fe); }
        add(l, item("powergrid:device_connector"), Kind.WATT, Kind.FE, fe);
        add(l, item("powergrid:fe_inverter"), Kind.FE, Kind.WATT, 1 / fe);
        return l;
    }

    private static void add(List<Way> l, ItemStack s, Kind from, Kind to, double rate) { if (!s.isEmpty()) l.add(new Way(s, from, to, rate)); }

    public static List<Way> ways(Kind from, Kind to) { return ways().stream().filter(w -> w.from == from && w.to == to).toList(); }

    private static double best(Kind from, Kind to) { return ways(from, to).stream().mapToDouble(Way::rate).max().orElse(0); }

    /** The part of the rotation one gets back over these stations, with the best machine for every step. 0 if there is no such way. More than 1 is power for nothing. */
    public static double back(Kind... over) {
        double part = 1;
        Kind at = Kind.SU;
        for (Kind k : over) { part *= best(at, k); at = k; }
        return part * best(at, Kind.SU);
    }

    public static String show(double v) { return new java.text.DecimalFormat(v >= 100 ? "#,##0" : v >= 10 ? "0.#" : v >= 1 ? "0.##" : "0.###", java.text.DecimalFormatSymbols.getInstance(Locale.ROOT)).format(v); }

    /** One for every machine, with the numbers as they are now. */
    public static List<Machine> machines() {
        List<Machine> l = new ArrayList<>();
        double su = suPerWatt(), fe = fePerWatt();
        for (MotorKind k : MotorKind.values()) {
            List<String> in = new ArrayList<>(List.of(show(k.use(256)) + " FE/t"));
            if (Wires.ON) in.add("or " + show(k.stress() * 256 / su / Config.wireEfficiency()) + " W");
            l.add(new Machine(new ItemStack(Motors.of(k).item().get()), in, List.of(show(k.stress() * 256) + " SU"), "At 256 RPM and full load"));
        }
        l.add(new Machine(new ItemStack(Power.BATTERY.get()), Wires.ON ? List.of(show(Config.batteryRate()) + " FE/t", "or " + show(Config.batteryRate() / fe) + " W") : List.of(show(Config.batteryRate()) + " FE/t"), Wires.ON ? List.of(show(Config.batteryRate()) + " FE/t", "or " + show(Config.batteryRate() / fe) + " W") : List.of(show(Config.batteryRate()) + " FE/t"), "The most one cabinet takes and gives"));
        l.add(new Machine(new ItemStack(Power.PYLON.get()), Wires.ON ? List.of(show(Config.lineRate()) + " FE/t", "or " + show(Config.lineRate() / fe) + " W") : List.of(show(Config.lineRate()) + " FE/t"), List.of("the same", "far away"), "At most. Loses " + Config.lineLoss() + "% every 1,000 blocks"));
        List<String> in = new ArrayList<>(List.of(show(Config.electrolyzerPower()) + " FE/t"));
        if (Wires.ON) in.add("or " + show(Config.electrolyzerPower() / dev.trey.tfmgpetro.wire.Wiring.feWorth()) + " W");
        l.add(new Machine(Units.of(UnitKind.ELECTROLYZER).item().toStack(), in, List.of("hydrogen", "and oxygen"), "Splits water"));
        for (UnitKind k : new UnitKind[]{UnitKind.GENERATOR, UnitKind.SMALL_GENERATOR}) {
            double s = 192.0 * (k == UnitKind.GENERATOR ? Config.generatorStress() : Config.smallGeneratorStress());
            l.add(new Machine(Units.of(k).item().toStack(), List.of(show(s) + " SU"), List.of(show(s * Config.generatorFePerSu()) + " FE/t"), "At 192 RPM and full load"));
        }
        for (Way w : ways()) {
            if (BuiltInRegistries.ITEM.getKey(w.machine.getItem()).getNamespace().equals("tfmgpetro")) continue;
            double much = w.from == Kind.SU ? 16384 : w.to == Kind.SU ? 16384 / w.rate : w.from == Kind.WATT ? 1000 : 100;
            l.add(new Machine(w.machine, List.of(amount(w.from, much)), List.of(amount(w.to, much * w.rate)), w.from == Kind.SU && w.to == Kind.WATT ? "At best, friction takes some of it" : w.from == Kind.SU ? "What this much rotation makes" : w.to == Kind.SU ? "What this much rotation takes" : "What it is changed into"));
        }
        return l;
    }

    public static String amount(Kind k, double v) { return show(v) + (k == Kind.SU ? " SU" : k == Kind.WATT ? " W" : " FE/t"); }

    private Worth() {}
}
