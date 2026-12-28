package com.flipperx.assist.hud;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.AssistState;
import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.config.ModConfig;
import com.flipperx.assist.game.Compat;
import com.flipperx.assist.game.GameUtil;
import com.flipperx.assist.game.Location;
import com.flipperx.assist.game.Misclick;
import com.flipperx.assist.mixin.AbstractContainerScreenAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class AssistHud {
    private AssistHud() {}

    private static final int PAD = 6;
    private static final int LINE = 11;
    private static final int MAX_WIDTH = 202;
    private static final int GOAL_BAR = 4;
    private static final int LIMIT_BAR = 3;
    private static final int ROW_GAP = 6;
    private static final int MIN_WIDTH = 100;
    private static final int TEXT_GAP = 8;
    private static final int MENU_W = 176;
    private static final int MENU_H = 222;
    private static final int GAP = 6;
    private static final int TOP_Y = 8;

    private static final int BG = 0x131416;
    private static final float BG_ALPHA = 0xF8 / 255f;
    public static final int BORDER = 0x37393B;
    public static final int AMBER = 0xE8A33D;
    public static final int TEXT = 0xE8E8E8;
    public static final int DIM = 0xB4B5B9;
    public static final int WARN = 0xD9534F;
    private static final int TRACK = 0x2A2A2A;
    private static final int LIGHT = mix(TRACK, AMBER, 0.42f);

    private static final float STEP_FADE_MS = 100f;
    private static final float STEP_DIM = 0.4f;
    private static final float NOTICE_FADE_MS = 400f;
    private static final float GOAL_TAU_MS = 220f;
    private static final float COUNT_MS = 650f;
    private static final float GLOW_MS = 1100f;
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
    private static long countAt, glowAt;
    private static float goalShown = -1f;
    private static float finishSolid = -1f, finishLight = -1f;
    private static float limitShown = -1f;
    private static double delta;
    private static long deltaAt;

    private record Line(FormattedCharSequence text, int color) {}

    static Step shown(AssistState state) {
        return state.running() && state.slow() ? SLOW : state.step();
    }

    static float stepAlpha(long since, long now) {
        if (since == 0) return 1f;
        float remaining = 1f - Math.clamp((now - since) / STEP_FADE_MS, 0f, 1f);
        return STEP_DIM + (1f - STEP_DIM) * remaining * remaining;
    }

    public static void render(GuiGraphicsExtractor g, AssistState state) {
        Minecraft mc = Minecraft.getInstance();
        if (Compat.hudHidden() || !Location.skyBlock()) {
            drawnHeight = 0;
            moneyX = goalX = Float.NaN;
            return;
        }
        long nowNs = System.nanoTime();
        float dt = lastFrameNs == 0 ? 0f : Math.min(100f, (nowNs - lastFrameNs) / 1_000_000f);
        lastFrameNs = nowNs;
        long now = System.currentTimeMillis();
        boolean running = state.running();
        if (!running && !state.resumePending()) {
            drawnHeight = 0;
            moneyX = goalX = Float.NaN;
            return;
        }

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
        int width = beside ? room : full;
        int inner = width - PAD * 2;
        Step step = shown(state);

        // Keep the same line wrapping and icon space until the next real step.
        long dimSince = running && step != SLOW ? state.dimSince() : 0;
        float stepAlpha = stepAlpha(dimSince, now);
        String title = running ? headline(step) : "Bazaar Assist";
        String detail = running ? detail(step) : null;
        String hint = running ? step.hint() : state.status();
        boolean iconSpace = running && step.itemId() != null;
        boolean compact = !cfg.fullHud && running;
        List<Line> titles = new ArrayList<>();
        int titleWidth = inner - (iconSpace ? 20 : 0);
        String wait = running ? step.countdown(dimSince == 0 ? now : dimSince) : "";
        if (!wait.isEmpty() || (running && !step.cue().button().isBlank())) {
            addLines(titles, wait.isEmpty() ? step.cue().button() : wait, titleWidth,
                    !wait.isEmpty() ? AMBER : "right".equals(step.click()) ? mix(titleColor(step, cfg), 0xFFFFFF, .35f) : 0x81BFFF);
            addLines(titles, step.cue().action().isBlank() ? title : step.cue().action(), titleWidth, TEXT);
        } else {
            addLines(titles, title, titleWidth, running ? titleColor(step, cfg) : AMBER);
        }
        List<Line> lines = new ArrayList<>();
        addLines(lines, running && !step.cue().detail().isBlank() ? step.cue().detail() : detail, inner, TEXT);
        if (running && state.showTarget() && !step.cue().blocked().isBlank() && Misclick.blocked(step)) {
            addLines(lines, step.cue().blocked(), inner, 0xFF9284);
        } else {
            addLines(lines, hint, inner, DIM);
        }
        String notice = state.notice();
        int noticeStart = lines.size();
        addLines(lines, notice, inner, AMBER);
        int noticeEnd = lines.size();
        var incident = state.incident();
        if (incident != null) {
            addLines(lines, incident.label() + ": " + incident.text(), inner,
                    "downtime".equals(incident.severity()) ? WARN : AMBER);
        }
        if (state.linked()) addLines(lines, state.cookieWarning(), inner, WARN);

        boolean money = state.resumePending() || (state.linked() && (state.profit() != 0 || running));
        AssistState.Goal goal = state.linked() && !compact ? state.goal() : null;
        AssistState.Limit limit = state.linked() ? state.limit() : null;
        if (limit == null) limitShown = -1f;
        AssistState.Finish finish = state.linked() && running ? state.finish() : null;
        if (finish == null) finishSolid = finishLight = -1f;
        List<AssistState.Row> rows = state.linked() ? state.rows() : List.of();
        int bars = (finish != null ? 1 : 0) + (limit != null ? 1 : 0) + (goal != null ? 1 : 0);

        Font font = mc.font;
        String runText = money ? runLeft(state) : "";
        int profitWidth = font.width("Profit " + compact(state.profit()));
        boolean runInline = !runText.isEmpty() && profitWidth + font.width(" " + runText) <= inner;
        int runLines = !runText.isEmpty() && !runInline ? 1 : 0;
        List<FormattedCharSequence> moneySpill = money
                ? spill(font, runInline ? profitWidth + font.width(" " + runText) : profitWidth,
                        moneyRight(state), inner) : List.of();
        List<List<FormattedCharSequence>> rowSpills = new ArrayList<>();
        for (AssistState.Row row : rows) {
            if (row.right().isEmpty() && !row.label().isEmpty()) {
                rowSpills.add(spill(font, font.width(row.label()), row.value(), inner));
            } else {
                rowSpills.add(spill(font, rowLeftWidth(font, row), row.right(), inner));
            }
        }
        List<FormattedCharSequence> finishSpill = finish != null
                ? spill(font, font.width(finish.label()), finish.right(), inner) : List.of();
        List<FormattedCharSequence> limitSpill = limit != null
                ? spill(font, font.width(LIMIT_LABEL), limitRight(limit), inner) : List.of();
        List<FormattedCharSequence> goalSpill = goal != null
                ? spill(font, font.width(goalName(goal)), goalRight(goal), inner) : List.of();
        int spilled = moneySpill.size() + runLines + finishSpill.size() + limitSpill.size() + goalSpill.size();
        for (List<FormattedCharSequence> r : rowSpills) spilled += r.size();

        // A right click or countdown adds a line. Keep the item and figures aligned
        // when the next item action fits on a single line.
        int titleHeight = Math.max(iconSpace ? 2 : 1, titles.size()) * LINE + 4;
        int footHeight = (money ? LINE : 0) + rows.size() * LINE + (finish != null ? LINE + GOAL_BAR : 0)
                + (limit != null ? LINE + LIMIT_BAR : 0) + (goal != null ? LINE + GOAL_BAR : 0)
                + Math.max(0, bars - 1) * ROW_GAP + spilled * LINE;
        int targetHeight = PAD * 2 + titleHeight + lines.size() * LINE + (footHeight > 0 ? 11 : 0) + footHeight;

        int[] anchor = anchor(g, cfg, manual, width, targetHeight, beside, s);
        int gx = Math.round(anchor[0] * s), gy = Math.round(anchor[1] * s), height = targetHeight;
        drawnX = gx; drawnY = gy; drawnScale = s;
        drawnWidth = (int) Math.ceil(width * s);
        drawnHeight = (int) Math.ceil(height * s);
        drawnScreen = GameUtil.shownScreen();
        g.pose().pushMatrix();
        g.pose().translate(gx, gy);
        g.pose().scale(s, s);
        int x = 0, y = 0;

        g.fill(x, y, x + width, y + height, argb(BG, BG_ALPHA));
        int border = argb(BORDER, 1f);
        g.fill(x, y, x + width, y + 1, border);
        g.fill(x, y + height - 1, x + width, y + height, border);
        g.fill(x, y, x + 1, y + height, border);
        g.fill(x + width - 1, y, x + width, y + height, border);

        g.enableScissor(x, y, x + width, y + height);
        if (iconSpace) {
            int ix = x + PAD, iy = y + PAD;
            // Native item models don't accept an alpha tint. Blend both icon types into the panel.
            if (ItemIcon.draw(g, step.look(), step.itemId(), step.icon(), ix, iy, 0xFFFFFFFF) && stepAlpha < 1f) {
                g.fill(ix, iy, ix + 16, iy + 16, argb(BG, 1f - stepAlpha));
            }
        }
        int textX = x + PAD + (iconSpace ? 20 : 0);
        int cursor = y + PAD + (iconSpace && titles.size() == 1 ? 4 : 0);
        for (Line line : titles) {
            g.text(mc.font, line.text(), textX, cursor, argb(line.color(), stepAlpha), false);
            cursor += LINE;
        }
        cursor = y + PAD + titleHeight;
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            float alpha = i < noticeStart ? stepAlpha : 1f;
            if (i >= noticeStart && i < noticeEnd) alpha *= noticeAlpha(state, now);
            g.text(mc.font, line.text(), x + PAD, cursor, argb(line.color(), alpha), false);
            cursor += LINE;
        }
        if (footHeight > 0) {
            g.fill(x + PAD, cursor + 4, x + width - PAD, cursor + 5, border);
            cursor += 11;
        }
        moneyX = goalX = Float.NaN;
        if (money) {
            drawMoney(g, font, state, x + PAD, x + width - PAD, cursor, now, moneySpill, runText, runInline);
            cursor += LINE * (1 + runLines + moneySpill.size());
        }
        for (int i = 0; i < rows.size(); i++) {
            drawRow(g, font, rows.get(i), x + PAD, x + width - PAD, cursor, rowSpills.get(i));
            cursor += LINE * (1 + rowSpills.get(i).size());
        }
        boolean barAbove = false;
        if (finish != null) {
            drawFinish(g, font, finish, x + PAD, x + width - PAD, cursor, dt, finishSpill);
            cursor += LINE * (1 + finishSpill.size()) + GOAL_BAR;
            barAbove = true;
        }
        if (limit != null) {
            if (barAbove) cursor += ROW_GAP;
            drawLimit(g, font, limit, x + PAD, x + width - PAD, cursor, dt, limitSpill);
            cursor += LINE * (1 + limitSpill.size()) + LIMIT_BAR;
            barAbove = true;
        }
        if (goal != null) {
            if (barAbove) cursor += ROW_GAP;
            drawGoal(g, font, goal, x + PAD, x + width - PAD, cursor, dt, goalSpill);
        }
        g.disableScissor();
        g.pose().popMatrix();
    }

    private static final String LIMIT_LABEL = "Daily limit";

    private static List<FormattedCharSequence> spill(Font font, int leftWidth, String right, int inner) {
        if (right == null || right.isEmpty() || leftWidth + TEXT_GAP + font.width(right) <= inner) return List.of();
        return font.split(Component.literal(right), inner);
    }

    private static int drawRight(GuiGraphicsExtractor g, Font font, String text, List<FormattedCharSequence> spill,
                                 int left, int right, int top) {
        if (spill.isEmpty()) {
            if (!text.isEmpty()) g.text(font, text, right - font.width(text), top, argb(DIM, 1f), false);
            return top + LINE;
        }
        int y = top + LINE;
        for (FormattedCharSequence line : spill) {
            g.text(font, line, left, y, argb(DIM, 1f), false);
            y += LINE;
        }
        return y;
    }

    private static String moneyRight(AssistState state) {
        Double rate = state.profitPerHour();
        if (rate != null) return compact(rate) + "/h";
        return runLeft(state).isEmpty() ? "this session" : "";
    }

    private static String runLeft(AssistState state) {
        AssistState.RunTime run = state.runTime();
        if (run == null || run.left().isEmpty()) return "";
        String time = duration(run.secondsAt(System.currentTimeMillis()) / 3600.0).replace(' ', '\u00a0');
        return run.left().replace("{time}", time);
    }

    private static int rowLeftWidth(Font font, AssistState.Row row) {
        return font.width(row.label().isEmpty() ? "" : row.label() + " ") + font.width(row.value());
    }

    private static String limitRight(AssistState.Limit limit) {
        if (!ModConfig.get().fullHud) return "~" + compact(limit.left()) + " left";
        return limit.hoursLeft() != null
                ? compact(limit.left()) + " left, out in about " + duration(limit.hoursLeft())
                : "about " + compact(limit.left()) + " left";
    }

    private static String goalName(AssistState.Goal goal) {
        return goal.label() == null || goal.label().isBlank() ? compact(goal.target()) : goal.label();
    }

    private static String goalRight(AssistState.Goal goal) {
        float frac = goal.target() > 0 ? (float) Math.clamp(goal.progress() / goal.target(), 0.0, 1.0) : 0f;
        int pct = (int) Math.floor(frac * 100);
        return frac >= 1f ? "reached" : pct + "%" + (goal.etaHours() != null
                ? ", about " + hours(goal.etaHours()) + " left" : "");
    }

    private static void drawMoney(GuiGraphicsExtractor g, Font font, AssistState state, int left, int right,
                                  int top, long now, List<FormattedCharSequence> spill, String runText,
                                  boolean runInline) {
        double target = state.profit();
        if (Double.isNaN(shownProfit)) {
            shownProfit = countFrom = countTo = target;
        } else if (target != countTo) {
            countFrom = shownProfit;
            countTo = target;
            countAt = now;
            if (target > countFrom) glowAt = now;
        }
        float t = ModConfig.get().reducedMotion ? 1f : Math.min(1f, (now - countAt) / COUNT_MS);
        shownProfit = countFrom + (countTo - countFrom) * easeOut3(t);
        float glow = glowAt == 0 ? 0f : 1f - Math.min(1f, (now - glowAt) / GLOW_MS);

        String label = "Profit ";
        g.text(font, label, left, top, argb(DIM, 1f), false);
        int lw = font.width(label);
        String value = compact(shownProfit);
        g.text(font, value, left + lw, top, argb(mix(TEXT, AMBER, glow), 1f), false);
        int vw = font.width(value);
        moneyX = left + lw + vw / 2f;
        moneyY = top;
        int end = left + lw + vw;
        String rightText = moneyRight(state);
        float rightAlpha = 1f, runAlpha = 1f;
        float pop = 0f;
        int lift = 0;
        String d = "";
        if (!ModConfig.get().reducedMotion && deltaAt != 0 && now - deltaAt < DELTA_MS) {
            float a = now - deltaAt;
            float in = Math.min(1f, a / 140f);
            float out = a > DELTA_MS * 0.7f ? 1f - (a - DELTA_MS * 0.7f) / (DELTA_MS * 0.3f) : 1f;
            pop = in * out;
            lift = Math.round((1f - easeOut3(Math.min(1f, a / 260f))) * 3f);
            d = plus(delta);
        }
        int runWidth = runInline ? font.width(" " + runText) : 0;
        boolean popOverRun = pop > 0 && runInline && end + runWidth + 5 + font.width(d) > right;
        if (popOverRun) runAlpha = 1f - pop;
        if (runInline) {
            g.text(font, " " + runText, end, top, argb(DIM, runAlpha), false);
        } else if (!runText.isEmpty()) {
            g.text(font, runText, left, top + LINE, argb(DIM, 1f), false);
        }
        if (pop > 0) {
            int at = popOverRun ? end + 5 : end + runWidth + 5;
            g.text(font, d, at, top + lift, argb(delta < 0 ? WARN : AMBER, pop), false);
            if (spill.isEmpty() && at + font.width(d) + TEXT_GAP > right - font.width(rightText)) {
                rightAlpha = 1f - pop;
            }
        }
        int runLines = !runText.isEmpty() && !runInline ? 1 : 0;
        if (spill.isEmpty()) {
            if (!rightText.isEmpty()) {
                g.text(font, rightText, right - font.width(rightText), top, argb(DIM, rightAlpha), false);
            }
            return;
        }
        int y = top + LINE * (1 + runLines);
        if (state.profitPerHour() != null && font.width("Hourly rate") + TEXT_GAP + font.width(rightText) <= right - left) {
            g.text(font, "Hourly rate", left, y, argb(DIM, 1f), false);
            g.text(font, rightText, right - font.width(rightText), y, argb(DIM, 1f), false);
            return;
        }
        for (FormattedCharSequence line : spill) {
            g.text(font, line, left, y, argb(DIM, 1f), false);
            y += LINE;
        }
    }

    private static void drawRow(GuiGraphicsExtractor g, Font font, AssistState.Row row, int left, int right,
                                int top, List<FormattedCharSequence> spill) {
        if (row.right().isEmpty() && !row.label().isEmpty()) {
            g.text(font, row.label(), left, top, argb(DIM, 1f), false);
            if (spill.isEmpty()) {
                g.text(font, row.value(), right - font.width(row.value()), top, argb(TEXT, 1f), false);
            } else {
                for (FormattedCharSequence line : spill) {
                    top += LINE;
                    g.text(font, line, left, top, argb(TEXT, 1f), false);
                }
            }
            return;
        }
        String label = row.label().isEmpty() ? "" : row.label() + " ";
        g.text(font, label, left, top, argb(DIM, 1f), false);
        g.text(font, row.value(), left + font.width(label), top, argb(TEXT, 1f), false);
        drawRight(g, font, row.right(), spill, left, right, top);
    }

    private static void drawGoal(GuiGraphicsExtractor g, Font font, AssistState.Goal goal, int left, int right,
                                 int top, float dt, List<FormattedCharSequence> spill) {
        float frac = goal.target() > 0 ? (float) Math.clamp(goal.progress() / goal.target(), 0.0, 1.0) : 0f;
        if (goalShown < 0) goalShown = frac;
        goalShown += (frac - goalShown) * approach(dt, GOAL_TAU_MS);
        g.text(font, goalName(goal), left, top, argb(TEXT, 1f), false);
        int bar = drawRight(g, font, goalRight(goal), spill, left, right, top);
        g.fill(left, bar, right, bar + 2, argb(TRACK, 1f));
        int filled = Math.round((right - left) * goalShown);
        if (filled > 0) g.fill(left, bar, left + filled, bar + 2, argb(AMBER, 1f));
        goalX = left + filled;
        goalY = bar;
    }

    private static void drawFinish(GuiGraphicsExtractor g, Font font, AssistState.Finish finish, int left, int right,
                                   int top, float dt, List<FormattedCharSequence> spill) {
        float solid = (float) Math.clamp(finish.solid(), 0.0, 1.0);
        float light = (float) Math.clamp(Math.max(finish.light(), finish.solid()), 0.0, 1.0);
        if (finishSolid < 0) { finishSolid = solid; finishLight = light; }
        float k = approach(dt, GOAL_TAU_MS);
        finishSolid += (solid - finishSolid) * k;
        finishLight += (light - finishLight) * k;
        g.text(font, finish.label(), left, top, argb(TEXT, 1f), false);
        int bar = drawRight(g, font, finish.right(), spill, left, right, top);
        g.fill(left, bar, right, bar + 2, argb(TRACK, 1f));
        int span = right - left;
        if (finish.time()) {
            int used = Math.round(span * finishSolid);
            if (used > 0) g.fill(left, bar, left + used, bar + 2, argb(DIM, 1f));
            return;
        }
        int lit = Math.round(span * finishLight);
        if (lit > 0) g.fill(left, bar, left + lit, bar + 2, argb(LIGHT, 1f));
        int sold = Math.round(span * finishSolid);
        if (sold > 0) g.fill(left, bar, left + sold, bar + 2, argb(AMBER, 1f));
    }

    private static void drawLimit(GuiGraphicsExtractor g, Font font, AssistState.Limit limit, int left, int right,
                                  int top, float dt, List<FormattedCharSequence> spill) {
        float frac = limit.cap() > 0 ? (float) Math.clamp(limit.used() / limit.cap(), 0.0, 1.0) : 0f;
        if (limitShown < 0) limitShown = frac;
        limitShown += (frac - limitShown) * approach(dt, GOAL_TAU_MS);
        g.text(font, LIMIT_LABEL, left, top, argb(TEXT, 1f), false);
        int bar = drawRight(g, font, limitRight(limit), spill, left, right, top) - 1;
        if (!ModConfig.get().fullHud) return;
        g.fill(left, bar, right, bar + 1, argb(TRACK, 1f));
        int filled = Math.round((right - left) * limitShown);
        if (filled > 0) g.fill(left, bar, left + filled, bar + 1, argb(DIM, 1f));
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
        return Math.min(MAX_WIDTH, Math.max(80, (int) (g.guiWidth() / s) - 8));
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

    public static boolean showingDeposits(AssistState state) {
        return state.running() && state.showTarget() && !state.step().depositSlots().isEmpty() && Location.skyBlock();
    }

    public static void renderDepositHotbar(GuiGraphicsExtractor g, AssistState state) {
        var player = Minecraft.getInstance().player;
        if (player == null || !showingDeposits(state)) return;
        Step step = state.step();
        int x = g.guiWidth() / 2 - 88;
        int y = g.guiHeight() - 19;
        List<int[]> rects = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            if (!isDeposit(step, i, player.getInventory().getItem(i))) continue;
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

    private static void addLines(List<Line> lines, String text, int width, int color) {
        if (text == null || text.isBlank()) return;
        for (FormattedCharSequence line : Minecraft.getInstance().font.split(Component.literal(text), width)) {
            lines.add(new Line(line, color));
        }
    }

    private static int titleColor(Step step, ModConfig cfg) {
        return step.isClick() && "right".equals(step.click()) ? SlotHighlight.Look.of(cfg).rightRgb() : AMBER;
    }

    private static String headline(Step step) {
        return switch (step.kind()) {
            case "command" -> {
                String key = AssistClient.get() == null ? null : AssistClient.get().autocommandKey();
                yield "Type /" + step.text() + (key == null ? "" : " or press " + key);
            }
            case "click" -> step.label();
            case "sign" -> "Type " + step.text() + " on the sign";
            case "close" -> step.label();
            case "wait" -> step.label().isEmpty() ? "One moment" : step.label();
            case "unreachable", "gated" -> step.label();
            case "done" -> step.label().isEmpty() ? "Nothing to do right now" : step.label();
            default -> step.label();
        };
    }

    private static String detail(Step step) {
        if (step.isCommand()) return step.label().isEmpty() ? null : step.label();
        String item = step.itemName();
        if (item == null || item.isBlank()) return null;
        if (step.isClick() || step.isSign() || step.isNpc()) {
            return step.label().toLowerCase().contains(item.toLowerCase()) ? null : item;
        }
        return null;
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
