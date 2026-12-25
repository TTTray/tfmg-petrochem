package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.trade.TradePanel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Buying at a metering valve, and the orders of an export dock. */
final class TradeScreen extends Screen {
    private static final int TEXT = 0xFFE8EDF0, DIM = 0xFF8A989F, GOLD = 0xFFF2C21A, GREEN = 0xFF56D678;
    private TradePanel.View view;
    /** The dock has more to say. */
    private int W = 260;
    private int age, x, y, h, mouseX, mouseY;
    private Component tip;
    /** What the buttons depend on. */
    private String made = "";

    private TradeScreen(TradePanel.View v) {
        super(Component.translatable("block.tfmgpetro." + (v.dock() ? "export_dock" : "metering_valve")));
        view = v;
        if (v.dock()) W = 330;
    }

    static void show(TradePanel.View v) {
        Minecraft mc = Minecraft.getInstance();
        if (v.open()) mc.setScreen(new TradeScreen(v));
        else if (mc.screen instanceof TradeScreen s && s.view.at().equals(v.at())) {
            s.view = v;
            if (!s.key().equals(s.made)) s.rebuildWidgets();
        }
    }

    private CompoundTag d() { return view.data(); }
    private boolean mine() { return d().getBoolean("Mine"); }
    private ListTag orders() { return d().getList("Orders", Tag.TAG_COMPOUND); }
    private ItemStack stack(String key) { return ItemStack.parseOptional(Minecraft.getInstance().level.registryAccess(), d().getCompound(key)); }
    private boolean selling() { return d().getBoolean("Selling"); }
    private String key() { return mine() + " " + selling() + d().getBoolean("Stopped") + d().getBoolean("Hoppers") + d().getBoolean("Held") + d().getBoolean("Swap") + orders().size() + (d().getLong("Open") > 0) + d().getBoolean("Yours") + d().getInt("Lot") + d().get("Price"); }

    private void send(String verb, int n) { PacketDistributor.sendToServer(new TradePanel.Act(view.at(), verb, n)); }
    private Button button(String s, int bx, int by, int w, Runnable r) { return addRenderableWidget(Button.builder(Component.literal(s), b -> r.run()).bounds(bx, by, w, 18).build()); }

    /** Buckets, with a point if need be. */
    private void buckets(int bx, int by) {
        EditBox e = addRenderableWidget(new EditBox(font, bx, by + 1, 52, 16, Component.literal("buckets")));
        e.setMaxLength(7);
        e.setFilter(s -> s.matches("[0-9]*[.,]?[0-9]*"));
        int mb = d().getInt("Lot");
        e.setValue(mb % 1000 == 0 ? mb / 1000 + "" : new java.math.BigDecimal(mb).movePointLeft(3).stripTrailingZeros().toPlainString());
        button("Set", bx + 56, by, 30, () -> {
            String s = e.getValue().replace(',', '.');
            if (!s.isEmpty() && !s.equals(".")) send("lot", (int) Math.clamp(Math.round(Double.parseDouble(s) * 1000), 1, 1_000_000));
        });
    }

    private void field(String label, int bx, int by, int value, int most, String verb) {
        EditBox e = addRenderableWidget(new EditBox(font, bx, by + 1, 52, 16, Component.literal(label)));
        e.setMaxLength(7);
        e.setFilter(s -> s.matches("[0-9]*"));
        e.setValue(Integer.toString(value));
        button("Set", bx + 56, by, 30, () -> { if (!e.getValue().isEmpty()) send(verb, Math.clamp(Long.parseLong(e.getValue()), 1, most)); });
    }

    @Override
    protected void init() {
        made = key();
        h = view.dock() ? 92 + Math.max(1, orders().size()) * 24 : !selling() ? 112 : mine() ? 212 : 112;
        x = (width - W) / 2;
        y = (height - h) / 2;
        int foot = y + h - 24;
        if (view.dock()) {
            if (!mine()) return;
            for (int i = 0; i < orders().size(); i++) {
                int n = i;
                if (d().getBoolean("Swap") && orders().getCompound(i).getInt("Done") == 0) button("Swap", x + W - 44, y + 25 + i * 24, 36, () -> send("swap", n));
            }
            till(foot);
            return;
        }
        int at = y + 62;
        if (!selling()) {
            boolean runs = d().getLong("Open") > 0;
            buckets(x + 78, y + 38);
            button(runs ? "Stop this batch" : "Run one now", x + 168, y + 38, 84, () -> send(runs ? "cancel" : "run", 0)).active = runs || !d().getBoolean("Stopped");
            button(d().getBoolean("Stopped") ? "Closed" : "Open", x + 8, foot, 92, () -> send("stop", 0));
            button("Sell it for money", x + 104, foot, 148, () -> send("selling", 0)).active = !runs;
            return;
        }
        boolean open = d().getLong("Open") > 0, may = !open || d().getBoolean("Yours") || d().getString("Buyer").isEmpty();
        button("Buy 1", x + 8, at, 46, () -> send("buy", 1)).active = may;
        button("Buy 10", x + 58, at, 50, () -> send("buy", 10)).active = may;
        button("All I have", x + 112, at, 62, () -> send("buy", 1000)).active = may;
        button("Money back", x + 178, at, 74, () -> send("refund", 0)).active = open && (mine() || d().getBoolean("Yours"));
        if (!mine()) return;
        buckets(x + 78, y + 100);
        field("price", x + 78, y + 122, stack("Price").getCount(), 99, "count");
        button("Use what I hold", x + 168, y + 122, 84, () -> send("price", 0));
        button(d().getBoolean("Held") ? "Closed" : "Open", x + 168, y + 100, 84, () -> send("stop", 0));
        till(foot - 22);
        button("Stop selling, use redstone", x + 8, foot, 244, () -> send("selling", 0)).active = !open;
    }

    private void till(int at) {
        button(view.dock() ? "Take it all" : "Take the money", x + 8, at, 92, () -> send("till", 0));
        button(d().getBoolean("Hoppers") ? "Hoppers may empty it" : "Hoppers may not empty it", x + 104, at, W - 112, () -> send("hoppers", 0));
    }

    @Override public void tick() { if (++age % 10 == 0) send("poll", 0); }
    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fill(x, y, x + W, y + h, 0xE0202226);
        g.renderOutline(x, y, W, h, 0xFF6B7075);
        g.fill(x + 1, y + 1, x + W - 1, y + 18, 0xFF33373C);
    }

    private static Component fluid(String id) { return new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse(id)), 1).getHoverName(); }
    private static String much(int n, boolean fluid) { return fluid ? n % 1000 == 0 || n >= 1_000_000 ? String.format(java.util.Locale.ROOT, "%,d", n / 1000) : String.format(java.util.Locale.ROOT, "%.1f", n / 1000.0) : Integer.toString(n); }
    private String cut(String s, int w) { return font.width(s) <= w ? s : font.plainSubstrByWidth(s, w - 6) + ".."; }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        g.drawString(font, title, x + 6, y + 5, TEXT, false);
        String who = view.dock() || selling() ? d().getString("Owner") : "";
        g.drawString(font, who, x + W - 6 - font.width(who), y + 5, DIM, false);
        mouseX = mx;
        mouseY = my;
        tip = null;
        if (view.dock()) dock(g); else meter(g);
        if (tip != null) g.renderTooltip(font, tip, mx, my);
    }

    private void batch(GuiGraphics g, String what) {
        g.drawString(font, cut(MeterRenderer.amount(d().getInt("Lot")) + " of " + what + " per redstone pulse", W - 12), x + 8, y + 25, TEXT, false);
        g.drawString(font, "Buckets", x + 8, y + 43, DIM, false);
        long open = d().getLong("Open");
        g.drawString(font, d().getBoolean("Stopped") ? "Closed, pulses do nothing" : open > 0 ? MeterRenderer.amount(open) + " to go, " + d().getInt("Flow") + " mB per tick" : "Ready for the next pulse", x + 8, y + 62, open > 0 ? GREEN : DIM, false);
        g.drawString(font, "Let through so far: " + MeterRenderer.amount(d().getLong("Sold")), x + 8, y + 74, DIM, false);
    }

    private void meter(GuiGraphics g) {
        ItemStack price = stack("Price");
        String what = d().contains("Fluid") ? fluid(d().getString("Fluid")).getString() : selling() ? "nothing in the pipe yet" : "what comes in";
        if (!selling()) { batch(g, what); return; }
        g.drawString(font, cut(MeterRenderer.amount(d().getInt("Lot")) + " of " + what, W - 12), x + 8, y + 25, TEXT, false);
        g.drawString(font, "for", x + 8, y + 42, DIM, false);
        g.renderItem(price, x + 26, y + 37);
        g.renderItemDecorations(font, price, x + 26, y + 37);
        g.drawString(font, cut(price.getCount() + " " + price.getHoverName().getString() + ", you have " + d().getInt("Has"), W - 56), x + 48, y + 42, GOLD, false);
        long open = d().getLong("Open");
        String s = d().getBoolean("Held") ? "Closed" : open > 0 ? MeterRenderer.amount(open) + " to go" + (d().getString("Buyer").isEmpty() ? "" : " for " + d().getString("Buyer")) + ", " + d().getInt("Flow") + " mB per tick" : "Shut until somebody pays";
        g.drawString(font, s, x + 8, y + 86, open > 0 ? GREEN : DIM, false);
        if (!mine()) return;
        g.drawString(font, "Buckets", x + 8, y + 105, DIM, false);
        g.drawString(font, "Price", x + 8, y + 127, DIM, false);
        g.drawString(font, "In the till: " + d().getInt("Till") + "     Sold so far: " + MeterRenderer.amount(d().getLong("Sold")), x + 8, y + 149, GOLD, false);
    }

    private void dock(GuiGraphics g) {
        for (int i = 0; i < orders().size(); i++) {
            CompoundTag o = orders().getCompound(i);
            int ly = y + 24 + i * 24, amount = o.getInt("Amount"), done = o.getInt("Done"), days = o.getInt("Days");
            boolean fluid = o.getBoolean("Fluid");
            String name = fluid ? fluid(o.getString("Id")).getString() : BuiltInRegistries.ITEM.get(ResourceLocation.parse(o.getString("Id"))).getDescription().getString();
            g.drawString(font, cut(name, 128), x + 8, ly, TEXT, false);
            String n = much(done, fluid) + " / " + much(amount, fluid) + (fluid ? " B" : "");
            g.drawString(font, n, x + 8, ly + 10, DIM, false);
            boolean big = o.getBoolean("Big");
            String t = big && done > 0 ? "waits" : days == 0 ? "last day" : days == 1 ? "1 day left" : days + (big ? " days" : " days left");
            g.drawString(font, t, x + 138 - font.width(t), ly + 10, days < 2 ? 0xFFD9A040 : DIM, false);
            if (big) g.fill(x + 3, ly - 2, x + 5, ly + 21, 0xFFE08A3C);
            g.fill(x + 8, ly + 19, x + 138, ly + 21, 0xFF14181B);
            g.fill(x + 8, ly + 19, x + 8 + (int) (130L * done / amount), ly + 21, GREEN);
            ItemStack pay = ItemStack.parseOptional(Minecraft.getInstance().level.registryAccess(), o.getCompound("Reward"));
            g.renderItem(pay, x + 146, ly + 1);
            boolean swap = mine() && d().getBoolean("Swap") && done == 0;
            String gives = o.getInt("Pays") + " " + pay.getHoverName().getString();
            g.drawString(font, cut(gives, W - 166 - (swap ? 48 : 8)), x + 166, big ? ly + 1 : ly + 6, GOLD, false);
            if (big) g.drawString(font, "HUGE ORDER", x + 166, ly + 11, 0xFFE08A3C, false);
            if (mouseX >= x + 144 && mouseX < x + W - (swap ? 46 : 6) && mouseY >= ly && mouseY < ly + 20) tip = Component.literal(gives + (big ? ", paid when all of it is there. Once begun it is never taken back" : ""));
        }
        if (orders().isEmpty()) g.drawString(font, "No orders. New ones come in the morning", x + 8, y + 28, DIM, false);
        int at = y + h - 60;
        g.drawString(font, "On top: distance +" + d().getInt("Far") + "%, full order +" + d().getInt("Bonus") + "%", x + 8, at, DIM, false);
        g.drawString(font, (mine() ? "In the till: " + d().getInt("Till") + "     " : "") + "Orders filled: " + d().getLong("Filled") + (d().getInt("Flow") > 0 ? "     " + d().getInt("Flow") + " mB per tick" : ""), x + 8, at + 14, GOLD, false);
    }
}
