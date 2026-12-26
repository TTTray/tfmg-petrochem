package dev.trey.freight.client;

import dev.trey.freight.Freight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Opt-in (-Dportsfreight.shots=true): makes a creative world, runs shots.txt in the game folder (tick, tab, command), saves screenshots and quits. */
final class ShotTest {
    static final boolean ENABLED = Boolean.getBoolean("portsfreight.shots");
    private static boolean started;
    private static int ticks;
    private static List<String> steps = List.of();

    static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (!started && mc.screen instanceof TitleScreen) {
                started = true;
                steps = Files.readAllLines(Path.of("shots.txt"));
                boolean real = steps.removeIf(s -> s.equals("real"));
                mc.options.renderDistance().set(12);
                mc.createWorldOpenFlows().createFreshLevel("freight_shots", new LevelSettings("freight_shots", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(4242, true, false),
                        r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(real ? WorldPresets.NORMAL : WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            }
            if (mc.level == null || mc.player == null || mc.getOverlay() != null) return;
            if (mc.screen instanceof PauseScreen) mc.setScreen(null);
            ticks++;
            for (String s : steps) {
                String[] x = s.split("\t", 2);
                if (x.length == 2 && Integer.parseInt(x[0]) == ticks) run(mc, x[1]);
            }
        } catch (Exception x) {
            Freight.LOG.error("[shots] failed", x);
            mc.stop();
        }
    }

    private static void run(Minecraft mc, String c) {
        String[] a = c.split(" ", 2);
        switch (a[0]) {
            case "@shot" -> Screenshot.grab(mc.gameDirectory, a[1] + ".png", mc.getMainRenderTarget(), m -> {});
            case "@quit" -> mc.stop();
            case "@close" -> mc.setScreen(null);
            case "@hud" -> mc.options.hideGui = !mc.options.hideGui;
            case "@tab" -> { DockScreen.turn(a[1]); AdminScreen.turn(a[1]); }
            case "@use" -> { String[] p = a[1].split(" "); var b = new net.minecraft.core.BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])); mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(b.getCenter(), net.minecraft.core.Direction.UP, b, false)); }
            case "@test" -> { MinecraftServer s = mc.getSingleplayerServer(); s.execute(() -> dev.trey.freight.Scenes.run(s, a[1])); }
            case "@ponder" -> mc.setScreen(net.createmod.ponder.foundation.ui.PonderUI.of(net.minecraft.resources.ResourceLocation.parse(a[1])));
            case "@cost" -> {
                for (int i = 0; i < 4; i++) {
                    var m = ShipModel.of(i > 1, i % 2 == 1);
                    try (var mem = new com.mojang.blaze3d.vertex.ByteBufferBuilder(4 << 20)) {
                        long t = 0;
                        int n = 0;
                        for (int k = 0; k < 300; k++) {
                            var b = new com.mojang.blaze3d.vertex.BufferBuilder(mem, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.BLOCK);
                            long from = System.nanoTime();
                            m.light(0xF000F0).renderInto(new com.mojang.blaze3d.vertex.PoseStack(), b);
                            if (k >= 200) t += System.nanoTime() - from;
                            try (var d = b.buildOrThrow()) { n = d.drawState().vertexCount(); }
                        }
                        Freight.LOG.info("[shots] {} {}: {} corners, {} ms a frame", i > 1 ? "air" : "boat", i % 2 == 1 ? "big" : "small", n, t / 100 / 1e6);
                    }
                }
            }
            case "@jei" -> dev.trey.freight.jei.JeiPages.open();
            default -> { MinecraftServer s = mc.getSingleplayerServer(); s.execute(() -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), c)); }
        }
    }
}
