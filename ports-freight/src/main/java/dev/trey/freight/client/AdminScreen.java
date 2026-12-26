package dev.trey.freight.client;

import dev.trey.freight.DockNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/** /freight admin: the config without leaving the game. */
final class AdminScreen extends Panel {
    private static final int ROWS = 7;
    private DockNet.View view;
    private String tab = "RULES";
    private int page;

    private AdminScreen(DockNet.View v) { super(Component.literal("Ports & Freight")); view = v; }

    static void show(DockNet.View v) {
        Minecraft mc = Minecraft.getInstance();
        if (v.open()) mc.setScreen(new AdminScreen(v));
        else if (mc.screen instanceof AdminScreen s && v.data().getString("Tab").equals(s.tab)) {
            s.view = v;
            s.news();
        }
    }

    /** Screenshot test. */
    static void turn(String to) { if (Minecraft.getInstance().screen instanceof AdminScreen s) s.to(to); }

    private void to(String t) {
        tab = t;
        page = 0;
        send("poll", 0, "");
    }

    private List<String> rows() { return view.data().getList("Rows", 8).stream().map(net.minecraft.nbt.Tag::getAsString).toList(); }
    private boolean here() { return view.data().getString("Tab").equals(tab); }
    @Override String key() { return tab + page + here() + rows(); }
    @Override void send(String verb, int n, String s) { PacketDistributor.sendToServer(new DockNet.Act(view.at(), true, tab, verb, n, s)); }

    /** The id of what is in the hand, or of the fluid in it. */
    private static String held() {
        ItemStack s = Minecraft.getInstance().player.getMainHandItem();
        return FluidUtil.getFluidContained(s).map(f -> BuiltInRegistries.FLUID.getKey(f.getFluid()).toString()).orElse(s.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
    }

    @Override
    void buttons() {
        tabs(new String[][]{{"RULES", "Rules"}, {"PRICES", "Orders"}, {"REWARDS", "Rewards"}, {"STOCK", "Shop"}}, tab, this::to);
        if (!here()) return;
        List<String> l = rows();
        boolean rules = tab.equals("RULES");
        int foot = y + H - 23;
        if (page >= l.size()) page = 0;
        for (int i = 0; i < ROWS && page + i < l.size(); i++) {
            int ly = y + 42 + i * 21;
            if (rules) {
                String[] r = l.get(page + i).split("\n", 4);
                switch (r[2]) {
                    case "b" -> button(r[3].equals("true") ? "Yes" : "No", x + 196, ly, 60, () -> send("set", 0, r[0] + "=" + !Boolean.parseBoolean(r[3])));
                    case "e" -> { for (String[] m : new String[][]{{"GOODS", "Rare goods"}, {"ITEM", "A coin"}, {"BANK", "Accounts"}}) button(m[1], x + (m[0].equals("GOODS") ? 146 : m[0].equals("ITEM") ? 212 : 274), ly, 62, () -> send("set", 0, r[0] + "=" + m[0])).active = !r[3].equals(m[0]); }
                    default -> {
                        EditBox e = field(x + 196, ly, r[2].equals("s") ? 112 : 70, r[3], 80);
                        button("Set", x + W - 34, ly, 28, () -> send("set", 0, r[0] + "=" + e.getValue()));
                        if (r[0].equals("currency") || r[0].equals("feeItem")) button("Held", x + 162, ly, 31, () -> { if (!held().isEmpty()) send("set", 0, r[0] + "=" + held()); });
                    }
                }
            } else {
                String[] r = l.get(page + i).split("=");
                EditBox e = field(x + 226, ly, 46, r[r.length - 1].strip(), 10);
                button("Set", x + 275, ly, 28, () -> send("put", 0, tab + ":" + r[0].strip() + "=" + e.getValue()));
                button("X", x + W - 38, ly, 18, () -> send("del", 0, tab + ":" + r[0].strip()));
            }
        }
        button("<", x + 6, foot, 20, () -> { page = Math.max(0, page - ROWS); rebuildWidgets(); }).active = page > 0;
        button(">", x + 28, foot, 20, () -> { page += ROWS; rebuildWidgets(); }).active = page + ROWS < l.size();
        if (!rules) {
            EditBox e = field(x + 208, foot, 40, "1", 10);
            button("Add what I hold", x + W - 93, foot, 88, () -> { if (!held().isEmpty()) send("put", 0, tab + ":" + held() + "=" + e.getValue()); });
        }
    }

    @Override
    void paint(GuiGraphics g) {
        text(g, title.getString(), x + 6, y + 5, TEXT);
        if (!here()) return;
        List<String> l = rows();
        boolean rules = tab.equals("RULES");
        right(g, "Saved in portsfreight-common.toml", x + W - 6, y + 5, DIM);
        for (int i = 0; i < ROWS && page + i < l.size(); i++) {
            int ly = y + 42 + i * 21;
            if (rules) { text(g, l.get(page + i).split("\n", 4)[1], x + 8, ly + 5, TEXT, l.get(page + i).startsWith("currency") || l.get(page + i).startsWith("feeItem") ? 150 : 186); continue; }
            String id = l.get(page + i).split("=")[0].strip();
            boolean there = !fluid(id).isEmpty() || !item(id).isEmpty();
            if (!item(id).isEmpty()) g.renderItem(item(id), x + 8, ly);
            else if (there) { var b = net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions.of(fluid(id).getFluid()); int c = b.getTintColor(); g.blit(x + 8, ly, 0, 16, 16, minecraft.getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS).apply(b.getStillTexture()), (c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, 1); }
            text(g, there ? nameOf(id) : id + " (not here)", x + 28, ly + 5, there ? TEXT : DIM, 190);
        }
        text(g, (l.isEmpty() ? 0 : page / ROWS + 1) + " / " + (l.size() + ROWS - 1) / ROWS, x + 54, y + H - 18, DIM);
        if (!rules) right(g, tab.equals("PRICES") ? "Points, one or a bucket:" : "Points for one:", x + 204, y + H - 18, DIM);
        if (!rules && over(x + 86, y + H - 24, 120, 18)) tip = Component.literal("Everything is worth points. An order is worth so many points and pays in things worth as much.");
    }
}
