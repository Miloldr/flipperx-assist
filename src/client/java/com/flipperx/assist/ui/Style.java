package com.flipperx.assist.ui;

import com.flipperx.assist.game.MenuKeys;
import com.flipperx.assist.net.Hosts;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Style {
    private static final Map<String, Integer> COLORS = Map.ofEntries(
            Map.entry("text", 0xFFFFFF), Map.entry("dim", 0xAAAAAA), Map.entry("good", 0x55FF55),
            Map.entry("bad", 0xFF8078), Map.entry("warn", 0xFFD27A), Map.entry("panel", 0x14120F),
            Map.entry("line", 0xFFFFFF), Map.entry("past", 0xD9D5CB), Map.entry("main", 0xF4F2EC),
            Map.entry("main_edge", 0xA9A294), Map.entry("main_text", 0x1A1714), Map.entry("shade", 0x000000),
            Map.entry("need", 0xFFB13B), Map.entry("wrong", 0xE5484D));
    private static final java.util.Set<String> PARTS = java.util.Set.of(
            "title", "note", "profit", "loss", "rate", "time", "goal", "goal_right", "sign");
    private static final Map<String, int[]> SIZES = Map.ofEntries(
            Map.entry("panel_alpha", new int[]{84, 30, 100}), Map.entry("line_alpha", new int[]{41, 10, 100}),
            Map.entry("track_alpha", new int[]{18, 5, 60}), Map.entry("shade_alpha", new int[]{80, 30, 95}),
            Map.entry("menu_shade", new int[]{66, 20, 90}), Map.entry("big", new int[]{5, 2, 6}),
            Map.entry("panel_big", new int[]{2, 1, 3}), Map.entry("panel_width", new int[]{172, 120, 220}),
            Map.entry("column", new int[]{226, 180, 300}), Map.entry("margin", new int[]{40, 8, 80}),
            Map.entry("camera", new int[]{1, 0, 1}), Map.entry("camera_side", new int[]{40, 0, 45}),
            Map.entry("hide_hud", new int[]{1, 0, 1}),
            Map.entry("panel_line", new int[]{20, 0, 100}), Map.entry("panel_pad", new int[]{7, 3, 14}),
            Map.entry("camera_distance", new int[]{36, 10, 120}), Map.entry("camera_pitch", new int[]{-8, -30, 80}),
            Map.entry("camera_turn", new int[]{0, -180, 180}), Map.entry("camera_height", new int[]{0, -15, 30}),
            Map.entry("camera_free", new int[]{1, 0, 1}), Map.entry("camera_walls", new int[]{1, 0, 1}),
            Map.entry("camera_drag", new int[]{1, 0, 1}), Map.entry("camera_npc", new int[]{0, 0, 1}),
            Map.entry("npc_range", new int[]{4, 1, 8}), Map.entry("npc_look", new int[]{42, 0, 100}),
            Map.entry("npc_side", new int[]{68, -180, 180}), Map.entry("npc_distance", new int[]{35, 0, 200}),
            Map.entry("npc_turn", new int[]{0, -90, 90}), Map.entry("npc_pitch", new int[]{2, -30, 80}),
            Map.entry("own_name", new int[]{1, 0, 1}), Map.entry("camera_keep", new int[]{9, 3, 40}), Map.entry("turn_player", new int[]{1, 0, 1}),
            Map.entry("player_turn", new int[]{30, -180, 180}), Map.entry("hide_names", new int[]{0, 0, 1}),
            Map.entry("hide_others", new int[]{1, 0, 2}),
            Map.entry("grid_guide", new int[]{1, 0, 1}), Map.entry("grid_take", new int[]{1, 0, 2}),
            Map.entry("grid_fade", new int[]{66, 0, 95}), Map.entry("grid_dim", new int[]{86, 0, 95}),
            Map.entry("grid_missing", new int[]{1, 0, 4}), Map.entry("grid_number", new int[]{100, 50, 100}),
            Map.entry("grid_lines", new int[]{2, 1, 3}), Map.entry("grid_plate", new int[]{80, 0, 100}),
            Map.entry("grid_blank", new int[]{85, 0, 95}), Map.entry("grid_made", new int[]{1, 0, 1}),
            Map.entry("panel_scale", new int[]{100, 50, 200}), Map.entry("panel_title", new int[]{100, 50, 300}),
            Map.entry("panel_note", new int[]{100, 50, 300}), Map.entry("panel_money", new int[]{0, 0, 400}),
            Map.entry("panel_rate", new int[]{100, 50, 300}), Map.entry("panel_cell", new int[]{100, 50, 300}),
            Map.entry("panel_goal", new int[]{100, 50, 300}), Map.entry("panel_icon", new int[]{100, 0, 300}),
            Map.entry("panel_row", new int[]{11, 8, 20}), Map.entry("panel_top", new int[]{8, 2, 20}),
            Map.entry("panel_gap", new int[]{5, 0, 20}), Map.entry("panel_bar", new int[]{3, 0, 10}),
            Map.entry("panel_shadow", new int[]{1, 0, 1}), Map.entry("panel_rate_under", new int[]{0, 0, 1}),
            Map.entry("panel_side", new int[]{0, 0, 1}), Map.entry("pop_big", new int[]{200, 50, 400}),
            Map.entry("pop_small", new int[]{100, 50, 300}), Map.entry("sign_big", new int[]{150, 50, 300}));

    private static final List<Tab> TABS = List.of(
            new Tab("controls", "Controls", List.of("key.start", "key.stop", "key.passive", "key.command", "key.unlock")),
            new Tab("helpers", "Helpers", List.of("access", "sign", "misclick", "tab_fill", "autocommand", "goto")),
            new Tab("alerts", "Alerts", List.of("comeback", "discord", "server.alerts")),
            new Tab("appearance", "Appearance", List.of("preview", "color", "fill", "line", "pulse", "slot_labels", "motion")),
            new Tab("orders", "Orders", List.of("server.orders")));
    private static final List<String> PANEL = List.of("money", "cells", "blocks", "finish", "goal");
    private static final int MAX_TEXTS = 200, MAX_TEXT = 240;

    public record Tab(String id, String label, List<String> rows) {}

    private static String kept = "";

    private static volatile Map<String, Integer> colors = COLORS;
    private static volatile Map<String, Integer> sizes = Map.of();
    private static volatile Map<String, String> texts = Map.of();
    private static volatile Map<String, JsonObject> labels = Map.of();
    private static volatile List<Tab> tabs = TABS;
    private static volatile List<String> panel = PANEL;
    private static volatile List<String> help = List.of();

    private Style() {}

    public static void apply(JsonObject msg) {
        Map<String, Integer> c = new HashMap<>(COLORS), s = new HashMap<>();
        if (msg.has("colors") && msg.get("colors").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : msg.getAsJsonObject("colors").entrySet()) {
                Integer rgb = COLORS.containsKey(e.getKey()) || PARTS.contains(e.getKey()) ? hex(text(e.getValue())) : null;
                if (rgb != null) c.put(e.getKey(), rgb);
            }
        }
        if (msg.has("sizes") && msg.get("sizes").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : msg.getAsJsonObject("sizes").entrySet()) {
                int[] range = SIZES.get(e.getKey());
                if (range == null || !e.getValue().isJsonPrimitive() || !e.getValue().getAsJsonPrimitive().isNumber()) continue;
                s.put(e.getKey(), Math.clamp(e.getValue().getAsInt(), range[1], range[2]));
            }
        }
        Map<String, String> t = new HashMap<>();
        if (msg.has("texts") && msg.get("texts").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : msg.getAsJsonObject("texts").entrySet()) {
                String v = text(e.getValue());
                if (v != null && t.size() < MAX_TEXTS) t.put(e.getKey(), v.length() > MAX_TEXT ? v.substring(0, MAX_TEXT) : v);
            }
        }
        Map<String, JsonObject> l = new HashMap<>();
        if (msg.has("labels") && msg.get("labels").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : msg.getAsJsonObject("labels").entrySet())
                if (e.getValue().isJsonObject() && l.size() < 60) l.put(e.getKey(), e.getValue().getAsJsonObject().deepCopy());
        }
        List<Tab> own = new ArrayList<>();
        if (msg.has("tabs") && msg.get("tabs").isJsonArray()) {
            for (JsonElement e : msg.getAsJsonArray("tabs")) {
                if (!e.isJsonObject() || own.size() >= 7) continue;
                JsonObject o = e.getAsJsonObject();
                String id = text(o.get("id")), label = text(o.get("label"));
                List<String> rows = words(o.get("rows"));
                if (id != null && label != null && !rows.isEmpty()) own.add(new Tab(id, label, rows));
            }
        }
        List<String> order = words(msg.get("panel"));
        colors = Map.copyOf(c);
        sizes = Map.copyOf(s);
        texts = Map.copyOf(t);
        labels = Map.copyOf(l);
        tabs = own.isEmpty() ? TABS : List.copyOf(own);
        panel = order.isEmpty() ? PANEL : order;
        help = words(msg.get("help"));
        MenuKeys.specs(msg.get("keys"));
        Hosts.home(text(msg.get("site")));
        Scene.again();
    }

    public static void receive(JsonObject msg) {
        apply(msg);
        String now = msg.toString();
        if (now.equals(kept)) return;
        kept = now;
        try {
            Path file = file();
            Files.createDirectories(file.getParent());
            Files.writeString(file, now);
        } catch (Exception ignored) {
        }
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("bzassist-look.json");
    }

    public static void restore() {
        try {
            Path file = file();
            if (!Files.exists(file) || Files.size(file) > 200_000) return;
            String text = Files.readString(file);
            apply(JsonParser.parseString(text).getAsJsonObject());
            kept = text;
        } catch (Exception ignored) {
            apply(new JsonObject());
        }
    }

    private static List<String> words(JsonElement e) {
        List<String> out = new ArrayList<>();
        if (e != null && e.isJsonArray()) for (JsonElement w : e.getAsJsonArray()) {
            String v = text(w);
            if (v != null && out.size() < 40) out.add(v);
        }
        return List.copyOf(out);
    }

    public static String text(String key, String fallback) {
        return texts.getOrDefault(key, fallback);
    }

    public static Label label(String name, Label base) {
        return base.with(name == null ? null : labels.get(name));
    }

    public static List<Tab> tabs() {
        return tabs;
    }

    public static List<String> help() {
        return help;
    }

    public static List<String> panel() {
        return panel;
    }

    public static int size(String name) {
        Integer v = sizes.get(name);
        return v != null ? v : SIZES.get(name)[0];
    }

    public static float share(String name) {
        return size(name) / 100f;
    }

    public static int color(String name) {
        return color(name, "goal_right".equals(name) ? "dim" : "text");
    }

    public static int color(String name, String fallback) {
        Integer v = name == null ? null : colors.get(name);
        if (v == null) v = hex(name);
        return v != null ? v : colors.get(fallback);
    }

    static Integer hex(String s) {
        if (s == null || !s.matches("#[0-9A-Fa-f]{6}")) return null;
        return Integer.parseInt(s.substring(1), 16);
    }

    private static String text(JsonElement e) {
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }
}
