package com.flipperx.assist.hud;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.AssistState;
import com.flipperx.assist.AssistState.Cue;
import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.config.ModConfig;
import com.flipperx.assist.game.Compat;
import com.flipperx.assist.game.GameUtil;
import com.flipperx.assist.game.Location;
import com.flipperx.assist.game.Misclick;
import com.flipperx.assist.mixin.AbstractContainerScreenAccessor;
import com.flipperx.assist.ui.Draw;
import com.flipperx.assist.ui.Style;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class AssistHud {
    private AssistHud() {}

    private static final int LINE = 11;
    private static int pad = 7;
    private static final int TOP = 8;
    private static final int NARROW = 140;
    private static final int EDGE_BAR = 3;
    private static final int MIN_WIDTH = 100;
    private static final int TEXT_GAP = 8;
    private static final int MENU_W = 176;
    private static final int MENU_H = 222;
    private static final int GAP = 6;
    private static final int TOP_Y = 8;

    private static final float STEP_FADE_MS = 100f;
    private static final float STEP_DIM = 0.4f;
    private static final float NOTICE_FADE_MS = 400f;
    private static final float GOAL_TAU_MS = 220f;
    private static final float COUNT_MS = 650f;
    private static final float DELTA_MS = 2200f;

    private static final SlotHighlight HIGHLIGHT = new SlotHighlight();
    private static final Step SLOW = new Step("wait", "", -1, "left", "Slow connection.", "Waiting for the next step.",
            null, null, null, null, AssistState.SignOf.NONE, 0, java.util.Map.of());

    private static boolean dragging = false;
    private static int dragDx, dragDy;

    private static int drawnX, drawnY, drawnWidth, drawnHeight;
    private static float drawnScale = 1f;
    private static Screen drawnScreen;
    private static float moneyX = Float.NaN, moneyY;
    private static float goalX = Float.NaN, goalY;

    private static long lastFrameNs;
    private static double shownProfit = Double.NaN, countFrom, countTo;
    private static long countAt;
    private static float barSolid = -1f, barLight = -1f;
    private static String barOf = "";
    private static double delta;
    private static long deltaAt;

    private record Line(FormattedCharSequence text, String color, boolean step, boolean notice) {}

    private record Text(FormattedCharSequence text, int x, int y, String color) {}

    private record Head(String text, String aside, boolean icon) {}

    static Step shown(AssistState state) {
        return state.running() && state.slow() ? SLOW : state.step();
    }

    static float stepAlpha(long since, long now) {
        if (since == 0) return 1f;
        float remaining = 1f - Math.clamp((now - since) / STEP_FADE_MS, 0f, 1f);
        return STEP_DIM + (1f - STEP_DIM) * remaining * remaining;
    }

    static Head head(Step step, boolean menu, String key) {
        String item = step.itemName();
        boolean named = item != null && !item.isBlank();
        Cue cue = step.cue();
        if (menu && !cue.menu().isBlank()) return new Head(cue.menu(), "", named);
        if (!menu && !cue.world().isBlank()) return new Head(cue.world(), step.isCommand() ? pressKey(key) : "", false);
        if (menu && named && (step.isClick() || step.isSign())) return new Head(item, "", true);
        if (step.isCommand() && !step.fill()) return new Head("/" + step.text(), pressKey(key), false);
        if (step.isCommand()) return new Head(step.label(), pressKey(key), named);
        if (step.isSign() && step.label().isEmpty()) return new Head("Type " + step.text(), "", false);
        String label = step.label();
        if (label.isEmpty()) label = "done".equals(step.kind()) ? Style.text("panel.done", "Nothing to do right now") : Style.text("panel.wait", "One moment");
        return new Head(label, "", menu && named);
    }

    private static String pressKey(String key) {
        return key == null ? "" : Style.text("panel.press", "or press {key}").replace("{key}", key);
    }

    public static void render(GuiGraphicsExtractor g, AssistState state) {
        Minecraft mc = Minecraft.getInstance();
        boolean running = state.running();
        if (Compat.hudHidden() || !Location.skyBlock() || !running && !state.resumePending()) {
            drawnHeight = 0;
            moneyX = goalX = Float.NaN;
            if (running) lastFrameNs = System.nanoTime();
            return;
        }
        long nowNs = System.nanoTime();
        float dt = lastFrameNs == 0 ? 0f : Math.min(100f, (nowNs - lastFrameNs) / 1_000_000f);
        lastFrameNs = nowNs;
        long now = System.currentTimeMillis();

        if (running) AssistClient.stepDrawn(state.step().label());
        ModConfig cfg = ModConfig.get();
        float s = 1f;
        int full = full(g, s);
        boolean manual = cfg.hudX >= 0;
        int room = room(g, manual, full, s);
        boolean beside = room >= MIN_WIDTH;
        int guiScale = mc.getWindow().getGuiScale();
        for (int p = guiScale - 1; !beside && !manual && p >= 1; p--) {
            float t = p / (float) guiScale;
            int r = room(g, manual, full(g, t), t);
            if (r >= MIN_WIDTH) {
                s = t;
                full = full(g, t);
                room = r;
                beside = true;
            }
        }
        pad = Style.size("panel_pad");
        int width = beside ? room : full, inner = width - pad * 2, right = width - pad;
        boolean narrow = width < NARROW;
        Font font = mc.font;
        Step step = shown(state);
        long dimSince = running && step != SLOW ? state.dimSince() : 0;
        float stepAlpha = stepAlpha(dimSince, now);

        AssistClient client = AssistClient.get();
        boolean menu = GameUtil.shownScreen() instanceof AbstractContainerScreen<?>
                || GameUtil.shownScreen() instanceof AbstractSignEditScreen;
        AssistState.Hand hand = running && !menu ? inHand(step) : AssistState.Hand.NONE;
        Head head = !hand.text().isEmpty() ? new Head(hand.text(), "", false)
                : running ? head(step, menu, client == null ? null : client.autocommandKey())
                : new Head("Bazaar Assist", "", false);
        boolean icon = head.icon() && step.itemId() != null;
        int indent = icon ? 21 : 0;
        List<FormattedCharSequence> title = font.split(Component.literal(head.text()), inner - indent);
        int asideAt = font.width(head.text() + " ");
        boolean asideFits = title.size() == 1 && asideAt + font.width(head.aside()) <= inner - indent;

        List<Line> notes = new ArrayList<>();
        if (!head.aside().isEmpty() && !asideFits) add(notes, font, head.aside(), inner, "dim", true, false);
        boolean blocked = running && state.showTarget() && !step.cue().blocked().isBlank() && Misclick.blocked(step);
        if (blocked) add(notes, font, step.cue().blocked(), inner, "bad", true, false);
        else add(notes, font, !hand.text().isEmpty() ? hand.why() : running ? step.hint() : state.status(), inner, "dim", true, false);
        add(notes, font, state.notice(), inner, "warn", false, true);
        var incident = state.incident();
        if (incident != null) add(notes, font, incident.label() + ": " + incident.text(), inner,
                "downtime".equals(incident.severity()) ? "bad" : "warn", false, false);
        if (state.linked()) add(notes, font, state.cookieWarning(), inner, "bad", false, false);

        int y = TOP + title.size() * LINE + (icon && title.size() == 1 && !notes.isEmpty() ? 2 : 0) + notes.size() * LINE + 5;
        boolean money = state.resumePending() || state.linked();
        List<Text> texts = new ArrayList<>();
        int moneyTop = y, blocksTop = -1;
        AssistState.Goal goal = state.linked() ? state.goal() : null;
        AssistState.Finish finish = state.linked() && running ? state.finish() : null;
        for (String part : Style.panel()) {
            switch (part) {
                case "money" -> {
                    if (!money) continue;
                    moneyTop = y;
                    y += narrow ? 20 + LINE : 24;
                }
                case "cells" -> { if (state.linked()) y = cells(font, texts, state.cells(), inner, right, y); }
                case "blocks" -> {
                    if (!state.linked() || state.blocks().entries().isEmpty()) continue;
                    blocksTop = y;
                    y += state.blocks().height(font, inner);
                }
                case "finish" -> { if (finish != null) y = pair(font, texts, finish.label(), finish.right(), inner, right, y + 3); }
                case "goal" -> { if (goal != null) y = pair(font, texts, goalName(goal), goalRight(goal), inner, right, y + 3); }
                default -> { }
            }
        }
        boolean bar = finish != null || goal != null;
        int height = y + (bar ? 5 : 3);

        int[] anchor = anchor(g, cfg, manual, width, height, beside, s);
        int gx = Math.round(anchor[0] * s), gy = Math.round(anchor[1] * s);
        drawnX = gx; drawnY = gy; drawnScale = s;
        drawnWidth = (int) Math.ceil(width * s);
        drawnHeight = (int) Math.ceil(height * s);
        drawnScreen = GameUtil.shownScreen();
        moneyX = goalX = Float.NaN;
        g.pose().pushMatrix();
        g.pose().translate(gx, gy);
        g.pose().scale(s, s);
        Draw.panel(g, 0, 0, width, height, bar ? 2 : 0);

        if (icon && ItemIcon.draw(g, step.look(), step.itemId(), step.icon(), pad, TOP - 4, 0xFFFFFFFF) && stepAlpha < 1f) {
            g.nextStratum();
            g.fill(pad, TOP - 4, pad + 16, TOP + 12, Draw.argb("panel", 1f - stepAlpha));
        }
        int cursor = TOP;
        for (FormattedCharSequence line : title) {
            g.text(font, line, pad + indent, cursor, Draw.argb("text", stepAlpha), true);
            cursor += LINE;
        }
        if (asideFits && !head.aside().isEmpty())
            g.text(font, head.aside(), pad + indent + asideAt, TOP, Draw.argb("dim", stepAlpha), true);
        if (icon && title.size() == 1) cursor += 2;
        for (Line line : notes) {
            float alpha = line.step() ? stepAlpha : line.notice() ? noticeAlpha(state, now) : 1f;
            g.text(font, line.text(), pad, cursor, Draw.argb(line.color(), alpha), true);
            cursor += LINE;
        }
        if (money && Style.panel().contains("money")) drawMoney(g, font, state, right, moneyTop, now, narrow);
        for (Text t : texts) g.text(font, t.text(), t.x(), t.y(), Draw.argb(t.color(), 1f), true);
        if (blocksTop >= 0) state.blocks().draw(g, font, pad, blocksTop, inner, 1f, 1f, -1, -1, new ArrayList<>());
        if (bar) drawBar(g, finish, goal, width, height, dt);
        g.pose().popMatrix();
    }

    private static void add(List<Line> out, Font font, String text, int width, String color, boolean step, boolean notice) {
        if (text == null || text.isBlank()) return;
        for (FormattedCharSequence line : font.split(Component.literal(text), width)) out.add(new Line(line, color, step, notice));
    }

    private static int cells(Font font, List<Text> out, List<AssistState.Cell> cells, int inner, int right, int y) {
        for (int i = 0; i < cells.size(); i++) {
            AssistState.Cell a = cells.get(i), b = i + 1 < cells.size() ? cells.get(i + 1) : null;
            if (b != null && font.width(a.text()) + TEXT_GAP + font.width(b.text()) <= inner) {
                out.add(new Text(Component.literal(a.text()).getVisualOrderText(), pad, y, a.color()));
                out.add(new Text(Component.literal(b.text()).getVisualOrderText(), right - font.width(b.text()), y, b.color()));
                y += LINE;
                i++;
                continue;
            }
            for (FormattedCharSequence line : font.split(Component.literal(a.text()), inner)) {
                out.add(new Text(line, pad, y, a.color()));
                y += LINE;
            }
        }
        return y;
    }

    private static int pair(Font font, List<Text> out, String left, String value, int inner, int right, int y) {
        boolean one = font.width(left) + TEXT_GAP + font.width(value) <= inner;
        if (one) out.add(new Text(Component.literal(value).getVisualOrderText(), right - font.width(value), y, "dim"));
        for (FormattedCharSequence line : font.split(Component.literal(left), inner)) {
            out.add(new Text(line, pad, y, "text"));
            y += LINE;
        }
        if (!one) for (FormattedCharSequence line : font.split(Component.literal(value), inner)) {
            out.add(new Text(line, pad, y, "dim"));
            y += LINE;
        }
        return y;
    }

    private static String goalName(AssistState.Goal goal) {
        return goal.label() == null || goal.label().isBlank() ? compact(goal.target()) : goal.label();
    }

    private static float share(AssistState.Goal goal) {
        return goal.target() > 0 ? (float) Math.clamp(goal.progress() / goal.target(), 0.0, 1.0) : 0f;
    }

    private static String goalRight(AssistState.Goal goal) {
        float share = share(goal);
        if (share >= 1f) return Style.text("panel.reached", "reached");
        String done = (int) Math.floor(share * 100) + "%";
        return goal.etaHours() == null ? done : Style.text("panel.goal", "{done}, about {time} left")
                .replace("{done}", done).replace("{time}", hours(goal.etaHours()));
    }

    private static void drawMoney(GuiGraphicsExtractor g, Font font, AssistState state, int right, int top, long now,
                                  boolean narrow) {
        double target = state.profit();
        if (Double.isNaN(shownProfit)) {
            shownProfit = countFrom = countTo = target;
        } else if (target != countTo) {
            countFrom = shownProfit;
            countTo = target;
            countAt = now;
        }
        float t = ModConfig.get().reducedMotion ? 1f : Math.min(1f, (now - countAt) / COUNT_MS);
        shownProfit = countFrom + (countTo - countFrom) * easeOut3(t);

        String value = plus(shownProfit);
        int scale = Style.size("panel_big"), rgb = Style.color(shownProfit < 0 ? "bad" : "good");
        while (scale > 1 && font.width(value) * scale > right - pad) scale--;
        Draw.big(g, font, value, pad, top, scale, rgb, 1f);
        int end = pad + font.width(value) * scale;
        moneyX = (pad + end) / 2f;
        moneyY = top;

        float pop = 0f;
        if (!ModConfig.get().reducedMotion && deltaAt != 0 && now - deltaAt < DELTA_MS) {
            float a = now - deltaAt;
            pop = Math.min(1f, a / 140f) * (a > DELTA_MS * 0.7f ? 1f - (a - DELTA_MS * 0.7f) / (DELTA_MS * 0.3f) : 1f);
        }
        String rate = state.profitPerHour() == null ? "" : compact(state.profitPerHour()) + Style.text("panel.per_hour", "/h");
        AssistState.RunTime run = state.runTime();
        String time = run == null ? "" : duration(run.secondsAt(now) / 3600.0);
        String gain = plus(delta);
        String gainColor = delta < 0 ? "bad" : "good";
        if (narrow) {
            int y = top + 20;
            put(g, font, rate, pad, y, "text", 1f - pop);
            put(g, font, time, right - font.width(time), y, "dim", 1f);
            put(g, font, gain, pad, y, gainColor, pop);
            return;
        }
        boolean two = !rate.isEmpty() && !time.isEmpty() && end + TEXT_GAP + Math.max(font.width(rate), font.width(time)) <= right;
        if (two) {
            put(g, font, rate, right - font.width(rate), top - 1, "text", 1f - pop);
            put(g, font, time, right - font.width(time), top + 9, "dim", 1f);
        } else {
            String one = rate.isEmpty() ? time : rate;
            if (end + TEXT_GAP + font.width(one) <= right)
                put(g, font, one, right - font.width(one), top + 4, rate.isEmpty() ? "dim" : "text", 1f - pop);
        }
        put(g, font, gain, right - font.width(gain), two ? top - 1 : top + 4, gainColor, pop);
    }

    private static void put(GuiGraphicsExtractor g, Font font, String text, int x, int y, String color, float alpha) {
        if (!text.isEmpty() && alpha > 0.04f) g.text(font, text, x, y, Draw.argb(color, alpha), true);
    }

    private static void drawBar(GuiGraphicsExtractor g, AssistState.Finish finish, AssistState.Goal goal, int width,
                                int height, float dt) {
        float solid = finish != null ? (float) Math.clamp(finish.solid(), 0.0, 1.0) : share(goal);
        float light = finish != null && !finish.time() ? (float) Math.clamp(Math.max(finish.light(), finish.solid()), 0.0, 1.0) : 0f;
        String of = finish != null ? "finish" : "goal";
        if (!of.equals(barOf) || barSolid < 0) {
            barOf = of;
            barSolid = solid;
            barLight = light;
        }
        float k = approach(dt, GOAL_TAU_MS);
        barSolid += (solid - barSolid) * k;
        barLight += (light - barLight) * k;
        int y = height - EDGE_BAR, x0 = 1, span = width - 2;
        g.fill(x0, y, x0 + span, height, Draw.argb("line", 0.16f));
        int lit = Math.round(span * barLight), done = Math.round(span * barSolid);
        if (lit > 0) g.fill(x0, y, x0 + lit, height, Draw.argb("past", 0.6f));
        if (done > 0) g.fill(x0, y, x0 + done, height, Draw.argb(finish != null && finish.time() ? "past" : "good", 1f));
        if (finish == null) {
            goalX = x0 + done;
            goalY = y;
        }
    }

    public static float[] moneyAnchor() {
        return Float.isNaN(moneyX) || drawnHeight == 0 ? null : new float[]{drawnX + moneyX * drawnScale, drawnY + moneyY * drawnScale};
    }

    public static float[] goalAnchor() {
        return Float.isNaN(goalX) || drawnHeight == 0 ? null : new float[]{drawnX + goalX * drawnScale, drawnY + goalY * drawnScale};
    }

    public static float[] underAnchor() {
        return drawnHeight == 0 ? null : new float[]{drawnX + drawnWidth / 2f, drawnY + drawnHeight};
    }

    public static void showDelta(double profit) {
        long now = System.currentTimeMillis();
        delta = now - deltaAt < DELTA_MS * 0.7f ? delta + profit : profit;
        deltaAt = now;
    }

    private static float noticeAlpha(AssistState state, long now) {
        float in = Math.min(1f, (now - state.noticeSince()) / NOTICE_FADE_MS);
        float out = Math.min(1f, (state.noticeUntil() - now) / NOTICE_FADE_MS);
        return ease(Math.max(0f, Math.min(in, out)));
    }

    private static int full(GuiGraphicsExtractor g, float s) {
        return Math.min(Style.size("panel_width"), Math.max(80, (int) (g.guiWidth() / s) - 8));
    }

    private static int[] menuRect(GuiGraphicsExtractor g) {
        return new int[]{(g.guiWidth() - MENU_W) / 2, (g.guiHeight() - MENU_H) / 2, MENU_W};
    }

    private static int room(GuiGraphicsExtractor g, boolean manual, int full, float s) {
        if (manual) return full;
        int gw = (int) (g.guiWidth() / s);
        int[] menu = menuRect(g);
        int left = (int) (menu[0] / s);
        int right = (int) Math.ceil((menu[0] + menu[2]) / s);
        return Math.min(full, Math.max(gw - right - GAP - 2, left - GAP - 2));
    }

    private static int[] anchor(GuiGraphicsExtractor g, ModConfig cfg, boolean manual, int width, int height,
                                boolean beside, float s) {
        int gw = (int) (g.guiWidth() / s);
        int maxX = Math.max(0, gw - width);
        int maxY = Math.max(0, (int) (g.guiHeight() / s) - height);
        if (manual) {
            return new int[]{Math.clamp(Math.round(cfg.hudX / s), 0, maxX),
                    Math.clamp(Math.round(cfg.hudY / s), 0, maxY)};
        }
        if (!beside) {
            return new int[]{(gw - width) / 2, Math.clamp(Math.round(TOP_Y / s), 0, maxY)};
        }
        int[] menu = menuRect(g);
        int left = (int) (menu[0] / s);
        int top = Math.clamp(Math.round(menu[1] / s), 0, maxY);
        int right = (int) Math.ceil((menu[0] + menu[2]) / s) + GAP;
        if (right + width <= gw) return new int[]{right, top};
        return new int[]{Math.max(0, left - width - GAP), top};
    }

    public static void renderHighlight(GuiGraphicsExtractor g, Screen screen, int slotX, int slotY, boolean right) {
        renderHighlight(g, screen, slotX, slotY, right, 0, 0);
    }

    public static void renderHighlight(GuiGraphicsExtractor g, Screen screen, int slotX, int slotY, boolean right,
                                       long coolStart, long coolEnd) {
        HIGHLIGHT.draw(g, screen, slotX, slotY, SlotHighlight.Look.of(ModConfig.get()), right, coolStart, coolEnd);
    }

    private static AssistState.Hand inHand(Step step) {
        var player = Minecraft.getInstance().player;
        if (player == null || step.hand().slots().isEmpty()) return AssistState.Hand.NONE;
        int slot = player.getInventory().getSelectedSlot();
        return step.hand().holds(slot, GameUtil.itemName(player.getInventory().getItem(slot))) ? step.hand() : AssistState.Hand.NONE;
    }

    public static boolean showingDeposits(AssistState state) {
        return state.running() && state.showTarget() && !state.step().depositSlots().isEmpty() && Location.skyBlock();
    }

    public static void renderDepositHotbar(GuiGraphicsExtractor g, AssistState state) {
        var player = Minecraft.getInstance().player;
        if (player == null || !state.running() || !state.showTarget() || !Location.skyBlock()) return;
        Step step = state.step();
        int to = inHand(step).to();
        if (to < 0 && step.depositSlots().isEmpty()) return;
        int x = g.guiWidth() / 2 - 88;
        int y = g.guiHeight() - 19;
        List<int[]> rects = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            if (i != to && !isDeposit(step, i, player.getInventory().getItem(i))) continue;
            int sx = x + i * 20;
            rects.add(new int[]{sx - 2, y - 2, sx + 18, y + 18});
        }
        SlotHighlight.drawDeposits(g, rects, SlotHighlight.HOTBAR_BG, 2);
    }

    public static boolean isDeposit(Step step, int index, ItemStack stack) {
        String name = step.depositSlots().get(index);
        return name != null && !stack.isEmpty() && name.equals(GameUtil.itemName(stack));
    }

    public static void renderDepositSlots(GuiGraphicsExtractor g, List<int[]> slots) {
        List<int[]> rects = new ArrayList<>(slots.size());
        for (int[] s : slots) rects.add(new int[]{s[0] - 1, s[1] - 1, s[0] + 17, s[1] + 17});
        SlotHighlight.drawDeposits(g, rects, SlotHighlight.SLOT_BG, 1);
    }

    public static void renderHighlightArea(GuiGraphicsExtractor g, Screen screen, int slotX, int slotY,
                                           List<int[]> slots, boolean right, long coolStart, long coolEnd) {
        HIGHLIGHT.drawArea(g, screen, slotX, slotY, slots, SlotHighlight.Look.of(ModConfig.get()), right,
                coolStart, coolEnd);
    }

    public static void clearHighlight() {
        HIGHLIGHT.clear();
    }

    public static String compact(double n) {
        String sign = n < 0 ? "-" : "";
        double a = Math.abs(n);
        if (a >= 1_000_000_000L) return sign + String.format("%.2fB", a / 1_000_000_000d);
        if (a >= 1_000_000L) return sign + String.format("%.1fM", a / 1_000_000d);
        if (a >= 1_000L) return sign + String.format("%.0fk", a / 1_000d);
        return sign + String.format("%.0f", a);
    }

    public static String plus(double n) {
        return n >= 0 ? "+" + compact(n) : compact(n);
    }

    public static String hours(double h) {
        if (h < 1) return Math.max(1, Math.round(h * 60)) + "min";
        return Math.round(h) + "h";
    }

    public static String duration(double h) {
        long m = Math.max(1, Math.round(h * 60));
        if (m < 60) return m + "min";
        return m % 60 == 0 ? m / 60 + "h" : m / 60 + "h " + m % 60 + "min";
    }

    public static float approach(float dtMs, float tauMs) {
        return 1f - (float) Math.exp(-dtMs / tauMs);
    }

    public static float ease(float t) {
        t = Math.clamp(t, 0f, 1f);
        return 1f - (1f - t) * (1f - t);
    }

    public static float easeOut3(float t) {
        t = Math.clamp(t, 0f, 1f);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    public static int argb(int rgb, float alpha) {
        int a = Math.round(255f * Math.clamp(alpha, 0f, 1f));
        if (a < 8) a = 8;
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    public static int mix(int rgbA, int rgbB, float t) {
        t = Math.clamp(t, 0f, 1f);
        int r = Math.round(((rgbA >> 16) & 0xFF) * (1 - t) + ((rgbB >> 16) & 0xFF) * t);
        int gr = Math.round(((rgbA >> 8) & 0xFF) * (1 - t) + ((rgbB >> 8) & 0xFF) * t);
        int b = Math.round((rgbA & 0xFF) * (1 - t) + (rgbB & 0xFF) * t);
        return (r << 16) | (gr << 8) | b;
    }

    public static boolean mouseClicked(double mouseX, double mouseY, int guiWidth) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || Compat.hudHidden() || drawnHeight == 0
                || drawnScreen != GameUtil.shownScreen()) return false;
        if (mouseX < drawnX || mouseX >= drawnX + drawnWidth
                || mouseY < drawnY || mouseY >= drawnY + drawnHeight) return false;
        if (GameUtil.shownScreen() instanceof AbstractContainerScreen<?> cs) {
            AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) cs;
            int left = acc.bzassist$getLeftPos(), top = acc.bzassist$getTopPos();
            if (mouseX >= left && mouseX < left + acc.bzassist$getImageWidth()
                    && mouseY >= top && mouseY < top + acc.bzassist$getImageHeight()) return false;
        }
        dragging = true;
        dragDx = (int) mouseX - drawnX;
        dragDy = (int) mouseY - drawnY;
        return true;
    }

    public static boolean mouseDragged(double mouseX, double mouseY) {
        if (!dragging) return false;
        if (drawnScreen != GameUtil.shownScreen()) { mouseReleased(); return false; }
        ModConfig cfg = ModConfig.get();
        var window = Minecraft.getInstance().getWindow();
        cfg.hudX = Math.clamp((int) mouseX - dragDx, 0, Math.max(0, window.getGuiScaledWidth() - drawnWidth));
        cfg.hudY = Math.clamp((int) mouseY - dragDy, 0, Math.max(0, window.getGuiScaledHeight() - drawnHeight));
        return true;
    }

    public static boolean mouseReleased() {
        if (!dragging) return false;
        dragging = false;
        ModConfig.get().save();
        return true;
    }
}
