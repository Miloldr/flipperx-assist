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
import com.flipperx.assist.game.MenuKeys;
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

    private static int pad = 7;
    private static final int NARROW = 140;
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

    private record Text(FormattedCharSequence text, float x, int y, String color, float scale) {}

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
        float base = Style.share("panel_scale"), s = base;
        int full = full(g, s);
        boolean manual = cfg.hudX >= 0;
        int room = room(g, manual, full, s);
        boolean beside = room >= MIN_WIDTH;
        int guiScale = mc.getWindow().getGuiScale();
        for (int p = guiScale - 1; !beside && !manual && p >= 1; p--) {
            float t = base * p / guiScale;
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
        float stepAlpha = 1f;

        AssistClient client = AssistClient.get();
        boolean menu = GameUtil.shownScreen() instanceof AbstractContainerScreen<?>
                || GameUtil.shownScreen() instanceof AbstractSignEditScreen;
        AssistState.Hand hand = running && !menu ? inHand(step) : AssistState.Hand.NONE;
        String keys = running && step != SLOW
                ? MenuKeys.line(GameUtil.shownScreen() instanceof AbstractContainerScreen<?> open ? open : null) : "";
        String guide = !keys.isEmpty() ? keys : running && step != SLOW ? GhostGrid.line() : "";
        Head head = !hand.text().isEmpty() ? new Head(hand.text(), "", false)
                : !guide.isEmpty() ? new Head(guide, "", true) : running ? head(step, menu, client == null ? null : client.autocommandKey())
                : new Head("FlipperX", "", false);
        if (guide.isEmpty()) stepAlpha = stepAlpha(dimSince, now);
        boolean icon = head.icon() && step.itemId() != null;
        float titled = Style.share("panel_title"), noted = Style.share("panel_note"), iconic = Style.share("panel_icon");
        int row = row(titled), noteRow = row(noted), top = Style.size("panel_top");
        boolean shadow = Style.size("panel_shadow") == 1;
        icon &= iconic > 0f;
        int indent = icon ? Math.round(16 * iconic) + 5 : 0;
        List<FormattedCharSequence> title = new ArrayList<>(font.split(Component.literal(head.text()), Math.round((inner - indent) / titled)));
        if (!guide.isEmpty()) while (title.size() < Style.size("grid_lines")) title.add(FormattedCharSequence.EMPTY);
        float asideAt = font.width(head.text() + " ") * titled;
        boolean asideFits = title.size() == 1 && asideAt + font.width(head.aside()) * titled <= inner - indent;
        int notesIn = Math.round(inner / noted);

        List<Line> notes = new ArrayList<>();
        if (!head.aside().isEmpty() && !asideFits) add(notes, font, head.aside(), notesIn, "dim", true, false);
        boolean blocked = running && state.showTarget() && !step.cue().blocked().isBlank() && Misclick.blocked(step);
        if (blocked) add(notes, font, step.cue().blocked(), notesIn, "bad", true, false);
        else add(notes, font, !hand.text().isEmpty() ? hand.why() : !keys.isEmpty() ? MenuKeys.under() : !guide.isEmpty() ? GhostGrid.under()
                : running ? step.hint() : state.status(), notesIn, "dim", true, false);
        add(notes, font, state.notice(), notesIn, "warn", false, true);
        var incident = state.incident();
        if (incident != null) add(notes, font, incident.label() + ": " + incident.text(), notesIn,
                "downtime".equals(incident.severity()) ? "bad" : "warn", false, false);
        if (state.linked()) add(notes, font, state.cookieWarning(), notesIn, "bad", false, false);

        int iconGap = icon && title.size() == 1 ? Math.max(0, Math.round(16 * iconic) - 14) : 0;
        int y = top + title.size() * row + (notes.isEmpty() ? 0 : iconGap) + notes.size() * noteRow + Style.size("panel_gap");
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
                    y += moneyHeight(narrow);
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
        int barHeight = Style.size("panel_bar");
        boolean bar = barHeight > 0 && (finish != null || goal != null);
        int height = y + (bar ? barHeight + 2 : 3);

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

        if (icon) {
            int iconTop = top + Math.round(4 * titled - 8 * iconic), side = Math.round(16 * iconic);
            g.pose().pushMatrix();
            g.pose().translate(pad, iconTop);
            g.pose().scale(iconic, iconic);
            boolean drew = ItemIcon.draw(g, step.look(), step.itemId(), step.icon(), 0, 0, 0xFFFFFFFF);
            g.pose().popMatrix();
            if (drew && stepAlpha < 1f) {
                g.nextStratum();
                g.fill(pad, iconTop, pad + side, iconTop + side, Draw.argb("panel", 1f - stepAlpha));
            }
        }
        int cursor = top;
        int titleColor = argb(Style.color("title", "text"), stepAlpha);
        for (FormattedCharSequence line : title) {
            Draw.text(g, font, line, pad + indent, cursor, titleColor, titled, shadow);
            cursor += row;
        }
        if (asideFits && !head.aside().isEmpty())
            Draw.text(g, font, Component.literal(head.aside()).getVisualOrderText(), pad + indent + asideAt, top,
                    argb(Style.color("note", "dim"), stepAlpha), titled, shadow);
        cursor += iconGap;
        for (Line line : notes) {
            float alpha = line.step() ? stepAlpha : line.notice() ? noticeAlpha(state, now) : 1f;
            int rgb = "dim".equals(line.color()) ? Style.color("note", "dim") : Style.color(line.color());
            Draw.text(g, font, line.text(), pad, cursor, argb(rgb, alpha), noted, shadow);
            cursor += noteRow;
        }
        if (money && Style.panel().contains("money")) drawMoney(g, font, state, right, moneyTop, now, narrow, shadow);
        for (Text t : texts) Draw.text(g, font, t.text(), t.x(), t.y(), Draw.argb(t.color(), 1f), t.scale(), shadow);
        if (blocksTop >= 0) state.blocks().draw(g, font, pad, blocksTop, inner, 1f, 1f, -1, -1, new ArrayList<>());
        if (bar) drawBar(g, finish, goal, width, height, dt);
        g.pose().popMatrix();
    }

    private static void add(List<Line> out, Font font, String text, int width, String color, boolean step, boolean notice) {
        if (text == null || text.isBlank()) return;
        for (FormattedCharSequence line : font.split(Component.literal(text), width)) out.add(new Line(line, color, step, notice));
    }

    private static int row(float scale) {
        return Math.max(1, Math.round(Style.size("panel_row") * scale));
    }

    private static float moneyScale() {
        int own = Style.size("panel_money");
        return own > 0 ? Math.max(50, own) / 100f : Style.size("panel_big");
    }

    private static int moneyHeight(boolean narrow) {
        int big = Math.round(8 * moneyScale()), rate = row(Style.share("panel_rate"));
        return under(narrow) ? big + 4 + rate : Math.max(big + 8, 2 * rate + 2);
    }

    private static boolean under(boolean narrow) {
        return narrow || Style.size("panel_rate_under") == 1;
    }

    private static int cells(Font font, List<Text> out, List<AssistState.Cell> cells, int inner, int right, int y) {
        float scale = Style.share("panel_cell");
        int row = row(scale);
        for (int i = 0; i < cells.size(); i++) {
            AssistState.Cell a = cells.get(i), b = i + 1 < cells.size() ? cells.get(i + 1) : null;
            if (b != null && (font.width(a.text()) + font.width(b.text())) * scale + TEXT_GAP <= inner) {
                out.add(new Text(Component.literal(a.text()).getVisualOrderText(), pad, y, a.color(), scale));
                out.add(new Text(Component.literal(b.text()).getVisualOrderText(), right - font.width(b.text()) * scale, y, b.color(), scale));
                y += row;
                i++;
                continue;
            }
            for (FormattedCharSequence line : font.split(Component.literal(a.text()), Math.round(inner / scale))) {
                out.add(new Text(line, pad, y, a.color(), scale));
                y += row;
            }
        }
        return y;
    }

    private static int pair(Font font, List<Text> out, String left, String value, int inner, int right, int y) {
        float scale = Style.share("panel_goal");
        int row = row(scale), fits = Math.round(inner / scale);
        boolean one = (font.width(left) + font.width(value)) * scale + TEXT_GAP <= inner;
        if (one) out.add(new Text(Component.literal(value).getVisualOrderText(), right - font.width(value) * scale, y, "goal_right", scale));
        for (FormattedCharSequence line : font.split(Component.literal(left), fits)) {
            out.add(new Text(line, pad, y, "goal", scale));
            y += row;
        }
        if (!one) for (FormattedCharSequence line : font.split(Component.literal(value), fits)) {
            out.add(new Text(line, pad, y, "goal_right", scale));
            y += row;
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
                                  boolean narrow, boolean shadow) {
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
        float scale = moneyScale(), most = (right - pad) / (float) Math.max(1, font.width(value));
        int rgb = Style.color(shownProfit < 0 ? "loss" : "profit", shownProfit < 0 ? "bad" : "good");
        if (scale > most) scale = scale > 1f ? Math.max(1f, scale == (int) scale ? (int) most : most) : scale;
        Draw.big(g, font, value, pad, top, scale, rgb, 1f);
        int end = pad + Math.round(font.width(value) * scale);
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
        int gainColor = Style.color(delta < 0 ? "loss" : "profit", delta < 0 ? "bad" : "good");
        int rateColor = Style.color("rate", "text"), timeColor = Style.color("time", "dim");
        float small = Style.share("panel_rate");
        float rateWide = font.width(rate) * small, timeWide = font.width(time) * small, gainWide = font.width(gain) * small;
        if (under(narrow)) {
            int y = top + Math.round(8 * moneyScale()) + 4;
            put(g, font, rate, pad, y, rateColor, 1f - pop, small, shadow);
            put(g, font, time, right - timeWide, y, timeColor, 1f, small, shadow);
            put(g, font, gain, pad, y, gainColor, pop, small, shadow);
            return;
        }
        boolean two = !rate.isEmpty() && !time.isEmpty() && end + TEXT_GAP + Math.max(rateWide, timeWide) <= right;
        int middle = top + Math.round(4 * moneyScale() - 4 * small);
        if (two) {
            put(g, font, rate, right - rateWide, top - 1, rateColor, 1f - pop, small, shadow);
            put(g, font, time, right - timeWide, top - 2 + row(small), timeColor, 1f, small, shadow);
        } else if (end + TEXT_GAP + (rate.isEmpty() ? timeWide : rateWide) <= right) {
            put(g, font, rate.isEmpty() ? time : rate, right - (rate.isEmpty() ? timeWide : rateWide), middle,
                    rate.isEmpty() ? timeColor : rateColor, 1f - pop, small, shadow);
        }
        put(g, font, gain, right - gainWide, two ? top - 1 : middle, gainColor, pop, small, shadow);
    }

    private static void put(GuiGraphicsExtractor g, Font font, String text, float x, int y, int rgb, float alpha, float scale,
                            boolean shadow) {
        if (!text.isEmpty() && alpha > 0.04f)
            Draw.text(g, font, Component.literal(text).getVisualOrderText(), x, y, argb(rgb, alpha), scale, shadow);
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
        int y = height - Style.size("panel_bar"), x0 = 1, span = width - 2;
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
        if (right + width <= gw && (Style.size("panel_side") == 0 || left - width - GAP < 0)) return new int[]{right, top};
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
