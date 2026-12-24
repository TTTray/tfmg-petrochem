package dev.trey.tfmgpetro.dcs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** A sum or a condition of the plant language. Yes is 1, no is 0, and NaN means the answer is not known right now. */
final class Expr {
    /** Where the numbers come from. */
    interface Env {
        /** @param prop empty for the main reading */
        double tag(String tag, String prop);
        double memory(String name);
        double signal(String tag);
        double age(String tag);
        /** 0 to 24, by the sun. */
        double hour();
    }

    /** Says what is wrong with a tag, null if nothing. */
    interface Known { String wrong(String tag, String prop); }

    static final class Bad extends RuntimeException {
        Bad(String m) { super(m, null, false, false); }
    }

    private interface Op { double get(Env e); }

    private static final int DEEP = 24;
    private static final Set<String> FUNCTIONS = Set.of("min", "max", "abs", "round", "signal", "age");
    private final List<String> words;
    private final Known known;
    private int at, deep;
    private final Op root;
    /** Roughly how much work one look is. */
    final int cost;

    Expr(String text, Known known) {
        this.known = known;
        words = split(text);
        cost = words.size();
        if (words.isEmpty()) throw new Bad("something is missing here");
        root = or();
        if (at < words.size()) throw new Bad("did not expect '" + words.get(at) + "'");
    }

    double get(Env e) { return root.get(e); }

    /** Tags keep their dashes: TK-7 is a tag, TK - 7 is a sum. */
    static List<String> split(String t) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < t.length(); ) {
            char c = t.charAt(i);
            int from = i;
            if (Character.isWhitespace(c)) { i++; continue; }
            if (c >= '0' && c <= '9') {
                while (i < t.length() && (t.charAt(i) >= '0' && t.charAt(i) <= '9' || t.charAt(i) == '.')) i++;
                if (i < t.length() && t.charAt(i) == '%') { out.add(t.substring(from, i++)); continue; }
                while (i < t.length() && Character.isLetter(t.charAt(i))) i++;
            } else if (letter(c) || c == '$') {
                i++;
                while (i < t.length() && (letter(t.charAt(i)) || t.charAt(i) >= '0' && t.charAt(i) <= '9' || t.charAt(i) == '-' && i + 1 < t.length() && (letter(t.charAt(i + 1)) || Character.isDigit(t.charAt(i + 1))))) i++;
            } else if ("<>!=".indexOf(c) >= 0) {
                i++;
                if (i < t.length() && t.charAt(i) == '=') i++;
            } else if ("+-*/().,".indexOf(c) >= 0) i++;
            else throw new Bad("did not expect '" + c + "'");
            out.add(t.substring(from, i));
        }
        return out;
    }

    private static boolean letter(char c) { return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_'; }

    /** 12, 2.5, 30s, 5m, 1h; times come out in seconds. */
    static double number(String w) {
        int n = w.length();
        double by = 1;
        if (n > 1 && Character.isLetter(w.charAt(n - 1))) {
            by = switch (w.charAt(--n)) { case 's' -> 1; case 'm' -> 60; case 'h' -> 3600; default -> throw new Bad("'" + w + "' is not a number"); };
            w = w.substring(0, n);
        }
        try {
            return Double.parseDouble(w) * by;
        } catch (NumberFormatException e) {
            throw new Bad("'" + w + "' is not a number");
        }
    }

    private String peek() { return at < words.size() ? words.get(at) : ""; }
    private boolean eat(String w) {
        if (!peek().equalsIgnoreCase(w)) return false;
        at++;
        return true;
    }
    private void need(String w) { if (!eat(w)) throw new Bad("expected '" + w + "'" + (peek().isEmpty() ? " at the end" : " before '" + peek() + "'")); }

    private Op or() {
        if (++deep > DEEP) throw new Bad("too many brackets");
        Op a = and();
        while (eat("or")) {
            Op l = a, r = and();
            a = e -> { double x = l.get(e), y = r.get(e); return x != 0 && x == x || y != 0 && y == y ? 1 : x != x || y != y ? Double.NaN : 0; };
        }
        deep--;
        return a;
    }

    private Op and() {
        Op a = not();
        while (eat("and")) {
            Op l = a, r = not();
            a = e -> { double x = l.get(e), y = r.get(e); return x == 0 || y == 0 ? 0 : x != x || y != y ? Double.NaN : 1; };
        }
        return a;
    }

    private Op not() {
        if (!eat("not")) return compare();
        if (++deep > DEEP) throw new Bad("too many 'not'");
        Op a = not();
        deep--;
        return e -> { double x = a.get(e); return x != x ? x : x == 0 ? 1 : 0; };
    }

    private Op compare() {
        Op l = sum();
        String w = peek();
        if (!List.of("<", ">", "<=", ">=", "=", "==", "!=").contains(w)) return l;
        at++;
        Op r = sum();
        return e -> {
            double x = l.get(e), y = r.get(e);
            if (x != x || y != y) return Double.NaN;
            boolean same = Math.abs(x - y) < 1e-6;
            return switch (w) { case "<" -> x < y; case ">" -> x > y; case "<=" -> x <= y; case ">=" -> x >= y; case "!=" -> !same; default -> same; } ? 1 : 0;
        };
    }

    private Op sum() {
        Op a = product();
        while (peek().equals("+") || peek().equals("-")) {
            boolean plus = words.get(at++).equals("+");
            Op l = a, r = product();
            a = plus ? e -> l.get(e) + r.get(e) : e -> l.get(e) - r.get(e);
        }
        return a;
    }

    private Op product() {
        Op a = one();
        while (peek().equals("*") || peek().equals("/")) {
            boolean times = words.get(at++).equals("*");
            Op l = a, r = one();
            a = times ? e -> l.get(e) * r.get(e) : e -> { double y = r.get(e); return y == 0 ? Double.NaN : l.get(e) / y; };
        }
        return a;
    }

    private Op one() {
        String w = peek();
        if (w.isEmpty()) throw new Bad("something is missing at the end");
        at++;
        if (w.equals("-")) {
            if (++deep > DEEP) throw new Bad("too many '-'");
            Op a = one();
            deep--;
            return e -> -a.get(e);
        }
        if (w.equals("(")) {
            Op a = or();
            need(")");
            return a;
        }
        char c = w.charAt(0);
        if (c >= '0' && c <= '9') {
            double n = number(w);
            return e -> n;
        }
        if (c == '$') return e -> e.memory(w);
        if (!letter(c)) throw new Bad("did not expect '" + w + "'");
        switch (w.toLowerCase(Locale.ROOT)) {
            case "on", "yes", "true" -> { return e -> 1; }
            case "off", "no", "false" -> { return e -> 0; }
            case "hour" -> { return Env::hour; }
            case "and", "or", "not" -> throw new Bad("something is missing before '" + w + "'");
            default -> {}
        }
        String f = w.toLowerCase(Locale.ROOT);
        if (peek().equals("(")) {
            if (!FUNCTIONS.contains(f)) throw new Bad("'" + w + "' is not something I can work out");
            return function(f);
        }
        String tag = w.toUpperCase(Locale.ROOT), prop = "";
        if (eat(".")) {
            prop = peek().toLowerCase(Locale.ROOT);
            at++;
        }
        check(tag, prop);
        String p = prop;
        return e -> e.tag(tag, p);
    }

    private Op function(String f) {
        need("(");
        if (f.equals("signal") || f.equals("age")) {
            String tag = peek().toUpperCase(Locale.ROOT);
            at++;
            check(tag, "");
            need(")");
            return f.equals("age") ? e -> e.age(tag) : e -> e.signal(tag);
        }
        Op a = or();
        if (f.equals("abs") || f.equals("round")) {
            need(")");
            return f.equals("abs") ? e -> Math.abs(a.get(e)) : e -> { double x = a.get(e); return x != x ? x : Math.round(x); };
        }
        need(",");
        Op b = or();
        need(")");
        return f.equals("min") ? e -> Math.min(a.get(e), b.get(e)) : e -> Math.max(a.get(e), b.get(e));
    }

    private void check(String tag, String prop) {
        String wrong = known == null ? null : known.wrong(tag, prop);
        if (wrong != null) throw new Bad(wrong);
    }
}
