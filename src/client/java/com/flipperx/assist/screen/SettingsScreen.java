package com.flipperx.assist.screen;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.config.ModConfig;
import com.flipperx.assist.game.Compat;
import com.flipperx.assist.game.Location;
import com.flipperx.assist.game.ScreenReader;
import com.flipperx.assist.hud.AssistHud;
import com.flipperx.assist.hud.SlotHighlight;
import com.flipperx.assist.hud.SlotHighlight.Look;
import com.flipperx.assist.hud.SlotHighlight.Pulse;
import com.flipperx.assist.port.Port;
import com.flipperx.assist.port.Ports;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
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
    private static final int PAD = 10;
    private static final int MAX_W = 336;
    private static final int LINE = 11;
    private static final int ROW = 18;
    private static final int CONTROL_H = 15;
    private static final int VALUE_W = 96;
    private static final int BUTTON_H = 20;
    private static final int SWATCH = 10;
    private static final int SWATCH_GAP = 3;
    private static final int HEX_W = 52;
    private static final int RECENT = 4;
    private static final int RECENT_GAP = 8;
    private static final int HEADER = 44;
    private static final int PREVIEW_H = 24;
    private static final String[] TABS = {"Controls", "Helpers", "Alerts", "Appearance", "Orders"};
    private static final int ACCESS = -1;
    private boolean firstRun;
    private int tab;
    private boolean confirmReset;

    private static final int CARD = 0x131416;
    private static final int BUTTON = 0x1E1E1E;
    private static final int[] SWATCHES = {
            0x3D8BE8, 0xE8A33D, 0xFFFFFF, 0xFFE14D, 0x7DDF3C, 0x3FC8FF, 0xE64CFF, 0xFF4A4A};
    private static final int CLASH = 0xFF5A5A;
    private static final String[][] KEYS = {
            {"start", "Start flipping"}, {"stop", "Stop flipping"}, {"passive", "Passive check-in"},
            {"command", "Command shortcut"}, {"unlock", "Override lock"}};
    private static final int KEYS_H = 5 + LINE + 5 + ROW * KEYS.length + 4 + 1;

    private record Hit(int x0, int y0, int x1, int y1, IntConsumer action) {
        boolean contains(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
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
    private final Map<EditBox, Integer> inputY = new HashMap<>();
    private int cardX0, cardY0, cardX1, cardY1;
    private int viewY0, viewY1, scroll, maxScroll;
    private int clipY0 = Integer.MIN_VALUE, clipY1 = Integer.MAX_VALUE;
    private float a;
    private String capturing;

    public SettingsScreen() {
        super(Component.literal("Bazaar Assist settings"));
    }

    public static SettingsScreen access() {
        SettingsScreen screen = new SettingsScreen();
        screen.firstRun = true;
        screen.tab = ACCESS;
        return screen;
    }

    public static SettingsScreen helpers() {
        SettingsScreen screen = new SettingsScreen();
        screen.tab = 1;
        return screen;
    }

    @Override
    public void onClose() {
        if (firstRun && tab != ACCESS) select(ACCESS);
        else super.onClose();
    }

    private static final int FOOTER = 8 + BUTTON_H + PAD;
    private static final int COLOR_ROW = PREVIEW_H + 6;

    private int serverTop() {
        return tab == 2 ? ROW * 2 + 5 : 0;
    }

    private int bodyHeight() {
        return switch (tab) {
            case ACCESS -> 133;
            case 0 -> KEYS_H;
            case 1 -> ROW * 6 + noteHeight() + LINE * 2 + 5;
            case 3 -> COLOR_ROW + ROW * 7;
            default -> serverTop() + serverRows().size() * ROW;
        };
    }

    private void select(int next) {
        if (next == tab) return;
        sendInputs();
        if (tab == 3) rememberColor();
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

    private static int noteHeight() {
        return helpersNote() == null ? 0 : LINE + 2;
    }

    private List<JsonObject> serverRows() {
        List<JsonObject> out = new ArrayList<>();
        JsonArray rows = AssistClient.state().serverSettings();
        if (tab != 2 && tab != 4) return out;
        for (JsonElement e : rows) {
            if (!e.isJsonObject()) continue;
            JsonObject row = e.getAsJsonObject();
            if ("alerts".equals(str(row, "section")) == (tab == 2)) out.add(row);
        }
        return out;
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    @Override
    protected void init() {
        noteShown = helpersNote() != null;
        int w = Math.min(MAX_W, width - 24);
        int body = bodyHeight();
        int header = tab == ACCESS ? 26 : HEADER;
        int h = Math.min(Math.max(tab == ACCESS ? 0 : 232, header + PAD + body + FOOTER), height - 16);
        cardX0 = (width - w) / 2;
        cardY0 = Math.max(8, (height - h) / 2);
        cardX1 = cardX0 + w;
        cardY1 = cardY0 + h;
        viewY0 = cardY0 + header + PAD;
        viewY1 = cardY1 - FOOTER;
        maxScroll = Math.max(0, body - (viewY1 - viewY0));
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        inputY.clear();

        int boxX = cardX1 - PAD - HEX_W;
        int boxY = COLOR_ROW + (ROW - CONTROL_H) / 2;
        hex = new EditBox(font, boxX + 5, 0, HEX_W - 7, 8, Component.literal("Color"));
        if (tab == 3) inputY.put(hex, boxY + 4);
        hex.setBordered(false);
        hex.setMaxLength(24);
        hex.setTextColor(0xFFE8E8E8);
        hex.setValue(SlotHighlight.formatColor(Look.of(cfg).rgb()));
        hex.setResponder(text -> {
            Integer rgb = SlotHighlight.parseColor(text);
            if (rgb == null) return;
            String color = SlotHighlight.formatColor(rgb);
            if (color.equals(cfg.highlightColor)) return;
            cfg.highlightColor = color;
            cfg.save();
        });
        if (tab == 3) addRenderableWidget(hex);

        if (serverVersion < 0) {
            AssistClient client = AssistClient.get();
            if (client != null) client.requestSettings();
        }
        serverVersion = AssistClient.state().serverSettingsVersion();
        inputs.clear();
        int y = serverTop();
        for (JsonObject r : serverRows()) {
            if ("text".equals(str(r, "kind"))) {
                String key = str(r, "key");
                int x0 = cardX1 - PAD - VALUE_W;
                int y0 = y + (ROW - CONTROL_H) / 2;
                EditBox box = new EditBox(font, x0 + 5, 0, VALUE_W - 7, 8, Component.literal(str(r, "label")));
                inputY.put(box, y0 + 4);
                box.setBordered(false);
                box.setMaxLength(r.has("max") ? Math.max(1, r.get("max").getAsInt()) : 64);
                box.setTextColor(0xFFE8E8E8);
                box.setValue(str(r, "value"));
                sent.put(key, str(r, "value"));
                inputs.put(key, box);
                addRenderableWidget(box);
            }
            y += ROW;
        }
        placeInputs();
    }

    private void placeInputs() {
        int top = viewY0 - scroll;
        for (Map.Entry<EditBox, Integer> e : inputY.entrySet()) {
            EditBox box = e.getKey();
            int y = top + e.getValue();
            box.setY(y);
            Port.get().visible(box, y >= viewY0 && y + 8 <= viewY1);
            if (!Port.get().visible(box) && box.isFocused()) setFocused(null);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll <= 0 || scrollY == 0) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(scrollY * ROW)));
        placeInputs();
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
        sendInputs();
        if (tab == 3) rememberColor();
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
        g.fill(0, 0, width, height, AssistHud.argb(0x000000, 0.38f * appear()));
    }

    private float appear() {
        if (cfg.reducedMotion) return 1f;
        return AssistHud.easeOut3(Math.min(1f, (System.currentTimeMillis() - openedAt) / 240f));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        a = appear();
        hits.clear();
        Font f = font;
        Look look = Look.of(cfg);

        g.fill(cardX0, cardY0, cardX1, cardY1, color(CARD));
        box(g, cardX0, cardY0, cardX1, cardY1, color(AssistHud.BORDER));
        int left = cardX0 + PAD, right = cardX1 - PAD, y = viewY0 - scroll;
        placeInputs();
        g.enableScissor(cardX0 + 1, viewY0, cardX1 - 1, viewY1);
        clipY0 = viewY0;
        clipY1 = viewY1;

        if (tab == ACCESS) {
            drawAccess(g, f, left, right, y, mouseX, mouseY);
        } else if (tab == 3) {
            drawPreview(g, left, y, look);
            y += COLOR_ROW;
            label(g, f, "Color", left, y);
            drawSwatches(g, right - HEX_W - 8, left + f.width("Color") + 8, y, look, mouseX, mouseY);
            int boxY = y + (ROW - CONTROL_H) / 2;
            g.fill(right - HEX_W, boxY, right, boxY + CONTROL_H, color(BUTTON));
            box(g, right - HEX_W, boxY, right, boxY + CONTROL_H, color(hex.isFocused() ? 0x5A5A5A : 0x3A3A3A));
            y += ROW;

            label(g, f, "Fill", left, y);
            value(g, f, look.fill() ? "On" : "Off", right, y, mouseX, mouseY, step -> {
                cfg.highlightFill = !look.fill();
                cfg.save();
            });
            y += ROW;

            label(g, f, "Line", left, y);
            value(g, f, look.width() == 2 ? "Thick" : "Thin", right, y, mouseX, mouseY, step -> {
                cfg.highlightWidth = look.width() == 2 ? 1 : 2;
                cfg.save();
            });
            y += ROW;

            label(g, f, "Pulse", left, y);
            value(g, f, look.pulse().label, right, y, mouseX, mouseY, step -> {
                cfg.highlightPulse = cycle(Pulse.values(), look.pulse(), step).name();
                cfg.save();
            });
            y += ROW;

            label(g, f, "Slot labels", left, y);
            value(g, f, cfg.slotLabels ? "On" : "Off", right, y, mouseX, mouseY, step -> {
                cfg.slotLabels = !cfg.slotLabels;
                cfg.save();
            });
            y += ROW;
            label(g, f, "Reduced motion", left, y);
            value(g, f, cfg.reducedMotion ? "On" : "Off", right, y, mouseX, mouseY, step -> {
                cfg.reducedMotion = !cfg.reducedMotion;
                cfg.save();
            });
            y += ROW;
            label(g, f, "HUD details", left, y);
            value(g, f, cfg.fullHud ? "Full" : "Compact", right, y, mouseX, mouseY, step -> {
                cfg.fullHud = !cfg.fullHud;
                cfg.save();
            });
        } else if (tab == 1) {
            drawHelpers(g, f, left, right, y, mouseX, mouseY);
        } else if (tab == 0) {
            int keysY = y;
            y += LINE + 5;
            String hint = capturing != null ? "Esc cancels, Backspace clears" : "Right click clears";
            for (String[] k : KEYS) {
                String clash = keyRow(g, f, k[0], k[1], left, right, y, mouseX, mouseY);
                if (clash != null && capturing == null) hint = clash;
                y += ROW;
            }
            g.text(f, "Keys", left, keysY, color(AssistHud.TEXT), false);
            int room = right - left - f.width("Keys") - 12;
            while (f.width(hint) > room && hint.length() > 1) hint = hint.substring(0, hint.length() - 1);
            g.text(f, hint, right - f.width(hint), keysY, color(AssistHud.DIM), false);
        } else {
            if (tab == 2) {
                label(g, f, "Tell me when to come back", left, y);
                value(g, f, cfg.comebackReminders ? "On" : "Off", right, y, mouseX, mouseY,
                        step -> setComebackReminders(!cfg.comebackReminders));
                y += ROW;

                label(g, f, "Discord status", left, y);
                value(g, f, cfg.discordStatus ? "On" : "Off", right, y, mouseX, mouseY,
                        step -> setDiscordStatus(!cfg.discordStatus));
                y += ROW;

            }
            y = viewY0 - scroll + serverTop();
            List<JsonObject> rows = serverRows();
            if (rows.isEmpty() && tab == 4) {
                g.text(f, AssistClient.state().linked() ? "No order settings available." : "Link your account for order settings.",
                        left, y, color(AssistHud.DIM), false);
            }
            for (JsonObject r : rows) {
                serverRow(g, f, r, left, right, y, mouseX, mouseY);
                y += ROW;
            }
        }

        if (Ports.V264) Port.get().renderWidgets(this, g, mouseX, mouseY, delta);
        else super.extractRenderState(g, mouseX, mouseY, delta);
        g.disableScissor();
        clipY0 = Integer.MIN_VALUE;
        clipY1 = Integer.MAX_VALUE;

        if (maxScroll > 0) {
            int track = viewY1 - viewY0;
            int thumb = Math.max(12, track * track / (track + maxScroll));
            int ty = viewY0 + (track - thumb) * scroll / maxScroll;
            g.fill(cardX1 - 4, viewY0, cardX1 - 2, viewY1, color(0x1E1E1E));
            g.fill(cardX1 - 4, ty, cardX1 - 2, ty + thumb, color(0x5A5A5A));
            if (scroll < maxScroll) g.fill(left, viewY1 - 1, right, viewY1, color(AssistHud.BORDER));
        }
        if (tab == ACCESS) {
            g.text(f, "Bazaar access", left, cardY0 + 10, color(AssistHud.TEXT), false);
            g.text(f, "Bazaar Assist", right - f.width("Bazaar Assist"), cardY0 + 10, color(AssistHud.DIM), false);
            int bottom = viewY1 + 8;
            g.fill(left, viewY1, right, viewY1 + 1, color(AssistHud.BORDER));
            button(g, f, "All helpers", left, bottom, left + 92, bottom + BUTTON_H, mouseX, mouseY,
                    step -> select(1));
            button(g, f, "Start flipping", right - 112, bottom, right, bottom + BUTTON_H, mouseX, mouseY,
                    step -> { if (step > 0) AssistClient.get().startFromSetup(); });
            return;
        }
        g.text(f, "Bazaar Assist settings", left, cardY0 + 10, color(AssistHud.TEXT), false);
        String escape = firstRun ? "Esc to go back" : "Esc to close";
        g.text(f, escape, right - f.width(escape), cardY0 + 10, color(AssistHud.DIM), false);
        int room = right - left;
        for (String name : TABS) room -= f.width(name);
        int tx = left;
        g.fill(left, viewY0 - PAD, right, viewY0 - PAD + 1, color(AssistHud.BORDER));
        for (int i = 0; i < TABS.length; i++) {
            int index = i, end = tx + f.width(TABS[i]);
            boolean hover = mouseX >= tx - 3 && mouseX < end + 3 && mouseY >= cardY0 + 23 && mouseY < viewY0 - PAD;
            g.text(f, TABS[i], tx, cardY0 + 29, color(tab == i ? AssistHud.AMBER : hover ? AssistHud.TEXT : AssistHud.DIM), false);
            if (tab == i) g.fill(tx, viewY0 - PAD - 1, end, viewY0 - PAD + 1, color(AssistHud.AMBER));
            hit(tx - 3, cardY0 + 23, end + 3, viewY0 - PAD, step -> select(index));
            tx = end + room / (TABS.length - 1);
        }
        y = viewY1 + 8;
        g.fill(left, viewY1, right, viewY1 + 1, color(AssistHud.BORDER));
        button(g, f, "Done", right - 74, y, right, y + BUTTON_H, mouseX, mouseY, step -> onClose());
        if (tab != 4 || serverRows().stream().anyMatch(r -> r.has("default"))) {
            String reset = confirmReset ? "Confirm reset" : "Reset " + TABS[tab].toLowerCase(java.util.Locale.ROOT);
            button(g, f, reset, left, y, left + 122, y + BUTTON_H, mouseX, mouseY, step -> {
                if (confirmReset) reset();
                confirmReset = !confirmReset;
            });
        }
    }

    private void serverRow(GuiGraphicsExtractor g, Font f, JsonObject r, int left, int right, int y,
                           int mouseX, int mouseY) {
        String kind = str(r, "kind"), key = str(r, "key"), text = str(r, "label");
        AssistClient client = AssistClient.get();
        switch (kind) {
            case "header" -> g.text(f, text, left, y + (ROW - 7) / 2, color(AssistHud.TEXT), false);
            case "choice" -> {
                label(g, f, text, left, y);
                List<String[]> options = new ArrayList<>();
                if (r.has("options") && r.get("options").isJsonArray()) {
                    for (JsonElement e : r.getAsJsonArray("options")) {
                        if (!e.isJsonObject()) continue;
                        options.add(new String[]{str(e.getAsJsonObject(), "value"), str(e.getAsJsonObject(), "label")});
                    }
                }
                if (options.isEmpty()) return;
                String current = str(r, "value");
                int at = 0;
                for (int i = 0; i < options.size(); i++) if (options.get(i)[0].equals(current)) at = i;
                int index = at;
                value(g, f, options.get(at)[1], right, y, mouseX, mouseY, step -> {
                    if (client != null) client.setting(key, options.get(Math.floorMod(index + step, options.size()))[0]);
                });
            }
            case "button" -> {
                label(g, f, text, left, y);
                value(g, f, str(r, "action"), right, y, mouseX, mouseY, step -> {
                    if (client != null) client.setting(key, "press");
                });
            }
            case "text" -> {
                label(g, f, text, left, y);
                EditBox box = inputs.get(key);
                int boxY = y + (ROW - CONTROL_H) / 2;
                g.fill(right - VALUE_W, boxY, right, boxY + CONTROL_H, color(BUTTON));
                box(g, right - VALUE_W, boxY, right, boxY + CONTROL_H,
                        color(box != null && box.isFocused() ? 0x5A5A5A : 0x3A3A3A));
            }
            default -> label(g, f, text, left, y);
        }
    }

    private static KeyMapping keyFor(String which) {
        AssistClient client = AssistClient.get();
        return client == null || which == null ? null : client.key(which);
    }

    private String keyRow(GuiGraphicsExtractor g, Font f, String which, String text, int left, int right, int y,
                          int mouseX, int mouseY) {
        label(g, f, text, left, y);
        KeyMapping key = keyFor(which);
        if (key == null) {
            value(g, f, "?", right, y, mouseX, mouseY, step -> {});
            return null;
        }
        boolean waiting = which.equals(capturing);
        String shown = waiting ? "Press a key" : key.isUnbound() ? "None" : key.getTranslatedKeyMessage().getString();
        String clash = waiting ? null : clashWith(key);
        int tint = waiting ? AssistHud.AMBER : clash != null ? CLASH : -1;
        int y0 = y + (ROW - CONTROL_H) / 2;
        button(g, f, shown, right - VALUE_W, y0, right, y0 + CONTROL_H, mouseX, mouseY, tint, step -> {
            setFocused(null);
            if (step < 0) {
                bind(key, InputConstants.UNKNOWN);
                capturing = null;
            } else {
                capturing = which;
            }
        });
        boolean hover = mouseX >= left && mouseX < right && mouseY >= Math.max(y, clipY0)
                && mouseY < Math.min(y + ROW, clipY1);
        return hover && clash != null ? "Also used by " + clash : null;
    }

    private static String clashWith(KeyMapping key) {
        if (key.isUnbound()) return null;
        for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
            KeyMapping.Category c = other.getCategory();
            if (c == KeyMapping.Category.DEBUG || c == KeyMapping.Category.CREATIVE
                    || c == KeyMapping.Category.SPECTATOR) continue;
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
        KeyMapping key = keyFor(capturing);
        if (key == null) {
            if (event.hasControlDown() && event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_TAB) {
                select(Math.floorMod(tab + (event.hasShiftDown() ? -1 : 1), TABS.length));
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

    private void drawAccess(GuiGraphicsExtractor g, Font f, int left, int right, int y, int mx, int my) {
        AssistClient client = AssistClient.get();
        String area = client.accessArea();
        boolean unavailable = noCookie(), npc = unavailable || cfg.npcRoute;
        boolean mouseOnly = npc && "hub".equals(area) && cfg.supersign && client.allowed("autosign");
        String help = "away".equals(area) && npc
                ? unavailable ? "Go to the Hub with /hub to use the NPC." : "Use /bz here. The NPC takes over in the Hub."
                : mouseOnly ? "Stand by the NPC in the Hub to flip with your mouse." : "Open the Bazaar at the NPC in the Hub.";
        route(g, f, left, right, y, mx, my, true, npc, false, "Bazaar NPC",
                mouseOnly ? "No keyboard needed" : "Recommended", help);
        route(g, f, left, right, y + 34, mx, my, false, !npc, unavailable, "Commands", "",
                unavailable ? "Requires an active Booster Cookie."
                        : npc ? "Use /bz anywhere with a Booster Cookie." : commandHelp());
        y += 73;
        signRow(g, f, right, left, y, mx, my);
        g.text(f, signHelp(), left, y + ROW + 2, color(AssistHud.DIM), false);
        if (!npc) helperRow(g, f, "Tab fills commands", "tab_fill", cfg.tabFill, right, left, y + 33, mx, my);
        else if (helpersNote() != null) g.text(f, helpersNote(), left, y + 36, color(AssistHud.DIM), false);
    }

    private void route(GuiGraphicsExtractor g, Font f, int left, int right, int y, int mx, int my,
                       boolean npc, boolean selected, boolean disabled, String label, String note, String help) {
        boolean hover = !disabled && mx >= left && mx < right && my >= y && my < y + 31;
        g.fill(left, y, right, y + 31, color(selected ? 0x303030 : hover ? 0x272727 : BUTTON));
        if (selected) g.fill(left, y, left + 2, y + 31, color(AssistHud.TEXT));
        box(g, left + 8, y + 6, left + 16, y + 14, color(selected ? AssistHud.TEXT : AssistHud.DIM));
        if (selected) g.fill(left + 10, y + 8, left + 14, y + 12, color(AssistHud.TEXT));
        g.text(f, label, left + 22, y + 6, color(disabled ? AssistHud.DIM : AssistHud.TEXT), false);
        g.text(f, note, right - 8 - f.width(note), y + 6, color(AssistHud.AMBER), false);
        g.text(f, help, left + 22, y + 18, color(AssistHud.DIM), false);
        if (!disabled) hit(left, y, right, y + 31, step -> setNpcRoute(npc));
    }

    private void drawHelpers(GuiGraphicsExtractor g, Font f, int left, int right, int y, int mx, int my) {
        int focus = mx >= left && mx < right && my >= y && my < y + ROW * 6 ? (my - y) / ROW : 1;
        boolean unavailable = noCookie();
        label(g, f, "Bazaar access", left, y);
        value(g, f, cfg.npcRoute || unavailable ? "Bazaar NPC" : "Commands", right, y, mx, my,
                step -> { if (!unavailable) setNpcRoute(!cfg.npcRoute); });
        signRow(g, f, right, left, y + ROW, mx, my);
        helperRow(g, f, "Block misclicks", "misclick", cfg.blockMisclicks, right, left, y + ROW * 2, mx, my);
        helperRow(g, f, "Tab fills commands", "tab_fill", cfg.tabFill, right, left, y + ROW * 3, mx, my);
        helperRow(g, f, "Command shortcut", "autocommand", cfg.autocommand, right, left, y + ROW * 4, mx, my);
        if (unavailable && !cfg.gotoButton) {
            label(g, f, "Go to item after cancel", left, y + ROW * 5);
            label(g, f, "Needs Cookie", right - VALUE_W + 10, y + ROW * 5);
        } else {
            helperRow(g, f, "Go to item after cancel", "goto", cfg.gotoButton, right, left, y + ROW * 5, mx, my);
        }
        y += ROW * 6 + 4;
        if (noteShown && helpersNote() != null) {
            g.text(f, helpersNote(), left, y, color(AssistHud.AMBER), false);
            y += LINE + 2;
        }
        KeyMapping key = AssistClient.get() == null ? null : AssistClient.get().key("command");
        String help = switch (focus) {
            case 0 -> unavailable ? "Commands need an active Booster Cookie."
                    : "Use the NPC in the Hub and /bz elsewhere with a Cookie.";
            case 2 -> "Blocks nearby wrong slots and wrong mouse buttons.\nA third try on the same slot in 4 seconds goes through.";
            case 3 -> "Press / to open chat. Tab fills the command.\nPress Enter to send it.";
            case 4 -> key == null || key.isUnbound() ? "Set a Command shortcut key in Controls."
                    : "Press " + key.getTranslatedKeyMessage().getString() + " to send the suggested command.\nClose any open menu first.";
            case 5 -> unavailable ? "This shortcut needs a Booster Cookie."
                    : "After cancelling a buy order, click Go to item\nto close the menu and run a /bz search.";
            default -> signHelp();
        };
        for (String line : help.split("\n")) {
            g.text(f, line, left, y, color(AssistHud.DIM), false);
            y += LINE;
        }
    }

    private void helperRow(GuiGraphicsExtractor g, Font f, String text, String helper, boolean on,
                           int right, int left, int y, int mouseX, int mouseY) {
        label(g, f, text, left, y);
        AssistClient assist = AssistClient.get();
        if (assist != null && !assist.allowed(helper)) {
            String unavailable = assist.helperText(helper, "label");
            value(g, f, unavailable == null ? "Off" : unavailable, right, y, mouseX, mouseY,
                    step -> assist.premium(helper));
            return;
        }
        String key = "autocommand".equals(helper) && on && assist != null ? assist.autocommandKey() : null;
        value(g, f, !on ? "Off" : key != null ? key : "On", right, y, mouseX, mouseY, step -> setHelper(helper, !on));
    }

    private void signRow(GuiGraphicsExtractor g, Font f, int right, int left, int y, int mouseX, int mouseY) {
        label(g, f, "Sign helper", left, y);
        AssistClient assist = AssistClient.get();
        if (assist != null && !assist.allowed("autosign")) {
            String unavailable = assist.helperText("autosign", "label");
            value(g, f, unavailable == null ? "Off" : unavailable, right, y, mouseX, mouseY,
                    step -> assist.premium("autosign"));
            return;
        }
        String mode = cfg.supersign ? "supersign" : cfg.signMode();
        int at = Arrays.asList(ModConfig.SIGN_MODES).indexOf(mode);
        String shown = switch (mode) {
            case "prefill" -> "Fill only";
            case "supersign" -> "Fill and close";
            case "clipboard" -> "Clipboard";
            default -> "Off";
        };
        value(g, f, shown, right, y, mouseX, mouseY, step -> {
            String next = ModConfig.SIGN_MODES[Math.floorMod(at + step, ModConfig.SIGN_MODES.length)];
            if (assist != null) assist.signMode(next);
        });
    }

    private void setHelper(String helper, boolean on) {
        AssistClient assist = AssistClient.get();
        if (assist == null) return;
        switch (helper) {
            case "autocommand" -> assist.setAutocommand(on);
            case "goto" -> assist.setGoto(on, this);
            case "misclick" -> assist.setMisclick(on);
            default -> assist.tabFill(on);
        }
    }

    private void drawPreview(GuiGraphicsExtractor g, int px, int py, Look look) {
        for (int i = 0; i < 2; i++) {
            int x = px + i * (cardX1 - cardX0 - 2 * PAD) / 2;
            g.fill(x, py, x + 22, py + 22, color(0xC6C6C6));
            g.fill(x + 2, py + 2, x + 20, py + 20, color(0x8B8B8B));
            g.item(previewItems[i], x + 3, py + 3);
            g.nextStratum();
            (i == 0 ? preview : secondary).draw(g, this, x + 3, py + 3, look, i == 1);
            g.text(font, i == 0 ? "Left click" : "Right click", x + 29, py + 7, color(AssistHud.TEXT), false);
        }
    }

    private void drawSwatches(GuiGraphicsExtractor g, int rightEdge, int leftEdge, int rowY, Look look,
                              int mouseX, int mouseY) {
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
        int sy = rowY + (ROW - SWATCH) / 2;
        for (int i = 0; i < recent.size(); i++) {
            swatch(g, recent.get(i), sx, sy, look, mouseX, mouseY);
            sx += SWATCH + (i == recent.size() - 1 ? RECENT_GAP : SWATCH_GAP);
        }
        for (int rgb : SWATCHES) {
            swatch(g, rgb, sx, sy, look, mouseX, mouseY);
            sx += SWATCH + SWATCH_GAP;
        }
    }

    private void swatch(GuiGraphicsExtractor g, int rgb, int sx, int sy, Look look, int mouseX, int mouseY) {
        boolean picked = rgb == look.rgb();
        boolean hover = mouseX >= sx - 1 && mouseX < sx + SWATCH + 1 && mouseY >= Math.max(sy - 1, clipY0)
                && mouseY < Math.min(sy + SWATCH + 1, clipY1);
        if (picked || hover) {
            box(g, sx - 2, sy - 2, sx + SWATCH + 2, sy + SWATCH + 2,
                    color(picked ? AssistHud.TEXT : 0x5A5A5A));
        }
        g.fill(sx, sy, sx + SWATCH, sy + SWATCH, color(rgb));
        hit(sx - 1, sy - 1, sx + SWATCH + 1, sy + SWATCH + 1, step -> {
            cfg.highlightColor = SlotHighlight.formatColor(rgb);
            cfg.save();
            hex.setValue(cfg.highlightColor);
        });
    }

    private void label(GuiGraphicsExtractor g, Font f, String text, int x, int rowY) {
        g.text(f, text, x, rowY + (ROW - 7) / 2, color(AssistHud.DIM), false);
    }

    private void value(GuiGraphicsExtractor g, Font f, String text, int right, int rowY, int mouseX, int mouseY,
                       IntConsumer action) {
        int y0 = rowY + (ROW - CONTROL_H) / 2;
        button(g, f, text, right - VALUE_W, y0, right, y0 + CONTROL_H, mouseX, mouseY, action);
    }

    private void button(GuiGraphicsExtractor g, Font f, String label, int x0, int y0, int x1, int y1,
                        int mouseX, int mouseY, IntConsumer action) {
        button(g, f, label, x0, y0, x1, y1, mouseX, mouseY, -1, action);
    }

    private void button(GuiGraphicsExtractor g, Font f, String label, int x0, int y0, int x1, int y1,
                        int mouseX, int mouseY, int tint, IntConsumer action) {
        boolean hover = mouseX >= x0 && mouseX < x1 && mouseY >= Math.max(y0, clipY0) && mouseY < Math.min(y1, clipY1);
        boolean primary = "Done".equals(label) || "Start flipping".equals(label);
        g.fill(x0, y0, x1, y1, color(primary ? (hover ? 0xFFCA74 : AssistHud.AMBER) : hover ? 0x2E2E2E : BUTTON));
        box(g, x0, y0, x1, y1, color(hover ? 0x5A5A5A : 0x3A3A3A));
        int text = primary ? 0x101010 : tint >= 0 ? tint : hover ? AssistHud.AMBER : AssistHud.TEXT;
        g.text(f, label, x0 + (x1 - x0 - f.width(label)) / 2 + 1, y0 + (y1 - y0 - 7) / 2,
                color(text), false);
        hit(x0, y0, x1, y1, action);
    }

    private void hit(int x0, int y0, int x1, int y1, IntConsumer action) {
        y0 = Math.max(y0, clipY0);
        y1 = Math.min(y1, clipY1);
        if (y1 > y0) hits.add(new Hit(x0, y0, x1, y1, action));
    }

    private void reset() {
        if (tab == 3) {
            cfg.highlightColor = Look.DEFAULT_COLOR;
            cfg.highlightFill = Look.DEFAULT.fill();
            cfg.highlightWidth = Look.DEFAULT.width();
            cfg.highlightPulse = Look.DEFAULT.pulse().name();
            cfg.slotLabels = true;
            cfg.fullHud = cfg.reducedMotion = false;
            cfg.save();
            hex.setValue(cfg.highlightColor);
            return;
        }
        if (tab == 2 || tab == 4) {
            if (tab == 2 && !cfg.comebackReminders) setComebackReminders(true);
            AssistClient client = AssistClient.get();
            for (JsonObject row : serverRows()) {
                if (client != null && row.has("default") && !str(row, "value").equals(str(row, "default")))
                    client.setting(str(row, "key"), str(row, "default"));
            }
            return;
        }
        if (tab == 1) {
            boolean hadTab = cfg.tabFill;
            String hadSign = cfg.supersign ? "supersign" : cfg.signMode();
            boolean hadCommand = cfg.autocommand, hadGoto = cfg.gotoButton, hadMisclick = cfg.blockMisclicks;
            ModConfig defaults = new ModConfig();
            cfg.tabFill = defaults.tabFill;
            cfg.signMode("off");
            cfg.supersign = defaults.supersign;
            cfg.autocommand = false;
            cfg.gotoButton = false;
            cfg.blockMisclicks = defaults.blockMisclicks;
            cfg.save();
            AssistClient assist = AssistClient.get();
            if (assist != null && hadTab != cfg.tabFill) assist.helperChanged("tab_fill", cfg.tabFill);
            if (assist != null && !hadSign.equals(cfg.supersign ? "supersign" : cfg.signMode())) assist.helperChanged("autosign", assist.signHelperOn());
            if (assist != null && hadCommand) assist.helperChanged("autocommand", false);
            if (assist != null && hadGoto) assist.helperChanged("goto", false);
            if (assist != null && hadMisclick != cfg.blockMisclicks) assist.helperChanged("misclick", cfg.blockMisclicks);
            if (cfg.npcRoute != defaults.npcRoute) setNpcRoute(defaults.npcRoute);
            return;
        }
        capturing = null;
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

    private static void box(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y0 + 1, argb);
        g.fill(x0, y1 - 1, x1, y1, argb);
        g.fill(x0, y0, x0 + 1, y1, argb);
        g.fill(x1 - 1, y0, x1, y1, argb);
    }

    private int color(int rgb) {
        return AssistHud.argb(rgb, a);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x(), my = event.y();
        capturing = null;
        for (Hit hit : hits) {
            if (!hit.contains(mx, my)) continue;
            if (my < viewY1) confirmReset = false;
            hit.action().accept(Compat.button(event.button()) == 1 ? -1 : 1);
            if (tab != 3 || !hex.isMouseOver(mx, my)) setFocused(null);
            return true;
        }
        if (mx < cardX0 || mx >= cardX1 || my < cardY0 || my >= cardY1) {
            onClose();
            return true;
        }
        if (my < viewY0 || my >= viewY1) {
            setFocused(null);
            return true;
        }
        return super.mouseClicked(event, doubled);
    }
}
