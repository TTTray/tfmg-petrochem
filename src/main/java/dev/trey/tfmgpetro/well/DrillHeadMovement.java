package dev.trey.tfmgpetro.well;

import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import com.simibubi.create.content.contraptions.render.ContraptionMatrices;
import com.simibubi.create.content.kinetics.base.BlockBreakingMovementBehaviour;
import com.simibubi.create.foundation.virtualWorld.VirtualRenderWorld;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.arm.Ports;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The head of a drill string on its way down, pushed by any contraption of Create. It only cuts while a Rotary Table beside the string
 * turns it; until then it holds the push up. Sable finds the block in front of it when the string hangs out of a ship.
 */
public final class DrillHeadMovement extends BlockBreakingMovementBehaviour {
    /** What the string is turned by, looked for once a second. */
    private static final class Found { long until; @Nullable BlockPos at; int stems; double done = -1; }

    @Override public boolean isActive(MovementContext c) { return super.isActive(c) && c.relativeMotion.y < 0; }
    @Override public Vec3 getActiveAreaOffset(MovementContext c) { return new Vec3(0, -0.65, 0); }

    /** Bedrock too, but not the last layer: the well ends there. Nothing that somebody has built. */
    @Override
    public boolean canBreak(Level l, BlockPos p, BlockState s) {
        return !s.isAir() && p.getY() > l.getMinBuildHeight() && !Wells.isDeposit(s) && !DrillStringBlock.is(s) && !(s.canBeReplaced() && !l.getFluidState(p).isEmpty()) && natural(l, p, s);
    }

    static boolean natural(Level l, BlockPos p, BlockState s) {
        return s.is(Blocks.BEDROCK) || l.getBlockEntity(p) == null && (s.canBeReplaced() || s.getDestroySpeed(l, p) >= 0 && s.is(Wells.DRILLABLE));
    }

    private static Found found(MovementContext c) { return c.temporaryData instanceof Found f ? f : (Found) (c.temporaryData = new Found()); }

    /** The Rotary Table that has hold of the string, null if there is none. */
    @Nullable
    static RotaryTableBlockEntity table(MovementContext c) {
        if (c.position == null) return null;
        Found f = found(c);
        long now = c.world.getGameTime();
        if (now >= f.until || f.until - now > 40) {
            f.until = now + 20;
            f.at = null;
            f.stems = 0;
            while (c.contraption.getBlocks().containsKey(c.localPos.above(f.stems + 1))) f.stems++; // the piston and its poles above it turn along
            BlockPos p = BlockPos.containing(c.position);
            for (int y = 0; y <= f.stems + 1 && f.at == null; y++) for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos q = p.above(y).relative(d);
                if (c.world.isLoaded(q) && c.world.getBlockState(q) instanceof BlockState s && s.getBlock() instanceof RotaryTableBlock && s.getValue(RotaryTableBlock.HORIZONTAL_FACING) == d.getOpposite()) { f.at = q; break; }
            }
        }
        return f.at != null && c.world.isLoaded(f.at) && c.world.getBlockEntity(f.at) instanceof RotaryTableBlockEntity t ? t : null;
    }
    static int stems(MovementContext c) { return found(c).stems; }

    @Override
    public void visitNewPosition(MovementContext c, BlockPos pos) {
        if (!c.world.isClientSide) {
            BlockPos p = BlockPos.containing(Ports.world(c.world, c.position));
            BlockState s = c.world.getBlockState(p);
            if (table(c) instanceof RotaryTableBlockEntity t) t.passes(p);
            if (p.getY() <= c.world.getMinBuildHeight() || Wells.isDeposit(s)) { tap(c, p, s); return; }
            if (!s.isAir() && !canBreak(c.world, p, s) && !s.getCollisionShape(c.world, p).isEmpty() && !DrillStringBlock.is(s) && table(c) instanceof RotaryTableBlockEntity t) t.report(depth(t, p), "in_the_way", s.getBlock().getName().getString() + " at " + p.toShortString());
        }
        super.visitNewPosition(c, pos);
    }

    private static int depth(RotaryTableBlockEntity t, BlockPos p) { return t.mouth(p); }

    /** Through: what is down there comes in from below. */
    private static void tap(MovementContext c, BlockPos p, BlockState s) {
        ServerLevel l = (ServerLevel) c.world;
        if (!Wells.isDeposit(s)) {
            Field f = Field.at(l, p.getX(), p.getZ());
            l.setBlock(p, (f.oil() > 0 && !f.tight() && Wells.deposit() != Blocks.AIR ? Wells.deposit() : Wells.TAPPED.get()).defaultBlockState(), Block.UPDATE_ALL);
            l.playSound(null, p.atY(Math.min(l.getMaxBuildHeight(), p.getY() + 16)), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2, 0.5F);
        }
        if (table(c) instanceof RotaryTableBlockEntity t) t.report(depth(t, p), "finished", "");
    }

    @Override
    public void tick(MovementContext c) {
        if (!c.world.isClientSide && !c.data.getBoolean("Turns") && c.contraption.entity != null) turning(c);
        if (c.world.isClientSide && c.stall && table(c) instanceof RotaryTableBlockEntity t && t.getSpeed() != 0) t.dust(Ports.world(c.world, c.position));
        super.tick(c);
    }

    /** From here on the string is drawn by us, so that it can turn. */
    private static void turning(MovementContext c) {
        c.data.putBoolean("Turns", true);
        BlockPos p = c.localPos;
        while (c.contraption.getBlocks().get(p) instanceof StructureTemplate.StructureBlockInfo i && i.state().hasProperty(DrillStringBlock.TURNING)) {
            c.contraption.entity.setBlock(p, new StructureTemplate.StructureBlockInfo(p, i.state().setValue(DrillStringBlock.TURNING, true), i.nbt()));
            p = p.above();
        }
    }

    @Override
    public void tickBreaker(MovementContext c) {
        CompoundTag d = c.data;
        if (c.world.isClientSide) return;
        if (!d.contains("BreakingPos")) { c.stall = false; return; }
        BlockPos p = net.createmod.catnip.nbt.NBTHelper.readBlockPos(d, "BreakingPos");
        BlockState s = c.world.getBlockState(p);
        Found f = found(c);
        if (!canBreak(c.world, p, s)) { let(c, p); return; }
        c.stall = true;
        RotaryTableBlockEntity t = table(c);
        if (t == null || t.power() == 0) {
            if (t != null) t.report(depth(t, p), t.on() ? "no_rotation" : "held", "");
            if (c.world.getGameTime() % 40 == 0) tell(c, p, t == null ? "tfmgpetro.table.none" : "tfmgpetro.table.stands");
            return;
        }
        t.report(depth(t, p), "drills", "");
        if (f.done < 0) f.done = d.getDouble("Done");
        double hard = s.is(Blocks.BEDROCK) ? 8 : Math.clamp(s.getDestroySpeed(c.world, p) / 1.5, 0.3, 4);
        int was = (int) (f.done * 10);
        f.done += Config.drillSpeed() / 20 * t.power() / hard;
        d.putDouble("Done", f.done);
        if (f.done < 1) {
            if ((int) (f.done * 10) != was) {
                c.world.destroyBlockProgress(d.getInt("BreakerId"), p, (int) (f.done * 10));
                c.world.playSound(null, p, s.getSoundType().getHitSound(), SoundSource.NEUTRAL, 0.25F, 1);
            }
            return;
        }
        ServerLevel l = (ServerLevel) c.world;
        List<ItemStack> drops = s.is(Blocks.BEDROCK) ? List.of() : Block.getDrops(s, l, p, null);
        l.levelEvent(2001, p, Block.getId(s));
        l.setBlock(p, l.getFluidState(p).createLegacyBlock(), Block.UPDATE_ALL);
        t.cut(drops);
        let(c, p);
    }

    /** On to the next block. */
    private static void let(MovementContext c, BlockPos p) {
        c.data.remove("BreakingPos");
        c.data.remove("Done");
        found(c).done = -1;
        c.stall = false;
        c.world.destroyBlockProgress(c.data.getInt("BreakerId"), p, -1);
    }

    private static void tell(MovementContext c, BlockPos p, String key) {
        Vec3 at = Ports.world(c.world, c.position);
        for (ServerPlayer q : ((ServerLevel) c.world).players()) if (Math.hypot(q.getX() - at.x, q.getZ() - at.z) < 12) q.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW), true);
    }

    @Override public boolean disableBlockEntityRendering() { return true; }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void renderInContraption(MovementContext c, VirtualRenderWorld world, ContraptionMatrices m, MultiBufferSource buffers) { dev.trey.tfmgpetro.client.DrillStringRenderer.render(c, m, buffers); }
}
