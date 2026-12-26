package dev.trey.freight;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Changes the config from inside the game. What is set here is written to the file at once. */
public final class Admin {
    private record Rule(String text, ModConfigSpec.ConfigValue<?> value) {}

    private static final Map<String, Rule> RULES = new LinkedHashMap<>();
    private static final Map<String, ModConfigSpec.ConfigValue<List<? extends String>>> LISTS = Map.of("PRICES", Config.PRICES, "REWARDS", Config.REWARDS, "STOCK", Config.STOCK);

    static {
        RULES.put("mode", new Rule("Money", Config.MODE));
        RULES.put("currency", new Rule("ITEM: the coin", Config.CURRENCY));
        RULES.put("feeItem", new Rule("GOODS: what fees cost", Config.FEE_ITEM));
        RULES.put("bankName", new Rule("BANK: name of the money", Config.CREDITS));
        RULES.put("bankStart", new Rule("BANK: a new account has", Config.START));
        RULES.put("worth", new Rule("Points one of it is worth", Config.WORTH));
        RULES.put("orders", new Rule("Orders open per player", Config.ORDERS));
        RULES.put("least", new Rule("Smallest order, points", Config.LEAST));
        RULES.put("most", new Rule("Largest order, points", Config.MOST));
        RULES.put("bonus", new Rule("Full order bonus %", Config.BONUS));
        RULES.put("far", new Rule("Distance bonus % per 1,000", Config.FAR));
        RULES.put("huge", new Rule("Huge orders %", Config.HUGE));
        RULES.put("visits", new Rule("Ships come", Config.VISITS));
        RULES.put("blocked", new Rule("Works without room for a ship", Config.BLOCKED));
        RULES.put("hold", new Rule("Buckets in a ship", Config.HOLD));
        RULES.put("fee", new Rule("Shipping fee, points", Config.FEE));
        RULES.put("feeFar", new Rule("Fee per 1,000 blocks", Config.FEE_FAR));
        RULES.put("air", new Rule("Airships cost times", Config.AIR));
        RULES.put("offers", new Rule("Contracts per dock and day", Config.OFFERS));
        RULES.put("pay", new Rule("Contract pay %", Config.PAY));
        RULES.put("claims", new Rule("Ports can be claimed", Config.CLAIMS));
        RULES.put("claim", new Rule("Claiming a port, points", Config.CLAIM));
        RULES.put("income", new Rule("Port income a day, points", Config.INCOME));
        RULES.put("cut", new Rule("Port owner's cut %", Config.CUT));
    }

    static CompoundTag view(String tab) {
        CompoundTag t = new CompoundTag();
        t.putString("Tab", tab);
        ListTag l = new ListTag();
        if (LISTS.get(tab) instanceof ModConfigSpec.ConfigValue<List<? extends String>> c) for (String s : c.get()) l.add(StringTag.valueOf(s));
        else RULES.forEach((key, r) -> l.add(StringTag.valueOf(key + "\n" + r.text + "\n" + (r.value.get() instanceof Boolean ? "b" : r.value.get() instanceof Enum<?> ? "e" : r.value.get() instanceof String ? "s" : "n") + "\n" + r.value.get())));
        t.put("Rows", l);
        return t;
    }

    /** @param verb "set" with key=value, or "put" and "del" with list:id=points */
    static void act(ServerPlayer p, String verb, String s) {
        String no = verb.equals("poll") ? "" : change(verb, s);
        if (!no.isEmpty()) p.displayClientMessage(Component.literal(no), true);
    }

    /** @return what is wrong with it */
    static String change(String verb, String s) {
        if (verb.equals("set")) {
            int i = s.indexOf('=');
            Rule r = i < 0 ? null : RULES.get(s.substring(0, i));
            return r == null ? "There is no such setting" : set(r.value, s.substring(i + 1).strip());
        }
        int i = s.indexOf(':');
        ModConfigSpec.ConfigValue<List<? extends String>> list = i < 0 ? null : LISTS.get(s.substring(0, i));
        if (list == null) return "There is no such list";
        String line = s.substring(i + 1).strip(), id = line.split("=")[0].strip();
        List<String> now = new ArrayList<>(list.get());
        int at = 0;
        while (at < now.size() && !now.get(at).split("=")[0].strip().equals(id)) at++;
        if (verb.equals("del")) { if (at < now.size()) now.remove(at); }
        else {
            Prices.Price q = Prices.parse(line);
            if (q == null || q.fluid() && list != Config.PRICES) return "'" + line + "' is no id with a price above zero";
            if (at < now.size()) now.set(at, line); else now.add(line);
        }
        list.set(now);
        Config.SPEC.save();
        return "";
    }

    @SuppressWarnings("unchecked")
    private static String set(ModConfigSpec.ConfigValue<?> c, String to) {
        Object v;
        try {
            Object now = c.get();
            v = now instanceof Boolean ? (Object) Boolean.parseBoolean(to) : now instanceof Integer ? (Object) Integer.parseInt(to) : now instanceof Double ? (Object) Double.parseDouble(to) : now instanceof Money.Mode ? Money.Mode.valueOf(to) : to;
        } catch (IllegalArgumentException e) {
            return "'" + to + "' does not fit there";
        }
        if (!c.getSpec().test(v)) return "'" + to + "' is out of range";
        if ((c == Config.CURRENCY || c == Config.FEE_ITEM) && Money.stack(to, 1).isEmpty()) return "There is no item " + to;
        ((ModConfigSpec.ConfigValue<Object>) c).set(v);
        Config.SPEC.save();
        return "";
    }

    private Admin() {}
}
