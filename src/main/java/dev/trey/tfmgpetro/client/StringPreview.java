package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.power.Power;
import dev.trey.tfmgpetro.power.PylonBlock;
import dev.trey.tfmgpetro.power.Strung;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The wire a player is stringing, from where it began to what they look at: green if it would hang, red if not, and why. */
final class StringPreview {
    private static Vec3 top(Strung k, BlockPos p) { return p.getCenter().add(0, k instanceof PylonBlock ? 11.5 : 5.5, 0); }

    static void tick() {
        var me = Minecraft.getInstance().player;
        var f = Strung.MINE[0];
        if (me == null || f == null) return;
        if (!f.good(me.level())) { Strung.MINE[0] = null; return; }
        if (!me.isHolding(Power.CABLE.get())) return;
        BlockPos from = f.at().pos();
        Vec3 to = me.getEyePosition().add(me.getLookAngle().scale(3));
        String why = Math.sqrt(from.distSqr(me.blockPosition())) > f.kind().span() ? "far" : "";
        if (Minecraft.getInstance().hitResult instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK && me.level().getBlockState(h.getBlockPos()) instanceof net.minecraft.world.level.block.state.BlockState s && s.getBlock() instanceof Strung k) {
            BlockPos foot = k.footOf(s, h.getBlockPos());
            to = top(k, foot);
            why = Strung.why(me.level(), f.kind(), from, k, foot, Strung.has(me));
            if (me.level().getGameTime() % 10 == 0 && !why.equals("same")) me.displayClientMessage(why.isEmpty() ? Component.translatable("tfmgpetro.string.would", Strung.cables(from, foot)).withStyle(ChatFormatting.GREEN)
                    : why.equals("joined") ? Component.translatable("tfmgpetro.string.off").withStyle(ChatFormatting.AQUA) : Strung.reason(why, k, from, foot), true);
        }
        net.createmod.catnip.outliner.Outliner.getInstance().showLine("tfmgpetro_wire", top(f.kind(), from), to).colored(why.isEmpty() ? 0x4FBF5B : why.equals("joined") ? 0x4F9BD8 : 0xD8503C).lineWidth(1 / 16F);
    }

    private StringPreview() {}
}
