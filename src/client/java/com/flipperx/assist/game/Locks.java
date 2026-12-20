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

    public record Set_(List<Order> orders, Set<String> items, List<String> orderLore, List<String> itemLore,
                       String blocked) {
        static final Set_ NONE = new Set_(List.of(), Set.of(), List.of(), List.of(), "");
    }

    private static final Pattern PRICE = Pattern.compile("(?i)price per unit:\\s*([\\d,]+(?:\\.\\d+)?)");
    private static final double DRIFT = 0.02;
    private static final long OVERRIDE_MS = 60_000;
    private static final int GOLD = 0xFFFFB13B;
    private static final int DARK = 0xFF3A2A10;

    private static volatile Set_ current = Set_.NONE;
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
        current = new Set_(List.copyOf(orders), Set.copyOf(items), lines(msg.get("order_lore")), lines(msg.get("item_lore")),
                str(msg, "blocked"));
    }

    private static List<String> lines(JsonElement e) {
        List<String> out = new ArrayList<>();
        if (e != null && e.isJsonArray()) for (JsonElement l : e.getAsJsonArray()) if (l.isJsonPrimitive()) out.add(l.getAsString());
        return List.copyOf(out);
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private static boolean ordersMenu(AbstractContainerScreen<?> menu) {
        String t = GameUtil.strip(menu.getTitle().getString()).trim().toLowerCase(Locale.ROOT);
        return t.endsWith("bazaar orders");
    }

    private static boolean tradeMenu(AbstractContainerScreen<?> menu) {
        return tradeTitle(GameUtil.strip(menu.getTitle().getString()));
    }

    public static boolean tradeTitle(String title) {
        String t = title.trim().toLowerCase(Locale.ROOT);
        return t.contains("bazaar") || t.contains("auction") || t.contains("\u279c") || t.equals("order options")
                || t.contains("at what price") || t.contains("how many") || t.contains("how much do you want to pay")
                || t.startsWith("confirm") && (t.contains("instant") || t.contains("buy order") || t.contains("sell offer"));
    }

    public static String keyOf(AbstractContainerScreen<?> menu, Slot slot) {
        Set_ s = current;
        if (slot == null || !slot.hasItem() || (s.orders().isEmpty() && s.items().isEmpty())) return null;
        ItemStack stack = slot.getItem();
        if (slot.container instanceof Inventory) {
            if (slot.getContainerSlot() >= 36 || !tradeMenu(menu)) return null;
            String name = AhMenus.key(GameUtil.itemName(stack));
            return s.items().contains(name) ? "i:" + name : null;
        }
        if (!ordersMenu(menu)) return null;
        String raw = AhMenus.key(GameUtil.rawName(stack));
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

    public static boolean locked(AbstractContainerScreen<?> menu, Slot slot) {
        String key = keyOf(menu, slot);
        if (key == null) return false;
        Long until = overrides.get(key);
        return until == null || until < System.currentTimeMillis();
    }

    public static List<String> lore(AbstractContainerScreen<?> menu, Slot slot) {
        if (!locked(menu, slot)) return List.of();
        List<String> raw = slot.container instanceof Inventory ? current.itemLore() : current.orderLore();
        String key = AssistClient.get() == null ? "the unlock key" : AssistClient.get().unlockKeyName();
        List<String> out = new ArrayList<>();
        for (String l : raw) out.add(l.replace("{key}", key));
        return out;
    }

    public static boolean press(AbstractContainerScreen<?> menu, int button) {
        if (!Location.skyBlock() || (button != 0 && button != 1)) return false;
        Slot slot = Port.get().hoveredSlot(menu);
        if (slot == null) return false;
        boolean sellAll = !(slot.container instanceof Inventory) && slot.hasItem()
                && GameUtil.strip(GameUtil.rawName(slot.getItem())).trim().equalsIgnoreCase("Sell Inventory Now")
                && holdsLocked(menu);
        if (!sellAll && !locked(menu, slot)) return false;
        AssistState state = AssistClient.state();
        AssistState.Step step = state.step();
        if (state.running() && state.current() && step.isClick() && step.slot() == slot.index) return false;
        String key = AssistClient.get() == null ? "the unlock key" : AssistClient.get().unlockKeyName();
        String text = current.blocked().isEmpty() ? "Locked by FlipperX. Press {key} to override." : current.blocked();
        state.notice(text.replace("{key}", key), 3000);
        return true;
    }

    private static boolean holdsLocked(AbstractContainerScreen<?> menu) {
        for (Slot s : menu.getMenu().slots) {
            if (s.container instanceof Inventory && s.getContainerSlot() < 36 && locked(menu, s)) return true;
        }
        return false;
    }

    public static boolean override(AbstractContainerScreen<?> menu) {
        Slot slot = Port.get().hoveredSlot(menu);
        String key = keyOf(menu, slot);
        if (key == null) {
            if (slot != null && slot.hasItem() && holdsLocked(menu)
                    && GameUtil.strip(GameUtil.rawName(slot.getItem())).trim().equalsIgnoreCase("Sell Inventory Now")) {
                for (Slot s : menu.getMenu().slots) {
                    String k = keyOf(menu, s);
                    if (k != null) overrides.put(k, System.currentTimeMillis() + OVERRIDE_MS);
                }
                AssistClient.state().notice("Unlocked for a minute.", 2500);
                return true;
            }
            return false;
        }
        overrides.put(key, System.currentTimeMillis() + OVERRIDE_MS);
        AssistClient.state().notice("Unlocked for a minute.", 2500);
        return true;
    }

    public static void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu) {
        if (!Location.skyBlock()) return;
        Set_ s = current;
        if (s.orders().isEmpty() && s.items().isEmpty()) return;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) menu;
        int left = acc.bzassist$getLeftPos(), top = acc.bzassist$getTopPos();
        boolean any = false;
        for (Slot slot : menu.getMenu().slots) {
            if (!locked(menu, slot)) continue;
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
