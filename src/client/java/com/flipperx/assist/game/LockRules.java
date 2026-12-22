package com.flipperx.assist.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class LockRules {
    private LockRules() {}

    public enum Need { ALWAYS, ITEM, PRODUCT, HOLDING, ORDER }

    private static final int MAX = 64;

    public record Rule(Pattern title, Pattern name, Set<Integer> slots, boolean inventory, Need need, int product,
                       Set<String> items, List<String> lore, String blocked, boolean mark) {
        public boolean on(String menuTitle) {
            return title == null || title.matcher(menuTitle).find();
        }

        public boolean covers(boolean inInventory, int slot, String itemName) {
            return inventory == inInventory && (slots.isEmpty() || slots.contains(slot))
                    && (name == null || name.matcher(itemName).find());
        }
    }

    public static List<Rule> parse(JsonElement e) {
        List<Rule> out = new ArrayList<>();
        if (e == null || !e.isJsonArray()) return List.of();
        for (JsonElement x : e.getAsJsonArray()) {
            if (out.size() >= MAX) break;
            try {
                out.add(rule(x.getAsJsonObject()));
            } catch (RuntimeException ignored) {
            }
        }
        return List.copyOf(out);
    }

    private static Rule rule(JsonObject o) {
        Set<Integer> slots = new HashSet<>();
        for (JsonElement s : array(o, "slots")) slots.add(s.getAsInt());
        Set<String> items = new HashSet<>();
        for (JsonElement i : array(o, "items")) items.add(AhMenus.key(i.getAsString()));
        List<String> lore = new ArrayList<>();
        for (JsonElement l : array(o, "lore")) lore.add(l.getAsString());
        String in = text(o, "in");
        if (!in.isEmpty() && !in.equals("menu") && !in.equals("inventory")) throw new IllegalArgumentException(in);
        String need = text(o, "need");
        return new Rule(pattern(o, "title"), pattern(o, "name"), Set.copyOf(slots), in.equals("inventory"),
                need.isEmpty() ? Need.ALWAYS : Need.valueOf(need.toUpperCase(Locale.ROOT)),
                o.has("product") ? o.get("product").getAsInt() : -1, Set.copyOf(items), List.copyOf(lore),
                text(o, "blocked"), !o.has("mark") || o.get("mark").getAsBoolean());
    }

    private static Pattern pattern(JsonObject o, String k) {
        String s = text(o, k);
        return s.isEmpty() ? null : Pattern.compile(s, Pattern.CASE_INSENSITIVE);
    }

    private static JsonArray array(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonArray() ? o.getAsJsonArray(k) : new JsonArray();
    }

    private static String text(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
}
