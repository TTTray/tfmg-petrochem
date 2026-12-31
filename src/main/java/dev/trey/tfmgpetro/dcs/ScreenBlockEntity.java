package dev.trey.tfmgpetro.dcs;

import dev.trey.tfmgpetro.GoggleText;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** The computer, a desk or an LCD panel. Of a wall only the upper left panel shows and knows anything. */
public class ScreenBlockEntity extends BlockEntity implements com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation {
    @Override public boolean addToGoggleTooltip(java.util.List<net.minecraft.network.chat.Component> t, boolean sneak) {
        var screen = main();
        if (screen == null) return false;
        GoggleText.line(t, getBlockState().getBlock().getName());
        if (screen.code == 0) GoggleText.line(t, Component.translatable("tfmgpetro.goggles.link"));
        else {
            GoggleText.line(t, Component.translatable(screen.view.getInt("Alarm") > 0 ? "tfmgpetro.goggles.alarm" : screen.view.isEmpty() ? "tfmgpetro.goggles.wait" : "tfmgpetro.goggles.watch"));
            if (GoggleText.all(sneak)) {
                GoggleText.line(t, Component.literal(screen.view.getString("Name")));
                GoggleText.line(t, Component.translatable("tfmgpetro.dcs.code", screen.code));
            } else GoggleText.more(t);
        }
        return true;
    }

    static final int WIDEST = 12, HIGHEST = 8;
    /** Plant, trends, alarms, overview. */
    static final int PAGES = 4;
    private int code, page;
    /** Size of the wall; 0 for the panels that belong to another one. */
    private int w = 1, h = 1;
    private BlockPos main = worldPosition;
    /** What the wall shows, on the client. */
    public CompoundTag view = new CompoundTag();
    /** The picture of it, kept by the renderer until something on it is different. */
    public Object picture;

    public ScreenBlockEntity(BlockPos p, BlockState s) { super(Dcs.SCREEN.get(), p, s); }

    public int code() { return code; }
    public int page() { return page; }
    public int wide() { return w; }
    public int high() { return h; }
    public boolean desk() { return getBlockState().getBlock() instanceof ScreenBlock b && b.desk; }

    @Nullable
    ScreenBlockEntity main() { return main.equals(worldPosition) ? this : level != null && level.isLoaded(main) && level.getBlockEntity(main) instanceof ScreenBlockEntity m ? m : null; }

    @Nullable
    Plant plant() { return level == null || level.getServer() == null ? null : Dcs.of(level.getServer()).plant(code); }

    /** Ponder scenes only: a page of a plant, and the size of the wall it is on (0 for the other panels). */
    public void show(CompoundTag view, int page, int w, int h) {
        this.view = view;
        this.page = page;
        this.w = w;
        this.h = h;
    }

    void join(int code) {
        this.code = code;
        view = new CompoundTag();
        changed();
    }

    void turn() {
        page = (page + 1) % PAGES;
        view = new CompoundTag();
        tellNow();
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    void tick() {
        if (code != 0 && w > 0 && (level.getGameTime() + worldPosition.hashCode()) % 20 == 0) tellNow();
    }

    /** Only when somebody could see it, and only when something is different. */
    void tellNow() {
        if (level.getNearestPlayer(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), 64, null) == null) return;
        Plant p = plant();
        CompoundTag now = p == null ? new CompoundTag() : DcsNet.view(p, page, false);
        if (now.equals(view)) return;
        view = now;
        changed();
    }

    /** Panels next to each other that make up a full rectangle become one screen; otherwise every one stands alone. */
    static void join(Level level, BlockPos from, BlockState s) {
        Direction f = s.getValue(ScreenBlock.FACING), right = f.getCounterClockWise();
        Set<BlockPos> all = new HashSet<>(Set.of(from.immutable()));
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(all);
        while (!todo.isEmpty() && all.size() <= WIDEST * HIGHEST * 2) {
            BlockPos p = todo.poll();
            for (Direction d : new Direction[]{Direction.UP, Direction.DOWN, right, right.getOpposite()}) {
                BlockPos q = p.relative(d);
                if (!level.isLoaded(q)) continue;
                BlockState o = level.getBlockState(q);
                if (o.is(s.getBlock()) && o.getValue(ScreenBlock.FACING) == f && all.add(q)) todo.add(q);
            }
        }
        int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y0 = x0, y1 = x1;
        for (BlockPos p : all) {
            int x = p.getX() * right.getStepX() + p.getZ() * right.getStepZ();
            x0 = Math.min(x0, x);
            x1 = Math.max(x1, x);
            y0 = Math.min(y0, p.getY());
            y1 = Math.max(y1, p.getY());
        }
        int w = x1 - x0 + 1, h = y1 - y0 + 1;
        boolean full = w * h == all.size() && w <= WIDEST && h <= HIGHEST;
        BlockPos first = from;
        int code = 0, page = 0;
        for (BlockPos p : all) {
            if (p.getX() * right.getStepX() + p.getZ() * right.getStepZ() == x0 && p.getY() == y1) first = p;
            if (level.getBlockEntity(p) instanceof ScreenBlockEntity b && b.code != 0 && (code == 0 || b.w > 0)) {
                code = b.code;
                page = b.page;
            }
        }
        for (BlockPos p : all) if (level.getBlockEntity(p) instanceof ScreenBlockEntity b) {
            b.main = full ? first : p;
            b.w = !full ? 1 : p.equals(first) ? w : 0;
            b.h = !full ? 1 : p.equals(first) ? h : 0;
            if (code != 0) b.code = code;
            b.page = page;
            b.view = new CompoundTag();
            b.changed();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.saveAdditional(tag, r);
        tag.putInt("Code", code);
        tag.putInt("Page", page);
        tag.putInt("W", w);
        tag.putInt("H", h);
        // Beside its own place, so a moved wall still fits together.
        tag.putLong("Main", main.subtract(worldPosition).asLong());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.loadAdditional(tag, r);
        code = tag.getInt("Code");
        page = Math.clamp(tag.getInt("Page"), 0, PAGES - 1);
        w = Math.clamp(tag.getInt("W"), 0, WIDEST);
        h = Math.clamp(tag.getInt("H"), 0, HIGHEST);
        main = worldPosition.offset(BlockPos.of(tag.getLong("Main")));
        if (tag.contains("View")) view = tag.getCompound("View");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider r) {
        CompoundTag t = saveWithoutMetadata(r);
        t.put("View", view);
        return t;
    }

    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
