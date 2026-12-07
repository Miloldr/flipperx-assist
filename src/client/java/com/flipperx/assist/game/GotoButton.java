package com.flipperx.assist.game;

import com.google.gson.JsonObject;

import com.flipperx.assist.mixin.AbstractContainerScreenAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

public final class GotoButton {
    public record Shown(Slot slot, String name, ItemStack icon) {}

    private static final String OPTIONS = "order options";
    private static final String BACK = "Go Back";
    private static final long ROW_MS = 120_000;
    private static final long ARM_MS = 5_000;
    private static final long ADOPT_MS = 3_000;
    private static final long FIND_MS = 10_000;
    private static final long DRAWN_MS = 250;
    private static final int SLOT_BG = 0xFF8B8B8B;
    private static final int HOVER = 0x80FFFFFF;

    private static String rowName;
    private static ItemStack rowIcon;
    private static long rowAt;
    private static String armedName;
    private static ItemStack armedIcon;
    private static long cancelAt;
    private static String name;
    private static ItemStack icon;
    private static AbstractContainerScreen<?> menu;
    private static long shownAt;
    private static String find;
    private static long findUntil;
    private static long drawnAt;
    private static int drawnX;
    private static int drawnY;

    private GotoButton() {}

    public static void clicked(String title, String raw, ItemStack stack) {
        long now = System.currentTimeMillis();
        String clicked = GameUtil.strip(raw).trim();
        String t = title.toLowerCase(Locale.ROOT);
        find = null;
        if (t.endsWith("bazaar orders")) {
            if (clicked.startsWith("BUY ") || clicked.startsWith("SELL ")) clear();
            if (clicked.startsWith("BUY ")) {
                rowName = clicked.substring(4).trim();
                rowIcon = stack.copyWithCount(1);
                rowAt = now;
            } else {
                rowName = null;
            }
        } else if (t.equals(OPTIONS) && clicked.equals("Cancel Order") && rowName != null && now - rowAt < ROW_MS) {
            armedName = rowName;
            armedIcon = rowIcon;
            cancelAt = now;
        }
    }

    public static void chat(String line) {
        if (armedName == null) return;
        long now = System.currentTimeMillis();
        if (now - cancelAt > ARM_MS) {
            armedName = null;
            return;
        }
        String plain = GameUtil.strip(line);
        if (!plain.contains("Cancelled! Refunded") || !plain.contains("from cancelling Buy Order")) return;
        name = armedName;
        icon = armedIcon;
        armedName = null;
        armedIcon = null;
        menu = null;
        shownAt = now;
    }

    public static void clear() {
        name = null;
        icon = null;
        menu = null;
    }

    public static Shown shown(Screen screen, boolean on) {
        if (!on || name == null || !(screen instanceof AbstractContainerScreen<?> cs)) return null;
        if (cs != menu) {
            String title = GameUtil.strip(cs.getTitle().getString()).trim().toLowerCase(Locale.ROOT);
            if (System.currentTimeMillis() - shownAt > ADOPT_MS || !adoptable(title)) {
                if (menu != null || System.currentTimeMillis() - shownAt > ADOPT_MS) clear();
                return null;
            }
            menu = cs;
        }
        if (held(name) || ScreenReader.noCookie()) return null;
        Slot slot = target(cs);
        return slot == null ? null : new Shown(slot, name, icon);
    }

    public static void went(String item) {
        clear();
        find = item;
        findUntil = System.currentTimeMillis() + FIND_MS;
    }

    public static JsonObject report(Screen screen, boolean on) {
        Shown b = shown(screen, on);
        if (b == null) return null;
        JsonObject o = new JsonObject();
        o.addProperty("slot", b.slot().index);
        o.addProperty("name", b.name());
        return o;
    }

    public static void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> cs, int mouseX, int mouseY, boolean on) {
        Shown b = shown(cs, on);
        if (b == null) return;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) cs;
        int x = acc.bzassist$getLeftPos() + b.slot().x, y = acc.bzassist$getTopPos() + b.slot().y;
        drawnAt = System.currentTimeMillis();
        drawnX = x;
        drawnY = y;
        g.fill(x, y, x + 16, y + 16, SLOT_BG);
        g.item(b.icon(), x, y);
        if (over(x, y, mouseX, mouseY)) g.fill(x, y, x + 16, y + 16, HOVER);
    }

    public static boolean tooltip(GuiGraphicsExtractor g, AbstractContainerScreen<?> cs, int mouseX, int mouseY, boolean on) {
        Shown b = shown(cs, on);
        if (b == null) return false;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) cs;
        int x = acc.bzassist$getLeftPos() + b.slot().x, y = acc.bzassist$getTopPos() + b.slot().y;
        if (!over(x, y, mouseX, mouseY) || !cs.getMenu().getCarried().isEmpty()) return false;
        g.setTooltipForNextFrame(Component.literal("Go to " + b.name()), mouseX, mouseY);
        return true;
    }

    public static Shown at(AbstractContainerScreen<?> cs, double mouseX, double mouseY, boolean on) {
        Shown b = shown(cs, on);
        if (b == null) return null;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) cs;
        int x = acc.bzassist$getLeftPos() + b.slot().x, y = acc.bzassist$getTopPos() + b.slot().y;
        return over(x, y, mouseX, mouseY) ? b : null;
    }

    public static boolean drawnUnder(double mouseX, double mouseY) {
        return name != null && System.currentTimeMillis() - drawnAt < DRAWN_MS && over(drawnX, drawnY, mouseX, mouseY);
    }

    public static String pending() {
        return name;
    }

    public static Slot found(AbstractContainerScreen<?> cs) {
        if (find == null) return null;
        if (System.currentTimeMillis() > findUntil) {
            find = null;
            return null;
        }
        String title = GameUtil.strip(cs.getTitle().getString()).trim().toLowerCase(Locale.ROOT);
        if (!title.startsWith("bazaar")) return null;
        for (Slot s : cs.getMenu().slots) {
            if (s.container instanceof Inventory || s.getItem().isEmpty()) continue;
            if (find.equalsIgnoreCase(GameUtil.strip(GameUtil.rawName(s.getItem())).trim())) return s;
        }
        return null;
    }

    private static boolean adoptable(String title) {
        return title.equals(OPTIONS) || title.endsWith("bazaar orders");
    }

    private static boolean over(int x, int y, double mouseX, double mouseY) {
        return mouseX >= x - 1 && mouseX < x + 17 && mouseY >= y - 1 && mouseY < y + 17;
    }

    private static Slot target(AbstractContainerScreen<?> cs) {
        Slot back = null;
        for (Slot s : cs.getMenu().slots) {
            if (s.container instanceof Inventory) continue;
            if (BACK.equals(GameUtil.strip(GameUtil.rawName(s.getItem())).trim())) {
                back = s;
                break;
            }
        }
        if (back == null || back.index % 9 == 0) return null;
        for (Slot s : cs.getMenu().slots) {
            if (s.index != back.index - 1 || s.container instanceof Inventory) continue;
            return GameUtil.strip(GameUtil.rawName(s.getItem())).trim().isEmpty() ? s : null;
        }
        return null;
    }

    private static boolean held(String item) {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        for (int i = 0; i < 36; i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st != null && !st.isEmpty() && item.equalsIgnoreCase(GameUtil.itemName(st))) return true;
        }
        return false;
    }
}
