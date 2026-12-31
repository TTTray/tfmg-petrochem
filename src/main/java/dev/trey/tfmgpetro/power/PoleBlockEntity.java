package dev.trey.tfmgpetro.power;

import dev.trey.tfmgpetro.duct.DuctNet;
import dev.trey.tfmgpetro.duct.Ducts;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/** Where its wires go; the lamp on it is all of {@link PostBlockEntity}, fed out of the line. */
public class PoleBlockEntity extends PostBlockEntity {
    private final List<BlockPos> to = new ArrayList<>();
    /** It went aboard a ship or came out of a schematic: what is not there now does not come any more. */
    private boolean moved;
    private double[] told = new double[4];

    public PoleBlockEntity(BlockPos p, BlockState s) { super(Ducts.POLE_ENTITY.get(), p, s); }

    private boolean lamp() { return getBlockState().getValue(PoleBlock.LAMP); }
    public List<BlockPos> wires() { return to; }

    boolean link(PoleBlockEntity o) {
        if (o == this || to.contains(o.worldPosition) || to.size() >= Strung.MOST || o.to.size() >= Strung.MOST) return false;
        to.add(o.worldPosition);
        o.to.add(worldPosition);
        BlockPos d = o.worldPosition.subtract(worldPosition);
        net.minecraft.core.Direction along = net.minecraft.core.Direction.getNearest(d.getX(), 0, d.getZ());
        if (along.getAxis().isHorizontal()) for (PoleBlockEntity b : new PoleBlockEntity[]{this, o}) if (b.to.size() == 1) b.turn(along);
        for (PoleBlockEntity b : new PoleBlockEntity[]{this, o}) { b.setChanged(); b.sendData(); DuctNet.touch(level, b.worldPosition); }
        return true;
    }

    /** The crossarm goes across the first wire; a lamp keeps its side then. */
    private void turn(net.minecraft.core.Direction d) {
        if (lamp() || getBlockState().getValue(PoleBlock.FACING).getAxis() == d.getAxis()) return;
        for (int i = 0; i <= 5; i++) {
            BlockState s = level.getBlockState(worldPosition.above(i));
            if (s.getBlock() instanceof PoleBlock) level.setBlock(worldPosition.above(i), s.setValue(PoleBlock.FACING, d), 2 | 16);
        }
    }

    /** For the tutorial: only what is drawn. */
    public void show(BlockPos... at) { to.clear(); to.addAll(List.of(at)); }

    void unlink(PoleBlockEntity o) {
        for (PoleBlockEntity b : new PoleBlockEntity[]{this, o}) { DuctNet.touch(level, b.worldPosition); b.to.remove(b == this ? o.worldPosition : worldPosition); b.setChanged(); b.sendData(); }
    }

    /** All wires off. @return how many cables that gives back */
    int cut() {
        if (to.isEmpty()) return 0;
        int back = 0;
        DuctNet.touch(level, worldPosition);
        for (BlockPos q : to) { back += Strung.cables(worldPosition, q); if (level.isLoaded(q) && level.getBlockEntity(q) instanceof PoleBlockEntity o) { o.to.remove(worldPosition); o.setChanged(); o.sendData(); DuctNet.touch(level, q); } }
        to.clear();
        setChanged();
        sendData();
        return back;
    }

    @Override
    void second(ServerLevel l) {
        // One whose other end is gone.
        if (to.removeIf(q -> l.isLoaded(q) ? !(l.getBlockEntity(q) instanceof PoleBlockEntity) : moved)) { DuctNet.touch(l, worldPosition); sendData(); }
        if (moved) { moved = false; setChanged(); }
        DuctNet n = DuctNet.at(l, worldPosition);
        if (n != null) told = new double[]{n.volts(), DuctNet.watts(n.flow()), n.lacks() ? 1 : 0, n.size() - n.poles() > 0 ? 1 : 0};
        if (!lamp()) { if (dev.trey.tfmgpetro.Near.anybody(l, worldPosition) && l.getGameTime() % 60 < 20) sendData(); return; }
        if (n != null) for (int i = 0; i < 20; i++) { int w = put(uses() * 25, true); if (w <= 0) break; int got = (int) n.take(w); if (got <= 0) break; put(got, false); } // full after a quarter of a minute
        super.second(l);
    }

    /** The lamp comes off. */
    void unlit() { end(); set(false, false); }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        if (lamp() && dev.trey.tfmgpetro.GoggleText.all(sneaking)) super.addToGoggleTooltip(t, sneaking); else t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        t.add(Component.literal("    ").append(Component.literal(DuctNet.show(told[0], "V") + "   " + DuctNet.show(told[1], "W")).withStyle(told[2] > 0 ? ChatFormatting.YELLOW : ChatFormatting.AQUA)));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) {
            if (to.isEmpty()) dev.trey.tfmgpetro.GoggleText.line(t, Component.translatable("tfmgpetro.goggles.pole"));
            dev.trey.tfmgpetro.GoggleText.compact(t);
            return true;
        }
        boolean high = ((PoleBlock) getBlockState().getBlock()).high;
        if (to.isEmpty()) for (String k : new String[]{"wire1", "wire2"}) t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.pole." + k).withStyle(ChatFormatting.GRAY)));
        else t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.string.count", to.size(), Strung.MOST).withStyle(ChatFormatting.GRAY)));
        if (told[3] == 0) t.add(Component.literal("    ").append(Component.translatable(high ? "tfmgpetro.pole.duct" : "tfmgpetro.pole.tray").withStyle(ChatFormatting.GRAY)));
        return true;
    }

    @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        t.putLongArray("To", to.stream().mapToLong(q -> q.subtract(worldPosition).asLong()).toArray());
        if (!client) { t.putLong("At", worldPosition.asLong()); t.putBoolean("Moved", moved); }
        if (client) for (int i = 0; i < 4; i++) t.putDouble("T" + i, told[i]);
    }
    @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.read(t, r, client);
        to.clear();
        for (long q : t.getLongArray("To")) to.add(worldPosition.offset(BlockPos.of(q)));
        if (!client) moved = t.getBoolean("Moved") || t.contains("At") && t.getLong("At") != worldPosition.asLong();
        if (client) for (int i = 0; i < 4; i++) told[i] = t.getDouble("T" + i);
    }
}
