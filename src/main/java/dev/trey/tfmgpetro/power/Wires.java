package dev.trey.tfmgpetro.power;

import net.neoforged.fml.loading.LoadingModList;

import java.util.function.Supplier;

/** Whether Create: Power Grid is there. Nothing outside the wire package may touch its classes, and nobody may ask for that package without looking here. */
public final class Wires {
    public static final boolean ON = LoadingModList.get().getModFileById("powergrid") != null;

    /** Two suppliers, so that the class of the first is not even looked for without the mod. */
    public static <T> T or(Supplier<T> with, Supplier<T> without) { return ON ? with.get() : without.get(); }

    private Wires() {}
}
