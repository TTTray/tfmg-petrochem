package dev.trey.tfmgpetro.valve;

import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBoard;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsFormatter;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import dev.trey.tfmgpetro.pump.BigPumpBlockEntity;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Create's mechanical pump with a motor inside that needs nothing: for building and trying things out in creative. The wrench turns it. */
public final class CreativePump extends PumpBlock {
    /** mB per tick: what it does when it is new, and the most. */
    static final int USUAL = 512, MOST = 2048;
    /** Pipes of Create it reaches through on either side. */
    public static final int REACH = 1000;
    /** One was loaded, so news of a changed pipe has to travel that far. */
    public static boolean used;

    public CreativePump(Properties p) { super(p); }

    @Override public BlockEntityType<? extends PumpBlockEntity> getBlockEntityType() { return Valves.CREATIVE_PUMP_ENTITY.get(); }
    @Override public boolean hasShaftTowards(LevelReader l, BlockPos p, BlockState s, Direction d) { return false; }

    public static final class Entity extends PumpBlockEntity {
        private Slider flow;

        public Entity(BlockPos p, BlockState s) { super(Valves.CREATIVE_PUMP_ENTITY.get(), p, s); used = true; }
        @Override public void addBehaviours(List<BlockEntityBehaviour> l) {
            super.addBehaviours(l);
            l.add(flow = new Slider(this));
            flow.between(0, MOST).withCallback(v -> updatePressureChange());
            flow.value = USUAL;
        }
        /** mB per tick. */
        public int flow() { return flow.getValue(); }
        public void flow(int mb) { flow.setValue(mb); }

        @Override public float getSpeed() { return waits || flow == null ? 0 : flow.getValue() * 2; }
        @Override public float getTheoreticalSpeed() { return 0; } // cogwheels beside it neither turn it nor are turned
        /** It is on from the moment it is put down, so it waits until the pipes lead somewhere. Otherwise it would flood the place while one still builds. */
        @Override protected void distributePressureTo(Direction side) {
            waits = waits();
            BigPumpBlockEntity.reach = REACH;
            try { super.distributePressureTo(side); } finally { BigPumpBlockEntity.reach = 0; }
        }
        private boolean waits() { Direction front = getBlockState().getValue(FACING); seen = 0; return open(front) || open(front.getOpposite()); }
        /** How many pipes there are to look at. */
        private int seen;

        @Override
        public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
            t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
            t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.big_pump.flow", flow()).withStyle(ChatFormatting.AQUA)));
            return true;
        }

        private boolean open(Direction side) {
            java.util.ArrayDeque<net.createmod.catnip.math.BlockFace> next = new java.util.ArrayDeque<>();
            java.util.Set<BlockPos> seen = new java.util.HashSet<>(), lines = new java.util.HashSet<>();
            next.add(new net.createmod.catnip.math.BlockFace(worldPosition, side));
            while (!next.isEmpty() && seen.size() < 2 * REACH) {
                var f = next.poll();
                BlockPos q = f.getConnectedPos();
                if (!level.isLoaded(q)) continue;
                var pipe = com.simibubi.create.content.fluids.FluidPropagator.getPipe(level, q);
                BlockState s = level.getBlockState(q);
                if (s.getBlock() instanceof dev.trey.tfmgpetro.unit.BigPipeBlock) { // on through the big pipe to whatever goes on from it
                    if (lines.add(q)) for (var g : dev.trey.tfmgpetro.unit.BigPipes.small(level, q)) if (lines.add(g.getPos()) | !g.isEquivalent(f)) next.add(g);
                    continue;
                }
                if (pipe == null || !pipe.canHaveFlowToward(s, f.getOppositeFace())) {
                    if (com.simibubi.create.content.fluids.FluidPropagator.isOpenEnd(level, f.getPos(), f.getFace())) return true;
                    continue;
                }
                if (PumpBlock.isPump(s) || !seen.add(q)) continue;
                this.seen++;
                for (Direction d : com.simibubi.create.content.fluids.FluidPropagator.getPipeConnections(s, pipe)) if (d != f.getOppositeFace()) next.add(new net.createmod.catnip.math.BlockFace(q, d));
            }
            return false;
        }

        /** Looked at now and then: a tank at the end of the line does not tell every pump. */
        private boolean waits = true;
        @Override public void tick() {
            super.tick();
            if (level.isClientSide || (level.getGameTime() + worldPosition.hashCode()) % (seen < 64 ? 5 : 40) != 0) return;
            boolean now = waits();
            if (now != waits) { waits = now; updatePressureChange(); }
        }

        @Override public void initialize() {
            if (level != null && !level.isClientSide) waits = waits();
            super.initialize();
            if (level != null && !level.isClientSide) updatePressureChange();
        }
    }

    /** Like the value boxes of Create: hold right click on its side. The upper row is for exact small amounts. */
    private static final class Slider extends ScrollValueBehaviour {
        private static final int STEP = 16, COLUMNS = 128;
        Slider(Entity e) {
            super(Component.translatable("tfmgpetro.creative_pump.flow"), e, new ValueBoxTransform.Sided() {
                @Override protected Vec3 getSouthLocation() { return VecHelper.voxelSpace(8, 8, 13.5); }
                @Override protected boolean isSideActive(BlockState s, Direction d) { return s.getBlock() instanceof CreativePump && d.getAxis() != s.getValue(FACING).getAxis(); }
            });
        }
        @Override public ValueSettingsBoard createBoard(Player p, BlockHitResult hit) {
            return new ValueSettingsBoard(label, COLUMNS, 16, List.of(Component.literal("x1"), Component.literal("x" + STEP)), new ValueSettingsFormatter(v -> Component.literal(String.format("%,d", of(v)))));
        }
        /** The wrench is for turning the pump, also right on the box. */
        @Override public boolean bypassesInput(net.minecraft.world.item.ItemStack held) { return held.getItem() instanceof com.simibubi.create.content.equipment.wrench.WrenchItem; }
        private static int of(ValueSettings v) { return v.row() == 0 ? v.value() : v.value() * STEP; }
        @Override public void setValueSettings(Player p, ValueSettings v, boolean ctrl) {
            if (v.equals(getValueSettings())) return;
            setValue(of(v));
            playFeedbackSound(this);
        }
        @Override public ValueSettings getValueSettings() { return value % STEP == 0 && value > 0 ? new ValueSettings(1, value / STEP) : new ValueSettings(0, Math.min(value, COLUMNS)); }
        /** Older ones have none. */
        @Override public void read(CompoundTag t, HolderLookup.Provider r, boolean client) { super.read(t, r, client); if (!t.contains("ScrollValue")) value = USUAL; }
    }
}
