package com.flipperx.assist.game;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.AssistState;
import com.flipperx.assist.mixin.AbstractContainerScreenAccessor;
import com.flipperx.assist.port.Port;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Locks {
    private Locks() {}

    public record Order(String name, String side, double price) {}

    public record Set_(List<LockRules.Rule> rules, List<Order> orders, Set<String> items, List<String> orderLore,
                       List<String> itemLore, String blocked) {
        static final Set_ NONE = new Set_(List.of(), List.of(), Set.of(), List.of(), List.of(), "");
    }

    private record Hit(String key, LockRules.Rule rule) {}

    private record Page(Set_ set, String title, List<LockRules.Rule> rules) {}

    private static final Pattern PRICE = Pattern.compile("(?i)price per unit:\\s*([\\d,]+(?:\\.\\d+)?)");
    private static final double DRIFT = 0.02;
    private static final long OVERRIDE_MS = 60_000;
    private static final String HOLDING = "h:";
    private static final int GOLD = 0xFFFFB13B;
    private static final int DARK = 0xFF3A2A10;

    private static volatile Set_ current = Set_.NONE;
    private static volatile Page page = new Page(Set_.NONE, "", List.of());
    private static final Map<String, Long> overrides = new ConcurrentHashMap<>();

    public static void receive(JsonObject msg) {
        List<Order> orders = new ArrayList<>();
        if (msg.has("orders") && msg.get("orders").isJsonArray()) {
            for (JsonElement e : msg.getAsJsonArray("orders")) {
                if (!e.isJsonObject()) continue;
                JsonObject o = e.getAsJsonObject();
                orders.add(new Order(AhMenus.key(str(o, "name")), str(o, "side").toLowerCase(Locale.ROOT),
                        o.has("price") && !o.get("price").isJsonNull() ? o.get("price").getAsDouble() : 0));
            }
        }
        Set<String> items = new HashSet<>();
        if (msg.has("items") && msg.get("items").isJsonArray()) {
            for (JsonElement e : msg.getAsJsonArray("items")) if (e.isJsonPrimitive()) items.add(AhMenus.key(e.getAsString()));
        }
        items.remove("");
        current = new Set_(LockRules.parse(msg.get("rules")), List.copyOf(orders), Set.copyOf(items),
                lines(msg.get("order_lore")), lines(msg.get("item_lore")), str(msg, "blocked"));
    }

    public static void clear() {
        current = Set_.NONE;
        overrides.clear();
    }

    private static List<String> lines(JsonElement e) {
        List<String> out = new ArrayList<>();
        if (e != null && e.isJsonArray()) for (JsonElement l : e.getAsJsonArray()) if (l.isJsonPrimitive()) out.add(l.getAsString());
        return List.copyOf(out);
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private static String title(AbstractContainerScreen<?> menu) {
        return GameUtil.strip(menu.getTitle().getString()).trim();
    }

    private static List<LockRules.Rule> rulesOn(Set_ s, String title) {
        Page p = page;
        if (p.set() != s || !p.title().equals(title)) {
            p = new Page(s, title, s.rules().stream().filter(r -> r.on(title)).toList());
            page = p;
        }
        return p.rules();
    }

    private static Hit hit(String title, List<Slot> slots, Slot slot) {
        Set_ s = current;
        if (slot == null || !slot.hasItem() || s.rules().isEmpty()) return null;
        boolean mine = slot.container instanceof Inventory;
        if (mine && slot.getContainerSlot() >= 36) return null;
        List<LockRules.Rule> rules = rulesOn(s, title);
        if (rules.isEmpty()) return null;
        ItemStack stack = slot.getItem();
        int at = mine ? slot.getContainerSlot() : slot.index;
        String name = GameUtil.strip(GameUtil.rawName(stack)).trim();
        for (LockRules.Rule r : rules) {
            if (!r.covers(mine, at, name)) continue;
            String key = switch (r.need()) {
                case ALWAYS -> "s:" + title + ":" + (mine ? "i" : "m") + at;
                case ITEM -> itemKey(s, r, stack);
                case PRODUCT -> itemKey(s, r, stackAt(slots, r.product()));
                case HOLDING -> held(s, r, slots).isEmpty() ? null : HOLDING;
                case ORDER -> orderKey(s, stack);
            };
            if (key != null) return new Hit(key, r);
        }
        return null;
    }

    private static String itemKey(Set_ s, LockRules.Rule r, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        String name = AhMenus.key(GameUtil.itemName(stack));
        return (r.items().isEmpty() ? s.items() : r.items()).contains(name) ? "i:" + name : null;
    }

    private static ItemStack stackAt(List<Slot> slots, int index) {
        for (Slot s : slots) {
            if (s.index == index && !(s.container instanceof Inventory)) return s.getItem();
        }
        return null;
    }

    private static List<String> held(Set_ s, LockRules.Rule r, List<Slot> slots) {
        List<String> out = new ArrayList<>();
        for (Slot x : slots) {
            if (!(x.container instanceof Inventory) || x.getContainerSlot() >= 36 || !x.hasItem()) continue;
            String key = itemKey(s, r, x.getItem());
            if (key != null && !overridden(key)) out.add(key);
        }
        return out;
    }

    private static String orderKey(Set_ s, ItemStack stack) {
        String raw = AhMenus.key(GameUtil.strip(GameUtil.rawName(stack)));
        String side = raw.startsWith("buy ") ? "buy" : raw.startsWith("sell ") ? "sell" : null;
        if (side == null) return null;
        String name = raw.substring(side.length() + 1).trim();
        Double price = null;
        for (String line : GameUtil.lore(stack)) {
            Matcher m = PRICE.matcher(GameUtil.strip(line));
            if (m.find()) {
                price = Double.parseDouble(m.group(1).replace(",", ""));
                break;
            }
        }
        for (Order o : s.orders()) {
            if (!o.name().equals(name) || !o.side().equals(side)) continue;
            if (price == null || o.price() <= 0 || Math.abs(price - o.price()) <= DRIFT * o.price()) {
                return "o:" + side + ":" + name + ":" + o.price();
            }
        }
        return null;
    }

    private static boolean overridden(String key) {
        Long until = overrides.get(key);
        return until != null && until >= System.currentTimeMillis();
    }

    private static Hit lock(String title, List<Slot> slots, Slot slot) {
        Hit h = hit(title, slots, slot);
        return h == null || overridden(h.key()) ? null : h;
    }

    static String lockedBy(String title, List<Slot> slots, Slot slot) {
        Hit h = lock(title, slots, slot);
        return h == null ? null : h.key();
    }

    static boolean unlock(String title, List<Slot> slots, Slot slot) {
        Hit h = hit(title, slots, slot);
        if (h == null) return false;
        long until = System.currentTimeMillis() + OVERRIDE_MS;
        if (h.key().equals(HOLDING)) for (String k : held(current, h.rule(), slots)) overrides.put(k, until);
        else overrides.put(h.key(), until);
        return true;
    }

    public static List<String> lore(AbstractContainerScreen<?> menu, Slot slot) {
        Hit h = lock(title(menu), menu.getMenu().slots, slot);
        if (h == null || !h.rule().mark()) return List.of();
        List<String> raw = !h.rule().lore().isEmpty() ? h.rule().lore()
                : h.rule().need() == LockRules.Need.ORDER ? current.orderLore() : current.itemLore();
        String key = AssistClient.get() == null ? "the unlock key" : AssistClient.get().unlockKeyName();
        List<String> out = new ArrayList<>();
        for (String l : raw) out.add(l.replace("{key}", key));
        return out;
    }

    public static boolean press(AbstractContainerScreen<?> menu, int button) {
        if (!Location.skyBlock() || (button != 0 && button != 1)) return false;
        Slot slot = Port.get().hoveredSlot(menu);
        if (slot == null) return false;
        Hit h = lock(title(menu), menu.getMenu().slots, slot);
        if (h == null) return false;
        AssistState state = AssistClient.state();
        AssistState.Step step = state.step();
        if (state.running() && state.current() && step.isClick() && step.slot() == slot.index) return false;
        String key = AssistClient.get() == null ? "the unlock key" : AssistClient.get().unlockKeyName();
        String text = !h.rule().blocked().isEmpty() ? h.rule().blocked()
                : current.blocked().isEmpty() ? "Locked by Bazaar Assist. Press {key} to override." : current.blocked();
        state.notice(text.replace("{key}", key), 3000);
        return true;
    }

    public static boolean override(AbstractContainerScreen<?> menu) {
        if (!unlock(title(menu), menu.getMenu().slots, Port.get().hoveredSlot(menu))) return false;
        AssistClient.state().notice("Unlocked for a minute.", 2500);
        return true;
    }

    public static void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu) {
        if (!Location.skyBlock()) return;
        String title = title(menu);
        if (rulesOn(current, title).isEmpty()) return;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) menu;
        int left = acc.bzassist$getLeftPos(), top = acc.bzassist$getTopPos();
        boolean any = false;
        for (Slot slot : menu.getMenu().slots) {
            Hit h = lock(title, menu.getMenu().slots, slot);
            if (h == null || !h.rule().mark()) continue;
            if (!any) {
                g.nextStratum();
                any = true;
            }
            padlock(g, left + slot.x + 9, top + slot.y);
        }
    }

    private static void padlock(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y + 3, x + 7, y + 8, DARK);
        g.fill(x + 1, y + 4, x + 6, y + 7, GOLD);
        g.fill(x + 1, y, x + 6, y + 1, DARK);
        g.fill(x + 1, y + 1, x + 2, y + 3, DARK);
        g.fill(x + 5, y + 1, x + 6, y + 3, DARK);
        g.fill(x + 3, y + 5, x + 4, y + 6, DARK);
    }
}
