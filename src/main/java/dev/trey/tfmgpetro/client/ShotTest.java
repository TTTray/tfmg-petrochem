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
            // the same flare at 100, 400, 1000, 2000 and 4000 mB per tick; small ones at 40, 150 and 500; one turned up slowly
            new Step(20, "gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 13000", "weather clear", "gamemode spectator @p", "tp @p 0 -45 27 180 0", "fill -28 -60 -10 -28 -51 -10 " + F + "hull", "setblock -28 -60 -10 " + F + "base[facing=south,wide=true]", "setblock -28 -50 -10 " + F + "cap[wide=true]", "@feed -28 -50 -10 1000", "fill -14 -60 -10 -14 -51 -10 " + F + "hull", "setblock -14 -60 -10 " + F + "base[facing=south,wide=true]", "setblock -14 -50 -10 " + F + "cap[wide=true]", "@feed -14 -50 -10 4000", "fill 0 -60 -10 0 -51 -10 " + F + "hull", "setblock 0 -60 -10 " + F + "base[facing=south,wide=true]", "setblock 0 -50 -10 " + F + "cap[wide=true]", "@feed 0 -50 -10 10000", "fill 14 -60 -10 14 -51 -10 " + F + "hull", "setblock 14 -60 -10 " + F + "base[facing=south,wide=true]", "setblock 14 -50 -10 " + F + "cap[wide=true]", "@feed 14 -50 -10 20000", "fill 28 -60 -10 28 -51 -10 " + F + "hull", "setblock 28 -60 -10 " + F + "base[facing=south,wide=true]", "setblock 28 -50 -10 " + F + "cap[wide=true]", "@feed 28 -50 -10 40000", "fill -6 -60 50 -6 -56 50 " + F + "stack", "setblock -6 -55 50 " + F + "cap", "@feed -6 -55 50 400", "fill 0 -60 50 0 -56 50 " + F + "stack", "setblock 0 -55 50 " + F + "cap", "@feed 0 -55 50 1500", "fill 6 -60 50 6 -56 50 " + F + "stack", "setblock 6 -55 50 " + F + "cap", "@feed 6 -55 50 5000"),
            new Step(220, "@shot a00"),
            new Step(221, "@shot a01"),
            new Step(222, "@shot a02"),
            new Step(223, "@shot a03"),
            new Step(224, "@shot a04"),
            new Step(225, "@shot a05"),
            new Step(226, "@shot a06"),
            new Step(227, "@shot a07"),
            new Step(228, "@shot a08"),
            new Step(229, "@shot a09"),
            new Step(230, "@shot a10"),
            new Step(231, "@shot a11"),
            new Step(232, "@shot a12"),
            new Step(233, "@shot a13"),
            new Step(234, "@shot a14"),
            new Step(235, "@shot a15"),
            new Step(236, "@shot a16"),
            new Step(237, "@shot a17"),
            new Step(238, "@shot a18"),
            new Step(239, "@shot a19"),
            new Step(240, "@shot a20"),
            new Step(241, "@shot a21"),
            new Step(242, "@shot a22"),
            new Step(243, "@shot a23"),
            new Step(244, "@shot a24"),
            new Step(245, "@shot a25"),
            new Step(246, "@shot a26"),
            new Step(247, "@shot a27"),
            new Step(248, "@shot a28"),
            new Step(249, "@shot a29"),
            new Step(250, "@shot a30"),
            new Step(251, "@shot a31"),
            new Step(252, "@shot a32"),
            new Step(253, "@shot a33"),
            new Step(254, "@shot a34"),
            new Step(255, "@shot a35"),
            new Step(256, "@shot a36"),
            new Step(257, "@shot a37"),
            new Step(258, "@shot a38"),
            new Step(259, "@shot a39"),
            new Step(260, "@shot a40"),
            new Step(261, "@shot a41"),
            new Step(262, "@shot a42"),
            new Step(263, "@shot a43"),
            new Step(264, "@shot a44"),
            new Step(265, "@shot a45"),
            new Step(266, "@shot a46"),
            new Step(267, "@shot a47"),
            new Step(268, "@shot a48"),
            new Step(269, "@shot a49"),
            new Step(270, "@shot a50"),
            new Step(271, "@shot a51"),
            new Step(272, "@shot a52"),
            new Step(273, "@shot a53"),
            new Step(274, "@shot a54"),
            new Step(275, "@shot a55"),
            new Step(276, "@shot a56"),
            new Step(277, "@shot a57"),
            new Step(278, "@shot a58"),
            new Step(279, "@shot a59"),
            new Step(280, "@shot a60"),
            new Step(281, "@shot a61"),
            new Step(282, "@shot a62"),
            new Step(283, "@shot a63"),
            new Step(284, "@shot a64"),
            new Step(285, "@shot a65"),
            new Step(286, "@shot a66"),
            new Step(287, "@shot a67"),
            new Step(288, "@shot a68"),
            new Step(289, "@shot a69"),
            new Step(291, "time set 6000"),
            new Step(310, "@shot b00"),
            new Step(311, "@shot b01"),
            new Step(312, "@shot b02"),
            new Step(313, "@shot b03"),
            new Step(314, "@shot b04"),
            new Step(315, "@shot b05"),
            new Step(316, "@shot b06"),
            new Step(317, "@shot b07"),
            new Step(318, "@shot b08"),
            new Step(319, "@shot b09"),
            new Step(320, "@shot b10"),
            new Step(321, "@shot b11"),
            new Step(322, "@shot b12"),
            new Step(323, "@shot b13"),
            new Step(324, "@shot b14"),
            new Step(325, "@shot b15"),
            new Step(326, "@shot b16"),
            new Step(327, "@shot b17"),
            new Step(328, "@shot b18"),
            new Step(329, "@shot b19"),
            new Step(330, "@shot b20"),
            new Step(331, "@shot b21"),
            new Step(332, "@shot b22"),
            new Step(333, "@shot b23"),
            new Step(334, "@shot b24"),
            new Step(335, "@shot b25"),
            new Step(336, "@shot b26"),
            new Step(337, "@shot b27"),
            new Step(338, "@shot b28"),
            new Step(339, "@shot b29"),
            new Step(340, "@shot b30"),
            new Step(341, "@shot b31"),
            new Step(342, "@shot b32"),
            new Step(343, "@shot b33"),
            new Step(344, "@shot b34"),
            new Step(345, "@shot b35"),
            new Step(346, "@shot b36"),
            new Step(347, "@shot b37"),
            new Step(348, "@shot b38"),
            new Step(349, "@shot b39"),
            new Step(350, "@shot b40"),
            new Step(351, "@shot b41"),
            new Step(352, "@shot b42"),
            new Step(353, "@shot b43"),
            new Step(354, "@shot b44"),
            new Step(355, "@shot b45"),
            new Step(356, "@shot b46"),
            new Step(357, "@shot b47"),
            new Step(358, "@shot b48"),
            new Step(359, "@shot b49"),
            new Step(361, "time set 13000", "tp @p 0 -54 39 0 0", "@feed 0 -50 -10 300"),
            new Step(440, "@shot c00"),
            new Step(441, "@shot c01"),
            new Step(442, "@shot c02"),
            new Step(443, "@shot c03"),
            new Step(444, "@shot c04"),
            new Step(445, "@shot c05"),
            new Step(446, "@shot c06"),
            new Step(447, "@shot c07"),
            new Step(448, "@shot c08"),
            new Step(449, "@shot c09"),
            new Step(450, "@shot c10"),
            new Step(451, "@shot c11"),
            new Step(452, "@shot c12"),
            new Step(453, "@shot c13"),
            new Step(454, "@shot c14"),
            new Step(455, "@shot c15"),
            new Step(456, "@shot c16"),
            new Step(457, "@shot c17"),
            new Step(458, "@shot c18"),
            new Step(459, "@shot c19"),
            new Step(460, "@shot c20"),
            new Step(461, "@shot c21"),
            new Step(462, "@shot c22"),
            new Step(463, "@shot c23"),
            new Step(464, "@shot c24"),
            new Step(465, "@shot c25"),
            new Step(466, "@shot c26"),
            new Step(467, "@shot c27"),
            new Step(468, "@shot c28"),
            new Step(469, "@shot c29"),
            new Step(470, "@shot c30"),
            new Step(471, "@shot c31"),
            new Step(472, "@shot c32"),
            new Step(473, "@shot c33"),
            new Step(474, "@shot c34"),
            new Step(475, "@shot c35"),
            new Step(476, "@shot c36"),
            new Step(477, "@shot c37"),
            new Step(478, "@shot c38"),
            new Step(479, "@shot c39"),
            new Step(480, "@shot c40"),
            new Step(481, "@shot c41"),
            new Step(482, "@shot c42"),
            new Step(483, "@shot c43"),
            new Step(484, "@shot c44"),
            new Step(485, "@shot c45"),
            new Step(486, "@shot c46"),
            new Step(487, "@shot c47"),
            new Step(488, "@shot c48"),
            new Step(489, "@shot c49"),
            new Step(490, "@shot c50"),
            new Step(491, "@shot c51"),
            new Step(492, "@shot c52"),
            new Step(493, "@shot c53"),
            new Step(494, "@shot c54"),
            new Step(495, "@shot c55"),
            new Step(496, "@shot c56"),
            new Step(497, "@shot c57"),
            new Step(498, "@shot c58"),
            new Step(499, "@shot c59"),
            new Step(501, "tp @p 31 -48 -3 145 8"),
            new Step(530, "@shot d00"),
            new Step(531, "@shot d01"),
            new Step(532, "@shot d02"),
            new Step(533, "@shot d03"),
            new Step(534, "@shot d04"),
            new Step(535, "@shot d05"),
            new Step(536, "@shot d06"),
            new Step(537, "@shot d07"),
            new Step(538, "@shot d08"),
            new Step(539, "@shot d09"),
            new Step(540, "@shot d10"),
            new Step(541, "@shot d11"),
            new Step(542, "@shot d12"),
            new Step(543, "@shot d13"),
            new Step(544, "@shot d14"),
            new Step(545, "@shot d15"),
            new Step(546, "@shot d16"),
            new Step(547, "@shot d17"),
            new Step(548, "@shot d18"),
            new Step(549, "@shot d19"),
            new Step(550, "@shot d20"),
            new Step(551, "@shot d21"),
            new Step(552, "@shot d22"),
            new Step(553, "@shot d23"),
            new Step(554, "@shot d24"),
            new Step(555, "@shot d25"),
            new Step(556, "@shot d26"),
            new Step(557, "@shot d27"),
            new Step(558, "@shot d28"),
            new Step(559, "@shot d29"),
            new Step(560, "@shot d30"),
            new Step(561, "@shot d31"),
            new Step(562, "@shot d32"),
            new Step(563, "@shot d33"),
            new Step(564, "@shot d34"),
            new Step(565, "@shot d35"),
            new Step(566, "@shot d36"),
            new Step(567, "@shot d37"),
            new Step(568, "@shot d38"),
            new Step(569, "@shot d39"),
            new Step(571, "tp @p 0 -44 16 180 0"),
            new Step(642, "@feed 0 -50 -10 300"),
            new Step(648, "@feed 0 -50 -10 437"),
            new Step(654, "@feed 0 -50 -10 636"),
            new Step(660, "@feed 0 -50 -10 927"),
            new Step(666, "@feed 0 -50 -10 1350"),
            new Step(672, "@feed 0 -50 -10 1967"),
            new Step(708, "@feed 0 -50 -10 2866"),
            new Step(684, "@feed 0 -50 -10 4175"),
            new Step(690, "@feed 0 -50 -10 6082"),
            new Step(696, "@feed 0 -50 -10 8860"),
            new Step(702, "@feed 0 -50 -10 12907"),
            new Step(708, "@feed 0 -50 -10 18802"),
            new Step(714, "@feed 0 -50 -10 27390"),
            new Step(720, "@feed 0 -50 -10 39900"),
            new Step(640, "@shot e00"),
            new Step(641, "@shot e01"),
            new Step(642, "@shot e02"),
            new Step(643, "@shot e03"),
            new Step(644, "@shot e04"),
            new Step(645, "@shot e05"),
            new Step(646, "@shot e06"),
            new Step(647, "@shot e07"),
            new Step(648, "@shot e08"),
            new Step(649, "@shot e09"),
            new Step(650, "@shot e10"),
            new Step(651, "@shot e11"),
            new Step(652, "@shot e12"),
            new Step(653, "@shot e13"),
            new Step(654, "@shot e14"),
            new Step(655, "@shot e15"),
            new Step(656, "@shot e16"),
            new Step(657, "@shot e17"),
            new Step(658, "@shot e18"),
            new Step(659, "@shot e19"),
            new Step(660, "@shot e20"),
            new Step(661, "@shot e21"),
            new Step(662, "@shot e22"),
            new Step(663, "@shot e23"),
            new Step(664, "@shot e24"),
            new Step(665, "@shot e25"),
            new Step(666, "@shot e26"),
            new Step(667, "@shot e27"),
            new Step(668, "@shot e28"),
            new Step(669, "@shot e29"),
            new Step(670, "@shot e30"),
            new Step(671, "@shot e31"),
            new Step(672, "@shot e32"),
            new Step(673, "@shot e33"),
            new Step(674, "@shot e34"),
            new Step(675, "@shot e35"),
            new Step(676, "@shot e36"),
            new Step(677, "@shot e37"),
            new Step(678, "@shot e38"),
            new Step(679, "@shot e39"),
            new Step(680, "@shot e40"),
            new Step(681, "@shot e41"),
            new Step(682, "@shot e42"),
            new Step(683, "@shot e43"),
            new Step(684, "@shot e44"),
            new Step(685, "@shot e45"),
            new Step(686, "@shot e46"),
            new Step(687, "@shot e47"),
            new Step(688, "@shot e48"),
            new Step(689, "@shot e49"),
            new Step(690, "@shot e50"),
            new Step(691, "@shot e51"),
            new Step(692, "@shot e52"),
            new Step(693, "@shot e53"),
            new Step(694, "@shot e54"),
            new Step(695, "@shot e55"),
            new Step(696, "@shot e56"),
            new Step(697, "@shot e57"),
            new Step(698, "@shot e58"),
            new Step(699, "@shot e59"),
            new Step(700, "@shot e60"),
            new Step(701, "@shot e61"),
            new Step(702, "@shot e62"),
            new Step(703, "@shot e63"),
            new Step(704, "@shot e64"),
            new Step(705, "@shot e65"),
            new Step(706, "@shot e66"),
            new Step(707, "@shot e67"),
            new Step(708, "@shot e68"),
            new Step(709, "@shot e69"),
            new Step(710, "@shot e70"),
            new Step(711, "@shot e71"),
            new Step(712, "@shot e72"),
            new Step(713, "@shot e73"),
            new Step(714, "@shot e74"),
            new Step(715, "@shot e75"),
            new Step(716, "@shot e76"),
            new Step(717, "@shot e77"),
            new Step(718, "@shot e78"),
            new Step(719, "@shot e79"),
            new Step(720, "@shot e80"),
            new Step(721, "@shot e81"),
            new Step(722, "@shot e82"),
            new Step(723, "@shot e83"),
            new Step(724, "@shot e84"),
            new Step(725, "@shot e85"),
            new Step(726, "@shot e86"),
            new Step(727, "@shot e87"),
            new Step(728, "@shot e88"),
            new Step(729, "@shot e89"),
            new Step(735, "@quit"),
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
        if (mc.screen != null && !(mc.screen instanceof FlareScreen) && !(mc.screen instanceof MotorScreen) && !(mc.screen instanceof ValueScreen) && !(mc.screen instanceof DcsScreen) && !(mc.screen instanceof LinkScreen) && !(mc.screen instanceof net.createmod.catnip.config.ui.ConfigScreen) && !(mc.screen instanceof net.createmod.ponder.foundation.ui.PonderUI)) mc.setScreen(null);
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
            case "@clouds" -> VoxelFire.clouds = !a[1].equals("off");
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
