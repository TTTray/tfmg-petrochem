package dev.trey.tfmgpetro.dcs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The program of a plant. One line of text is one block, so the block page and the script page are two views of the same thing.
 * Used on both sides: the server runs it, the client draws and checks it.
 */
public final class Script {
    public static final int MOST_CHARS = 24_000, MOST_LINES = 800, DEEPEST = 8;

    /** @param form how the line reads, {} for each field  @param opens has lines of its own up to "end"  @param top stands by itself */
    public enum Kind {
        RULE("rule {}", true, true), INTERLOCK("interlock {}", true, true), SEQUENCE("sequence {}", true, true), FILL("fill {} through {} up to {}", false, true), EMPTY("empty {} through {} down to {}", false, true), HOLD("hold {} at {} with {} from {} to {}", false, true),
        WHEN("when {}", false, false), WHENFOR("when {} for {}", false, false), EVERY("every {}", false, false),
        IF("if {}", true, false), REPEAT("repeat {}", true, false), SET("set {} {}", false, false), RAMP("ramp {} to {} over {}", false, false),
        WAIT("wait {}", false, false), UNTIL("wait until {}", false, false), ALARM("alarm {} {}", false, false), LOG("log {}", false, false),
        ANNOUNCE("announce {}", false, false), START("start {}", false, false), BLOCK("block {}", false, false), SHUTDOWN("shutdown {}", false, false), NOTE("# {}", false, true);

        public final String form;
        public final boolean opens, top;
        public final int fields;
        Kind(String form, boolean opens, boolean top) {
            this.form = form;
            this.opens = opens;
            this.top = top;
            fields = form.split("\\{}", -1).length - 1;
        }

        /** What a new block starts with. */
        public String[] fresh() {
            return switch (this) {
                case RULE -> new String[]{"\"New rule\""};
                case INTERLOCK -> new String[]{"\"Reason\""};
                case SEQUENCE, START -> new String[]{"\"Start up\""};
                case FILL -> new String[]{"TK-1 TK-2", "V-1 V-2", "95"};
                case EMPTY -> new String[]{"TK-1 TK-2", "V-1 V-2", "5"};
                case HOLD -> new String[]{"TAG", "50", "TAG.speed", "0", "256"};
                case WHEN, IF, UNTIL -> new String[]{"TAG > 0"};
                case WHENFOR -> new String[]{"TAG > 0", "5s"};
                case EVERY, WAIT -> new String[]{"10s"};
                case REPEAT -> new String[]{"3"};
                case SET -> new String[]{"TAG", "on"};
                case RAMP -> new String[]{"TAG.speed", "128", "30s"};
                case ALARM -> new String[]{"high", "\"Something is wrong\""};
                case LOG, ANNOUNCE, SHUTDOWN -> new String[]{"\"Text\""};
                case BLOCK -> new String[]{"TAG"};
                case NOTE -> new String[]{"note"};
            };
        }
    }

    public static final class Node {
        public final Kind kind;
        public final String[] args;
        public final List<Node> body = new ArrayList<>();
        /** After "else"; null without one. */
        public List<Node> other;
        public int line;
        Expr a, b, c, d;
        String target, prop = "";
        /** For fill and empty: the tanks and what lets into or out of each. */
        List<String> tanks = List.of(), ways = List.of();

        public Node(Kind kind, String... args) {
            this.kind = kind;
            this.args = args;
        }

        public String text() {
            StringBuilder s = new StringBuilder();
            String[] parts = kind.form.split("\\{}", -1);
            for (int i = 0; i < parts.length; i++) s.append(parts[i]).append(i < args.length ? args[i] : "");
            return s.toString().stripTrailing();
        }

        public Node copy() {
            Node n = new Node(kind, args.clone());
            for (Node x : body) n.body.add(x.copy());
            if (other != null) for (n.other = new ArrayList<>(); n.other.size() < other.size(); ) n.other.add(other.get(n.other.size()).copy());
            return n;
        }

        /** The text in quotes, without them. */
        String words(int i) { return args[i].length() > 1 && args[i].startsWith("\"") ? args[i].substring(1, args[i].length() - 1) : args[i]; }
    }

    public static final class Wrong extends Exception {
        public final int line;
        Wrong(int line, String m) {
            super(m, null, false, false);
            this.line = line;
        }
    }

    /** What the checker has to know about the plant. */
    public interface Tags {
        /** Null if fine. @param write whether it can be set; prop may be empty */
        String wrong(String tag, String prop, boolean write);
    }

    public final List<Node> top = new ArrayList<>();

    private static final String S = "\\s+", TEXT = "(\"[^\"]*\")";
    private static final Pattern
            NAMED = Pattern.compile("(rule|interlock|sequence|start|log|announce|shutdown)" + S + TEXT, 2), HOLD = Pattern.compile("hold" + S + "(.+?)" + S + "at" + S + "(.+?)" + S + "with" + S + "(\\S+)" + S + "from" + S + "(.+?)" + S + "to" + S + "(.+)", 2),
            FARM = Pattern.compile("(?:fill|empty)" + S + "(.+?)" + S + "through" + S + "(.+?)" + S + "(?:up|down)" + S + "to" + S + "(.+)", 2),
            WHENFOR = Pattern.compile("when" + S + "(.+)" + S + "for" + S + "(\\S+)", 2), RAMP = Pattern.compile("ramp" + S + "(\\S+)" + S + "to" + S + "(.+)" + S + "over" + S + "(\\S+)", 2),
            SET = Pattern.compile("set" + S + "(\\S+)" + S + "(?:(?:to|=)" + S + ")?(.+)", 2), ALARM = Pattern.compile("alarm" + S + "(low|high|critical)" + S + TEXT, 2);

    /** Splits the text into blocks. Does not look at tags, see {@link #check}. */
    public static Script parse(String text) throws Wrong {
        Script s = new Script();
        if (text.length() > MOST_CHARS) throw new Wrong(1, "too long, " + MOST_CHARS + " letters at most");
        String[] lines = text.split("\n", -1);
        if (lines.length > MOST_LINES) throw new Wrong(MOST_LINES, "too long, " + MOST_LINES + " lines at most");
        List<Node> open = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i].strip();
            if (l.isEmpty()) continue;
            Node in = open.isEmpty() ? null : open.getLast();
            if (l.equalsIgnoreCase("end")) {
                if (in == null) throw new Wrong(i + 1, "'end' without anything to end");
                open.removeLast();
                continue;
            }
            if (l.equalsIgnoreCase("else")) {
                if (in == null || in.kind != Kind.IF || in.other != null) throw new Wrong(i + 1, "'else' without an 'if'");
                in.other = new ArrayList<>();
                continue;
            }
            Node n = line(l, i + 1);
            n.line = i + 1;
            if (in == null && !n.kind.top) throw new Wrong(i + 1, "'" + n.kind.form.split(" ")[0] + "' has to be inside a rule");
            if (in != null && n.kind.top && n.kind != Kind.NOTE) throw new Wrong(i + 1, "a " + n.kind.form.split(" ")[0] + " cannot be inside another; is an 'end' missing?");
            (in == null ? s.top : in.other != null ? in.other : in.body).add(n);
            if (n.kind.opens) open.add(n);
            if (open.size() > DEEPEST) throw new Wrong(i + 1, "too many blocks inside each other");
        }
        if (!open.isEmpty()) throw new Wrong(open.getLast().line, "'end' is missing for this one");
        return s;
    }

    private static Node line(String l, int at) throws Wrong {
        String first = l.split("\\s", 2)[0].toLowerCase(Locale.ROOT), rest = l.substring(Math.min(l.length(), first.length())).strip();
        if (first.startsWith("#")) return new Node(Kind.NOTE, l.substring(1).strip());
        return switch (first) {
            case "rule", "interlock", "sequence", "start", "log", "announce", "shutdown" -> { Matcher m = match(NAMED, l, at, first + " \"text\""); yield new Node(Kind.valueOf(first.toUpperCase(Locale.ROOT)), m.group(2)); }
            case "hold" -> { Matcher m = match(HOLD, l, at, "hold TAG at 60 with TAG.speed from 0 to 256"); yield new Node(Kind.HOLD, m.group(1), m.group(2), m.group(3), m.group(4), m.group(5)); }
            case "fill", "empty" -> { Matcher m = match(FARM, l, at, first.equals("fill") ? "fill TK-1 TK-2 through V-1 V-2 up to 95" : "empty TK-1 TK-2 through V-1 V-2 down to 5"); yield new Node(Kind.valueOf(first.toUpperCase(Locale.ROOT)), m.group(1), m.group(2), m.group(3)); }
            case "when" -> { Matcher m = WHENFOR.matcher(l); yield m.matches() ? new Node(Kind.WHENFOR, m.group(1), m.group(2)) : new Node(Kind.WHEN, some(rest, at)); }
            case "every" -> new Node(Kind.EVERY, some(rest, at));
            case "if" -> new Node(Kind.IF, some(rest, at));
            case "repeat" -> new Node(Kind.REPEAT, some(rest, at));
            case "set" -> { Matcher m = match(SET, l, at, "set TAG.speed 128"); yield new Node(Kind.SET, m.group(1), m.group(2)); }
            case "ramp" -> { Matcher m = match(RAMP, l, at, "ramp TAG.speed to 128 over 30s"); yield new Node(Kind.RAMP, m.group(1), m.group(2), m.group(3)); }
            case "wait" -> rest.toLowerCase(Locale.ROOT).startsWith("until ") ? new Node(Kind.UNTIL, some(rest.substring(6).strip(), at)) : new Node(Kind.WAIT, some(rest, at));
            case "alarm" -> { Matcher m = match(ALARM, l, at, "alarm low|high|critical \"text\""); yield new Node(Kind.ALARM, m.group(1).toLowerCase(Locale.ROOT), m.group(2)); }
            case "block" -> new Node(Kind.BLOCK, some(rest, at));
            default -> throw new Wrong(at, "'" + first + "' is not something I know");
        };
    }

    private static Matcher match(Pattern p, String l, int at, String how) throws Wrong {
        Matcher m = p.matcher(l);
        if (!m.matches()) throw new Wrong(at, "write it like: " + how);
        return m;
    }

    private static String some(String s, int at) throws Wrong {
        if (s.isEmpty()) throw new Wrong(at, "something is missing at the end");
        return s;
    }

    /** Works out every sum and looks up every tag; the program can run after this. */
    public void check(Tags tags) throws Wrong {
        Expr.Known read = (t, p) -> tags.wrong(t, p, false);
        List<String> names = new ArrayList<>();
        for (Node n : top) if (n.kind == Kind.SEQUENCE) {
            if (names.contains(n.words(0))) throw new Wrong(n.line, "there are two sequences with this name");
            names.add(n.words(0));
        }
        for (Node n : top) {
            check(n, null, tags, read);
            starts(n, names);
        }
    }

    private static void starts(Node n, List<String> names) throws Wrong {
        if (n.kind == Kind.START && !names.contains(n.words(0))) throw new Wrong(n.line, "there is no sequence " + n.args[0]);
        for (Node x : n.body) starts(x, names);
        if (n.other != null) for (Node x : n.other) starts(x, names);
    }

    private static List<String> list(String s) { return java.util.Arrays.stream(s.toUpperCase(Locale.ROOT).split("[,\\s]+")).filter(x -> !x.isEmpty()).toList(); }

    private static void check(Node n, Node in, Tags tags, Expr.Known read) throws Wrong {
        try {
            switch (n.kind) {
                case HOLD -> {
                    n.a = new Expr(n.args[0], read);
                    n.b = new Expr(n.args[1], read);
                    target(n, n.args[2], tags, false);
                    n.c = new Expr(n.args[3], read);
                    n.d = new Expr(n.args[4], read);
                    if (n.prop.equals("on")) throw new Expr.Bad("hold needs something with a number, like " + n.target + ".speed");
                }
                case FILL, EMPTY -> {
                    n.tanks = list(n.args[0]);
                    n.ways = list(n.args[1]);
                    if (n.tanks.size() != n.ways.size()) throw new Expr.Bad("each tank needs its own valve, tap, pump or motor: " + n.tanks.size() + " and " + n.ways.size());
                    if (new java.util.HashSet<>(n.ways).size() != n.ways.size()) throw new Expr.Bad("the same valve twice");
                    for (int i = 0; i < n.tanks.size(); i++) {
                        String no = tags.wrong(n.tanks.get(i), "level", false);
                        if (no == null) no = tags.wrong(n.ways.get(i), "on", true);
                        if (no != null) throw new Expr.Bad(no);
                    }
                    n.a = new Expr(n.args[2], read);
                }
                case WHEN, IF, UNTIL, EVERY, WAIT, REPEAT -> n.a = new Expr(n.args[0], read);
                case WHENFOR -> { n.a = new Expr(n.args[0], read); n.b = new Expr(n.args[1], read); }
                case SET -> {
                    if (n.args[0].startsWith("$")) n.target = n.args[0];
                    else target(n, n.args[0], tags, List.of("on", "off").contains(n.args[1].toLowerCase(Locale.ROOT)));
                    n.a = new Expr(n.args[1], read);
                }
                case RAMP -> { target(n, n.args[0], tags, false); n.a = new Expr(n.args[1], read); n.b = new Expr(n.args[2], read); }
                case BLOCK -> target(n, n.args[0], tags, true);
                default -> {}
            }
        } catch (Expr.Bad e) {
            throw new Wrong(n.line, e.getMessage());
        }
        boolean trigger = n.kind == Kind.WHEN || n.kind == Kind.WHENFOR || n.kind == Kind.EVERY;
        if (n.kind == Kind.RULE || n.kind == Kind.INTERLOCK) {
            Node first = trigger(n);
            if (first == null) throw new Wrong(n.line, "this needs a 'when' first");
            if (n.kind == Kind.INTERLOCK && first.kind == Kind.EVERY) throw new Wrong(first.line, "an interlock needs a 'when'");
        }
        if (trigger && (in == null || in.kind != Kind.RULE && in.kind != Kind.INTERLOCK || trigger(in) != n)) throw new Wrong(n.line, "'when' and 'every' come first in a rule, once");
        if (in != null && in.kind == Kind.INTERLOCK && !trigger && n.kind != Kind.BLOCK && n.kind != Kind.ALARM && n.kind != Kind.NOTE) throw new Wrong(n.line, "an interlock can only have 'block' and 'alarm'");
        if (n.kind == Kind.BLOCK && (in == null || in.kind != Kind.INTERLOCK)) throw new Wrong(n.line, "'block' belongs in an interlock");
        for (Node x : n.body) check(x, n, tags, read);
        if (n.other != null) for (Node x : n.other) check(x, n, tags, read);
    }

    static Node trigger(Node rule) {
        for (Node x : rule.body) if (x.kind != Kind.NOTE) return x.kind == Kind.WHEN || x.kind == Kind.WHENFOR || x.kind == Kind.EVERY ? x : null;
        return null;
    }

    private static void target(Node n, String what, Tags tags, boolean onOff) {
        int dot = what.indexOf('.');
        n.target = (dot < 0 ? what : what.substring(0, dot)).toUpperCase(Locale.ROOT);
        n.prop = dot < 0 ? onOff ? "on" : "" : what.substring(dot + 1).toLowerCase(Locale.ROOT);
        String wrong = tags.wrong(n.target, n.prop, true);
        if (wrong != null) throw new Expr.Bad(wrong);
    }

    /** Back to text, neatly indented. */
    public String text() {
        StringBuilder s = new StringBuilder();
        Node before = null;
        for (Node n : top) {
            if (before != null && (before.kind.opens || n.kind.opens && before.kind != Kind.NOTE)) s.append('\n');
            before = n;
            write(n, 0, s);
        }
        return s.toString();
    }

    private static void write(Node n, int in, StringBuilder s) {
        s.append("  ".repeat(in)).append(n.text()).append('\n');
        if (!n.kind.opens) return;
        for (Node x : n.body) write(x, in + 1, s);
        if (n.other != null) {
            s.append("  ".repeat(in)).append("else\n");
            for (Node x : n.other) write(x, in + 1, s);
        }
        s.append("  ".repeat(in)).append("end\n");
    }
}
