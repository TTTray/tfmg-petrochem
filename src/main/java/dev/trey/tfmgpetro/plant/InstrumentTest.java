package dev.trey.tfmgpetro.plant;

import net.minecraft.server.level.ServerLevel;

/** Lets the self-test read an instrument without waiting for the world to tick. */
public final class InstrumentTest {
    public static void look(ServerLevel level, InstrumentBlockEntity at) { at.look(level); }

    private InstrumentTest() {}
}
