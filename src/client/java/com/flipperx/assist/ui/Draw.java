package com.flipperx.assist.ui;

import com.flipperx.assist.hud.AssistHud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class Draw {
    public static final int BUTTON_H = 22;

    private Draw() {}

    public static int argb(String color, float alpha) {
        return AssistHud.argb(Style.color(color), alpha);
    }

    public static void block(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0 + 1, y0, x1 - 1, y0 + 1, argb);
        g.fill(x0, y0 + 1, x1, y1 - 1, argb);
        g.fill(x0 + 1, y1 - 1, x1 - 1, y1, argb);
    }

    public static void line(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0 + 1, y0, x1 - 1, y0 + 1, argb);
        g.fill(x0 + 1, y1 - 1, x1 - 1, y1, argb);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, argb);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, argb);
    }

    public static void panel(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int bar) {
        block(g, x0, y0, x1, y1, argb("panel", Style.share("panel_alpha")));
        if (Style.size("panel_line") == 0) return;
        int edge = argb("line", Style.share("panel_line"));
        if (bar == 0) {
            line(g, x0, y0, x1, y1, edge);
            return;
        }
        g.fill(x0 + 1, y0, x1 - 1, y0 + 1, edge);
        g.fill(x0, y0 + 1, x0 + 1, y1 - bar, edge);
        g.fill(x1 - 1, y0 + 1, x1, y1 - bar, edge);
    }

    public static void box(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, boolean hover, float alpha) {
        block(g, x0, y0, x1, y1, argb("panel", (hover ? 0.85f : 0.6f) * alpha));
        line(g, x0, y0, x1, y1, argb("line", (hover ? 0.85f : Style.share("line_alpha")) * alpha));
    }

    public static void button(GuiGraphicsExtractor g, Font f, String label, int x0, int y0, int x1, int y1,
                              boolean main, boolean live, boolean hover, float alpha) {
        int tx = x0 + (x1 - x0 - f.width(label) + 1) / 2, ty = y0 + (y1 - y0 - 8) / 2;
        if (main && live) {
            block(g, x0, y0, x1, y1, argb("main_edge", alpha));
            block(g, x0, y0, x1, y1 - 1, hover ? AssistHud.argb(0xFFFFFF, alpha) : argb("main", alpha));
            g.text(f, label, tx, ty, argb("main_text", alpha), false);
            return;
        }
        box(g, x0, y0, x1, y1, hover && live, alpha);
        g.text(f, label, tx, ty, argb(live ? "text" : "dim", alpha), true);
    }

    public static void big(GuiGraphicsExtractor g, Font f, String text, float x, float y, float scale, int rgb, float alpha) {
        if (scale <= 1f) {
            text(g, f, net.minecraft.network.chat.Component.literal(text).getVisualOrderText(), x, y,
                    AssistHud.argb(rgb, alpha), scale, true);
            return;
        }
        int dark = AssistHud.mix(rgb, 0x000000, 0.75f);
        float off = Math.clamp(scale - 1f, 0.5f, 2f);
        for (int pass = 0; pass < 2; pass++) {
            g.pose().pushMatrix();
            g.pose().translate(x + (pass == 0 ? off : 0), y + (pass == 0 ? off : 0));
            g.pose().scale(scale, scale);
            g.text(f, text, 0, 0, AssistHud.argb(pass == 0 ? dark : rgb, alpha), false);
            g.pose().popMatrix();
        }
    }

    public static void text(GuiGraphicsExtractor g, Font f, net.minecraft.util.FormattedCharSequence text, float x, float y,
                            int argb, float scale, boolean shadow) {
        if (scale == 1f && x == (int) x && y == (int) y) {
            g.text(f, text, (int) x, (int) y, argb, shadow);
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(f, text, 0, 0, argb, shadow);
        g.pose().popMatrix();
    }

    public static void shade(GuiGraphicsExtractor g, int width, int height, int full, int end, float alpha) {
        int rgb = Style.color("shade"), step = 2;
        g.fill(0, 0, full, height, AssistHud.argb(rgb, alpha));
        for (int x = full; x < end; x += step) {
            float t = (x - full) / (float) (end - full), a = alpha * (1f - t * t * (3f - 2f * t));
            g.fill(x, 0, Math.min(width, x + step), height, Math.round(a * 255) << 24 | rgb);
        }
    }
}
