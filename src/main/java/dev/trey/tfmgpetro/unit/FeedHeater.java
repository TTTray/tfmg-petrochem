package dev.trey.tfmgpetro.unit;

import com.simibubi.create.api.boiler.BoilerHeater;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.Near;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import javax.annotation.Nullable;
import java.util.List;

/** Stands on a Blaze Burner. Crude Oil goes in at the back and comes out hot in front, and a tower that gets it hot needs no burners of its own. */
public final class FeedHeater extends Block implements EntityBlock, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public FeedHeater(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
    /** Away from what it is put against, otherwise the way you look. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getClickedFace().getAxis().isHorizontal() ? c.getClickedFace() : c.getHorizontalDirection()); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new Entity(p, s); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) { return level.isClientSide ? null : (l, p, st, be) -> { if (be instanceof Entity h) h.tick(); }; }
    @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
        if (dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS;
        if (!l.isClientSide && l.getBlockEntity(p) instanceof Entity h) player.displayClientMessage(h.status(), true);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    public static final class Entity extends BlockEntity implements IHaveGoggleInformation {
        static final int ROOM = 4000;
        final FluidTank in = tank(), out = tank();
        private int heat = -1, flow, moved, told = -1;

        public Entity(BlockPos p, BlockState s) { super(Units.HEATER_ENTITY.get(), p, s); }
        private FluidTank tank() { return new FluidTank(ROOM) { @Override protected void onContentsChanged() { setChanged(); } }; }

        /** mB per tick at a heat: a campfire, a burner, a superheated one. */
        static int rate(int heat) { return heat < 0 ? 0 : heat == 0 ? 5 : heat == 1 ? 20 : 40; }

        void tick() {
            long t = level.getGameTime() + worldPosition.hashCode();
            if (t % 20 == 0) {
                BlockPos b = worldPosition.below();
                int h = (int) BoilerHeater.findHeat(level, b, level.getBlockState(b));
                flow = moved / 20;
                moved = 0;
                boolean news = h != heat || flow != told;
                heat = h;
                if (news && Near.anybody(level, worldPosition)) { told = flow; setChanged(); level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS); }
            }
            int n = Math.min(Math.min(rate(heat), in.getFluidAmount()), out.getSpace());
            if (n <= 0) return;
            in.drain(n, IFluidHandler.FluidAction.EXECUTE);
            out.fill(Job.of("hot_crude_oil", n), IFluidHandler.FluidAction.EXECUTE);
            moved += n;
        }

        @Nullable
        IFluidHandler pipes(@Nullable Direction side) {
            Direction front = getBlockState().getValue(FACING);
            if (side == null || side.getAxis() != front.getAxis()) return null;
            boolean way = side != front;
            return new IFluidHandler() {
                @Override public int getTanks() { return 1; }
                @Override public FluidStack getFluidInTank(int i) { return (way ? in : out).getFluid(); }
                @Override public int getTankCapacity(int i) { return ROOM; }
                @Override public boolean isFluidValid(int i, FluidStack f) { return way && f.is(Job.fluid("tfmg:crude_oil")); }
                @Override public int fill(FluidStack f, FluidAction a) { return isFluidValid(0, f) ? in.fill(f, a) : 0; }
                @Override public FluidStack drain(FluidStack f, FluidAction a) { return way ? FluidStack.EMPTY : out.drain(f, a); }
                @Override public FluidStack drain(int n, FluidAction a) { return way ? FluidStack.EMPTY : out.drain(n, a); }
            };
        }

        Component status() {
            if (rate(heat) == 0) return Component.translatable("tfmgpetro.heater.cold").withStyle(ChatFormatting.YELLOW);
            if (out.getSpace() == 0) return Component.translatable("tfmgpetro.heater.full").withStyle(ChatFormatting.YELLOW);
            if (in.isEmpty()) return Component.translatable("tfmgpetro.heater.empty").withStyle(ChatFormatting.YELLOW);
            return Component.translatable("tfmgpetro.heater.runs", flow, rate(heat)).withStyle(ChatFormatting.GREEN);
        }
        @Override public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
            t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
            t.add(Component.literal("     ").append(status()));
            return true;
        }

        @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) { super.saveAdditional(t, r); t.put("In", in.writeToNBT(r, new CompoundTag())); t.put("Out", out.writeToNBT(r, new CompoundTag())); t.putInt("Heat", heat); t.putInt("Flow", flow); }
        @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) { super.loadAdditional(t, r); in.readFromNBT(r, t.getCompound("In")); out.readFromNBT(r, t.getCompound("Out")); heat = t.getInt("Heat"); flow = t.getInt("Flow"); }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    }
}
