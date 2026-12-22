package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.tank.LargeTanks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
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

/** Opt-in (-Dtfmgpetro.shots=true): makes a flat creative world, builds some tanks, saves screenshots and quits. */
final class ShotTest {
    static final boolean ENABLED = Boolean.getBoolean("tfmgpetro.shots");
    private static boolean started;
    private static int ticks;

    private record Step(int at, String... commands) {}

    private static final String T = "tfmgpetro:large_steel_tank";
    private static final String F = "tfmgpetro:flare_";
    private static final BlockPos CAP = new BlockPos(0, -26, 0);
    /** -Dtfmgpetro.film=true films the flare instead. */
    private static final boolean FILM = Boolean.getBoolean("tfmgpetro.film");
    private static final Step[] FILM_STEPS = {
            new Step(20, "gamerule sendCommandFeedback false", "gamerule logAdminCommands false", "gamerule doDaylightCycle false", "gamerule randomTickSpeed 0",
                    "gamerule doMobSpawning false", "time set 13400", "weather clear", "gamerule commandModificationBlockLimit 200000", "gamemode spectator @p",
                    "fill 0 -60 0 0 -27 0 " + F + "hull", "setblock 0 -26 0 " + F + "cap[wide=true]",
                    "fill 0 -29 0 0 -27 0 " + F + "hull[color=1]", "fill 0 -32 0 0 -30 0 " + F + "hull[color=15]", "fill 0 -35 0 0 -33 0 " + F + "hull[color=1]", "fill 0 -38 0 0 -36 0 " + F + "hull[color=15]", "fill 0 -41 0 0 -39 0 " + F + "hull[color=1]",
                    "fill 12 -60 -6 23 -51 5 " + T, "fill 28 -60 -6 39 -51 5 " + T, "fill 12 -60 10 23 -51 21 " + T,
                    "fill 11 -51 -7 24 -51 -7 tfmgpetro:steel_catwalk", "fill 15 -60 -7 15 -52 -7 tfmgpetro:dyeable_steel_ladder[facing=north]"),
            new Step(40, "@look 12 -60 -6 14 0", "@look 28 -60 -6 11 4", "@look 12 -60 10 -1 4", "@fill 12 -60 -6 tfmgpetro:jet_fuel 70", "@fill 28 -60 -6 tfmg:diesel 55",
                    "@fill 12 -60 10 tfmg:crude_oil 80", "@label 12 -60 -6 JET", "@label 28 -60 -6 DIESEL", "@label 12 -60 10 CRUDE"),
    };

    private static final Step[] STEPS = {
            // ten big flares at full burn, full and low graphics, then the menus
            new Step(20, "gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 13000", "gamemode spectator @p", "tp @p 0 -48 25 180 5",
                    "fill -20 -60 -10 -20 -51 -10 " + F + "hull", "setblock -20 -50 -10 " + F + "cap[wide=true]", "fill -20 -60 -25 -20 -51 -25 " + F + "hull", "setblock -20 -50 -25 " + F + "cap[wide=true]", "fill -10 -60 -10 -10 -51 -10 " + F + "hull", "setblock -10 -50 -10 " + F + "cap[wide=true]", "fill -10 -60 -25 -10 -51 -25 " + F + "hull", "setblock -10 -50 -25 " + F + "cap[wide=true]", "fill 0 -60 -10 0 -51 -10 " + F + "hull", "setblock 0 -50 -10 " + F + "cap[wide=true]", "fill 0 -60 -25 0 -51 -25 " + F + "hull", "setblock 0 -50 -25 " + F + "cap[wide=true]", "fill 10 -60 -10 10 -51 -10 " + F + "hull", "setblock 10 -50 -10 " + F + "cap[wide=true]", "fill 10 -60 -25 10 -51 -25 " + F + "hull", "setblock 10 -50 -25 " + F + "cap[wide=true]", "fill 20 -60 -10 20 -51 -10 " + F + "hull", "setblock 20 -50 -10 " + F + "cap[wide=true]", "fill 20 -60 -25 20 -51 -25 " + F + "hull", "setblock 20 -50 -25 " + F + "cap[wide=true]"),
            new Step(140, "@fps none"),
            new Step(160, "@fps none"),
            new Step(180, "@fps none"),
            new Step(200, "@fps none"),
            new Step(220, "@fps none"),
            new Step(222, "@feed -20 -50 -10 40000", "@feed -20 -50 -25 40000", "@feed -10 -50 -10 40000", "@feed -10 -50 -25 40000", "@feed 0 -50 -10 40000", "@feed 0 -50 -25 40000", "@feed 10 -50 -10 40000", "@feed 10 -50 -25 40000", "@feed 20 -50 -10 40000", "@feed 20 -50 -25 40000"),
            new Step(320, "@fps full"),
            new Step(340, "@fps full"),
            new Step(360, "@fps full"),
            new Step(380, "@fps full"),
            new Step(400, "@fps full"),
            new Step(402, "@shot row", "@graphics LOW"),
            new Step(450, "@fps low"),
            new Step(470, "@fps low"),
            new Step(490, "@fps low"),
            new Step(510, "@fps low"),
            new Step(530, "@fps low"),
            new Step(532, "@shot close", "fill -20 -60 -10 -10 -50 -10 air", "fill 10 -60 -10 20 -50 -10 air", "fill -20 -60 -25 20 -50 -25 air",
                    "fill 12 -60 -10 12 -51 -10 " + F + "stack", "setblock 12 -50 -10 " + F + "cap", "@feed 12 -50 -10 5000", "tp @p 6 -47 14 180 0"),
            new Step(620, "@shot far"),
            new Step(623, "@shot big"),
            new Step(626, "@shot broken"),
            new Step(640, "tp @p 0 -36 -2 180 40"),
            new Step(650, "@shot p_steam", "@graphics FULL"),
            new Step(655, "@quit"),
    };

    /** One take: from tick, to tick, camera at both ends (x y z), and what it looks at. */
    private record Take(int from, int to, double[] a, double[] b, double[] look) {}
    private static final int START = 140;
    private static final Take[] TAKES = {
            new Take(0, 150, new double[]{-34, -57, -40}, new double[]{-28, -55, -36}, new double[]{0, -30, 0}),      // lights up, from the ground
            new Take(150, 250, new double[]{34, -18, -40}, new double[]{48, -14, 6}, new double[]{0, -16, 0}),       // level with the flame, going round
            new Take(250, 330, new double[]{-3, -58.4, -7}, new double[]{-7, -58.4, -3}, new double[]{0, -22, 0}),   // at the foot, looking up
            new Take(330, 410, new double[]{-22, 26, -34}, new double[]{-34, 22, -10}, new double[]{4, -34, 0}),     // from above
            new Take(410, 480, new double[]{-190, -46, -240}, new double[]{-150, -46, -260}, new double[]{0, -30, 0}), // 300 blocks
            new Take(480, 560, new double[]{0, -44, -1500}, new double[]{30, -44, -1500}, new double[]{0, -36, 0}),  // 1500 blocks, long out of render distance
            new Take(560, 720, new double[]{-40, -52, -34}, new double[]{-46, -50, -30}, new double[]{0, -30, 0}),   // fuel cut, dies down
    };
    private static java.io.PrintWriter track;

    private static void film(Minecraft mc) {
        int t = ticks - START;
        // Fuel: a trickle, opened up over four seconds, shut off for the last take.
        if (t == 15) run(mc, "@feed 0 -26 0 150");
        if (t >= 40 && t <= 120 && t % 10 == 0) run(mc, "@feed 0 -26 0 " + (int) (40000 * Math.pow((t - 30) / 90.0, 2)));
        if (t == 590) run(mc, "@feed 0 -26 0 0");
        for (Take k : TAKES) {
            // Move early so far away chunks and flares are there when the take starts; the wait is not filmed.
            if (t < k.from || t >= k.to) continue;
            double f = (t - k.from) / (double) (k.to - k.from);
            double[] p = {k.a[0] + (k.b[0] - k.a[0]) * f, k.a[1] + (k.b[1] - k.a[1]) * f, k.a[2] + (k.b[2] - k.a[2]) * f};
            double dx = k.look[0] - p[0], dy = k.look[1] - p[1] - 1.62, dz = k.look[2] - p[2];
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            mc.player.moveTo(p[0], p[1], p[2], yaw, pitch);
            mc.player.setYHeadRot(yaw);
            mc.player.yHeadRotO = yaw;
            mc.player.getAbilities().flying = true;
            mc.player.setDeltaMovement(0, 0, 0);
        }
    }

    /** After the frame is drawn: keep it, with the sound level the game gives for this spot. */
    static void frame(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        int t = ticks - START;
        if (!FILM || mc.level == null || t < 0 || t >= TAKES[TAKES.length - 1].to || t == lastFrame) return;
        lastFrame = t;
        try {
            java.io.File dir = new java.io.File(mc.gameDirectory, "film");
            dir.mkdirs();
            if (track == null) track = new java.io.PrintWriter(new java.io.File(dir, "sound.csv"));
            float burn = FlareRenderer.shown(CAP);
            double d = Math.sqrt(CAP.distToCenterSqr(mc.gameRenderer.getMainCamera().getPosition()));
            track.println(t + "," + burn + "," + FlareSounds.loudness(d, burn) + "," + FlareSounds.pitch(burn) + "," + d);
            track.flush();
            var image = Screenshot.takeScreenshot(mc.getMainRenderTarget());
            net.minecraft.Util.ioPool().execute(() -> {
                try (image) {
                    image.writeToFile(new java.io.File(dir, String.format("f%04d.png", t)));
                } catch (java.io.IOException e) {
                    TfmgPetro.LOG.error("[shots] film", e);
                }
            });
        } catch (java.io.IOException e) {
            TfmgPetro.LOG.error("[shots] film", e);
        }
    }

    private static int lastFrame = -1;

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!started && mc.screen instanceof TitleScreen) {
            started = true;
            GameRules rules = new GameRules();
            mc.createWorldOpenFlows().createFreshLevel("shots_" + System.currentTimeMillis(),
                    new LevelSettings("shots", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1, false, false),
                    r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
        }
        if (mc.player == null || mc.getSingleplayerServer() == null) return;
        if (mc.screen != null && !(mc.screen instanceof FlareScreen) && !(mc.screen instanceof net.createmod.catnip.config.ui.ConfigScreen) && !(mc.screen instanceof net.createmod.ponder.foundation.ui.PonderUI)) mc.setScreen(null);
        ticks++;
        mc.options.hideGui = true;
        if (FILM) {
            film(mc);
            if (ticks > START + TAKES[TAKES.length - 1].to + 60) mc.stop();
        }
        for (Step s : FILM ? FILM_STEPS : STEPS) if (s.at == ticks) for (String c : s.commands) run(mc, c);
    }

    private static void run(Minecraft mc, String c) {
        MinecraftServer server = mc.getSingleplayerServer();
        String[] a = c.split(" ");
        switch (a[0]) {
            case "@quit" -> mc.stop();
            case "@close" -> mc.setScreen(null);
            case "@fps" -> TfmgPetro.LOG.info("[shots] pumps {} fps {} on {}", a[1], mc.getFps(), com.mojang.blaze3d.platform.GlUtil.getRenderer());
            case "@graphics" -> dev.trey.tfmgpetro.ClientConfig.setFlames(dev.trey.tfmgpetro.ClientConfig.FlareGraphics.valueOf(a[1]));
            case "@config" -> {
                var menu = new net.createmod.catnip.config.ui.BaseConfigScreen(null, TfmgPetro.MODID);
                boolean mine = c.endsWith("CLIENT");
                mc.setScreen(a.length == 1 ? menu : new net.createmod.catnip.config.ui.SubMenuConfigScreen(menu, mine ? net.neoforged.fml.config.ModConfig.Type.CLIENT : net.neoforged.fml.config.ModConfig.Type.COMMON,
                        mine ? dev.trey.tfmgpetro.ClientConfig.SPEC : dev.trey.tfmgpetro.Config.SPEC));
            }
            case "@flare", "@panel" -> server.execute(() -> dev.trey.tfmgpetro.flare.Flares.testTouch(server.overworld(), a));
            case "@shot" -> {
                Screenshot.grab(mc.gameDirectory, a[1] + ".png", mc.getMainRenderTarget(), m -> TfmgPetro.LOG.info("[shots] {} fps {}", m.getString(), mc.getFps()));
            }
            case "@ponder" -> mc.setScreen(net.createmod.ponder.foundation.ui.PonderUI.of(net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .get(net.minecraft.resources.ResourceLocation.parse(a[1])).getDefaultInstance()));
            case "@look", "@fill", "@amount", "@label", "@ignite", "@plate", "@save", "@dye", "@feed", "@pump", "@pipe", "@line", "@line-state", "@bend", "@build" -> server.execute(() -> LargeTanks.testTouch(server.overworld(), a));
            default -> server.execute(() -> server.getCommands().performPrefixedCommand(
                    server.createCommandSourceStack().withPermission(Commands.LEVEL_OWNERS), c));
        }
    }

    private ShotTest() {}
}
