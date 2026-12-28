package com.flipperx.assist.screen;

import com.flipperx.assist.hud.AssistHud;
import com.flipperx.assist.ui.Blocks;
import com.flipperx.assist.ui.Blocks.Block;
import com.flipperx.assist.ui.Blocks.Button;
import com.flipperx.assist.ui.Blocks.Buttons;
import com.flipperx.assist.ui.Blocks.Part;
import com.flipperx.assist.ui.Blocks.Row;
import com.flipperx.assist.ui.Blocks.Text;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;

public record Report(Kind kind, Blocks head, Blocks foot, List<Button> side, Blocks details,
                     Flex.Offer flex, Reminder reminder, String shareId, String shareUrl, boolean sells,
                     String id, boolean world) {
    public enum Kind { SESSION, PASSIVE, PAGE }

    public record Reminder(String label, String url, boolean enabled, boolean retry) {
        public static Reminder from(JsonObject o) {
            String label = str(o, "label");
            return label == null ? null : new Reminder(label, str(o, "url"), flag(o, "enabled"), flag(o, "retry"));
        }
    }

    public static Report from(JsonObject o, Kind kind) {
        boolean passive = kind == Kind.PASSIVE;
        JsonObject page = o.has("page") && o.get("page").isJsonObject() ? o.getAsJsonObject("page") : new JsonObject();
        Blocks head = Blocks.from(page.get("head")), foot = Blocks.from(page.get("foot"));
        Blocks side = Blocks.from(page.get("side")), details = Blocks.from(page.get("details"));
        boolean plain = head == null || head.entries().isEmpty() || !closes(foot);
        return new Report(kind, plain ? plain(o, passive) : head,
                plain ? Blocks.of(new Buttons(List.of(new Button("Done", "close", "", true, true)))) : foot,
                buttons(side), details == null || details.entries().isEmpty() ? null : details,
                Flex.Offer.from(o.get("flex")),
                o.has("notify") && o.get("notify").isJsonObject() ? Reminder.from(o.getAsJsonObject("notify")) : null,
                str(o, "share_id"), str(o, "share_url"), o.has("sell_off") && o.get("sell_off").isJsonObject(),
                str(o, "id"), !page.has("world") || flag(page, "world"));
    }

    private static boolean closes(Blocks blocks) {
        return buttons(blocks).stream().anyMatch(b -> "close".equals(b.action()));
    }

    private static List<Button> buttons(Blocks blocks) {
        if (blocks == null) return List.of();
        for (Blocks.Entry e : blocks.entries()) if (e.block() instanceof Buttons b) return b.items();
        return List.of();
    }

    private static Blocks plain(JsonObject o, boolean passive) {
        Block title = new Text(passive ? "Passive check in" : "Session over", "dim", 1);
        Block total = new Row(List.of(Part.plus(num(o, passive ? "since" : "profit"), "good")), List.of(), 5, 0);
        if (passive) return Blocks.of(title, total);
        return Blocks.of(title, total, new Text("in " + AssistHud.duration(num(o, "run_s") / 3600.0), "dim", 0));
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || !e.isJsonPrimitive() ? null : e.getAsString();
    }

    private static double num(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || !e.isJsonPrimitive() ? 0 : e.getAsDouble();
    }

    private static boolean flag(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsBoolean();
    }
}
