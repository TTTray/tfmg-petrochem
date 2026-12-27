package dev.trey.freight.client;

import dev.trey.freight.DockNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Locale;

/** Orders, shipping, contracts, and at a port its shop and who holds it. */
final class DockScreen extends Panel {
    private DockNet.View view;
    private String tab = "SELL";
    private int page;

    private DockScreen(DockNet.View v) { super(Component.empty()); view = v; }

    static void show(DockNet.View v) {
        Minecraft mc = Minecraft.getInstance();
        if (v.open()) mc.setScreen(new DockScreen(v));
        else if (mc.screen instanceof DockScreen s && s.view.at().equals(v.at()) && v.data().getString("Tab").equals(s.tab)) {
            s.view = v;
            s.news();
        }
    }

    /** Screenshot test. */
    static void turn(String to) { if (Minecraft.getInstance().screen instanceof DockScreen s) s.to(to); }

    private void to(String t) {
        tab = t;
        page = 0;
        send("poll", 0, "");
    }

    private CompoundTag d() { return view.data(); }
    private boolean mine() { return d().getBoolean("Mine"); }
    private boolean natural() { return d().getBoolean("Natural"); }
    private boolean claimed() { return !d().getString("Owner").isEmpty(); }
    private String credits() { return d().getString("Credits"); }
    private boolean bank() { return d().getString("Unit").equals("bank"); }
    private String unit() { return bank() ? credits() : nameOf(d().getString("Unit")); }
    /** The tab that is shown is the one the news are about. */
    private boolean here() { return d().getString("Tab").equals(tab); }

    @Override void send(String verb, int n, String s) { PacketDistributor.sendToServer(new DockNet.Act(view.at(), false, tab, verb, n, s)); }

    @Override
    String key() {
        StringBuilder k = new StringBuilder(tab).append(here()).append(mine()).append(claimed()).append(page).append(d().getString("Name"));
        for (String b : new String[]{"Hoppers", "Swap", "Sends", "Open", "Flip", "Selling", "Aboard"}) k.append(d().getBoolean(b));
        for (CompoundTag o : list(d(), "Orders")) k.append(o.getString("Id")).append(o.getInt("Done") == 0);
        for (CompoundTag o : list(d(), "Docks")) k.append(o.getLong("At")).append(o.getBoolean("On"));
        for (String l : new String[]{"Mine_", "Offers"}) for (CompoundTag c : list(d(), l)) k.append(l).append(c.getInt("Id")).append(c.getBoolean("Loaded"));
        for (CompoundTag o : list(d(), "Shop")) k.append(o.getString("Id")).append(o.getInt("Left") > 0 && d().getInt("Has") >= o.getInt("Price"));
        return k.append(d().getInt("Has") >= d().getInt("Cost")).append(d().getInt("Chest") > 0).append(d().getInt("Purse") > 0).toString();
    }

    @Override
    void buttons() {
        tabs(natural() ? new String[][]{{"SELL", "Orders"}, {"WORK", "Contracts"}, {"PORT", claimed() ? "Port and shop" : "Shop"}, {"SHIP", "Shipping"}} : new String[][]{{"SELL", "Orders"}, {"SHIP", "Shipping"}, {"WORK", "Contracts"}}, tab, this::to);
        if (!here() || d().getBoolean("Aboard")) return;
        int foot = y + H - 23;
        switch (tab) {
            case "SELL" -> {
                List<CompoundTag> o = list(d(), "Orders");
                if (mine() && d().getBoolean("Swap")) for (int i = 0; i < o.size(); i++) if (o.get(i).getInt("Done") == 0) { int n = i; String id = o.get(i).getString("Id"); button("Swap", x + W - 42, y + 43 + i * 24, 36, () -> send("swap", n, id)); }
                boolean may = mine() || natural();
                button(d().getBoolean("Selling") ? "Taking it off.." : "Sell from my ship", x + 6, foot, 104, () -> send("sell", 0, "")).active = may && !d().getBoolean("Selling");
                button("Take the pay", x + 113, foot, 84, () -> send("till", 0, "")).active = mine() || natural() && !claimed();
                if (mine()) button(d().getBoolean("Hoppers") ? "Hoppers may take it" : "Hoppers may not take it", x + 200, foot, W - 206, () -> send("hoppers", 0, ""));
            }
            case "SHIP" -> ship(foot);
            case "WORK" -> {
                int at = y + 54;
                for (CompoundTag c : list(d(), "Mine_")) {
                    int id = c.getInt("Id");
                    if (!c.getBoolean("Loaded") && c.getBoolean("Here")) button("Load my ship", x + W - 118, at, 76, () -> send("load", id, ""));
                    button("Drop", x + W - 40, at, 34, () -> send("giveup", id, ""));
                    at += 23;
                    if (at > y + H - 30) return;
                }
                at += 14;
                boolean room = list(d(), "Mine_").size() < d().getInt("Active");
                for (CompoundTag c : list(d(), "Offers")) {
                    if (at > y + H - 24) return;
                    int id = c.getInt("Id");
                    button("Accept", x + W - 52, at, 46, () -> send("accept", id, "")).active = room;
                    at += 23;
                }
            }
            case "PORT" -> {
                List<CompoundTag> l = list(d(), "Shop");
                for (int i = 0; i < l.size(); i++) {
                    int n = i;
                    String seen = l.get(i).getString("Id") + " " + l.get(i).getInt("Price");
                    button("Buy", x + W - 42, y + 53 + i * 20, 36, () -> send("buy", n, seen)).active = l.get(i).getInt("Left") > 0 && d().getInt("Has") >= l.get(i).getInt("Price");
                }
                if (!claimed()) { if (d().getBoolean("Claims")) button("Claim this port", x + 6, foot, 110, () -> send("claim", 0, "")).active = d().getInt("Has") >= d().getInt("Cost"); }
                else if (mine()) {
                    button("Store supplies", x + 6, foot, 92, () -> send("supply", 0, ""));
                    button("Take the earnings", x + 101, foot, 104, () -> send("collect", 0, ""));
                    button("Give it up", x + W - 72, foot, 66, () -> send("release", 0, ""));
                }
            }
            default -> {}
        }
    }

    private static final int ROWS = 4;

    private void ship(int foot) {
        if (!mine()) return;
        boolean sends = d().getBoolean("Sends");
        if (!natural()) {
            EditBox e = field(x + 44, y + 42, 128, d().getString("Name"), 28);
            button("Set", x + 175, y + 42, 28, () -> send("name", 0, e.getValue()));
        }
        button("Show the way", x + 207, y + 42, 74, () -> { send("look", 0, ""); DockRenderer.shown = view.at(); DockRenderer.until = Minecraft.getInstance().level.getGameTime() + 300; onClose(); });
        button("Turn it", x + 284, y + 42, 54, () -> send("flip", 0, ""));
        button(sends ? "Sends goods" : "Fills orders", x + 6, y + 64, 84, () -> send("sends", 0, ""));
        if (!natural()) button(d().getBoolean("Open") ? "Others may send here" : "Only I may send here", x + 93, y + 64, 122, () -> send("open", 0, ""));
        if (sends) {
            button("Set sail", x + 284, y + 64, 54, () -> send("sail", 0, ""));
            List<CompoundTag> l = list(d(), "Docks");
            for (int i = 0; i < ROWS && page + i < l.size(); i++) {
                CompoundTag c = l.get(page + i);
                button(c.getBoolean("On") ? "Goes here" : "Send here", x + W - 66, y + 98 + i * 20, 60, () -> send("to", 0, Long.toString(c.getLong("At")))).active = !c.getBoolean("On");
            }
            if (l.size() > ROWS) {
                button("<", x + W - 104, y + 84, 16, () -> { page = Math.max(0, page - ROWS); rebuildWidgets(); }).active = page > 0;
                button(">", x + W - 86, y + 84, 16, () -> { page += ROWS; rebuildWidgets(); }).active = page + ROWS < l.size();
            }
            if (!bank()) {
                button("Pay in 16", x + 6, foot, 58, () -> send("payin", 16, ""));
                button("All", x + 66, foot, 28, () -> send("payin", 1_000_000, ""));
                button("Back", x + 96, foot, 34, () -> send("payout", 0, "")).active = d().getInt("Purse") > 0;
            }
        }
        button("Take the goods", x + W - 172, foot, 88, () -> send("take", 0, "")).active = d().getInt("Chest") > 0;
        button("Empty the tank", x + W - 82, foot, 76, () -> { if (hasShiftDown()) send("drainaway", 0, ""); }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Shift-click: throws away what is in the tank")));
    }

    // ---- drawn

    @Override
    void paint(GuiGraphics g) {
        text(g, d().getString("Name"), x + 6, y + 5, TEXT, 170);
        String has = String.format(Locale.ROOT, "You have %,d ", d().getInt("Has")) + unit(), who = natural() ? claimed() ? "Held by " + d().getString("Owner") : "" : mine() && d().getString("Owner").equals(Minecraft.getInstance().player.getGameProfile().getName()) ? "" : d().getString("Owner");
        right(g, who.isEmpty() ? has : who + "    " + has, x + W - 6, y + 5, DIM);
        if (d().getBoolean("Aboard")) { text(g, d().getString("State"), x + 8, y + 50, RED); return; }
        if (!here()) return;
        switch (tab) { case "SHIP" -> shipping(g); case "WORK" -> work(g); case "PORT" -> shop(g); default -> orders(g); }
    }

    private void state(GuiGraphics g, int by) { String s = d().getString("State"); text(g, s, x + 8, by, (s.startsWith("A ship") || s.startsWith("The ") || s.startsWith("Ships")) && !s.contains("no room") ? GREEN : AMBER, W - 16); }

    private void orders(GuiGraphics g) {
        List<CompoundTag> l = list(d(), "Orders");
        if (d().getBoolean("Sends")) wrap(g, "This dock sends goods now. Orders wait. Change that under Shipping", x + 8, y + H - 76, AMBER, W - 16);
        else state(g, y + H - 65);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag o = l.get(i);
            int ly = y + 42 + i * 24, amount = o.getInt("Amount"), done = o.getInt("Done"), days = o.getInt("Days");
            boolean fluid = o.getBoolean("Fluid"), big = o.getBoolean("Big");
            text(g, nameOf(o.getString("Id")), x + 8, ly, TEXT, 130);
            text(g, much(done, fluid) + " / " + much(amount, fluid) + (fluid ? " B" : ""), x + 8, ly + 10, DIM);
            right(g, big && done > 0 ? "waits" : days == 0 ? "last day" : days == 1 ? "1 day left" : days + (big ? " days" : " days left"), x + 138, ly + 10, days < 2 ? 0xFFD9A040 : DIM);
            if (big) g.fill(x + 3, ly - 1, x + 5, ly + 21, AMBER);
            bar(g, x + 8, ly + 19, 130, done / (double) amount, GREEN);
            boolean swap = mine() && d().getBoolean("Swap") && done == 0;
            pay(g, o.getString("Pay"), o.getInt("Pays"), credits(), x + 146, big ? ly - 3 : ly + 1, W - 154 - (swap ? 40 : 0), GOLD);
            if (big) text(g, "HUGE ORDER", x + 166, ly + 11, AMBER);
            if (big && over(x + 144, ly, 150, 20)) tip = Component.literal("Paid when all of it is there. Once begun it is never taken back");
        }
        if (l.isEmpty()) text(g, "No orders. New ones come in the morning", x + 8, y + 48, DIM);
        text(g, "On top: distance +" + d().getInt("Far") + "%, full order +" + d().getInt("Bonus") + "%", x + 8, y + H - 51, DIM);
        text(g, "Pay waiting: " + d().getInt("Till") + "     Orders filled: " + d().getLong("Filled") + (d().getInt("Flow") > 0 ? "     " + d().getInt("Flow") + " mB per tick" : ""), x + 8, y + H - 37, GOLD);
    }

    private void shipping(GuiGraphics g) {
        if (!mine()) { text(g, natural() && !claimed() ? "Whoever claims this port can send goods from here" : "Only the owner can send goods from here", x + 8, y + 48, DIM); return; }
        if (!natural()) text(g, "Name", x + 8, y + 47, DIM);
        if (d().getBoolean("Sends")) {
            List<CompoundTag> l = list(d(), "Docks");
            text(g, "Where to", x + 8, y + 88, DIM);
            for (int i = 0; i < ROWS && page + i < l.size(); i++) {
                CompoundTag c = l.get(page + i);
                int ly = y + 103 + i * 20;
                BlockPos p = BlockPos.of(c.getLong("At"));
                text(g, c.getString("Name"), x + 8, ly, c.getBoolean("On") ? GREEN : TEXT, 104);
                if (over(x + 8, ly, 104, 10)) tip = Component.literal(c.getString("Name") + ", " + p.toShortString());
                text(g, String.format(Locale.ROOT, "%,d blocks", c.getInt("Far")), x + 116, ly, DIM);
                text(g, c.getInt("Fee") + " " + unit() + ", " + (c.getInt("Seconds") < 100 ? c.getInt("Seconds") + " s" : c.getInt("Seconds") / 60 + " min"), x + 180, ly, GOLD, W - 250);
            }
            if (l.isEmpty()) wrap(g, "No other dock of this kind takes your goods. Build one, or let a friend open theirs", x + 8, y + 104, DIM, W - 16);
            if (!bank()) text(g, "Paid in for ships: " + d().getInt("Purse"), x + 8, y + H - 37, GOLD);
        } else wrap(g, "Press Fills orders to send goods to another dock in place of selling them", x + 8, y + 90, DIM, W - 16);
        state(g, y + H - 49);
        FluidStack f = FluidStack.parseOptional(Minecraft.getInstance().level.registryAccess(), d().getCompound("Tank"));
        String in = "Arrived: " + (f.isEmpty() ? "" : much(f.getAmount(), true) + " B " + f.getHoverName().getString() + ", ") + d().getInt("Chest") + " items";
        if (d().getLong("Coming") > 0) in += "     On the way: " + d().getLong("Coming") + ", next in " + d().getInt("Soonest") + " s";
        right(g, in, x + W - 8, y + H - 37, DIM);
    }

    private void line(GuiGraphics g, CompoundTag c, int ly, boolean mine) {
        BlockPos p = BlockPos.of(c.getLong("To"));
        String s = c.getInt("Crates") + " crates of " + c.getString("Goods") + (c.getInt("Delivered") > 0 ? ", " + c.getInt("Delivered") + " there" : "");
        int w = mine ? 126 : 158;
        text(g, s, x + 8, ly, TEXT, w);
        text(g, (mine && !c.getBoolean("Loaded") ? "from " + c.getString("FromName") + " " : "") + "to " + c.getString("ToName") + ", " + p.getX() + " " + p.getZ(), x + 8, ly + 10, mine && c.getBoolean("Loaded") ? GREEN : DIM, w);
        if (over(x + 8, ly, w, 20)) tip = Component.literal(s + (c.getBoolean("Loaded") ? ", loaded, " : ", from " + c.getString("FromName") + ", ") + "for " + c.getString("ToName") + " at " + p.toShortString() + ". " + c.getInt("Far") + " blocks, days left: " + c.getInt("Days"));
        pay(g, c.getString("Pay"), (int) Math.round(c.getDouble("Pays")), credits(), x + w + 14, ly + 1, mine ? c.getBoolean("Here") && !c.getBoolean("Loaded") ? 78 : 150 : 112, GOLD);
    }

    private void work(GuiGraphics g) {
        List<CompoundTag> mine = list(d(), "Mine_"), offers = list(d(), "Offers");
        text(g, "Yours (" + mine.size() + " of " + d().getInt("Active") + ")", x + 8, y + 43, AMBER);
        if (mine.isEmpty()) text(g, "Accept one, load your ship, sail or fly it there", x + 96, y + 43, DIM, W - 104);
        int at = y + 54;
        for (CompoundTag c : mine) { line(g, c, at, true); at += 23; if (at > y + H - 30) return; }
        text(g, "Offered here today", x + 8, at + 2, AMBER);
        at += 14;
        for (CompoundTag c : offers) { if (at > y + H - 24) return; line(g, c, at, false); at += 23; }
        if (offers.isEmpty()) wrap(g, "None. A contract goes to another dock at least " + d().getInt("Nearest") + " blocks away: one of yours, one that is open to others, or a port you have been to. New ones come every morning.", x + 8, at + 2, DIM, W - 16);
        else if (at < y + H - 36) wrap(g, "The dock puts the crates into vaults or shipping containers on a ship or train that lies still here. The other dock takes them out.", x + 8, at + 2, DIM, W - 16);
    }

    private void shop(GuiGraphics g) {
        text(g, "For sale today", x + 8, y + 43, AMBER);
        List<CompoundTag> l = list(d(), "Shop");
        for (int i = 0; i < l.size(); i++) {
            CompoundTag c = l.get(i);
            int ly = y + 54 + i * 20;
            pay(g, c.getString("Id"), c.getInt("Lot"), "", x + 8, ly, 150, c.getInt("Left") > 0 ? TEXT : DIM);
            text(g, c.getInt("Left") > 0 ? "for " + c.getInt("Price") + " " + unit() : "sold out", x + 164, ly + 5, GOLD, 90);
            right(g, c.getInt("Left") + " left", x + W - 48, ly + 5, DIM);
        }
        int at = y + 142;
        if (!claimed()) {
            if (!d().getBoolean("Claims")) return;
            for (String s : new String[]{"Nobody holds this port. For " + String.format(Locale.ROOT, "%,d ", d().getInt("Cost")) + unit() + " it is yours:", "it earns you something every day, and " + d().getInt("Cut") + "% of what others", "make and spend here, as long as it has supplies (" + d().getInt("PerDay") + " a day)."}) { text(g, s, x + 8, at, DIM); at += 11; }
            return;
        }
        if (!mine()) { text(g, d().getString("Owner") + " holds this port", x + 8, at, DIM); return; }
        int has = d().getInt("Supplies"), per = d().getInt("PerDay");
        text(g, "Supplies: " + has + " of " + d().getInt("Most") + (per > 0 ? ", enough for " + has / per + " days" : ""), x + 8, at, has < per ? RED : TEXT);
        bar(g, x + 8, at + 10, 200, has / (double) Math.max(1, d().getInt("Most")), has < per ? RED : GREEN);
        text(g, "Bread, baked potatoes, dried kelp, coal, charcoal, torches, planks", x + 8, at + 16, DIM, W - 16);
        text(g, String.format(Locale.ROOT, "Earned so far: %.1f points, and %d more every day", d().getDouble("Earned"), d().getInt("Income")), x + 8, at + 32, GOLD);
    }
}
