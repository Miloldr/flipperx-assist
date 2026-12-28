package com.flipperx.assist.ui;

import com.flipperx.assist.hud.AssistHud;
import com.flipperx.assist.hud.ItemIcon;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.UnaryOperator;

public record Blocks(List<Entry> entries) {
    public static final Blocks NONE = new Blocks(List.of());
    public static final Set<String> ACTIONS = Set.of("close", "details", "back", "sell", "replay", "flex",
            "reminder", "tell", "link");
    private static final int MAX_BLOCKS = 40, MAX_PARTS = 8, MAX_TEXT = 240, MAX_POINTS = 600;
    public static final int LINE = 11, ICON = 16;
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE HH:mm", Locale.ENGLISH);

    public record Entry(Block block, int drop) {}

    public sealed interface Block permits Row, Bar, Text, Space, Buttons, Chart {}

    public record Part(String text, Double coins, boolean sign, String color, Icon icon) {
        public static Part of(String text, String color) { return new Part(text, null, false, color, null); }
        public static Part plus(double coins, String color) { return new Part("", coins, true, color, null); }
        public static Part coins(double coins, String color) { return new Part("", coins, false, color, null); }
        public static Part icon(ItemIcon.Look look, String id, String url) {
            return new Part("", null, false, "text", new Icon(look, id, url));
        }

        String shown(float count) {
            if (coins == null) return text;
            return sign ? AssistHud.plus(coins * count) : AssistHud.compact(coins * count);
        }
    }

    public record Icon(ItemIcon.Look look, String id, String url) {}
    public record Row(List<Part> left, List<Part> right, int scale, int gap, int rightScale) implements Block {
        public Row(List<Part> left, List<Part> right, int scale, int gap) { this(left, right, scale, gap, 1); }

        Row sized(int most, int gap) {
            return new Row(left, right, Math.min(scale, most), gap, Math.min(rightScale, most));
        }
    }
    public record Segment(double to, String color) {}
    public record Bar(List<Segment> parts, int height, int gap) implements Block {}
    public record Text(String text, String color, int gap, int scale) implements Block {
        public Text(String text, String color, int gap) { this(text, color, gap, 1); }
    }
    public record Space(int height) implements Block {}
    public record Button(String label, String action, String value, boolean main, boolean live, String ask) {
        public Button(String label, String action, String value, boolean main, boolean live) {
            this(label, action, value, main, live, "");
        }
    }
    public record Buttons(List<Button> items) implements Block {}
    public record Chart(double[] x, double[] y, String color, int height, String from, String to, boolean when) implements Block {}
    public record Hit(int x0, int y0, int x1, int y1, Button button) {
        public boolean contains(double x, double y) { return x >= x0 && x < x1 && y >= y0 && y < y1; }
    }

    public static Blocks from(JsonElement e) {
        if (e == null || !e.isJsonArray()) return null;
        List<Entry> out = new ArrayList<>();
        for (JsonElement b : e.getAsJsonArray()) {
            if (out.size() >= MAX_BLOCKS) break;
            Block block = b.isJsonObject() ? block(b.getAsJsonObject()) : null;
            if (block != null) out.add(new Entry(block, whole(b.getAsJsonObject(), "drop", 0, 0, 9)));
        }
        return new Blocks(List.copyOf(out));
    }

    private static Block block(JsonObject o) {
        try {
            return switch (str(o, "type", "row")) {
                case "row" -> new Row(parts(o.get("left")), parts(o.get("right")), whole(o, "scale", 1, 1, 6), whole(o, "gap", 0, 0, 40), whole(o, "right_scale", 1, 1, 6));
                case "bar" -> {
                    List<Segment> s = new ArrayList<>();
                    for (JsonElement p : list(o.get("parts"))) {
                        if (s.size() < MAX_PARTS && p.isJsonObject()) s.add(new Segment(
                                Math.clamp(num(p.getAsJsonObject(), "to", 0), 0, 1), str(p.getAsJsonObject(), "color", "good")));
                    }
                    yield new Bar(List.copyOf(s), whole(o, "height", 5, 1, 12), whole(o, "gap", 0, 0, 40));
                }
                case "text" -> new Text(cut(str(o, "text", "")), str(o, "color", "dim"), whole(o, "gap", 0, 0, 40), whole(o, "scale", 1, 1, 6));
                case "space" -> new Space(whole(o, "height", 6, 0, 80));
                case "buttons" -> {
                    List<Button> b = new ArrayList<>();
                    for (JsonElement p : list(o.get("items"))) {
                        if (b.size() >= MAX_PARTS || !p.isJsonObject()) continue;
                        JsonObject q = p.getAsJsonObject();
                        String action = str(q, "action", "tell");
                        if (ACTIONS.contains(action)) b.add(new Button(cut(str(q, "label", "")), action,
                                cut(str(q, "value", "")), flag(q, "main", false), flag(q, "live", true), cut(str(q, "ask", ""))));
                    }
                    yield new Buttons(List.copyOf(b));
                }
                case "chart" -> {
                    List<JsonElement> pts = list(o.get("points"));
                    int n = Math.min(MAX_POINTS, pts.size());
                    double[] x = new double[n], y = new double[n];
                    for (int i = 0; i < n; i++) {
                        JsonArray p = pts.get(i).getAsJsonArray();
                        x[i] = p.get(0).getAsDouble();
                        y[i] = p.get(1).getAsDouble();
                    }
                    yield new Chart(x, y, str(o, "color", "good"), whole(o, "height", 50, 16, 120),
                            cut(str(o, "from", "")), cut(str(o, "to", "")), flag(o, "when", false));
                }
                default -> null;
            };
        } catch (RuntimeException bad) {
            return null;
        }
    }

    private static List<Part> parts(JsonElement e) {
        List<Part> out = new ArrayList<>();
        for (JsonElement p : list(e)) {
            if (out.size() >= MAX_PARTS) break;
            if (p.isJsonPrimitive()) out.add(Part.of(cut(p.getAsString()), "text"));
            if (!p.isJsonObject()) continue;
            JsonObject o = p.getAsJsonObject();
            Icon icon = null;
            if (o.has("item") && o.get("item").isJsonObject()) {
                JsonObject i = o.getAsJsonObject("item");
                icon = new Icon(ItemIcon.Look.from(i.get("look")), str(i, "item_id", null), str(i, "icon", null));
            }
            out.add(new Part(cut(str(o, "text", "")), o.has("coins") && o.get("coins").isJsonPrimitive() ? o.get("coins").getAsDouble() : null,
                    flag(o, "sign", false), str(o, "color", "text"), icon));
        }
        return List.copyOf(out);
    }

    public static Blocks of(Block... blocks) {
        List<Entry> out = new ArrayList<>();
        for (Block b : blocks) out.add(new Entry(b, 0));
        return new Blocks(List.copyOf(out));
    }

    public Blocks map(UnaryOperator<Block> change) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries) {
            Block b = change.apply(e.block());
            if (b != null) out.add(new Entry(b, e.drop()));
        }
        return new Blocks(List.copyOf(out));
    }

    public Blocks fit(Font f, int width, int room) {
        Blocks b = this;
        if (b.height(f, width) <= room) return b;
        b = b.map(x -> switch (x) {
            case Space s -> new Space(s.height() / 2);
            case Row r when r.gap() > 2 -> r.sized(6, 2);
            case Text t when t.gap() > 1 -> new Text(t.text(), t.color(), 1, t.scale());
            default -> x;
        });
        if (b.height(f, width) <= room) return b;
        b = b.map(x -> switch (x) {
            case Row r when Math.max(r.scale(), r.rightScale()) > 3 -> r.sized(Math.max(r.scale(), r.rightScale()) - 1, r.gap());
            case Chart c when c.height() > 50 -> new Chart(c.x(), c.y(), c.color(), 50, c.from(), c.to(), c.when());
            default -> x;
        });
        for (int drop = 9; drop > 0 && b.height(f, width) > room; drop--) {
            int least = drop;
            b = new Blocks(b.entries.stream().filter(e -> e.drop() < least).toList());
        }
        if (b.height(f, width) <= room) return b;
        return b.map(x -> switch (x) {
            case Chart c -> new Chart(c.x(), c.y(), c.color(), 24, c.from(), c.to(), c.when());
            case Row r -> r.sized(2, r.gap());
            case Text t -> new Text(t.text(), t.color(), t.gap());
            default -> x;
        });
    }

    public int height(Font f, int width) {
        int h = 0;
        for (Entry e : entries) h += height(e.block(), f, width);
        return h;
    }

    private static int height(Block b, Font f, int width) {
        return switch (b) {
            case Row r -> Math.max(hasIcon(r) ? ICON : LINE, tall(Math.max(r.scale(), r.rightScale()))) + r.gap();
            case Bar r -> r.height() + r.gap();
            case Text t -> f.split(Component.literal(t.text()), width / t.scale()).size() * tall(t.scale()) + t.gap();
            case Space s -> s.height();
            case Buttons s -> s.items().isEmpty() ? 0 : Draw.BUTTON_H;
            case Chart c -> c.height() + LINE + 4;
        };
    }

    private static int tall(int scale) {
        return scale > 1 ? 8 * scale + 3 : LINE;
    }

    private static boolean hasIcon(Row r) {
        for (Part p : r.left()) if (p.icon() != null) return true;
        return false;
    }

    public int draw(GuiGraphicsExtractor g, Font f, int x, int y, int width, float alpha, float count,
                    int mx, int my, List<Hit> hits) {
        for (Entry e : entries) {
            Block b = e.block();
            switch (b) {
                case Row r -> row(g, f, r, x, y, width, alpha, count);
                case Bar r -> bar(g, r.parts(), x, y, x + width, r.height(), alpha, count);
                case Text t -> {
                    int yy = y;
                    for (FormattedCharSequence line : f.split(Component.literal(t.text()), width / t.scale())) {
                        g.pose().pushMatrix();
                        g.pose().translate(x, yy);
                        g.pose().scale(t.scale(), t.scale());
                        g.text(f, line, 0, 0, Draw.argb(t.color(), alpha), true);
                        g.pose().popMatrix();
                        yy += tall(t.scale());
                    }
                }
                case Space s -> { }
                case Buttons s -> buttons(g, f, s.items(), x, y, width, alpha, mx, my, hits);
                case Chart c -> chart(g, f, c, x, y, width, alpha, count, mx, my);
            }
            y += height(b, f, width);
        }
        return y;
    }

    private static void row(GuiGraphicsExtractor g, Font f, Row r, int x, int y, int width, float alpha, float count) {
        int k = r.scale(), rk = r.rightScale(), most = Math.max(k, rk), room = width;
        int text = hasIcon(r) ? y + 4 : y;
        int rightW = 0;
        for (Part p : r.right()) rightW += f.width(p.shown(count)) * rk;
        int rx = x + width - rightW;
        int cx = x;
        for (Part p : r.left()) {
            if (p.icon() != null) {
                if (ItemIcon.draw(g, p.icon().look(), p.icon().id(), p.icon().url(), cx, y, AssistHud.argb(0xFFFFFF, alpha))) cx += ICON + 5;
                continue;
            }
            String s = p.shown(count);
            if (k == 1) {
                int left = (rightW > 0 ? rx - 6 : x + room) - cx;
                if (f.width(s) > left) s = f.plainSubstrByWidth(s, Math.max(0, left));
                g.text(f, s, cx, text + 8 * (most - 1), Draw.argb(p.color(), alpha), true);
            } else {
                Draw.big(g, f, s, cx, y + 8 * (most - k), k, Style.color(p.color()), alpha);
            }
            cx += f.width(s) * k;
        }
        for (Part p : r.right()) {
            String s = p.shown(count);
            if (rk == 1) g.text(f, s, rx, text + 8 * (most - 1), Draw.argb(p.color(), alpha), true);
            else Draw.big(g, f, s, rx, y + 8 * (most - rk), rk, Style.color(p.color()), alpha);
            rx += f.width(s) * rk;
        }
    }

    public static void bar(GuiGraphicsExtractor g, List<Segment> parts, int x0, int y, int x1, int h, float alpha, float count) {
        int track = Draw.argb("line", Style.share("track_alpha") * alpha), w = x1 - x0;
        if (h < 3) g.fill(x0, y, x1, y + h, track);
        else Draw.block(g, x0, y, x1, y + h, track);
        double from = 0;
        int at = x0;
        for (int i = 0; i < parts.size(); i++) {
            Segment s = parts.get(i);
            double to = i == 0 ? s.to() : from + (s.to() - from) * count;
            int end = x0 + (int) Math.round(w * to);
            if (end > at) {
                int start = i > 0 && at > x0 ? at + 1 : at;
                int c = Draw.argb(s.color(), alpha);
                if (h < 3) g.fill(start, y, end, y + h, c);
                else {
                    int cutL = start == x0 ? 1 : 0, cutR = end == x1 ? 1 : 0;
                    g.fill(start + cutL, y, end - cutR, y + 1, c);
                    g.fill(start, y + 1, end, y + h - 1, c);
                    g.fill(start + cutL, y + h - 1, end - cutR, y + h, c);
                }
                at = end;
            }
            from = s.to();
        }
    }

    public static void buttons(GuiGraphicsExtractor g, Font f, List<Button> items, int x, int y, int width, float alpha,
                               int mx, int my, List<Hit> hits) {
        int n = items.size(), gap = 4;
        if (n == 0) return;
        int need = 0;
        for (Button b : items) need += f.width(b.label()) + 14;
        int spare = width - need - gap * (n - 1), cx = x;
        for (int i = 0; i < n; i++) {
            Button b = items.get(i);
            int w = n == 2 && Math.max(f.width(items.get(0).label()), f.width(items.get(1).label())) + 8 <= (width - gap) / 2
                    ? (width - gap) / 2 : f.width(b.label()) + 14 + spare / n;
            int x1 = i == n - 1 ? x + width : cx + w;
            boolean hover = mx >= cx && mx < x1 && my >= y && my < y + Draw.BUTTON_H;
            Draw.button(g, f, b.label(), cx, y, x1, y + Draw.BUTTON_H, b.main(), b.live(), hover, alpha);
            if (b.live()) hits.add(new Hit(cx, y, x1, y + Draw.BUTTON_H, b));
            cx = x1 + gap;
        }
    }

    public static int natural(Font f, List<Button> items) {
        int w = 0;
        for (Button b : items) w += f.width(b.label()) + 14;
        return w + 4 * Math.max(0, items.size() - 1);
    }

    private static void chart(GuiGraphicsExtractor g, Font f, Chart c, int x, int y, int width, float alpha, float count,
                              int mx, int my) {
        int n = c.x().length, bottom = y + c.height();
        g.fill(x, bottom, x + width, bottom + 1, Draw.argb("line", Style.share("track_alpha") * alpha));
        g.text(f, c.from(), x, bottom + 4, Draw.argb("dim", alpha), true);
        g.text(f, c.to(), x + width - f.width(c.to()), bottom + 4, Draw.argb("dim", alpha), true);
        if (n == 0) return;
        double lo = 0, hi = 0, x0 = c.x()[0], span = Math.max(1e-9, c.x()[n - 1] - x0);
        for (double v : c.y()) { lo = Math.min(lo, v); hi = Math.max(hi, v); }
        double range = Math.max(1e-9, hi - lo);
        int color = Draw.argb(c.color(), alpha), px = x, py = bottom - 1 - (int) Math.round((c.y()[0] - lo) / range * (c.height() - 3));
        g.enableScissor(x, y - 2, x + Math.round(width * count) + 1, bottom + 1);
        for (int i = 1; i < n; i++) {
            int nx = x + (int) Math.round((c.x()[i] - x0) / span * (width - 2));
            int ny = bottom - 1 - (int) Math.round((c.y()[i] - lo) / range * (c.height() - 3));
            g.fill(px, py - 1, nx + 2, py + 1, color);
            if (ny != py) g.fill(nx, Math.min(py, ny) - 1, nx + 2, Math.max(py, ny) + 1, color);
            px = nx;
            py = ny;
        }
        g.disableScissor();
        if (count < 1f || mx < x || mx > x + width || my < y - 4 || my > bottom + 2) return;
        double at = x0 + (mx - x) / (double) (width - 2) * span;
        int idx = 0;
        for (int i = 0; i < n; i++) if (c.x()[i] <= at) idx = i;
        int hy = bottom - 1 - (int) Math.round((c.y()[idx] - lo) / range * (c.height() - 3));
        g.fill(mx, y, mx + 1, bottom, Draw.argb("line", 0.3f * alpha));
        g.fill(mx - 1, hy - 1, mx + 2, hy + 2, Draw.argb("text", alpha));
        int rgb = Style.color(c.color());
        String when = c.when() ? WHEN.format(Instant.ofEpochMilli((long) c.x()[idx]).atZone(ZoneId.systemDefault()))
                : AssistHud.duration(at / 3600.0) + " in";
        g.setComponentTooltipForNextFrame(f, List.of(
                Component.literal(AssistHud.compact(c.y()[idx])).withStyle(st -> st.withColor(rgb)),
                Component.literal(when).withStyle(ChatFormatting.GRAY)), mx, my);
    }

    private static List<JsonElement> list(JsonElement e) {
        return e != null && e.isJsonArray() ? e.getAsJsonArray().asList() : List.of();
    }

    private static String cut(String s) {
        return s == null || s.length() <= MAX_TEXT ? s : s.substring(0, MAX_TEXT);
    }

    private static String str(JsonObject o, String key, String fallback) {
        JsonElement e = o.get(key);
        return e == null || !e.isJsonPrimitive() ? fallback : e.getAsString();
    }

    private static double num(JsonObject o, String key, double fallback) {
        JsonElement e = o.get(key);
        return e == null || !e.isJsonPrimitive() ? fallback : e.getAsDouble();
    }

    private static int whole(JsonObject o, String key, int fallback, int min, int max) {
        return Math.clamp((int) num(o, key, fallback), min, max);
    }

    private static boolean flag(JsonObject o, String key, boolean fallback) {
        JsonElement e = o.get(key);
        return e == null || !e.isJsonPrimitive() ? fallback : e.getAsBoolean();
    }
}
