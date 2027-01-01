package com.flipperx.assist;

import com.flipperx.assist.hud.ItemIcon;
import com.flipperx.assist.ui.Blocks;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.Map;

public final class AssistState {
    public record SignOf(String what, String from, boolean prefix) {
        public static final SignOf NONE = new SignOf("", "", false);

        public static SignOf from(com.google.gson.JsonElement e) {
            if (e == null || !e.isJsonObject()) return NONE;
            JsonObject o = e.getAsJsonObject();
            return new SignOf(Step.str(o, "for", ""), Step.str(o, "from", "").toLowerCase(java.util.Locale.ROOT),
                    o.has("prefix") && !o.get("prefix").isJsonNull() && o.get("prefix").getAsBoolean());
        }

        public boolean opensFrom(String menuTitle) {
            if (from.isEmpty()) return true;
            String title = menuTitle == null ? "" : menuTitle;
            return prefix ? title.startsWith(from) : title.equals(from);
        }
    }

    public record Guard(java.util.Set<Integer> block, String button, boolean swap, boolean soft,
                        int clicks, String id, long heldUntil) {
        public static final Guard NONE = new Guard(java.util.Set.of(), null, false, false, 0, "", 0);

        static Guard from(com.google.gson.JsonElement e) {
            if (e == null || !e.isJsonObject()) return NONE;
            JsonObject o = e.getAsJsonObject();
            java.util.Set<Integer> block = new java.util.HashSet<>();
            if (o.has("block") && o.get("block").isJsonArray()) {
                for (var v : o.getAsJsonArray("block")) {
                    if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber()) block.add(v.getAsInt());
                }
            }
            String button = o.has("button") && o.get("button").isJsonPrimitive() ? o.get("button").getAsString() : null;
            if (!"left".equals(button) && !"right".equals(button)) button = null;
            int clicks = Math.max(0, number(o, "clicks", 0));
            if (block.isEmpty() && button == null && clicks == 0) return NONE;
            int ms = Math.min(10_000, number(o, "ms", 0));
            return new Guard(java.util.Set.copyOf(block), button, flag(o, "swap"), flag(o, "soft"),
                    clicks, text(o, "id"), ms > 0 ? System.currentTimeMillis() + ms : 0);
        }

        private static boolean flag(JsonObject o, String key) {
            return o.has(key) && o.get(key).isJsonPrimitive() && o.getAsJsonPrimitive(key).isBoolean()
                    && o.get(key).getAsBoolean();
        }

        public boolean empty() {
            return block.isEmpty() && button == null && clicks == 0;
        }
    }

    public record Ghost(int slot, String itemId, String name, int count, String icon, ItemIcon.Look look) {
        static java.util.List<Ghost> list(com.google.gson.JsonElement e) {
            if (e == null || !e.isJsonArray()) return java.util.List.of();
            java.util.List<Ghost> out = new java.util.ArrayList<>();
            for (var v : e.getAsJsonArray()) {
                if (!v.isJsonObject()) continue;
                JsonObject o = v.getAsJsonObject();
                if (!o.has("slot") || o.get("slot").isJsonNull()) continue;
                out.add(new Ghost(o.get("slot").getAsInt(), Step.str(o, "item_id", null), Step.str(o, "name", ""),
                        o.has("n") && !o.get("n").isJsonNull() ? Math.max(1, o.get("n").getAsInt()) : 1,
                        Step.str(o, "icon", null), ItemIcon.Look.from(o.get("look"))));
            }
            return java.util.List.copyOf(out);
        }
    }

    public record Spot(int slot, boolean click, String color, String text, String at, String textColor, String style) {
        static java.util.List<Spot> list(com.google.gson.JsonElement e) {
            if (e == null || !e.isJsonArray()) return java.util.List.of();
            java.util.List<Spot> out = new java.util.ArrayList<>();
            for (var v : e.getAsJsonArray()) {
                if (!v.isJsonObject() || out.size() >= 60) continue;
                JsonObject o = v.getAsJsonObject();
                if (!o.has("slot") || !o.get("slot").isJsonPrimitive()) continue;
                out.add(new Spot(o.get("slot").getAsInt(),
                        o.has("click") && o.get("click").isJsonPrimitive() && o.get("click").getAsBoolean(),
                        Step.str(o, "color", null), Step.str(o, "text", ""), Step.str(o, "at", "top_left"),
                        Step.str(o, "text_color", "text"), Step.str(o, "style", "spot")));
            }
            return java.util.List.copyOf(out);
        }
    }

    public record Grid(String title, java.util.Set<Integer> blank, int madeSlot, String made, Map<String, String> words,
                       int left, int of) {
        public static final Grid NONE = new Grid("", java.util.Set.of(), -1, "", Map.of(), 0, 0);

        static Grid from(com.google.gson.JsonElement e) {
            if (e == null || !e.isJsonObject()) return NONE;
            JsonObject o = e.getAsJsonObject();
            java.util.Set<Integer> blank = new java.util.HashSet<>();
            if (o.has("blank") && o.get("blank").isJsonArray())
                for (var v : o.getAsJsonArray("blank")) blank.add(v.getAsInt());
            JsonObject made = o.has("made") && o.get("made").isJsonObject() ? o.getAsJsonObject("made") : new JsonObject();
            Map<String, String> words = new HashMap<>();
            if (o.has("words") && o.get("words").isJsonObject()) {
                for (var w : o.getAsJsonObject("words").entrySet())
                    if (w.getValue().isJsonPrimitive() && words.size() < 30) words.put(w.getKey(), w.getValue().getAsString());
            }
            return new Grid(Step.str(o, "title", ""), java.util.Set.copyOf(blank),
                    made.has("slot") ? made.get("slot").getAsInt() : -1, Step.str(made, "name", ""), Map.copyOf(words),
                    made.has("left") ? made.get("left").getAsInt() : 0, made.has("of") ? made.get("of").getAsInt() : 0);
        }
    }

    public record Cue(String above, String countdown, String button, String action, String detail, String blocked,
                      String menu, String world) {
        static final Cue NONE = new Cue("", "", "", "", "", "", "", "");

        static Cue from(com.google.gson.JsonElement e) {
            if (e == null || !e.isJsonObject()) return NONE;
            JsonObject o = e.getAsJsonObject();
            return new Cue(Step.str(o, "above", ""), Step.str(o, "wait", ""), Step.str(o, "button", ""),
                    Step.str(o, "action", ""), Step.str(o, "detail", ""), Step.str(o, "blocked", ""),
                    Step.str(o, "menu", ""), Step.str(o, "world", ""));
        }
    }

    public record Hand(Map<Integer, String> slots, int to, String text, String why) {
        public static final Hand NONE = new Hand(Map.of(), -1, "", "");

        static Hand from(com.google.gson.JsonElement e) {
            if (e == null || !e.isJsonObject()) return NONE;
            JsonObject o = e.getAsJsonObject();
            Map<Integer, String> slots = Step.names(o.get("slots"), 9);
            String text = Step.str(o, "text", "");
            if (slots.isEmpty() || text.isBlank()) return NONE;
            int to = o.has("to") && o.get("to").isJsonPrimitive() ? o.get("to").getAsInt() : -1;
            return new Hand(slots, to < 0 || to > 8 ? -1 : to, text, Step.str(o, "why", ""));
        }

        public boolean holds(int slot, String name) {
            return name != null && !name.isEmpty() && name.equals(slots.get(slot));
        }
    }

    public record Step(String kind, String text, int slot, String click,
                       String label, String hint, String itemId, String itemName, String icon,
                       ItemIcon.Look look, SignOf signOf, long keepMs, Map<Integer, String> depositSlots,
                       long coolStart, long coolEnd, Guard guard, java.util.List<Ghost> ghosts, Cue cue,
                       boolean fill, Hand hand, java.util.List<Spot> spots, Grid grid) {
        public static final Step NONE =
                new Step("wait", "", -1, "left", "", "", null, null, null, null, SignOf.NONE, 0, Map.of(), 0, 0,
                        Guard.NONE, java.util.List.of(), Cue.NONE, false, Hand.NONE, java.util.List.of(), Grid.NONE);

        public Step(String kind, String text, int slot, String click, String label, String hint, String itemId,
                    String itemName, String icon, ItemIcon.Look look, SignOf signOf, long keepMs,
                    Map<Integer, String> depositSlots) {
            this(kind, text, slot, click, label, hint, itemId, itemName, icon, look, signOf, keepMs, depositSlots, 0, 0,
                    Guard.NONE, java.util.List.of(), Cue.NONE, false, Hand.NONE, java.util.List.of(), Grid.NONE);
        }

        public static Step from(JsonObject o) {
            long now = System.currentTimeMillis();
            long left = o.has("cooldown_ms") && !o.get("cooldown_ms").isJsonNull()
                    ? Math.max(0, Math.min(10_000, o.get("cooldown_ms").getAsLong())) : 0;
            long of = o.has("cooldown_of") && !o.get("cooldown_of").isJsonNull()
                    ? Math.max(left, Math.min(10_000, o.get("cooldown_of").getAsLong())) : left;
            return new Step(
                    str(o, "kind", "wait"),
                    str(o, "text", ""),
                    o.has("slot") && !o.get("slot").isJsonNull() ? o.get("slot").getAsInt() : -1,
                    str(o, "click", "left"),
                    str(o, "label", ""),
                    str(o, "hint", ""),
                    str(o, "item_id", null),
                    str(o, "item_name", null),
                    str(o, "icon", null),
                    ItemIcon.Look.from(o.get("look")),
                    SignOf.from(o.get("sign_of")),
                    o.has("keep_ms") && !o.get("keep_ms").isJsonNull()
                            ? Math.max(0, Math.min(3_000, o.get("keep_ms").getAsLong())) : 0,
                    readDepositSlots(o),
                    left > 0 ? now + left - of : 0,
                    left > 0 ? now + left : 0,
                    Guard.from(o.get("guard")),
                    Ghost.list(o.get("ghosts")), Cue.from(o.get("cue")),
                    o.has("fill") && o.get("fill").isJsonPrimitive() && o.get("fill").getAsBoolean(),
                    Hand.from(o.get("hand")), Spot.list(o.get("spots")), Grid.from(o.get("grid")));
        }

        public boolean takes(int at) {
            if (at == slot) return true;
            for (Spot s : spots) if (s.click() && s.slot() == at) return true;
            return false;
        }

        public boolean exact() {
            for (Spot s : spots) if (s.click() && s.slot() == slot) return true;
            return false;
        }

        public boolean cooling(long now) {
            return now < coolEnd;
        }

        public String countdown(long now) {
            if (!cooling(now) || cue.countdown().isBlank()) return "";
            long tenths = (coolEnd - now + 99) / 100;
            return cue.countdown().replace("{time}", tenths / 10 + "." + tenths % 10);
        }

        public String above(long now) {
            return cooling(now) ? countdown(now) : cue.above();
        }

        private static Map<Integer, String> readDepositSlots(JsonObject step) {
            return names(step.get("deposit_slots"), 36);
        }

        static Map<Integer, String> names(com.google.gson.JsonElement value, int size) {
            if (value == null || !value.isJsonObject()) return Map.of();
            var slots = value.getAsJsonObject();
            Map<Integer, String> names = new HashMap<>();
            for (int i = 0; i < size; i++) {
                var name = slots.get(Integer.toString(i));
                if (name != null && name.isJsonPrimitive() && name.getAsJsonPrimitive().isString()) {
                    names.put(i, name.getAsString());
                }
            }
            return Map.copyOf(names);
        }

        static String str(JsonObject o, String key, String fallback) {
            return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : fallback;
        }

        public boolean isCommand() { return "command".equals(kind); }
        public boolean isClick()   { return "click".equals(kind); }
        public boolean isSign()    { return "sign".equals(kind); }
        public boolean isNpc()     { return "npc".equals(kind); }
        public boolean isPlayers() {
            return isCommand() || isNpc() || isClick() || isSign() || "close".equals(kind) || "place".equals(kind);
        }

        public Step ahead(int atSlot, Step current) {
            boolean same = current != null && itemId != null && itemId.equals(current.itemId);
            return new Step(kind, text, atSlot, click, label, hint, itemId,
                    same ? current.itemName : itemName, same ? current.icon : icon,
                    same ? current.look : look, signOf, keepMs, depositSlots, coolStart, coolEnd, guard, ghosts, cue,
                    fill, hand, spots, grid);
        }

        public boolean reads(Step other) {
            return other != null && kind.equals(other.kind) && text.equals(other.text)
                    && label.equals(other.label) && slot == other.slot && click.equals(other.click);
        }
    }

    private volatile Step step = Step.NONE;
    private volatile Step previous = Step.NONE;
    private volatile long stepSince = 0;
    private volatile boolean current;
    private volatile boolean awaitingStep;
    private volatile int clickedTarget = -1;
    private volatile boolean slow;
    private volatile long dimSince;
    private volatile boolean running = false;
    private volatile com.google.gson.JsonArray serverSettings = new com.google.gson.JsonArray();
    private volatile int serverSettingsVersion = 0;
    private volatile boolean linked = false;
    private volatile double profit = 0;
    private volatile Double profitPerHour = null;
    private volatile RunTime runTime = null;
    public record Goal(String label, double target, double progress, Double etaHours) {}
    private volatile Goal goal = null;
    public record Finish(String label, String right, double solid, double light, boolean time) {}
    private volatile Finish finish = null;
    public record Cell(String text, String color) {}

    public record RunTime(double seconds, boolean ticking, long at, String left) {
        public double secondsAt(long now) {
            return seconds + (ticking ? Math.max(0, now - at) / 1000.0 : 0);
        }
    }
    public record Mark(int slot, String name, int background, String lore, int loreColor) {}
    private volatile java.util.List<Mark> marks = java.util.List.of();
    private static final int MAX_LABELS = 16;
    private static final int MAX_LABEL_LINES = 60;

    public record MenuLabel(String title, int viewId, String text, int color,
                            java.util.List<net.minecraft.network.chat.Component> lines,
                            String place, int dx, int dy, boolean shadow) {
        public boolean on(String menuTitle, int view) {
            if (title == null && viewId == 0) return false;
            return (title == null || title.equals(menuTitle)) && (viewId == 0 || viewId == view);
        }
    }

    private volatile java.util.List<MenuLabel> menuLabels = java.util.List.of();
    private volatile java.util.List<Cell> cells = java.util.List.of();
    private volatile Blocks blocks = Blocks.NONE;
    private volatile String cookieWarning = null;
    private volatile String notice = null;
    private volatile long noticeUntil = 0;
    private volatile long noticeSince = 0;
    private volatile com.flipperx.assist.net.StatusCheck.Incident incident = null;

    private volatile java.util.Set<String> ahItems = java.util.Set.of();

    public java.util.Set<String> ahItems() { return ahItems; }

    public void ahItems(com.google.gson.JsonArray names) {
        java.util.Set<String> out = new java.util.HashSet<>();
        if (names != null) for (var e : names) {
            if (e.isJsonPrimitive()) out.add(com.flipperx.assist.game.AhMenus.key(e.getAsString()));
        }
        out.remove("");
        ahItems = java.util.Set.copyOf(out);
    }

    public Step step() { return step; }
    public Step previous() { return previous; }
    public long stepSince() { return stepSince; }

    public void step(Step s) { set(s); }

    private void set(Step s) {
        Step next = s == null ? Step.NONE : s;
        if (!next.reads(step)) {
            previous = step;
            stepSince = System.currentTimeMillis();
        }
        step = next;
        current = next != Step.NONE;
        awaitingStep = false;
        clickedTarget = -1;
        dimSince = 0;
        slow = false;
    }

    public boolean current() { return current; }
    public void current(boolean value) {
        current = value;
        if (value && !awaitingStep) dimSince = 0;
        else if (!value) beginDim();
    }

    public void targetClicked() { targetClicked(-1); }

    public void targetClicked(int slot) {
        if (!step.isClick() || step.guard().clicks() > 1 || step.cooling(System.currentTimeMillis())) return;
        awaitingStep = true;
        clickedTarget = slot;
        beginDim();
    }

    public boolean stillLit(int slot) {
        return current && step.takes(slot) && (!awaitingStep || clickedTarget >= 0 && slot != clickedTarget);
    }

    private void beginDim() {
        if (dimSince == 0 && step.isPlayers()) dimSince = System.currentTimeMillis();
    }

    public boolean showTarget() { return current && !awaitingStep; }
    public long dimSince() { return dimSince; }
    public boolean slow() { return slow; }
    public void slow(boolean value) { slow = value; }

    public void receiveStep(Step incoming, boolean pending) {
        if (!pending || step == Step.NONE) set(incoming);
        if (pending) {
            awaitingStep = true;
            current(false);
        }
    }

    public boolean running() { return running; }
    public void running(boolean r) { this.running = r; }

    private static final long RESUME_WINDOW_MS = 180_000;

    private volatile String status = "Run /assist login to link this account.";
    private volatile long resumeUntil = 0;
    public String status() { return status; }
    public void status(String value) { status = value; }
    public void disconnected() {
        if (running) resumeUntil = System.currentTimeMillis() + RESUME_WINDOW_MS;
        linked = false;
        running = false;
        marks = java.util.List.of();
        menuLabels = java.util.List.of();
        set(Step.NONE);
        status("Connection lost. Reconnecting...");
    }
    public boolean takeResume() {
        boolean resume = System.currentTimeMillis() < resumeUntil;
        resumeUntil = 0;
        return resume;
    }
    public void forgetResume() { resumeUntil = 0; }
    public boolean resumePending() { return System.currentTimeMillis() < resumeUntil; }
    public void reset() {
        disconnected();
        resumeUntil = 0;
        profit = 0;
        profitPerHour = null;
        runTime = null;
        goal = null;
        finish = null;
        cells = java.util.List.of();
        cookieWarning = null;
        notice = null;
    }

    public boolean linked() { return linked; }
    public void linked(boolean l) { this.linked = l; }

    public double profit() { return profit; }
    public Double profitPerHour() { return profitPerHour; }
    public RunTime runTime() { return runTime; }
    public Goal goal() { return goal; }
    public Finish finish() { return finish; }
    public java.util.List<Cell> cells() { return cells; }
    public Blocks blocks() { return blocks; }

    public com.google.gson.JsonArray serverSettings() { return serverSettings; }
    public int serverSettingsVersion() { return serverSettingsVersion; }

    public void serverSettings(com.google.gson.JsonArray rows) {
        serverSettings = rows == null ? new com.google.gson.JsonArray() : rows;
        serverSettingsVersion++;
    }

    public void marks(com.google.gson.JsonArray arr) {
        java.util.List<Mark> out = new java.util.ArrayList<>();
        if (arr != null) for (var e : arr) {
            if (!e.isJsonObject()) continue;
            JsonObject m = e.getAsJsonObject();
            if (!m.has("slot") || !m.has("background")) continue;
            out.add(new Mark(m.get("slot").getAsInt(), text(m, "name"), m.get("background").getAsInt(),
                    text(m, "lore"), m.has("lore_color") ? m.get("lore_color").getAsInt() : 0xFFFFFF));
        }
        marks = java.util.List.copyOf(out);
    }

    public void menuLabels(JsonObject msg) {
        java.util.List<MenuLabel> out = new java.util.ArrayList<>();
        if (msg.has("labels") && msg.get("labels").isJsonArray()) for (var e : msg.getAsJsonArray("labels")) {
            if (out.size() >= MAX_LABELS) break;
            if (!e.isJsonObject()) continue;
            MenuLabel label = menuLabel(e.getAsJsonObject());
            if (label != null) out.add(label);
        }
        menuLabels = java.util.List.copyOf(out);
    }

    public void ordersTotal(JsonObject msg) {
        MenuLabel label = menuLabel(msg);
        menuLabels = label == null ? java.util.List.of() : java.util.List.of(label);
    }

    private static MenuLabel menuLabel(JsonObject o) {
        String value = text(o, "text");
        if (value.isEmpty()) return null;
        java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
        if (o.has("lines") && o.get("lines").isJsonArray()) for (var row : o.getAsJsonArray("lines")) {
            if (!row.isJsonArray() || lines.size() >= MAX_LABEL_LINES) continue;
            var line = net.minecraft.network.chat.Component.empty();
            for (var e : row.getAsJsonArray()) {
                if (!e.isJsonObject()) continue;
                JsonObject part = e.getAsJsonObject();
                line.append(net.minecraft.network.chat.Component.literal(text(part, "text"))
                        .withColor(number(part, "color", 0xFFFFFF)));
            }
            lines.add(line);
        }
        return new MenuLabel(o.has("title") && !o.get("title").isJsonNull() ? text(o, "title") : null,
                number(o, "view_id", 0), value, 0xFF000000 | number(o, "color", 0x404040), java.util.List.copyOf(lines),
                text(o, "place"), number(o, "dx", 0), number(o, "dy", 0),
                o.has("shadow") && !o.get("shadow").isJsonNull() && o.get("shadow").getAsBoolean());
    }

    private static int number(JsonObject o, String key, int fallback) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsInt() : fallback;
    }

    public java.util.List<MenuLabel> menuLabels() {
        return linked ? menuLabels : java.util.List.of();
    }

    public Mark mark(int slot, String rawName) {
        if (running || !linked) return null;
        for (Mark m : marks) {
            if (m.slot() == slot && m.name().equals(rawName)) return m;
        }
        return null;
    }
    public boolean finishing() { return running && finish != null; }
    public String cookieWarning() { return cookieWarning; }

    public void hud(JsonObject hud) {
        if (hud == null) return;
        if (hud.has("running")) this.running = hud.get("running").getAsBoolean();
        if (hud.has("stopped_reason") && !hud.get("stopped_reason").isJsonNull()) {
            this.running = false;
            status("Stopped: " + hud.get("stopped_reason").getAsString() + ".");
        }
        if (hud.has("stopped_text") && !hud.get("stopped_text").isJsonNull()) {
            status(hud.get("stopped_text").getAsString());
        }
        if (hud.has("profit") && !hud.get("profit").isJsonNull()) {
            this.profit = hud.get("profit").getAsDouble();
        }
        this.profitPerHour = hud.has("profit_per_hour") && !hud.get("profit_per_hour").isJsonNull()
                ? hud.get("profit_per_hour").getAsDouble() : null;
        this.runTime = null;
        if (hud.has("run") && hud.get("run").isJsonObject()) {
            JsonObject r = hud.getAsJsonObject("run");
            if (r.has("s") && r.get("s").isJsonPrimitive()) {
                this.runTime = new RunTime(r.get("s").getAsDouble(),
                        r.has("ticking") && r.get("ticking").getAsBoolean(), System.currentTimeMillis(),
                        text(r, "left"));
            }
        }
        this.cookieWarning = cookieWarningFrom(hud);
        this.goal = null;
        if (hud.has("goal") && hud.get("goal").isJsonObject()) {
            JsonObject g = hud.getAsJsonObject("goal");
            this.goal = new Goal(
                    g.has("label") && !g.get("label").isJsonNull() ? g.get("label").getAsString() : "",
                    g.get("target").getAsDouble(),
                    g.has("progress") ? g.get("progress").getAsDouble() : 0,
                    g.has("eta_hours") && !g.get("eta_hours").isJsonNull() ? g.get("eta_hours").getAsDouble() : null);
        }
        this.finish = null;
        if (hud.has("finish") && hud.get("finish").isJsonObject()) {
            JsonObject f = hud.getAsJsonObject("finish");
            this.finish = new Finish(
                    f.has("label") && !f.get("label").isJsonNull() ? f.get("label").getAsString() : "",
                    f.has("right") && !f.get("right").isJsonNull() ? f.get("right").getAsString() : "",
                    f.has("solid") ? f.get("solid").getAsDouble() : 0,
                    f.has("light") ? f.get("light").getAsDouble() : 0,
                    f.has("time") && f.get("time").getAsBoolean());
        }
        java.util.List<Cell> cells = new java.util.ArrayList<>();
        if (hud.has("cells") && hud.get("cells").isJsonArray()) {
            for (var e : hud.getAsJsonArray("cells")) {
                if (!e.isJsonObject() || cells.size() >= 8) continue;
                JsonObject c = e.getAsJsonObject();
                String color = text(c, "color");
                if (!text(c, "text").isBlank()) cells.add(new Cell(text(c, "text"), color.isBlank() ? "dim" : color));
            }
        }
        this.cells = java.util.List.copyOf(cells);
        Blocks extra = Blocks.from(hud.get("blocks"));
        this.blocks = extra == null ? Blocks.NONE : extra;
    }

    private static String text(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    private static String cookieWarningFrom(JsonObject hud) {
        if (!hud.has("cookie") || hud.get("cookie").isJsonNull()) return null;
        JsonObject c = hud.getAsJsonObject("cookie");
        boolean active = c.has("active") && c.get("active").getAsBoolean();
        if (!active) return "No Booster Cookie. Use the Bazaar NPC in the Hub.";
        String left = c.has("time_left") ? c.get("time_left").getAsString() : "";
        String lower = left.toLowerCase();
        boolean soon = !lower.contains("day") || lower.startsWith("1 day");
        return soon ? "Cookie runs out in " + left + ". Worth buying another." : null;
    }

    public void notice(String text, long millis) {
        if (text == null || text.isBlank()) return;
        this.notice = text;
        this.noticeSince = System.currentTimeMillis();
        this.noticeUntil = noticeSince + millis;
    }

    public String notice() {
        return System.currentTimeMillis() < noticeUntil ? notice : null;
    }

    public com.flipperx.assist.net.StatusCheck.Incident incident() { return incident; }
    public void incident(com.flipperx.assist.net.StatusCheck.Incident value) { incident = value; }

    public long noticeSince() { return noticeSince; }
    public long noticeUntil() { return noticeUntil; }
}
