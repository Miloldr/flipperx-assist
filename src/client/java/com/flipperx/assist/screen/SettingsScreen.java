package com.flipperx.assist.screen;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.config.ModConfig;
import com.flipperx.assist.game.Compat;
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
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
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
    private static final int MAX_W = 280;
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
    private static final int PREVIEW_ROWS = 3;
    private static final int PREVIEW_W = 176;
    private static final int PREVIEW_H = PREVIEW_ROWS * 18 + 24;
    private static final long PREVIEW_STEP_MS = 1800;

    private static final int CARD = 0x121212;
    private static final int BUTTON = 0x1E1E1E;
    private static final int[] SWATCHES = {
            0x3D8BE8, 0xE8A33D, 0xFFFFFF, 0xFFE14D, 0x7DDF3C, 0x3FC8FF, 0xE64CFF, 0xFF4A4A};
    private static final int[] PREVIEW_PATH = {15, 16, 10};
    private static final int PREVIEW_RIGHT = 1;
    private static final int CLASH = 0xFF5A5A;
    private static final String[][] KEYS = {
            {"start", "Start"}, {"stop", "Stop"}, {"passive", "Passive"}, {"command", "Autocommand"}};
    private static final int KEYS_H = 5 + LINE + 5 + ROW * KEYS.length + 4 + 1;

    private record Hit(int x0, int y0, int x1, int y1, IntConsumer action) {
        boolean contains(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    private final ModConfig cfg = ModConfig.get();
    private final SlotHighlight preview = new SlotHighlight();
    private final ItemStack[] previewItems = new ItemStack[PREVIEW_ROWS * 9];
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
        for (int i = 0; i < previewItems.length; i++) previewItems[i] = new ItemStack(Compat.item("black_stained_glass_pane"));
        previewItems[10] = new ItemStack(Items.GOLDEN_HORSE_ARMOR);
        previewItems[11] = new ItemStack(Items.HOPPER);
        previewItems[13] = shiny(Items.DIAMOND_BLOCK);
        previewItems[15] = new ItemStack(Items.FILLED_MAP);
        previewItems[16] = new ItemStack(Items.MAP);
        previewItems[21] = new ItemStack(Items.ARROW);
    }

    private static ItemStack shiny(Item item) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return stack;
    }

    private static final int FOOTER = 8 + BUTTON_H + PAD;
    private static final int COLOR_ROW = LINE + 5 + PREVIEW_H + 8;

    private static int serverTop() {
        return COLOR_ROW + ROW * 4 + 4 + 1 + 5 + ROW * 8 + noteHeight() + 4 + 1 + KEYS_H + 5;
    }

    private static int bodyHeight() {
        int rows = serverRows().size();
        return serverTop() - 5 + (rows > 0 ? 5 + ROW * rows + 4 + 1 : 0);
    }

    private static String helpersNote() {
        AssistClient client = AssistClient.get();
        return client == null ? null : client.helpersNote();
    }

    private static int noteHeight() {
        return helpersNote() == null ? 0 : LINE + 2;
    }

    private static List<JsonObject> serverRows() {
        List<JsonObject> out = new ArrayList<>();
        JsonArray rows = AssistClient.state().serverSettings();
        for (JsonElement e : rows) if (e.isJsonObject()) out.add(e.getAsJsonObject());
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
        int h = Math.min(PAD + body + FOOTER, Math.max(PAD + ROW * 3 + FOOTER, height - 16));
        cardX0 = (width - w) / 2;
        cardY0 = Math.max(8, (height - h) / 2);
        cardX1 = cardX0 + w;
        cardY1 = cardY0 + h;
        viewY0 = cardY0 + PAD;
        viewY1 = cardY1 - FOOTER;
        maxScroll = Math.max(0, body - (viewY1 - viewY0));
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        inputY.clear();

        int boxX = cardX1 - PAD - HEX_W;
        int boxY = COLOR_ROW + (ROW - CONTROL_H) / 2;
        hex = new EditBox(font, boxX + 5, 0, HEX_W - 7, 8, Component.literal("Color"));
        inputY.put(hex, boxY + 4);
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
        addRenderableWidget(hex);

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
                sent.putIfAbsent(key, str(r, "value"));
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
        rememberColor();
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

        g.text(f, "Slot highlight", left, y, color(AssistHud.TEXT), false);
        y += LINE + 5;

        int px = cardX0 + (cardX1 - cardX0 - PREVIEW_W) / 2;
        drawPreview(g, px, y, look);
        y += PREVIEW_H + 8;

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

        y += 4;
        g.fill(left, y, right, y + 1, color(AssistHud.BORDER));
        y += 1 + 5;

        helperRow(g, f, "Tab fills the command", "tab_fill", cfg.tabFill, right, left, y, mouseX, mouseY);
        y += ROW;

        signRow(g, f, right, left, y, mouseX, mouseY);
        y += ROW;

        helperRow(g, f, "Autocommand", "autocommand", cfg.autocommand, right, left, y, mouseX, mouseY);
        y += ROW;

        helperRow(g, f, "Go to button after a cancel", "goto", cfg.gotoButton, right, left, y, mouseX, mouseY);
        y += ROW;

        helperRow(g, f, "Block misclicks", "misclick", cfg.blockMisclicks, right, left, y, mouseX, mouseY);
        y += ROW;

        String note = helpersNote();
        if (note != null && noteShown) {
            g.text(f, note, left, y + 1, color(AssistHud.AMBER), false);
            y += LINE + 2;
        }

        label(g, f, "Interact with bazaar via", left, y);
        value(g, f, cfg.npcRoute ? "NPC" : "Commands", right, y, mouseX, mouseY,
                step -> setNpcRoute(!cfg.npcRoute));
        y += ROW;

        label(g, f, "Tell me when to come back", left, y);
        value(g, f, cfg.comebackReminders ? "On" : "Off", right, y, mouseX, mouseY,
                step -> setComebackReminders(!cfg.comebackReminders));
        y += ROW;

        label(g, f, "Discord status", left, y);
        value(g, f, cfg.discordStatus ? "On" : "Off", right, y, mouseX, mouseY,
                step -> setDiscordStatus(!cfg.discordStatus));
        y += ROW;

        y += 4;
        g.fill(left, y, right, y + 1, color(AssistHud.BORDER));
        y += 1;

        y += 5;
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
        y += 4;
        g.fill(left, y, right, y + 1, color(AssistHud.BORDER));
        y += 1;

        List<JsonObject> rows = serverRows();
        if (!rows.isEmpty()) {
            y += 5;
            for (JsonObject r : rows) {
                serverRow(g, f, r, left, right, y, mouseX, mouseY);
                y += ROW;
            }
            y += 4;
            g.fill(left, y, right, y + 1, color(AssistHud.BORDER));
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
        y = viewY1 + 8;

        String done = "Done";
        int doneX0 = right - f.width(done) - 24;
        button(g, f, done, doneX0, y, right, y + BUTTON_H, mouseX, mouseY, step -> onClose());
        String reset = "Reset";
        int resetX1 = doneX0 - 4;
        button(g, f, reset, resetX1 - f.width(reset) - 24, y, resetX1, y + BUTTON_H, mouseX, mouseY,
                step -> reset());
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
        if (key == null) return super.keyPressed(event);
        int code = event.key();
        if (code != Compat.KEY_ESCAPE) {
            boolean clear = code == Compat.KEY_BACKSPACE || code == Compat.KEY_DELETE;
            bind(key, clear ? InputConstants.UNKNOWN : InputConstants.getKey(event));
        }
        capturing = null;
        return true;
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
        value(g, f, on ? "On" : "Off", right, y, mouseX, mouseY, step -> setHelper(helper, !on));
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
            case "prefill" -> "Prefill";
            case "supersign" -> "Supersign";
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
        int w = PREVIEW_W, h = PREVIEW_H;
        g.fill(px, py, px + w, py + h, color(0xC6C6C6));
        g.fill(px, py, px + w - 1, py + 1, color(0xFFFFFF));
        g.fill(px, py, px + 1, py + h - 1, color(0xFFFFFF));
        g.fill(px + 1, py + h - 1, px + w, py + h, color(0x555555));
        g.fill(px + w - 1, py + 1, px + w, py + h, color(0x555555));
        for (int i = 0; i < previewItems.length; i++) {
            int sx = px + 8 + (i % 9) * 18, sy = py + 8 + (i / 9) * 18;
            g.fill(sx - 1, sy - 1, sx + 17, sy + 17, color(0x8B8B8B));
            g.fill(sx - 1, sy - 1, sx + 16, sy, color(0x373737));
            g.fill(sx - 1, sy, sx, sy + 16, color(0x373737));
            g.fill(sx, sy + 16, sx + 17, sy + 17, color(0xFFFFFF));
            g.fill(sx + 16, sy, sx + 17, sy + 16, color(0xFFFFFF));
            g.item(previewItems[i], sx, sy);
        }
        long t = System.currentTimeMillis() - openedAt;
        int stop = (int) ((t / PREVIEW_STEP_MS) % PREVIEW_PATH.length);
        int slot = PREVIEW_PATH[stop];
        boolean right = stop == PREVIEW_RIGHT;
        preview.draw(g, this, px + 8 + (slot % 9) * 18, py + 8 + (slot / 9) * 18, look, right);
        String says = right ? "Corners: right click" : "Outline: left click";
        g.text(font, says, px + w - 6 - font.width(says), py + h - 11, color(0x3F3F3F), false);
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
        g.fill(x0, y0, x1, y1, color(hover ? 0x2E2E2E : BUTTON));
        box(g, x0, y0, x1, y1, color(hover ? 0x5A5A5A : 0x3A3A3A));
        int text = tint >= 0 ? tint : hover ? AssistHud.AMBER : AssistHud.TEXT;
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
        cfg.highlightColor = Look.DEFAULT_COLOR;
        cfg.highlightFill = Look.DEFAULT.fill();
        cfg.highlightWidth = Look.DEFAULT.width();
        cfg.highlightPulse = Look.DEFAULT.pulse().name();
        boolean hadTab = cfg.tabFill;
        String hadSign = cfg.supersign ? "supersign" : cfg.signMode();
        boolean hadCommand = cfg.autocommand, hadGoto = cfg.gotoButton, hadMisclick = cfg.blockMisclicks;
        ModConfig defaults = new ModConfig();
        cfg.tabFill = defaults.tabFill;
        cfg.signMode("off");
        cfg.supersign = defaults.supersign;
        cfg.autocommand = false;
        cfg.gotoButton = false;
        cfg.blockMisclicks = false;
        cfg.save();
        AssistClient assist = AssistClient.get();
        if (assist != null && hadTab != cfg.tabFill) assist.helperChanged("tab_fill", cfg.tabFill);
        if (assist != null && !hadSign.equals(cfg.supersign ? "supersign" : cfg.signMode())) assist.helperChanged("autosign", assist.signHelperOn());
        if (assist != null && hadCommand) assist.helperChanged("autocommand", false);
        if (assist != null && hadGoto) assist.helperChanged("goto", false);
        if (assist != null && hadMisclick) assist.helperChanged("misclick", false);
        hex.setValue(cfg.highlightColor);
        if (cfg.npcRoute) setNpcRoute(false);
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
            hit.action().accept(event.button() == 1 ? -1 : 1);
            if (!hex.isMouseOver(mx, my)) setFocused(null);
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
