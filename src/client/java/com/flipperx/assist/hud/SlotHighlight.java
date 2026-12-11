package com.flipperx.assist.hud;

import com.flipperx.assist.config.ModConfig;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SlotHighlight {
    public enum Pulse {
        ALWAYS("Always"), MOVES("When it moves"), OFF("Off");

        public final String label;

        Pulse(String label) { this.label = label; }
    }

    public record Look(int rgb, boolean fill, int width, Pulse pulse) {
        public static final String DEFAULT_COLOR = "#3D8BE8";
        public static final Look DEFAULT = new Look(0x3D8BE8, true, 2, Pulse.ALWAYS);
        public static final int RIGHT = 0xE0559E;
        public static final int RIGHT_ALT = 0x4CC38A;

        public int rightRgb() {
            return hueGap(rgb, RIGHT) < 45f ? RIGHT_ALT : RIGHT;
        }

        public static Look of(ModConfig cfg) {
            Integer rgb = parseColor(cfg.highlightColor);
            boolean fill = cfg.highlightFill != null ? cfg.highlightFill
                    : !"OUTLINE".equals(cfg.highlightShape) && !"CORNERS".equals(cfg.highlightShape);
            return new Look(rgb == null ? DEFAULT.rgb : rgb, fill,
                    cfg.highlightWidth == 2 ? 2 : 1,
                    parse(Pulse.class, cfg.highlightPulse, DEFAULT.pulse));
        }
    }

    private static final float GLIDE_TAU_MS = 55f;
    private static final double PULSE_S = 1.6;
    private static final long MOVE_PULSE_MS = 3200;
    private static final int CORNER = 6;
    private static final long READY_FLASH_MS = 300;

    private float x = Float.NaN, y;
    private int targetX, targetY;
    private Object screen;
    private long lastNs, movedAt;

    public void draw(GuiGraphicsExtractor g, Object screen, int slotX, int slotY, Look look, boolean right) {
        draw(g, screen, slotX, slotY, look, right, 0, 0);
    }

    public void draw(GuiGraphicsExtractor g, Object screen, int slotX, int slotY, Look look, boolean right,
                     long coolStart, long coolEnd) {
        long nowNs = System.nanoTime();
        float dt = lastNs == 0 ? 0f : Math.min(100f, (nowNs - lastNs) / 1_000_000f);
        lastNs = nowNs;
        long now = System.currentTimeMillis();
        if (Float.isNaN(x) || this.screen != screen) {
            x = slotX; y = slotY;
            this.screen = screen;
            movedAt = now;
        } else {
            if (slotX != targetX || slotY != targetY) movedAt = now;
            float k = AssistHud.approach(dt, GLIDE_TAU_MS);
            x += (slotX - x) * k;
            y += (slotY - y) * k;
        }
        targetX = slotX; targetY = slotY;

        int sx = Math.round(x), sy = Math.round(y);
        int rgb = right ? look.rightRgb() : look.rgb();
        int w = look.width();
        int x0 = sx - 1, y0 = sy - 1, x1 = sx + 17, y1 = sy + 17;
        if (now < coolEnd && coolEnd > coolStart) {
            float p = Math.clamp((now - coolStart) / (float) (coolEnd - coolStart), 0f, 1f);
            cooling(g, x0, y0, x1, y1, w, rgb, p, look.fill());
            return;
        }
        float flash = coolEnd > 0 && now - coolEnd < READY_FLASH_MS ? 1f - (now - coolEnd) / (float) READY_FLASH_MS : 0f;
        float alpha = flash > 0f ? 1f : alpha(look.pulse(), now);
        int line = AssistHud.argb(rgb, alpha);
        if (look.fill() || flash > 0f) {
            float a = (look.fill() ? 0.25f : 0f) + 0.35f * flash;
            g.fill(x0 + w, y0 + w, x1 - w, y1 - w, AssistHud.argb(rgb, a));
        }
        if (right) corners(g, x0, y0, x1, y1, w, line);
        else ring(g, x0, y0, x1, y1, w, line);
    }

    public void drawArea(GuiGraphicsExtractor g, Object screen, int slotX, int slotY, List<int[]> slots, Look look,
                         boolean right, long coolStart, long coolEnd) {
        long now = System.currentTimeMillis();
        if (slots.size() < 2 || (now < coolEnd && coolEnd > coolStart)) {
            draw(g, screen, slotX, slotY, look, right, coolStart, coolEnd);
            return;
        }
        lastNs = System.nanoTime();
        if (Float.isNaN(x) || this.screen != screen || slotX != targetX || slotY != targetY) movedAt = now;
        x = slotX; y = slotY;
        targetX = slotX; targetY = slotY;
        this.screen = screen;
        int rgb = right ? look.rightRgb() : look.rgb();
        List<int[]> rects = new ArrayList<>(slots.size());
        for (int[] s : slots) rects.add(new int[]{s[0] - 1, s[1] - 1, s[0] + 17, s[1] + 17});
        area(g, rects, look.width(), look.fill() ? AssistHud.argb(rgb, 0.25f) : 0,
                AssistHud.argb(rgb, alpha(look.pulse(), now)), SLOT_BG, 1);
    }

    public void clear() {
        x = Float.NaN;
        screen = null;
    }

    static final int GOLD = 0xFFD05A;
    static final int SLOT_BG = 0xFF8B8B8B;
    static final int HOTBAR_BG = 0x7A000000;

    static void drawDeposits(GuiGraphicsExtractor g, List<int[]> rects, int mask, int seam) {
        area(g, rects, 1, AssistHud.argb(GOLD, 0.17f), AssistHud.argb(GOLD, 1f), mask, seam);
    }

    static void area(GuiGraphicsExtractor g, List<int[]> rects, int w, int fill, int line, int mask, int seam) {
        Set<Long> at = new HashSet<>();
        for (int[] r : rects) at.add(key(r[0], r[1]));
        for (int[] r : rects) {
            int x0 = r[0], y0 = r[1], x1 = r[2], y1 = r[3], cw = x1 - x0, ch = y1 - y0;
            boolean up = at.contains(key(x0, y0 - ch)), down = at.contains(key(x0, y1));
            boolean left = at.contains(key(x0 - cw, y0)), right = at.contains(key(x1, y0));
            int mx0 = left ? x0 + seam : x0, mx1 = right ? x1 - seam : x1;
            if (left) g.fill(x0, y0, x0 + seam, y1, mask);
            if (right) g.fill(x1 - seam, y0, x1, y1, mask);
            if (up) g.fill(mx0, y0, mx1, y0 + seam, mask);
            if (down) g.fill(mx0, y1 - seam, mx1, y1, mask);
            int[] xs = {x0, x0 + w, x1 - w, x1}, ys = {y0, y0 + w, y1 - w, y1};
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    boolean edge;
                    if (row == 1 && col == 1) edge = false;
                    else if (row == 1) edge = !(col == 0 ? left : right);
                    else if (col == 1) edge = !(row == 0 ? up : down);
                    else {
                        boolean v = row == 0 ? up : down, h = col == 0 ? left : right;
                        int dx = col == 0 ? x0 - cw : x1, dy = row == 0 ? y0 - ch : y1;
                        edge = !v || !h || !at.contains(key(dx, dy));
                    }
                    int c = edge ? line : fill;
                    if (c != 0) g.fill(xs[col], ys[row], xs[col + 1], ys[row + 1], c);
                }
            }
        }
    }

    private static long key(int x, int y) {
        return (long) x << 32 | (y & 0xFFFFFFFFL);
    }

    private float alpha(Pulse pulse, long now) {
        return switch (pulse) {
            case ALWAYS -> 0.72f + 0.28f * (float) Math.sin(now / 1000.0 * Math.PI * 2 / PULSE_S);
            case MOVES -> {
                long since = now - movedAt;
                yield since >= MOVE_PULSE_MS ? 1f
                        : 0.72f + 0.28f * (float) Math.cos(since / 1000.0 * Math.PI * 2 / PULSE_S);
            }
            case OFF -> 1f;
        };
    }

    private static void cooling(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int w, int rgb, float p,
                                boolean fill) {
        if (fill) {
            int h = Math.round((y1 - y0 - 2 * w) * p);
            if (h > 0) g.fill(x0 + w, y1 - w - h, x1 - w, y1 - w, AssistHud.argb(rgb, 0.25f));
        }
        ring(g, x0, y0, x1, y1, w, AssistHud.argb(rgb, 0.3f));
        int line = AssistHud.argb(rgb, 1f);
        int half = (x1 - x0) / 2, side = y1 - y0 - 2 * w, mid = x0 + half;
        float len = p * (half + side + half);
        int bottom = Math.round(Math.min(len, half));
        if (bottom > 0) g.fill(mid - bottom, y1 - w, mid + bottom, y1, line);
        int up = Math.round(Math.clamp(len - half, 0f, side));
        if (up > 0) {
            g.fill(x0, y1 - w - up, x0 + w, y1 - w, line);
            g.fill(x1 - w, y1 - w - up, x1, y1 - w, line);
        }
        int top = Math.round(Math.clamp(len - half - side, 0f, half));
        if (top > 0) {
            g.fill(x0, y0, x0 + top, y0 + w, line);
            g.fill(x1 - top, y0, x1, y0 + w, line);
        }
    }

    private static void ring(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int w, int argb) {
        g.fill(x0, y0, x1, y0 + w, argb);
        g.fill(x0, y1 - w, x1, y1, argb);
        g.fill(x0, y0 + w, x0 + w, y1 - w, argb);
        g.fill(x1 - w, y0 + w, x1, y1 - w, argb);
    }

    private static void corners(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int w, int argb) {
        g.fill(x0, y0, x0 + CORNER, y0 + w, argb);
        g.fill(x0, y0 + w, x0 + w, y0 + CORNER, argb);
        g.fill(x1 - CORNER, y0, x1, y0 + w, argb);
        g.fill(x1 - w, y0 + w, x1, y0 + CORNER, argb);
        g.fill(x0, y1 - w, x0 + CORNER, y1, argb);
        g.fill(x0, y1 - CORNER, x0 + w, y1 - w, argb);
        g.fill(x1 - CORNER, y1 - w, x1, y1, argb);
        g.fill(x1 - w, y1 - CORNER, x1, y1 - w, argb);
    }

    static float hueGap(int a, int b) {
        float d = Math.abs(hue(a) - hue(b));
        return Math.min(d, 360f - d);
    }

    private static float hue(int rgb) {
        float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        if (d == 0f) return 0f;
        float h = max == r ? ((g - b) / d) % 6f : max == g ? (b - r) / d + 2f : (r - g) / d + 4f;
        return (h * 60f + 360f) % 360f;
    }

    private static final Pattern HEX = Pattern.compile("(?:#|0x)?([0-9a-f]{3}|[0-9a-f]{6}|[0-9a-f]{8})");
    private static final Pattern NUMBERS = Pattern.compile("(rgba?|hsla?)?\\(?\\s*([\\d.]+%?)[\\s,]+([\\d.]+%?)[\\s,]+([\\d.]+%?)(?:[\\s,/]+[\\d.]+%?)?\\s*\\)?");

    public static Integer parseColor(String text) {
        if (text == null) return null;
        String t = text.trim().toLowerCase(Locale.ROOT);
        Matcher m = HEX.matcher(t);
        if (m.matches()) {
            String hex = m.group(1);
            if (hex.length() == 3) {
                hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
            } else if (hex.length() == 8) {
                hex = t.startsWith("0x") ? hex.substring(2) : hex.substring(0, 6);
            }
            return Integer.parseInt(hex, 16);
        }
        m = NUMBERS.matcher(t);
        if (!m.matches()) return null;
        try {
            if (m.group(1) != null && m.group(1).startsWith("hsl")) {
                return hsl(number(m.group(2), 360), number(m.group(3), 1), number(m.group(4), 1));
            }
            int r = channel(m.group(2)), g = channel(m.group(3)), b = channel(m.group(4));
            return r < 0 || g < 0 || b < 0 ? null : r << 16 | g << 8 | b;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int channel(String s) {
        double v = s.endsWith("%") ? Double.parseDouble(s.substring(0, s.length() - 1)) * 2.55 : Double.parseDouble(s);
        return v < 0 || v > 255.5 ? -1 : (int) Math.round(v);
    }

    private static double number(String s, double full) {
        if (s.endsWith("%")) return Double.parseDouble(s.substring(0, s.length() - 1)) / 100 * full;
        double v = Double.parseDouble(s);
        return full == 1 && v > 1 ? v / 100 : v;
    }

    private static Integer hsl(double h, double s, double l) {
        if (s < 0 || s > 1 || l < 0 || l > 1) return null;
        double c = (1 - Math.abs(2 * l - 1)) * s, hp = (h % 360 + 360) % 360 / 60, x = c * (1 - Math.abs(hp % 2 - 1));
        double[] rgb = hp < 1 ? new double[]{c, x, 0} : hp < 2 ? new double[]{x, c, 0} : hp < 3 ? new double[]{0, c, x}
                : hp < 4 ? new double[]{0, x, c} : hp < 5 ? new double[]{x, 0, c} : new double[]{c, 0, x};
        double m = l - c / 2;
        return (int) Math.round((rgb[0] + m) * 255) << 16 | (int) Math.round((rgb[1] + m) * 255) << 8
                | (int) Math.round((rgb[2] + m) * 255);
    }

    public static String formatColor(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String name, E fallback) {
        if (name == null) return fallback;
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
