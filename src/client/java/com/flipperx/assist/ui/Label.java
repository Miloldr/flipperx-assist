package com.flipperx.assist.ui;

import com.flipperx.assist.hud.AssistHud;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

public record Label(boolean show, String text, String color, int size, int alpha, String font, boolean bold, boolean italic,
                    boolean underline, boolean shadow, String back, int backAlpha, int padX, int padY, String edge,
                    int edgeAlpha, String at, int x, int y) {
    public static final Map<String, int[]> LIMITS = Map.ofEntries(
            Map.entry("show", new int[]{0, 1}), Map.entry("size", new int[]{25, 400}), Map.entry("alpha", new int[]{0, 100}),
            Map.entry("bold", new int[]{0, 1}), Map.entry("italic", new int[]{0, 1}), Map.entry("underline", new int[]{0, 1}),
            Map.entry("shadow", new int[]{0, 1}), Map.entry("back_alpha", new int[]{0, 100}), Map.entry("pad_x", new int[]{0, 20}),
            Map.entry("pad_y", new int[]{0, 20}), Map.entry("edge_alpha", new int[]{0, 100}), Map.entry("x", new int[]{-90, 90}),
            Map.entry("y", new int[]{-90, 90}));
    private static final int MAX_TEXT = 60, SLOT = 16;

    public static Label plain(String text, String at) {
        return new Label(true, text, "text", 100, 100, "", false, false, false, true, "shade", 0, 1, 1, "line", 0, at, 0, 0);
    }

    public Label back(int alpha) {
        return new Label(show, text, color, size, this.alpha, font, bold, italic, underline, shadow, back, alpha, padX, padY,
                edge, edgeAlpha, at, x, y);
    }

    public Label look(String color, int size) {
        return new Label(show, text, color, size, alpha, font, bold, italic, underline, shadow, back, backAlpha, padX, padY,
                edge, edgeAlpha, at, x, y);
    }

    public Label put(String at, int x, int y) {
        return new Label(show, text, color, size, alpha, font, bold, italic, underline, shadow, back, backAlpha, padX, padY,
                edge, edgeAlpha, at, x, y);
    }

    public int width(Font f, Map<String, String> values) {
        return (int) Math.ceil((f.width(styled(filled(values))) - 1) * size / 100f) + padX * 2;
    }

    public Label with(JsonObject o) {
        if (o == null) return this;
        return new Label(num(o, "show", show ? 1 : 0) == 1, str(o, "text", text), str(o, "color", color), num(o, "size", size),
                num(o, "alpha", alpha), str(o, "font", font), num(o, "bold", bold ? 1 : 0) == 1,
                num(o, "italic", italic ? 1 : 0) == 1, num(o, "underline", underline ? 1 : 0) == 1,
                num(o, "shadow", shadow ? 1 : 0) == 1, str(o, "back", back), num(o, "back_alpha", backAlpha),
                num(o, "pad_x", padX), num(o, "pad_y", padY), str(o, "edge", edge), num(o, "edge_alpha", edgeAlpha),
                str(o, "at", at), num(o, "x", x), num(o, "y", y));
    }

    private static int num(JsonObject o, String key, int now) {
        JsonElement e = o.get(key);
        int[] range = LIMITS.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) return now;
        return Math.clamp(e.getAsInt(), range[0], range[1]);
    }

    private static String str(JsonObject o, String key, String now) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonPrimitive()) return now;
        String v = e.getAsString();
        return v.length() > MAX_TEXT ? v.substring(0, MAX_TEXT) : v;
    }

    public String filled(Map<String, String> values) {
        String out = text;
        for (Map.Entry<String, String> e : values.entrySet()) out = out.replace("{" + e.getKey() + "}", e.getValue());
        return out;
    }

    public float[] box(float w, float h) {
        float tx = switch (at) {
            case "top_left", "left", "bottom_left" -> 0;
            case "top", "center", "bottom", "under", "above" -> (SLOT - w) / 2f;
            case "before" -> -2 - padX - w;
            case "after" -> SLOT + 2 + padX;
            default -> SLOT - w;
        };
        float ty = switch (at) {
            case "top_left", "top", "top_right" -> 0;
            case "left", "center", "right", "before", "after" -> (SLOT - h) / 2f;
            case "under" -> SLOT + 3 + padY;
            case "above" -> -3 - padY - h;
            default -> SLOT - h;
        };
        return new float[]{tx + x, ty + y};
    }

    public void draw(GuiGraphicsExtractor g, int slotX, int slotY, Map<String, String> values) {
        String line = filled(values);
        if (!show || line.isBlank()) return;
        Font f = Minecraft.getInstance().font;
        Component styled = styled(line);
        float scale = size / 100f, w = (f.width(styled) - 1) * scale, h = 7 * scale;
        float[] at = box(w, h);
        float tx = slotX + at[0], ty = slotY + at[1];
        int x0 = (int) Math.floor(tx) - padX, y0 = (int) Math.floor(ty) - padY;
        int x1 = (int) Math.ceil(tx + w) + padX, y1 = (int) Math.ceil(ty + h) + padY;
        if (backAlpha > 0) g.fill(x0, y0, x1, y1, AssistHud.argb(Style.color(back, "shade"), backAlpha / 100f));
        if (edgeAlpha > 0) {
            int argb = AssistHud.argb(Style.color(edge, "line"), edgeAlpha / 100f);
            g.fill(x0 - 1, y0 - 1, x1 + 1, y0, argb);
            g.fill(x0 - 1, y1, x1 + 1, y1 + 1, argb);
            g.fill(x0 - 1, y0, x0, y1, argb);
            g.fill(x1, y0, x1 + 1, y1, argb);
        }
        g.pose().pushMatrix();
        g.pose().translate(tx, ty);
        g.pose().scale(scale, scale);
        g.text(f, styled, 0, 0, AssistHud.argb(Style.color(color, "text"), alpha / 100f), shadow);
        g.pose().popMatrix();
    }

    private Component styled(String line) {
        var style = net.minecraft.network.chat.Style.EMPTY;
        if (bold) style = style.withBold(true);
        if (italic) style = style.withItalic(true);
        if (underline) style = style.withUnderlined(true);
        Identifier id = font.isBlank() ? null : Identifier.tryParse(font);
        if (id != null) style = style.withFont(new FontDescription.Resource(id));
        return Component.literal(line).withStyle(style);
    }

    public static Map<String, String> values(String... pairs) {
        Map<String, String> out = new HashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) out.put(pairs[i], pairs[i + 1]);
        return out;
    }
}
