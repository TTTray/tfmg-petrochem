package dev.trey.tfmgpetro.power;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Horn and loudspeaker of a plant. TONE is what it sounds now, LEVEL from which priority on it does. No block entity. */
public class SirenBlock extends Block implements IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** 0 quiet, 1 low, 2 high, 3 critical */
    public static final IntegerProperty TONE = IntegerProperty.create("tone", 0, 3);
    /** 1 every alarm, 2 high and critical, 3 only critical, 0 mute */
    public static final IntegerProperty LEVEL = IntegerProperty.create("from", 0, 3);
    private static final VoxelShape[] SHAPES = {box(2, 2, 0, 14, 14, 13), box(3, 2, 2, 16, 14, 14), box(2, 2, 3, 14, 14, 16), box(0, 2, 2, 13, 14, 14)};

    public SirenBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(TONE, 0).setValue(LEVEL, 2));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, TONE, LEVEL); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPES[s.getValue(FACING).get2DDataValue()]; }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getClickedFace().getAxis().isHorizontal() ? c.getClickedFace() : c.getHorizontalDirection().getOpposite()); }

    public static void tone(ServerLevel level, BlockPos p, int tone) {
        BlockState s = level.getBlockState(p);
        if (!(s.getBlock() instanceof SirenBlock) || s.getValue(TONE) == tone) return;
        level.setBlock(p, s.setValue(TONE, tone), UPDATE_CLIENTS);
        if (tone > 0) level.scheduleTick(p, s.getBlock(), 1);
    }

    public static void from(ServerLevel level, BlockPos p, int from) {
        BlockState s = level.getBlockState(p);
        if (s.getBlock() instanceof SirenBlock) level.setBlock(p, s.setValue(LEVEL, Math.clamp(from, 0, 3)), UPDATE_CLIENTS);
    }

    /** One note after the other while it lasts. */
    @Override
    protected void tick(BlockState s, ServerLevel level, BlockPos p, RandomSource r) {
        int tone = s.getValue(TONE);
        float range = Config.sirenRange() / 16F;
        if (tone == 0 || range <= 0) return;
        int every = tone == 1 ? 60 : tone == 2 ? 20 : 8;
        boolean odd = level.getGameTime() / every % 2 == 1;
        if (tone == 1) level.playSound(null, p, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, range, 0.8F);
        else level.playSound(null, p, SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), SoundSource.BLOCKS, range, tone == 2 ? odd ? 1.2F : 0.9F : odd ? 2 : 1.5F);
        level.scheduleTick(p, this, every);
    }

    /** Spoken words: a chime and a line for everybody in range. */
    public static void say(ServerLevel level, BlockPos p, java.util.Set<java.util.UUID> told, String plant, String text) {
        int range = Config.sirenRange();
        boolean any = false;
        for (var pl : level.players()) if (pl.distanceToSqr(p.getCenter()) <= (double) range * range) {
            any = true;
            if (told.add(pl.getUUID())) pl.sendSystemMessage(Component.literal("[" + plant + "] ").withStyle(ChatFormatting.GOLD).append(Component.literal(text).withStyle(ChatFormatting.WHITE)));
        }
        if (any) level.playSound(null, p, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, range / 16F, 0.9F);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS; // whatever is in the hand gets its turn: a pipe, a cable, a wrench
        if (!player.mayBuild()) return InteractionResult.PASS;
        if (level instanceof ServerLevel server) {
            int next = (s.getValue(LEVEL) + 1) % 4;
            from(server, p, next);
            player.displayClientMessage(Component.translatable("tfmgpetro.siren.from" + next).withStyle(ChatFormatting.AQUA), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
