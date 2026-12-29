package dev.trey.tfmgpetro.motor;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.trey.tfmgpetro.pump.BigPumpBlockEntity;
import dev.trey.tfmgpetro.pump.BigPumps;
import dev.trey.tfmgpetro.pump.PumpKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.function.BiConsumer;

/** Real motors, placed with real clicks and fed through the capability other mods use. */
public final class MotorSelfTest {
    private static final BlockPos GROUND = new BlockPos(540, 60, 100);

    private static void clear(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(GROUND.offset(-8, 0, -8), GROUND.offset(8, 6, 8)))
            level.setBlock(p, p.getY() == GROUND.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
        level.getEntitiesOfClass(ItemEntity.class, new AABB(GROUND).inflate(9)).forEach(ItemEntity::discard);
    }

    private static void ticks(ServerLevel level, int n) {
        for (int i = 0; i < n; i++) for (BlockPos p : BlockPos.betweenClosed(GROUND.offset(-8, 0, -8), GROUND.offset(8, 6, 8))) if (level.getBlockEntity(p) instanceof KineticBlockEntity k) k.tick();
    }

    private static IEnergyStorage power(ServerLevel level, BlockPos p) { return level.getCapability(Capabilities.EnergyStorage.BLOCK, p, Direction.UP); }

    private static void click(ServerPlayer player, ServerLevel level, BlockPos on, Direction face, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, new BlockHitResult(on.getCenter().relative(face, 0.5), face, on, false));
    }

    public static void run(ServerLevel level, BiConsumer<String, Boolean> check) {
        ServerPlayer player = FakePlayerFactory.getMinecraft(level);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        for (MotorKind k : MotorKind.LOOSE) {
            boolean whole = true, plugs = true, gone = true, runs = true, cost = true;
            for (Direction look : Direction.Plane.HORIZONTAL) {
                clear(level);
                player.setYRot(look.toYRot());
                player.setPos(GROUND.getX() + 0.5 - look.getStepX() * 5, 61, GROUND.getZ() + 0.5 - look.getStepZ() * 5);
                click(player, level, GROUND, Direction.UP, new ItemStack(Motors.of(k).item().get()));
                BlockPos core = GROUND.above(1 + k.up);
                BlockState s = level.getBlockState(core);
                whole &= s.is(Motors.of(k).core().get()) && s.getValue(MotorBlock.FACING) == look.getOpposite() && player.getMainHandItem().isEmpty();
                if (!whole || !(level.getBlockEntity(core) instanceof MotorBlockEntity m)) { whole = false; break; }
                for (var spot : k.spots) {
                    BlockPos p = spot.at(core, look.getOpposite());
                    BlockState part = level.getBlockState(p);
                    whole &= part.getBlock() instanceof MotorPartBlock b && b.kind == k && MotorPartBlock.core(part, p).equals(core);
                    BlockEntity socket = level.getBlockEntity(p);
                    plugs &= socket != null && power(level, p) != null && power(level, p).receiveEnergy(1, false) == 1;
                }
                m.set(256, true);
                ticks(level, 3);
                runs &= m.getSpeed() == 0 && !m.running(); // no power yet
                BlockPos end = k.spots.isEmpty() ? core : k.spots.getLast().at(core, look.getOpposite());
                IEnergyStorage in = power(level, end);
                in.receiveEnergy(1_000_000, false);
                plugs &= in.getEnergyStored() == k.buffer() && !in.canExtract() && in.extractEnergy(100, false) == 0;
                ticks(level, 3);
                runs &= m.running() && Math.abs(m.getSpeed()) == 256 && m.calculateAddedStressCapacity() == (float) k.stress();
                // idling costs a twentieth
                int before = m.energy();
                ticks(level, 10);
                cost &= Math.abs(before - m.energy() - k.use(256) * 0.05 * 10) <= 1.5;
                level.destroyBlock(end, true, player);
                for (BlockPos p : BlockPos.betweenClosed(core.offset(-3, -1, -3), core.offset(3, 2, 3))) gone &= p.getY() == GROUND.getY() || level.getBlockState(p).isAir();
                var items = level.getEntitiesOfClass(ItemEntity.class, new AABB(core).inflate(6), e -> e.getItem().is(Motors.of(k).item().get()));
                gone &= items.size() == 1;
            }
            check.accept(k.id + ": all " + (k.spots.size() + 1) + " blocks in every direction, back to one item", whole && gone);
            check.accept(k.id + ": takes FE on every block and gives none back", whole && plugs);
            check.accept(k.id + ": " + (int) (k.stress() * 256) + " SU at 256 RPM, " + Math.round(k.use(256)) + " FE per tick at full load, a twentieth idling", whole && runs && cost);
        }

        // a large motor on a large pump: finds the shaft by itself and pays for what the pump takes
        clear(level);
        BlockPos pump = GROUND.above().east(4);
        BigPumps.testPlace(PumpKind.LARGE, level, pump, Direction.NORTH);
        player.setYRot(0);
        click(player, level, GROUND.east(1), Direction.UP, new ItemStack(Motors.of(MotorKind.LARGE).item().get()));
        BlockPos core = GROUND.above(2).east(1);
        boolean aims = level.getBlockState(core).getBlock() instanceof MotorBlock && level.getBlockState(core).getValue(MotorBlock.FACING) == Direction.EAST;
        if (aims && level.getBlockEntity(core) instanceof MotorBlockEntity m && level.getBlockEntity(pump) instanceof BigPumpBlockEntity p) {
            m.set(256, true);
            m.receive(1_000_000, false);
            ticks(level, 6);
            float load = m.load();
            int before = m.energy();
            ticks(level, 10);
            int paid = (before - m.energy()) / 10;
            check.accept("motor on pump: lines up with its shaft and drives it, " + Math.round(load * 100) + "% load, " + paid + " FE per tick",
                    Math.abs(p.shaftSpeed()) == 256 && Math.abs(load - 81920 / 98304F) < 0.01 && Math.abs(paid - m.kind.use(256) * load) < 3);
            m.receive(1_000_000, false);
            m.set(-m.target(), true);
            ticks(level, 3);
            check.accept("motor on pump: turns the other way round and still drives it", m.getSpeed() * m.target() != 0 && Math.abs(p.shaftSpeed()) == 256);
            m.receive(1_000_000, false);
            // redstone against any part
            BlockPos far = GROUND.above().west(1).north(2);
            level.setBlock(far, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            ticks(level, 3);
            boolean stops = m.getSpeed() == 0 && p.shaftSpeed() == 0;
            level.setBlock(far, Blocks.AIR.defaultBlockState(), 3);
            m.receive(1_000_000, false);
            ticks(level, 3);
            check.accept("motor on pump: redstone on any part stops it, and it comes back", stops && Math.abs(p.shaftSpeed()) == 256);
            // a supply that is too weak: long runs and pauses, not a flicker
            int switches = 0;
            boolean was = m.running();
            for (int i = 0; i < 400; i++) {
                m.receive(1300, false);
                ticks(level, 1);
                if (m.running() != was) switches++;
                was = m.running();
            }
            check.accept("motor on pump: half the power it needs, switches " + switches + " times in 20 seconds", switches >= 2 && switches <= 14);
            var copy = BlockEntity.loadStatic(core, level.getBlockState(core), m.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
            check.accept("motor on pump: speed and power survive saving", copy instanceof MotorBlockEntity c && c.target() == m.target() && c.energy() == m.energy() && c.running() == m.running());
        } else check.accept("motor on pump: lines up with its shaft", false);

        // TFMG's own cable hub
        clear(level);
        BlockPos at = GROUND.above();
        Motors.testPlace(MotorKind.SMALL, level, at, Direction.EAST);
        String[] blocks = {"tfmg:copper_cable_hub", "tfmg:creative_generator"};
        for (int i = 0; i < 2; i++) level.setBlock(at.west(1 + i), BuiltInRegistries.BLOCK.get(ResourceLocation.parse(blocks[i])).defaultBlockState(), 3);
        StringBuilder is = new StringBuilder();
        for (int i = 1; i <= 2; i++) is.append(BuiltInRegistries.BLOCK.getKey(level.getBlockState(at.west(i)).getBlock()).getPath()).append(level.getBlockEntity(at.west(i)) == null ? " without entity " : " ");
        dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] motor next to {}: power is checked in the screenshot test, where the world ticks", is);
        clear(level);
        player.getInventory().clearContent();
    }

    private MotorSelfTest() {}
}
