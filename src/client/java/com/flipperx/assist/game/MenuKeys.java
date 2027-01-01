package com.flipperx.assist.game;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.AssistState;
import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.config.ModConfig;
import com.flipperx.assist.hud.AssistHud;
import com.flipperx.assist.mixin.AbstractContainerScreenAccessor;
import com.flipperx.assist.ui.Draw;
import com.flipperx.assist.ui.Label;
import com.flipperx.assist.ui.Style;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class MenuKeys {
    public record Key(String id, String label, String help, String normal, String toggle) {}

    public record Toggle(String id, String label, String help) {}

    public record Button(String key, String title, boolean prefix, String name, Set<String> not, String after,
                         boolean counts, String click) {
        boolean on(String menu) {
            return prefix ? menu.startsWith(title) : menu.equals(title);
        }
    }

    public record Ask(String button, String title, boolean prefix, int row, int col, int cols, int height, int x, int y, int pad, int gap, boolean cover,
                      String back, int backAlpha, String edge, int edgeAlpha, List<JsonObject> parts, List<String> tip,
                      String tipAt) {}

    public record Spec(Toggle toggle, List<Key> keys, List<Button> buttons, String line, String under, JsonObject cap,
                       boolean light, long again, long waitMs, long keep, Ask ask) {
        Button on(String menu) {
            for (Button b : buttons) if (b.on(menu)) return b;
            return null;
        }
    }

    public record Run(String use, String id, int want, boolean ready, boolean ask, Map<String, String> words) {}

    public record Target(Spec spec, Button button, Slot slot) {}

    private record Box(int x0, int y0, int x1, int y1, String action) {
        boolean has(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    private static final int PRESS = 1;
    private static final int COLUMNS = 9, PITCH = 18;
    private static final JsonObject CAP = JsonParser.parseString("{\"color\":\"#0B0B0C\",\"back\":\"#F4F3EF\",\"back_alpha\":100,"
            + "\"edge\":\"#0B0B0C\",\"edge_alpha\":100,\"pad_x\":2,\"pad_y\":1,\"shadow\":0,\"y\":7}").getAsJsonObject();

    private static volatile Map<String, Spec> specs = Map.of();
    private static int action;
    private static final Set<String> seen = new HashSet<>();
    private static Run run;
    private static String counted = "";
    private static int done, clicks, from, countedView;
    private static final Deque<Long> waiting = new ArrayDeque<>();
    private static boolean astray;
    private static String last = "";
    private static int pressedView;
    private static long pressedAt;
    private static String keptLine = "", keptUnder = "";
    private static long keptAt;
    private static String answered = "";
    private static AbstractContainerScreen<?> askedOn;
    private static Box strip;
    private static final List<Box> boxes = new ArrayList<>();

    private MenuKeys() {}

    public static void keyboard(int now) {
        action = now;
    }

    public static void specs(JsonElement all) {
        Map<String, Spec> out = new LinkedHashMap<>();
        if (all != null && all.isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : all.getAsJsonObject().entrySet()) {
                if (!e.getValue().isJsonObject() || out.size() >= 20) continue;
                try {
                    out.put(e.getKey(), read(e.getValue().getAsJsonObject()));
                } catch (RuntimeException ignored) {
                }
            }
        }
        specs = out;
    }

    static Spec read(JsonObject o) {
        JsonObject t = object(o, "switch");
        Toggle toggle = new Toggle(text(t, "id"), text(t, "label"), text(t, "help"));
        List<Key> keys = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : object(o, "keys").entrySet()) {
            if (!e.getValue().isJsonObject() || keys.size() >= 12) continue;
            JsonObject k = e.getValue().getAsJsonObject();
            keys.add(new Key(e.getKey(), text(k, "label"), text(k, "help"), full(text(k, "default")), toggle.id()));
        }
        List<Button> buttons = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (JsonObject b : objects(o, "buttons", 12)) {
            String key = text(b, "key"), title = text(b, "title"), name = text(b, "name");
            if (title.isEmpty() || name.isEmpty() || keys.stream().noneMatch(k -> k.id().equals(key)) || !used.add(key)) continue;
            buttons.add(new Button(key, title, flag(b, "prefix", false), name, Set.copyOf(words(b, "not", 20)), text(b, "after"),
                    flag(b, "counts", false), text(b, "click")));
        }
        Ask ask = null;
        if (o.has("ask") && o.get("ask").isJsonObject()) {
            JsonObject a = o.getAsJsonObject("ask");
            ask = new Ask(text(a, "button"), text(a, "title"), flag(a, "prefix", false), number(a, "row", 4, 0, 5), number(a, "col", 0, 0, 8), number(a, "cols", 9, 1, 9),
                    number(a, "height", 18, 10, 108), number(a, "x", 0, -200, 200), number(a, "y", 0, -200, 200),
                    number(a, "pad", 4, 0, 20), number(a, "gap", 4, 0, 20), flag(a, "cover", false),
                    text(a, "back", "#0B0B0C"), number(a, "back_alpha", 100, 0, 100), text(a, "edge", "line"),
                    number(a, "edge_alpha", 0, 0, 100), objects(a, "parts", 20), words(a, "tip", 10), text(a, "tip_at", "under"));
        }
        return new Spec(toggle, List.copyOf(keys), List.copyOf(buttons), text(o, "line"), text(o, "under"), object(o, "cap"),
                flag(o, "light", true), number(o, "again_ms", 700, 150, 5000), number(o, "wait_ms", 3000, 500, 15000),
                number(o, "keep_ms", 400, 0, 3000), ask);
    }

    public static void receive(JsonObject step) {
        run = null;
        if (!step.has("keys") || !step.get("keys").isJsonObject()) return;
        JsonObject o = step.getAsJsonObject("keys");
        if (text(o, "id").isEmpty()) return;
        Map<String, String> words = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : object(o, "words").entrySet())
            if (e.getValue().isJsonPrimitive() && words.size() < 20) words.put(e.getKey(), e.getValue().getAsString());
        run = new Run(text(o, "use"), text(o, "id"), number(o, "want", -1, -1, 1_000_000), flag(o, "ready", true),
                flag(o, "ask", false), words);
        Spec spec = spec();
        if (spec != null) seen.add(spec.toggle().id());
        count(run.id(), number(o, "done", 0, 0, 1_000_000));
    }

    private static Spec spec() {
        return run == null ? null : specs.get(run.use());
    }

    static void count(String id, int nowDone) {
        if (!id.equals(counted)) {
            counted = id;
            done = clicks = from = nowDone;
            waiting.clear();
            astray = false;
            return;
        }
        for (; done < nowDone; done++) waiting.pollFirst();
        clicks = Math.max(clicks, done);
    }

    static int left(long now) {
        Spec spec = spec();
        if (spec == null) return 0;
        while (!waiting.isEmpty() && now - waiting.peekFirst() > spec.waitMs()) waiting.pollFirst();
        return run.want() < 0 ? Integer.MAX_VALUE : run.want() - done - waiting.size();
    }

    static boolean may(Button button, boolean onStep, long now) {
        if (left(now) <= 0) return false;
        return onStep || run.ready() && !astray && (button.after().isEmpty() || button.after().equals(last));
    }

    static void clicked(Button button, String name, boolean onStep, int view, long now) {
        if (button != null && button.counts() && button.name().equals(name) && view != countedView) {
            boolean again = !astray && (button.after().isEmpty() || button.after().equals(last)) && (run.ready() || clicks > from);
            astray = !onStep && !again;
            if (!astray) {
                countedView = view;
                waiting.addLast(now);
                clicks++;
            }
        }
        last = name;
    }

    public static void clicked(Slot slot) {
        Spec spec = spec();
        if (spec == null || !(GameUtil.currentScreen() instanceof AbstractContainerScreen<?> menu)) {
            last = "";
            return;
        }
        clicked(spec.on(title(menu)), name(slot), onStep(slot), System.identityHashCode(menu), System.currentTimeMillis());
    }

    public static JsonObject report() {
        if (run == null) return null;
        JsonObject o = new JsonObject();
        o.addProperty("id", run.id());
        o.addProperty("n", clicks);
        return o;
    }

    public static boolean switched(String toggle) {
        return Boolean.TRUE.equals(ModConfig.get().menuSwitches.get(toggle));
    }

    public static boolean shown(String toggle) {
        AssistClient client = AssistClient.get();
        return switched(toggle) || seen.contains(toggle) || client != null && "true".equals(client.helperText(toggle, "shown"));
    }

    public static List<Toggle> toggles() {
        List<Toggle> out = new ArrayList<>();
        for (Spec s : specs.values()) if (!s.toggle().id().isEmpty() && out.stream().noneMatch(t -> t.id().equals(s.toggle().id()))) out.add(s.toggle());
        return out;
    }

    public static List<Key> keys() {
        List<Key> out = new ArrayList<>();
        for (Spec s : specs.values()) for (Key k : s.keys()) if (out.stream().noneMatch(o -> o.id().equals(k.id()))) out.add(k);
        return out;
    }

    private static boolean available(Spec spec) {
        AssistClient client = AssistClient.get();
        return spec != null && client != null && AssistClient.state().running() && Location.skyBlock()
                && client.allowed(spec.toggle().id());
    }

    private static boolean on(Spec spec) {
        return available(spec) && switched(spec.toggle().id());
    }

    private static boolean onStep(Slot slot) {
        AssistState state = AssistClient.state();
        Step step = state.step();
        return state.running() && state.showTarget() && step.isClick() && step.slot() == slot.index;
    }

    private static String title(AbstractContainerScreen<?> menu) {
        return GameUtil.strip(menu.getTitle().getString()).trim();
    }

    private static String name(Slot slot) {
        return GameUtil.strip(GameUtil.rawName(slot.getItem())).trim();
    }

    private static Slot find(AbstractContainerScreen<?> menu, Button button) {
        for (Slot slot : menu.getMenu().slots) {
            if (slot.container instanceof Inventory || slot.getItem().isEmpty() || !name(slot).equals(button.name())) continue;
            return button.not().contains(BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).toString()) ? null : slot;
        }
        return null;
    }

    private static Target ready(Spec spec, AbstractContainerScreen<?> menu) {
        Button button = spec.on(title(menu));
        Slot slot = button == null ? null : find(menu, button);
        return slot == null || !may(button, onStep(slot), System.currentTimeMillis()) ? null : new Target(spec, button, slot);
    }

    public static Target target(AbstractContainerScreen<?> menu) {
        Spec spec = spec();
        if (!on(spec)) return null;
        Target t = ready(spec, menu);
        return t == null || name(t.button().key()).isEmpty() ? null : t;
    }

    public static boolean finishing(AbstractContainerScreen<?> menu) {
        Spec spec = spec();
        return on(spec) && !waiting.isEmpty() && left(System.currentTimeMillis()) <= 0 && spec.on(title(menu)) != null;
    }

    public static boolean press(AbstractContainerScreen<?> menu, KeyEvent event) {
        Spec spec = spec();
        if (!on(spec)) return false;
        Button button = spec.on(title(menu));
        if (button == null) return false;
        InputConstants.Key key = InputConstants.getKey(event);
        if (spec.keys().stream().noneMatch(k -> is(k.id(), key))) return false;
        if (action != PRESS || !is(button.key(), key)) return true;
        Target t = ready(spec, menu);
        long now = System.currentTimeMillis();
        int view = System.identityHashCode(menu);
        Minecraft mc = Minecraft.getInstance();
        if (t == null || view == pressedView && now - pressedAt < spec.again() || !menu.getMenu().getCarried().isEmpty()
                || mc.gameMode == null || mc.player == null) return true;
        pressedView = view;
        pressedAt = now;
        AssistClient.keyClicked(t.slot());
        String click = button.click();
        mc.gameMode.handleContainerInput(menu.getMenu().containerId, t.slot().index, "right".equals(click) ? 1 : "middle".equals(click) ? 2 : 0,
                "shift".equals(click) ? ContainerInput.QUICK_MOVE : "middle".equals(click) ? ContainerInput.CLONE : ContainerInput.PICKUP, mc.player);
        return true;
    }

    private static boolean is(String id, InputConstants.Key key) {
        InputConstants.Key own = bound(id);
        return !own.equals(InputConstants.UNKNOWN) && own.equals(key);
    }

    private static String full(String key) {
        return key.isEmpty() || key.contains(".") ? key : "key.keyboard." + key.toLowerCase(java.util.Locale.ROOT);
    }

    public static InputConstants.Key bound(String id) {
        String name = ModConfig.get().menuKeys.get(id);
        if (name == null) for (Key k : keys()) if (k.id().equals(id)) name = k.normal();
        try {
            return name == null || name.isBlank() ? InputConstants.UNKNOWN : InputConstants.getKey(name);
        } catch (RuntimeException e) {
            return InputConstants.UNKNOWN;
        }
    }

    public static void bind(String id, InputConstants.Key key) {
        ModConfig cfg = ModConfig.get();
        boolean none = key == null || key.equals(InputConstants.UNKNOWN);
        if (!none) for (Key other : keys()) if (!other.id().equals(id) && is(other.id(), key)) cfg.menuKeys.put(other.id(), "");
        cfg.menuKeys.put(id, none ? "" : key.getName());
        cfg.save();
    }

    public static void defaults() {
        ModConfig cfg = ModConfig.get();
        if (cfg.menuKeys.isEmpty()) return;
        cfg.menuKeys.clear();
        cfg.save();
    }

    public static String name(String id) {
        InputConstants.Key key = bound(id);
        return key.equals(InputConstants.UNKNOWN) ? "" : key.getDisplayName().getString();
    }

    public static String filled(String text) {
        for (Key k : keys()) {
            String at = "{" + k.id() + "}";
            if (!text.contains(at)) continue;
            String name = name(k.id());
            if (name.isEmpty()) return "";
            text = text.replace(at, name);
        }
        return text;
    }

    private static String filled(String text, long now) {
        int left = left(now), want = run.want(), n = want < 0 ? clicks + 1 : Math.clamp(want - left + 1, 1, Math.max(1, want));
        for (Map.Entry<String, String> e : run.words().entrySet()) text = text.replace("{" + e.getKey() + "}", e.getValue());
        return filled(text.replace("{n}", Integer.toString(n)).replace("{of}", Integer.toString(Math.max(0, want)))
                .replace("{left}", Integer.toString(Math.max(0, left))));
    }

    public static String line(AbstractContainerScreen<?> menu) {
        long now = System.currentTimeMillis();
        Spec spec = spec();
        if (menu != null && (target(menu) != null || finishing(menu))) {
            keptLine = filled(spec.line(), now);
            keptUnder = filled(spec.under(), now);
            keptAt = now;
            return keptLine;
        }
        return spec != null && now - keptAt < spec.keep() ? keptLine : "";
    }

    public static String under() {
        return keptUnder;
    }

    private static Label cap(Spec spec) {
        return Label.plain("{key}", "above").with(CAP).with(spec.cap());
    }

    public static boolean drawTarget(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu) {
        Target t = target(menu);
        if (t == null) return false;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) menu;
        int x = acc.bzassist$getLeftPos() + t.slot().x, y = acc.bzassist$getTopPos() + t.slot().y;
        if (t.spec().light()) AssistHud.renderHighlight(g, menu, x, y, "right".equals(t.button().click()));
        cap(t.spec()).draw(g, x, y, Label.values("key", name(t.button().key())));
        return true;
    }

    private static boolean asks(Spec spec, AbstractContainerScreen<?> menu) {
        if (!available(spec) || spec.ask() == null || !run.ask() || run.id().equals(answered) || switched(spec.toggle().id())) return false;
        Ask ask = spec.ask();
        String title = title(menu);
        if (!ask.title().isEmpty()) {
            if (ask.prefix() ? !title.startsWith(ask.title()) : !title.equals(ask.title())) return false;
        } else {
            Button button = spec.on(title);
            if (button == null || !ask.button().isEmpty() && !ask.button().equals(button.key()) || ready(spec, menu) == null) return false;
        }
        var slots = menu.getMenu().slots;
        for (int row = ask.row(); row < ask.row() + (ask.height() + PITCH - 1) / PITCH; row++) {
            for (int col = ask.col(); col < Math.min(COLUMNS, ask.col() + ask.cols()); col++) {
                int i = row * COLUMNS + col;
                if (i >= slots.size() || slots.get(i).container instanceof Inventory) return false;
                if (!ask.cover() && !name(slots.get(i)).isEmpty()) return false;
            }
        }
        return true;
    }

    public static void drawAsk(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, int mouseX, int mouseY) {
        askedOn = null;
        boxes.clear();
        Spec spec = spec();
        if (!asks(spec, menu)) return;
        Ask ask = spec.ask();
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) menu;
        Slot first = menu.getMenu().slots.get(ask.row() * COLUMNS + ask.col());
        Font font = Minecraft.getInstance().font;
        int x0 = acc.bzassist$getLeftPos() + first.x - 1 + ask.x(), y0 = acc.bzassist$getTopPos() + first.y - 1 + ask.y();
        int x1 = x0 + ask.cols() * PITCH, y1 = y0 + ask.height();
        if (ask.backAlpha() > 0) g.fill(x0, y0, x1, y1, AssistHud.argb(Style.color(ask.back(), "panel"), ask.backAlpha() / 100f));
        if (ask.edgeAlpha() > 0) Draw.line(g, x0, y0, x1, y1, AssistHud.argb(Style.color(ask.edge(), "line"), ask.edgeAlpha() / 100f));
        Label cap = cap(spec).put("left", 0, 0);
        int used = 0, parts = 0, spaces = 0;
        for (JsonObject p : ask.parts()) {
            if (p.has("space")) spaces++;
            int w = width(font, cap, p);
            used += w;
            if (w > 0) parts++;
        }
        used += Math.max(0, parts - 1) * ask.gap();
        int room = ask.cols() * PITCH - ask.pad() * 2, spare = Math.max(0, room - used);
        float scale = Math.min(1f, room / (float) Math.max(1, used));
        g.pose().pushMatrix();
        g.pose().translate(x0 + ask.pad(), y0 + ask.height() / 2f);
        g.pose().scale(scale, scale);
        int x = 0;
        for (JsonObject p : ask.parts()) {
            if (p.has("space")) {
                x += spare / spaces;
                continue;
            }
            int w = width(font, cap, p);
            if (w == 0) continue;
            if (p.has("text")) {
                g.text(font, filled(text(p, "text"), System.currentTimeMillis()), x, -4, AssistHud.argb(Style.color(text(p, "color", "text"), "text"), 1f),
                        flag(p, "shadow", false));
            } else if (p.has("key")) {
                cap.draw(g, x + cap.padX() + 1, -8, Label.values("key", name(text(p, "key"))));
            } else if (p.has("button")) {
                int h = number(p, "height", 14, 9, 40);
                Box box = new Box(Math.round(x0 + ask.pad() + x * scale), Math.round(y0 + ask.height() / 2f - h / 2f * scale),
                        Math.round(x0 + ask.pad() + (x + w) * scale), Math.round(y0 + ask.height() / 2f + h / 2f * scale), text(p, "do", "hide"));
                Draw.button(g, font, filled(text(p, "button"), System.currentTimeMillis()), x, -h / 2, x + w, h - h / 2, flag(p, "main", false), true, box.has(mouseX, mouseY), 1f);
                boxes.add(box);
            }
            x += w + ask.gap();
        }
        g.pose().popMatrix();
        askedOn = menu;
        strip = new Box(x0, y0, x1, y1, "");
    }

    private static int width(Font font, Label cap, JsonObject part) {
        if (part.has("gap")) return number(part, "gap", 0, 0, 100);
        if (part.has("text")) return font.width(filled(text(part, "text"), System.currentTimeMillis()));
        if (part.has("button")) return font.width(filled(text(part, "button"), System.currentTimeMillis())) + number(part, "pad", 4, 0, 30) * 2 - 1;
        if (!part.has("key") || name(text(part, "key")).isEmpty()) return 0;
        return cap.width(font, Label.values("key", name(text(part, "key")))) + 2;
    }

    public static boolean tooltip(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, int mouseX, int mouseY) {
        Spec spec = spec();
        if (menu != askedOn || strip == null || !strip.has(mouseX, mouseY) || !asks(spec, menu)) return false;
        List<Component> tip = new ArrayList<>();
        for (String line : spec.ask().tip()) {
            String text = filled(line, System.currentTimeMillis());
            if (!text.isEmpty()) tip.add(Component.literal(text));
        }
        if (tip.isEmpty()) return true;
        boolean mouse = "mouse".equals(spec.ask().tipAt()), above = "above".equals(spec.ask().tipAt());
        int y = above ? strip.y0() - 10 * tip.size() + 6 : strip.y1() + 17;
        g.setComponentTooltipForNextFrame(Minecraft.getInstance().font, tip, mouse ? mouseX : strip.x0() - 8, mouse ? mouseY : y);
        return true;
    }

    public static boolean askPress(AbstractContainerScreen<?> menu, double x, double y) {
        Spec spec = spec();
        if (menu != askedOn || !asks(spec, menu)) return false;
        for (Box box : boxes) {
            if (!box.has(x, y)) continue;
            answered = run.id();
            AssistClient client = AssistClient.get();
            switch (box.action()) {
                case "on", "off" -> client.setMenuSwitch(spec.toggle().id(), "on".equals(box.action()));
                case "settings" -> client.settings();
                case "hide" -> { }
                default -> { if (box.action().startsWith("/flipperx ")) client.command(box.action().substring(10)); }
            }
            return true;
        }
        return false;
    }

    private static JsonObject object(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : new JsonObject();
    }

    private static List<JsonObject> objects(JsonObject o, String key, int most) {
        List<JsonObject> out = new ArrayList<>();
        if (o.has(key) && o.get(key).isJsonArray())
            for (JsonElement e : o.getAsJsonArray(key)) if (e.isJsonObject() && out.size() < most) out.add(e.getAsJsonObject());
        return List.copyOf(out);
    }

    private static List<String> words(JsonObject o, String key, int most) {
        List<String> out = new ArrayList<>();
        if (o.has(key) && o.get(key).isJsonArray())
            for (JsonElement e : o.getAsJsonArray(key)) if (e.isJsonPrimitive() && out.size() < most) out.add(e.getAsString());
        return List.copyOf(out);
    }

    private static String text(JsonObject o, String key) {
        return text(o, key, "");
    }

    private static String text(JsonObject o, String key, String otherwise) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : otherwise;
    }

    private static int number(JsonObject o, String key, int otherwise, int least, int most) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.getAsJsonPrimitive(key).isNumber()
                ? Math.clamp(o.get(key).getAsInt(), least, most) : otherwise;
    }

    private static boolean flag(JsonObject o, String key, boolean otherwise) {
        if (!o.has(key) || !o.get(key).isJsonPrimitive()) return otherwise;
        var v = o.getAsJsonPrimitive(key);
        return v.isNumber() ? v.getAsInt() != 0 : v.getAsBoolean();
    }
}
