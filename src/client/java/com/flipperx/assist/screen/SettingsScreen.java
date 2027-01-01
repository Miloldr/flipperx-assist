package com.flipperx.assist.screen;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.config.ModConfig;
import com.flipperx.assist.game.Compat;
import com.flipperx.assist.game.Location;
import com.flipperx.assist.game.ScreenReader;
import com.flipperx.assist.game.MenuKeys;
import com.flipperx.assist.hud.AssistHud;
import com.flipperx.assist.hud.SlotHighlight;
import com.flipperx.assist.hud.SlotHighlight.Look;
import com.flipperx.assist.hud.SlotHighlight.Pulse;
import com.flipperx.assist.port.Port;
import com.flipperx.assist.port.Ports;
import com.flipperx.assist.ui.Draw;
import com.flipperx.assist.ui.Scene;
import com.flipperx.assist.ui.Style;
import com.flipperx.assist.ui.Style.Tab;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

public final class SettingsScreen extends Screen {
    private static final int ROW_H = Draw.BUTTON_H;
    private static final int ROW_GAP = 5;
    private static final int COL_W = 186;
    private static final int COL_GAP = 8;
    private static final int LINE = 11;
    private static final int PAD = 8;
    private static final int TAB_H = 20;
    private static final int INPUT_W = 78;
    private static final int SWATCH = 10;
    private static final int SWATCH_GAP = 3;
    private static final int RECENT = 4;
    private static final int RECENT_GAP = 8;
    private static final String ACCESS = "access";
    private static final Tab SETUP = new Tab(ACCESS, "Bazaar access", List.of("route.npc", "route.commands", "sign", "tab_fill"));
    private static final int[] SWATCHES = {
            0x3D8BE8, 0xE8A33D, 0xFFFFFF, 0xFFE14D, 0x7DDF3C, 0x3FC8FF, 0xE64CFF, 0xFF4A4A};
    private static final String[][] KEYS = {
            {"start", "Start flipping"}, {"stop", "Stop flipping"}, {"passive", "Passive check in"},
            {"command", "Command shortcut"}, {"unlock", "Override lock"}};

    private boolean firstRun;
    private Tab tab = Style.tabs().getFirst();
    private boolean confirmReset;

    private record Hit(int x0, int y0, int x1, int y1, IntConsumer action) {
        boolean contains(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    private interface Paint {
        void draw(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1);
    }

    private static final class Item {
        final String id, label, value, color;
        final IntConsumer action;
        EditBox box;
        Paint paint;
        boolean wide, header, live = true, main;
        String help;
        int height = ROW_H, x0, y0, x1;

        Item(String id, String label, String value, String color, IntConsumer action) {
            this.id = id;
            this.label = label;
            this.value = value == null ? "" : value;
            this.color = color;
            this.action = action;
        }

        Item wide() { wide = true; return this; }
        Item help(String text) { help = Style.text("help." + id, text); return this; }
        Item off() { live = false; return this; }
    }

    private final ModConfig cfg = ModConfig.get();
    private final SlotHighlight preview = new SlotHighlight();
    private final SlotHighlight secondary = new SlotHighlight();
    private final ItemStack[] previewItems = {new ItemStack(Items.FILLED_MAP), new ItemStack(Items.MAP)};
    private final List<Hit> hits = new ArrayList<>();
    private final long openedAt = System.currentTimeMillis();
    private EditBox hex;
    private final Map<String, EditBox> inputs = new HashMap<>();
    private final Map<String, String> sent = new HashMap<>();
    private int serverVersion = -1;
    private boolean noteShown;
    private List<Item> items = List.of();
    private int bodyX0, bodyX1, footY, bodyH;
    private int viewY0, viewY1, scroll, maxScroll;
    private int clipY0 = Integer.MIN_VALUE, clipY1 = Integer.MAX_VALUE;
    private float a;
    private String capturing;

    public SettingsScreen() {
        super(Component.literal("FlipperX settings"));
    }

    public static SettingsScreen access() {
        SettingsScreen screen = new SettingsScreen();
        screen.firstRun = true;
        screen.tab = SETUP;
        return screen;
    }

    public static SettingsScreen helpers() {
        SettingsScreen screen = new SettingsScreen();
        screen.tab = find("helpers");
        return screen;
    }

    @Override
    public void onClose() {
        if (firstRun && !setup()) select(SETUP);
        else super.onClose();
    }

    private static Tab find(String id) {
        for (Tab t : Style.tabs()) if (t.id().equals(id)) return t;
        return Style.tabs().getFirst();
    }

    private boolean setup() {
        return ACCESS.equals(tab.id());
    }

    private boolean has(String row) {
        return tab.rows().contains(row);
    }

    private void select(Tab next) {
        if (next.equals(tab)) return;
        sendInputs();
        if (has("color")) rememberColor();
        tab = next;
        confirmReset = false;
        capturing = null;
        scroll = 0;
        setFocused(null);
        hits.clear();
        rebuildWidgets();
    }

    private static String helpersNote() {
        AssistClient client = AssistClient.get();
        return client == null ? null : client.helpersNote();
    }

    private static List<JsonObject> serverRows(String section) {
        List<JsonObject> out = new ArrayList<>();
        JsonArray rows = AssistClient.state().serverSettings();
        for (JsonElement e : rows) {
            if (!e.isJsonObject()) continue;
            JsonObject row = e.getAsJsonObject();
            String at = str(row, "section");
            if (section.equals(at.isEmpty() ? "orders" : at)) out.add(row);
        }
        return out;
    }

    private List<JsonObject> serverRows() {
        List<JsonObject> out = new ArrayList<>();
        for (String row : tab.rows()) if (row.startsWith("server.")) out.addAll(serverRows(row.substring(7)));
        return out;
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    @Override
    protected void init() {
        noteShown = helpersNote() != null;
        Scene.hideHud();
        hex = new EditBox(font, 0, 0, INPUT_W - 26, 9, Component.literal("Color"));
        hex.setBordered(false);
        hex.setMaxLength(24);
        hex.setTextColor(0xFFFFFFFF);
        hex.setValue(SlotHighlight.formatColor(Look.of(cfg).rgb()));
        hex.setResponder(text -> {
            Integer rgb = SlotHighlight.parseColor(text);
            if (rgb == null) return;
            String color = SlotHighlight.formatColor(rgb);
            if (color.equals(cfg.highlightColor)) return;
            cfg.highlightColor = color;
            cfg.save();
        });
        if (has("color")) addRenderableWidget(hex);
        if (serverVersion < 0) {
            AssistClient client = AssistClient.get();
            if (client != null) client.requestSettings();
        }
        serverVersion = AssistClient.state().serverSettingsVersion();
        inputs.clear();
        for (JsonObject r : serverRows()) {
            if (!"text".equals(str(r, "kind"))) continue;
            String key = str(r, "key");
            EditBox box = new EditBox(font, 0, 0, INPUT_W, 9, Component.literal(str(r, "label")));
            box.setBordered(false);
            box.setMaxLength(r.has("max") ? Math.max(1, r.get("max").getAsInt()) : 64);
            box.setTextColor(0xFFFFFFFF);
            box.setValue(str(r, "value"));
            sent.put(key, str(r, "value"));
            inputs.put(key, box);
            addRenderableWidget(box);
        }
        arrange();
    }

    private void arrange() {
        boolean tall = height >= 300;
        int w = Math.min(COL_W * 2 + COL_GAP, width - 16);
        items = build();
        boolean single = (w - COL_GAP) / 2 < 150;
        for (Item i : items) {
            fit(i.box);
            int two = Math.min(need(i) * 2 + COL_GAP, width - 16);
            if (!single && !i.wide && !i.header && need(i) * 2 + COL_GAP <= width - 16) w = Math.max(w, two);
        }
        bodyX0 = (width - w) / 2;
        bodyX1 = bodyX0 + w;
        footY = height - (tall ? 42 : 28);
        viewY0 = (tall ? 14 : 6) + TAB_H + (tall ? 20 : 8);
        int col = (w - COL_GAP) / 2, y = 0, at = 0;
        Item last = null;
        for (Item i : items) {
            int need = need(i);
            boolean wide = single || i.wide || i.header || need > col;
            if (wide && need > w && i.paint == null) i.height = ROW_H + LINE;
            if (wide && at == 1) {
                if (!i.header) last.x1 = bodyX1;
                y += ROW_H + ROW_GAP;
                at = 0;
            }
            if (i.header && y > 0) y += 5;
            i.x0 = wide || at == 0 ? bodyX0 : bodyX0 + col + COL_GAP;
            i.x1 = wide ? bodyX1 : i.x0 + col;
            i.y0 = y;
            if (wide || at == 1) {
                y += i.height + (i.header ? 3 : ROW_GAP);
                at = 0;
            } else {
                at = 1;
            }
            last = i;
        }
        if (at == 1) y += ROW_H + ROW_GAP;
        bodyH = Math.max(0, y - ROW_GAP);
        viewY1 = footY - helpRoom() - 6;
        maxScroll = Math.max(0, bodyH - (viewY1 - viewY0));
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        for (Item i : items) {
            if (i.box == null) continue;
            int by = viewY0 - scroll + i.y0 + 7;
            i.box.setX(i.x1 - PAD - font.width(i.box.getValue()) - (i.box.isFocused() ? 6 : 0));
            i.box.setY(by);
            Port.get().visible(i.box, by >= viewY0 && by + 8 <= viewY1);
            if (!Port.get().visible(i.box) && i.box.isFocused()) setFocused(null);
        }
    }

    private int need(Item i) {
        return font.width(i.label) + (i.box != null ? INPUT_W + 8 : font.width(i.value)) + 26;
    }

    private void fit(EditBox box) {
        if (box != null) box.setWidth(Math.min(INPUT_W, font.width(box.getValue()) + 7));
    }

    private int helpRoom() {
        boolean any = false;
        for (Item i : items) any |= i.help != null;
        return any ? LINE * 2 + 4 : 0;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll <= 0 || scrollY == 0) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(scrollY * (ROW_H + ROW_GAP))));
        arrange();
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (AssistClient.state().serverSettingsVersion() != serverVersion || noteShown != (helpersNote() != null)) {
            sendInputs();
            rebuildWidgets();
        }
    }

    private void sendInputs() {
        AssistClient client = AssistClient.get();
        for (Map.Entry<String, EditBox> e : inputs.entrySet()) {
            String value = e.getValue().getValue();
            if (value.equals(sent.get(e.getKey()))) continue;
            sent.put(e.getKey(), value);
            if (client != null) client.setting(e.getKey(), value);
        }
    }

    @Override
    public void removed() {
        Scene.close();
        sendInputs();
        if (has("color")) rememberColor();
        super.removed();
    }

    private void rememberColor() {
        Integer rgb = SlotHighlight.parseColor(cfg.highlightColor);
        if (rgb == null) return;
        for (int preset : SWATCHES) {
            if (preset == rgb) return;
        }
        String color = SlotHighlight.formatColor(rgb);
        if (!cfg.recentColors.isEmpty() && color.equals(cfg.recentColors.get(0))) return;
        cfg.recentColors.remove(color);
        cfg.recentColors.add(0, color);
        while (cfg.recentColors.size() > RECENT) cfg.recentColors.remove(cfg.recentColors.size() - 1);
        cfg.save();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public void extractBackground(GuiGraphicsExtractor g) {
        Port port = Port.get();
        extractBackground(g, port.mouseX(g), port.mouseY(g), port.partialTick(g));
    }

    public void extractRenderState(GuiGraphicsExtractor g) {
        Port port = Port.get();
        extractRenderState(g, port.mouseX(g), port.mouseY(g), port.partialTick(g));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, AssistHud.argb(Style.color("shade"), Style.share("menu_shade") * appear()));
    }

    private float appear() {
        if (cfg.reducedMotion) return 1f;
        return AssistHud.easeOut3(Math.min(1f, (System.currentTimeMillis() - openedAt) / 240f));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        a = appear();
        hits.clear();
        arrange();
        tabs(g, mouseX, mouseY);

        clipY0 = viewY0;
        clipY1 = viewY1;
        g.enableScissor(bodyX0 - 2, viewY0 - 2, bodyX1 + 2, viewY1 + 2);
        String help = null, first = null;
        for (Item i : items) {
            int y0 = viewY0 - scroll + i.y0, y1 = y0 + i.height;
            if (first == null) first = i.help;
            if (y1 < viewY0 - 2 || y0 > viewY1 + 2) continue;
            boolean over = mouseX >= i.x0 && mouseX < i.x1 && mouseY >= Math.max(y0, viewY0) && mouseY < Math.min(y1, viewY1);
            if (over && i.help != null) help = i.help;
            row(g, i, y0, y1, over);
        }
        if (Ports.V264) Port.get().renderWidgets(this, g, mouseX, mouseY, delta);
        else super.extractRenderState(g, mouseX, mouseY, delta);
        g.disableScissor();
        clipY0 = Integer.MIN_VALUE;
        clipY1 = Integer.MAX_VALUE;
        if (maxScroll > 0) {
            int track = viewY1 - viewY0, thumb = Math.max(12, track * track / (track + maxScroll));
            int ty = viewY0 + (track - thumb) * scroll / maxScroll;
            g.fill(bodyX1 + 4, viewY0, bodyX1 + 6, viewY1, Draw.argb("line", 0.18f * a));
            g.fill(bodyX1 + 4, ty, bodyX1 + 6, ty + thumb, Draw.argb("line", 0.6f * a));
        }
        if (help == null) help = first;
        if (help != null) {
            int hy = Math.min(viewY0 + bodyH - scroll + 9, viewY1 + 8);
            for (String line : help.split("\n")) {
                for (var part : font.split(Component.literal(line), bodyX1 - bodyX0)) {
                    if (hy + 8 > footY) break;
                    g.text(font, part, (width - font.width(part)) / 2, hy, Draw.argb("dim", a), true);
                    hy += LINE;
                }
            }
        }
        footer(g, mouseX, mouseY);
    }

    private void tabs(GuiGraphicsExtractor g, int mx, int my) {
        int top = height >= 300 ? 14 : 6;
        if (setup()) {
            String title = Style.text("tab.access", tab.label());
            g.text(font, title, (width - font.width(title)) / 2, top + 6, Draw.argb("text", a), true);
            return;
        }
        List<Tab> all = Style.tabs();
        int each = Math.min(82, (width - 12) / all.size()), x = (width - each * all.size()) / 2;
        for (Tab t : all) {
            boolean on = t.equals(tab), over = mx >= x && mx < x + each && my >= top && my < top + TAB_H;
            if (on) Draw.block(g, x + 1, top, x + each - 1, top + TAB_H, Draw.argb("main", a));
            String label = font.plainSubstrByWidth(t.label(), each - 4);
            g.text(font, label, x + (each - font.width(label) + 1) / 2, top + 6,
                    Draw.argb(on ? "main_text" : over ? "text" : "dim", a), !on);
            hit(x, top, x + each, top + TAB_H, step -> select(t));
            x += each;
        }
    }

    private void row(GuiGraphicsExtractor g, Item i, int y0, int y1, boolean over) {
        if (i.header) {
            g.text(font, i.label, i.x0, y0 + 2, Draw.argb("dim", a), true);
            return;
        }
        Draw.box(g, i.x0, y0, i.x1, y1, over && i.live || i.main || i.box != null && i.box.isFocused(), a);
        if (i.paint != null) i.paint.draw(g, i.x0, y0, i.x1, y1);
        else {
            boolean two = i.height > ROW_H;
            g.text(font, i.label, i.x0 + PAD, y0 + (two ? 6 : 7), Draw.argb("text", a), true);
            if (i.box == null) {
                String value = font.plainSubstrByWidth(i.value, i.x1 - i.x0 - PAD * 2);
                g.text(font, value, two ? i.x0 + PAD : i.x1 - PAD - font.width(value), y0 + (two ? 18 : 7),
                        Draw.argb(i.color, a), true);
            }
        }
        if (i.live && i.action != null) hit(i.x0, y0, i.x1, y1, i.action);
    }

    private void footer(GuiGraphicsExtractor g, int mx, int my) {
        int mid = (bodyX0 + bodyX1) / 2, l1 = mid - COL_GAP / 2, r0 = mid + COL_GAP / 2;
        if (setup()) {
            button(g, "All helpers", bodyX0, l1, false, mx, my, step -> select(find("helpers")));
            button(g, "Start flipping", r0, bodyX1, true, mx, my,
                    step -> { if (step > 0) AssistClient.get().startFromSetup(); });
            return;
        }
        boolean resets = false;
        for (String row : tab.rows()) resets |= !row.startsWith("server.");
        for (JsonObject row : serverRows()) resets |= row.has("default");
        if (resets) {
            String reset = confirmReset ? "Confirm reset" : "Reset " + tab.label().toLowerCase(java.util.Locale.ROOT);
            button(g, reset, bodyX0, l1, false, mx, my, step -> {
                if (confirmReset) reset();
                confirmReset = !confirmReset;
            });
        }
        button(g, Style.text("settings.done", "Done"), resets ? r0 : bodyX0, bodyX1, true, mx, my, step -> onClose());
    }

    private void button(GuiGraphicsExtractor g, String label, int x0, int x1, boolean main, int mx, int my, IntConsumer action) {
        boolean over = mx >= x0 && mx < x1 && my >= footY && my < footY + Draw.BUTTON_H;
        Draw.button(g, font, label, x0, footY, x1, footY + Draw.BUTTON_H, main, true, over, a);
        hit(x0, footY, x1, footY + Draw.BUTTON_H, action);
    }

    private List<Item> build() {
        List<Item> out = new ArrayList<>();
        for (String id : tab.rows()) {
            if (id.startsWith("server.")) {
                List<JsonObject> rows = serverRows(id.substring(7));
                for (JsonObject r : rows) {
                    Item i = serverItem(r);
                    if (i != null) out.add(i);
                }
                if (rows.isEmpty() && tab.rows().size() == 1) {
                    Item i = new Item(id, AssistClient.state().linked() ? "No order settings available."
                            : "Link your account for order settings.", "", "dim", null);
                    i.header = true;
                    out.add(i);
                }
                continue;
            }
            Item i = id.startsWith("switch.") ? switchItem(id.substring(7)) : !id.startsWith("key.") ? localItem(id)
                    : menuKey(id.substring(4)) != null ? menuKeyItem(menuKey(id.substring(4))) : keyItem(id.substring(4));
            if (i != null) out.add(i);
        }
        if ("helpers".equals(tab.id())) {
            for (MenuKeys.Toggle t : MenuKeys.toggles()) if (!listed("switch." + t.id())) add(out, switchItem(t.id()));
        } else if ("controls".equals(tab.id())) {
            for (MenuKeys.Key k : MenuKeys.keys()) if (!listed("key." + k.id())) add(out, menuKeyItem(k));
        }
        if (noteShown && helpersNote() != null && (has("access") || setup())) {
            Item note = new Item("note", helpersNote(), "", "warn", null);
            note.header = true;
            out.add(note);
        }
        return out;
    }

    private static Item toggle(String id, String label, boolean on, Runnable flip) {
        return new Item(id, Style.text("row." + id, label), on ? "On" : "Off", on ? "good" : "dim", step -> flip.run());
    }

    private static Item choice(String id, String label, String value, IntConsumer action) {
        return new Item(id, Style.text("row." + id, label), value, "Off".equals(value) ? "dim" : "On".equals(value) ? "good" : "text", action);
    }

    private Item localItem(String id) {
        Look look = Look.of(cfg);
        AssistClient client = AssistClient.get();
        boolean noCookie = noCookie();
        return switch (id) {
            case "access" -> choice(id, "Bazaar access", cfg.npcRoute || noCookie ? "Bazaar NPC" : "Commands",
                    step -> { if (!noCookie) setNpcRoute(!cfg.npcRoute); })
                    .help(noCookie ? "Commands need an active Booster Cookie."
                            : "Use the NPC in the Hub and /bz elsewhere with a Cookie.");
            case "sign" -> signItem();
            case "misclick" -> helperItem(id, "Block misclicks", cfg.blockMisclicks)
                    .help("Blocks nearby wrong slots and wrong mouse buttons.\nA third try on the same slot in 4 seconds goes through.");
            case "tab_fill" -> setup() && (cfg.npcRoute || noCookie) ? null : helperItem(id, "Tab fills commands", cfg.tabFill)
                    .help("Press / to open chat. Tab fills the command.\nPress Enter to send it.");
            case "autocommand" -> {
                KeyMapping key = client == null ? null : client.key("command");
                yield helperItem(id, "Command shortcut", cfg.autocommand).help(key == null || key.isUnbound()
                        ? "Set a Command shortcut key in Controls."
                        : "Press " + key.getTranslatedKeyMessage().getString() + " to send the suggested command.\nClose any open menu first.");
            }
            case "goto" -> noCookie && !cfg.gotoButton
                    ? new Item(id, "Go to item after cancel", "Needs Cookie", "dim", null).off().help("This shortcut needs a Booster Cookie.")
                    : helperItem(id, "Go to item after cancel", cfg.gotoButton)
                    .help("After cancelling a buy order, click Go to item\nto close the menu and run a /bz search.");
            case "comeback" -> toggle(id, "Tell me when to come back", cfg.comebackReminders,
                    () -> setComebackReminders(!cfg.comebackReminders));
            case "discord" -> toggle(id, "Discord status", cfg.discordStatus, () -> setDiscordStatus(!cfg.discordStatus));
            case "fill" -> toggle(id, "Fill", look.fill(), () -> save(() -> cfg.highlightFill = !look.fill()));
            case "line" -> choice(id, "Line", look.width() == 2 ? "Thick" : "Thin",
                    step -> save(() -> cfg.highlightWidth = look.width() == 2 ? 1 : 2));
            case "pulse" -> choice(id, "Pulse", look.pulse().label,
                    step -> save(() -> cfg.highlightPulse = cycle(Pulse.values(), look.pulse(), step).name()));
            case "slot_labels" -> toggle(id, "Slot labels", cfg.slotLabels, () -> save(() -> cfg.slotLabels = !cfg.slotLabels));
            case "motion" -> toggle(id, "Reduced motion", cfg.reducedMotion, () -> save(() -> cfg.reducedMotion = !cfg.reducedMotion));
            case "preview" -> {
                Item i = new Item(id, "", "", "text", null).wide().off();
                i.height = 30;
                i.paint = (g, x0, y0, x1, y1) -> drawPreview(g, x0, y0, x1, look);
                yield i;
            }
            case "color" -> {
                Item i = new Item(id, "Color", "", "text", null).wide().off();
                i.box = hex;
                i.paint = (g, x0, y0, x1, y1) -> {
                    g.text(font, "Color", x0 + PAD, y0 + 7, Draw.argb("text", a), true);
                    drawSwatches(g, x1 - PAD - INPUT_W + 18, x0 + PAD + font.width("Color") + 8, y0, look);
                };
                yield i;
            }
            case "route.npc", "route.commands" -> routeItem(id.endsWith("npc"));
            default -> null;
        };
    }

    private void save(Runnable change) {
        change.run();
        cfg.save();
    }

    private Item serverItem(JsonObject r) {
        String key = str(r, "key"), text = str(r, "label"), help = str(r, "help");
        AssistClient client = AssistClient.get();
        Item out;
        switch (str(r, "kind")) {
            case "choice" -> {
                List<String[]> options = new ArrayList<>();
                if (r.has("options") && r.get("options").isJsonArray()) {
                    for (JsonElement e : r.getAsJsonArray("options")) {
                        if (!e.isJsonObject()) continue;
                        options.add(new String[]{str(e.getAsJsonObject(), "value"), str(e.getAsJsonObject(), "label")});
                    }
                }
                if (options.isEmpty()) return null;
                String current = str(r, "value");
                int at = 0;
                for (int i = 0; i < options.size(); i++) if (options.get(i)[0].equals(current)) at = i;
                int index = at;
                out = choice(key, text, options.get(at)[1], step -> {
                    if (client != null) client.setting(key, options.get(Math.floorMod(index + step, options.size()))[0]);
                });
            }
            case "button" -> out = new Item(key, text, str(r, "action"), "text", step -> {
                if (client != null) client.setting(key, "press");
            });
            case "text" -> {
                EditBox box = inputs.get(key);
                out = new Item(key, text, "", "text", step -> setFocused(box));
                out.box = box;
            }
            default -> {
                out = new Item(key, text, "", "dim", null);
                out.header = true;
                out.height = LINE;
            }
        }
        return help.isEmpty() ? out : out.help(help);
    }

    private static void add(List<Item> out, Item item) {
        if (item != null) out.add(item);
    }

    private static boolean listed(String row) {
        return Style.tabs().stream().anyMatch(t -> t.rows().contains(row));
    }

    private static MenuKeys.Key menuKey(String id) {
        for (MenuKeys.Key k : MenuKeys.keys()) if (k.id().equals(id)) return k;
        return null;
    }

    private Item switchItem(String id) {
        for (MenuKeys.Toggle t : MenuKeys.toggles()) {
            if (!t.id().equals(id) || !MenuKeys.shown(id)) continue;
            Item i = helperItem(id, t.label(), MenuKeys.switched(id));
            String help = MenuKeys.filled(t.help());
            return help.isEmpty() ? i : i.help(help);
        }
        return null;
    }

    private Item menuKeyItem(MenuKeys.Key key) {
        if (!MenuKeys.shown(key.toggle())) return null;
        boolean waiting = key.id().equals(capturing);
        String name = MenuKeys.name(key.id());
        Item i = new Item(key.id(), Style.text("row.key." + key.id(), key.label()), waiting ? "Press a key" : name.isEmpty() ? "None" : name,
                name.isEmpty() && !waiting ? "dim" : "text", step -> {
            setFocused(null);
            if (step < 0) MenuKeys.bind(key.id(), null);
            capturing = step < 0 ? null : key.id();
        });
        i.main = waiting;
        return i.help(capturing != null ? "Esc cancels, Backspace clears." : !key.help().isEmpty() ? key.help()
                : "Click to change a key. Right click clears it.");
    }

    private static KeyMapping keyFor(String which) {
        AssistClient client = AssistClient.get();
        return client == null || which == null ? null : client.key(which);
    }

    private Item keyItem(String which) {
        String label = which;
        for (String[] k : KEYS) if (k[0].equals(which)) label = k[1];
        label = Style.text("row.key." + which, label);
        KeyMapping key = keyFor(which);
        if (key == null) return new Item(which, label, "?", "dim", null).off();
        boolean waiting = which.equals(capturing);
        String clash = waiting ? null : clashWith(key);
        String shown = waiting ? "Press a key" : key.isUnbound() ? "None" : key.getTranslatedKeyMessage().getString();
        Item i = new Item(which, label, shown, clash != null ? "bad" : key.isUnbound() && !waiting ? "dim" : "text", step -> {
            setFocused(null);
            if (step < 0) {
                bind(key, InputConstants.UNKNOWN);
                capturing = null;
            } else {
                capturing = which;
            }
        });
        i.main = waiting;
        return i.help(capturing != null ? "Esc cancels, Backspace clears." : clash != null ? "Also used by " + clash + "."
                : "Click to change a key. Right click clears it.");
    }

    private static String clashWith(KeyMapping key) {
        if (key.isUnbound()) return null;
        for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
            KeyMapping.Category c = other.getCategory();
            if (c == KeyMapping.Category.DEBUG || c == KeyMapping.Category.CREATIVE
                    || c == KeyMapping.Category.SPECTATOR) continue;
            if (key == keyFor("unlock") && c != KeyMapping.Category.INVENTORY && c != key.getCategory()) continue;
            if (other != key && key.same(other)) return Component.translatable(other.getName()).getString();
        }
        return null;
    }

    private static void bind(KeyMapping key, InputConstants.Key to) {
        key.setKey(to);
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (menuKey(capturing) != null) {
            int pressed = event.key();
            if (pressed != Compat.KEY_ESCAPE) MenuKeys.bind(capturing,
                    pressed == Compat.KEY_BACKSPACE || pressed == Compat.KEY_DELETE ? null : InputConstants.getKey(event));
            capturing = null;
            return true;
        }
        KeyMapping key = keyFor(capturing);
        if (key == null) {
            if (event.hasControlDown() && event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_TAB) {
                List<Tab> all = Style.tabs();
                select(all.get(Math.floorMod(all.indexOf(tab) + (event.hasShiftDown() ? -1 : 1), all.size())));
                return true;
            }
            return super.keyPressed(event);
        }
        int code = event.key();
        if (code != Compat.KEY_ESCAPE) {
            boolean clear = code == Compat.KEY_BACKSPACE || code == Compat.KEY_DELETE;
            bind(key, clear ? InputConstants.UNKNOWN : InputConstants.getKey(event));
        }
        capturing = null;
        return true;
    }

    private boolean noCookie() {
        return Location.skyBlock() && ScreenReader.noCookie();
    }

    private String signHelp() {
        AssistClient client = AssistClient.get();
        if (client != null && !client.allowed("autosign")) return "Sign help is unavailable on this account.";
        if (cfg.supersign) return "Assist fills and submits searches, amounts and prices.";
        return switch (cfg.signMode()) {
            case "prefill" -> "Check the filled sign and press Enter.";
            case "clipboard" -> "Paste the copied value and press Enter.";
            default -> "Enter each value yourself.";
        };
    }

    private String commandHelp() {
        AssistClient client = AssistClient.get();
        String key = client == null ? null : client.autocommandKey();
        if (key != null) return "Press " + key + " to send the suggested command.";
        if (cfg.tabFill && client != null && client.allowed("tab_fill"))
            return "Press /, then Tab. Enter sends the command.";
        return "Type the command shown in the HUD.";
    }

    private Item routeItem(boolean npc) {
        AssistClient client = AssistClient.get();
        boolean noCookie = noCookie(), byNpc = noCookie || cfg.npcRoute;
        String area = client == null ? "" : client.accessArea();
        boolean mouseOnly = byNpc && "hub".equals(area) && cfg.supersign && client.allowed("autosign");
        String help = !npc ? noCookie ? "Requires an active Booster Cookie."
                : byNpc ? "Use /bz anywhere with a Booster Cookie." : commandHelp()
                : "away".equals(area) && byNpc
                ? noCookie ? "Go to the Hub with /hub to use the NPC." : "Use /bz here. The NPC takes over in the Hub."
                : mouseOnly ? "Stand by the NPC in the Hub to flip with your mouse." : "Open the Bazaar at the NPC in the Hub.";
        boolean selected = npc == byNpc, live = npc || !noCookie;
        Item i = new Item(npc ? "npc" : "commands", npc ? "Bazaar NPC" : "Commands", "", "text", step -> setNpcRoute(npc)).wide();
        if (!live) i.off();
        i.height = 34;
        i.main = selected;
        String note = npc ? mouseOnly ? "No keyboard needed" : "Recommended" : "";
        i.paint = (g, x0, y0, x1, y1) -> {
            Draw.line(g, x0 + PAD, y0 + 6, x0 + PAD + 9, y0 + 15, Draw.argb(selected ? "text" : "dim", a));
            if (selected) g.fill(x0 + PAD + 2, y0 + 8, x0 + PAD + 7, y0 + 13, Draw.argb("text", a));
            g.text(font, i.label, x0 + PAD + 15, y0 + 7, Draw.argb(live ? "text" : "dim", a), true);
            g.text(font, note, x1 - PAD - font.width(note), y0 + 7, Draw.argb("good", a), true);
            g.text(font, font.plainSubstrByWidth(help, x1 - x0 - PAD * 2 - 15), x0 + PAD + 15, y0 + 19, Draw.argb("dim", a), true);
        };
        return i;
    }

    private Item helperItem(String helper, String text, boolean on) {
        AssistClient assist = AssistClient.get();
        if (assist != null && !assist.allowed(helper)) {
            String unavailable = assist.helperText(helper, "label");
            return choice(helper, text, unavailable == null ? "Off" : unavailable, step -> assist.premium(helper));
        }
        String key = "autocommand".equals(helper) && on && assist != null ? assist.autocommandKey() : null;
        Item i = new Item(helper, Style.text("row." + helper, text), !on ? "Off" : key != null ? key : "On",
                on ? "good" : "dim", step -> setHelper(helper, !on));
        return i;
    }

    private Item signItem() {
        AssistClient assist = AssistClient.get();
        if (assist != null && !assist.allowed("autosign")) {
            String unavailable = assist.helperText("autosign", "label");
            return choice("sign", "Sign helper", unavailable == null ? "Off" : unavailable, step -> assist.premium("autosign"))
                    .help(signHelp());
        }
        String mode = cfg.supersign ? "supersign" : cfg.signMode();
        int at = Arrays.asList(ModConfig.SIGN_MODES).indexOf(mode);
        String shown = switch (mode) {
            case "prefill" -> "Fill only";
            case "supersign" -> "Fill and close";
            case "clipboard" -> "Clipboard";
            default -> "Off";
        };
        Item item = choice("sign", "Sign helper", shown, step -> {
            String next = ModConfig.SIGN_MODES[Math.floorMod(at + step, ModConfig.SIGN_MODES.length)];
            if (assist != null) assist.signMode(next);
        }).help(signHelp());
        return setup() ? item.wide() : item;
    }

    private void setHelper(String helper, boolean on) {
        AssistClient assist = AssistClient.get();
        if (assist == null) return;
        switch (helper) {
            case "autocommand" -> assist.setAutocommand(on);
            case "goto" -> assist.setGoto(on, this);
            case "misclick" -> assist.setMisclick(on);
            case "tab_fill" -> assist.tabFill(on);
            default -> assist.setMenuSwitch(helper, on);
        }
    }

    private void drawPreview(GuiGraphicsExtractor g, int x0, int y0, int x1, Look look) {
        for (int i = 0; i < 2; i++) {
            int x = x0 + PAD + i * (x1 - x0) / 2, y = y0 + 5;
            g.fill(x, y, x + 20, y + 20, AssistHud.argb(0x8B8B8B, a));
            g.item(previewItems[i], x + 2, y + 2);
            g.nextStratum();
            (i == 0 ? preview : secondary).draw(g, this, x + 2, y + 2, look, i == 1);
            g.text(font, i == 0 ? "Left click" : "Right click", x + 28, y + 6, Draw.argb("text", a), true);
        }
    }

    private void drawSwatches(GuiGraphicsExtractor g, int rightEdge, int leftEdge, int rowY, Look look) {
        int span = SWATCHES.length * SWATCH + (SWATCHES.length - 1) * SWATCH_GAP;
        List<Integer> recent = new ArrayList<>();
        for (String c : cfg.recentColors) {
            Integer rgb = SlotHighlight.parseColor(c);
            if (rgb == null) continue;
            int more = recent.size() * (SWATCH + SWATCH_GAP) + SWATCH + RECENT_GAP;
            if (rightEdge - span - more < leftEdge) break;
            recent.add(rgb);
        }
        int sx = rightEdge - span - (recent.isEmpty() ? 0 : recent.size() * (SWATCH + SWATCH_GAP) - SWATCH_GAP + RECENT_GAP);
        int sy = rowY + (ROW_H - SWATCH) / 2;
        for (int i = 0; i < recent.size(); i++) {
            swatch(g, recent.get(i), sx, sy, look);
            sx += SWATCH + (i == recent.size() - 1 ? RECENT_GAP : SWATCH_GAP);
        }
        for (int rgb : SWATCHES) {
            swatch(g, rgb, sx, sy, look);
            sx += SWATCH + SWATCH_GAP;
        }
    }

    private void swatch(GuiGraphicsExtractor g, int rgb, int sx, int sy, Look look) {
        if (rgb == look.rgb()) Draw.line(g, sx - 2, sy - 2, sx + SWATCH + 2, sy + SWATCH + 2, Draw.argb("text", a));
        g.fill(sx, sy, sx + SWATCH, sy + SWATCH, AssistHud.argb(rgb, a));
        hit(sx - 1, sy - 1, sx + SWATCH + 1, sy + SWATCH + 1, step -> {
            cfg.highlightColor = SlotHighlight.formatColor(rgb);
            cfg.save();
            hex.setValue(cfg.highlightColor);
        });
    }

    private void hit(int x0, int y0, int x1, int y1, IntConsumer action) {
        y0 = Math.max(y0, clipY0);
        y1 = Math.min(y1, clipY1);
        if (y1 > y0) hits.add(new Hit(x0, y0, x1, y1, action));
    }

    private void reset() {
        if (has("color")) {
            cfg.highlightColor = Look.DEFAULT_COLOR;
            cfg.highlightFill = Look.DEFAULT.fill();
            cfg.highlightWidth = Look.DEFAULT.width();
            cfg.highlightPulse = Look.DEFAULT.pulse().name();
            cfg.slotLabels = true;
            cfg.reducedMotion = false;
            cfg.save();
            hex.setValue(cfg.highlightColor);
            return;
        }
        if (!serverRows().isEmpty() || has("comeback")) {
            if (has("comeback") && !cfg.comebackReminders) setComebackReminders(true);
            AssistClient client = AssistClient.get();
            for (JsonObject row : serverRows()) {
                if (client != null && row.has("default") && !str(row, "value").equals(str(row, "default")))
                    client.setting(str(row, "key"), str(row, "default"));
            }
            return;
        }
        if (has("access")) {
            boolean hadTab = cfg.tabFill;
            String hadSign = cfg.supersign ? "supersign" : cfg.signMode();
            boolean hadCommand = cfg.autocommand, hadGoto = cfg.gotoButton, hadMisclick = cfg.blockMisclicks;
            ModConfig defaults = new ModConfig();
            cfg.tabFill = defaults.tabFill;
            cfg.signMode("off");
            cfg.supersign = defaults.supersign;
            cfg.autocommand = false;
            cfg.gotoButton = false;
            List<String> hadSwitches = cfg.menuSwitches.entrySet().stream().filter(e -> e.getValue()).map(Map.Entry::getKey).toList();
            cfg.menuSwitches.clear();
            cfg.blockMisclicks = defaults.blockMisclicks;
            cfg.save();
            AssistClient assist = AssistClient.get();
            if (assist != null && hadTab != cfg.tabFill) assist.helperChanged("tab_fill", cfg.tabFill);
            if (assist != null && !hadSign.equals(cfg.supersign ? "supersign" : cfg.signMode())) assist.helperChanged("autosign", assist.signHelperOn());
            if (assist != null && hadCommand) assist.helperChanged("autocommand", false);
            if (assist != null && hadGoto) assist.helperChanged("goto", false);
            if (assist != null) hadSwitches.forEach(id -> assist.helperChanged(id, false));
            if (assist != null && hadMisclick != cfg.blockMisclicks) assist.helperChanged("misclick", cfg.blockMisclicks);
            if (cfg.npcRoute != defaults.npcRoute) setNpcRoute(defaults.npcRoute);
            return;
        }
        capturing = null;
        MenuKeys.defaults();
        boolean keysChanged = false;
        for (String[] k : KEYS) {
            KeyMapping key = keyFor(k[0]);
            if (key == null || key.isDefault()) continue;
            key.setKey(key.getDefaultKey());
            keysChanged = true;
        }
        if (keysChanged) {
            KeyMapping.resetMapping();
            Minecraft.getInstance().options.save();
        }
    }

    private static void setNpcRoute(boolean on) {
        AssistClient client = AssistClient.get();
        if (client != null) {
            client.setNpcRoute(on);
            return;
        }
        ModConfig cfg = ModConfig.get();
        cfg.npcRoute = on;
        cfg.save();
    }

    private static void setDiscordStatus(boolean on) {
        AssistClient client = AssistClient.get();
        if (client != null) {
            client.setDiscordStatus(on);
            return;
        }
        ModConfig cfg = ModConfig.get();
        cfg.discordStatus = on;
        cfg.save();
    }

    private static void setComebackReminders(boolean on) {
        AssistClient client = AssistClient.get();
        if (client != null) {
            client.comebackReminders(on, true);
            return;
        }
        ModConfig cfg = ModConfig.get();
        cfg.comebackReminders = on;
        cfg.save();
    }

    private static <E> E cycle(E[] values, E current, int step) {
        int i = 0;
        while (i < values.length && values[i] != current) i++;
        return values[Math.floorMod(i + step, values.length)];
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x(), my = event.y();
        capturing = null;
        for (Hit hit : hits) {
            if (!hit.contains(mx, my)) continue;
            if (my < viewY1) confirmReset = false;
            setFocused(null);
            hit.action().accept(Compat.button(event.button()) == 1 ? -1 : 1);
            return true;
        }
        if (my < viewY0 || my >= viewY1) {
            setFocused(null);
            return true;
        }
        return super.mouseClicked(event, doubled);
    }
}
