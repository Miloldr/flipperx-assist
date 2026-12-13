package com.flipperx.assist.game;

import com.flipperx.assist.AssistClient;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.world.inventory.Slot;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class AhMenus {
    private AhMenus() {}

    private static final Pattern LEVEL = Pattern.compile("^\\[lvl \\d+\\]\\s*");
    private static final long KEEP_MS = 250;
    private static final long SIGN_MS = 30_000;
    private static volatile Screen seen;
    private static volatile long seenAt;
    private static volatile boolean seenOurs;
    private static volatile long oursAt;

    public static boolean ours() {
        Set<String> names = AssistClient.state().ahItems();
        if (names.isEmpty()) return false;
        Screen screen = GameUtil.currentScreen();
        long now = System.currentTimeMillis();
        if (screen instanceof AbstractSignEditScreen) return now - oursAt < SIGN_MS;
        if (screen == seen && now - seenAt < KEEP_MS) return seenOurs;
        boolean on = read(screen, names);
        seen = screen;
        seenAt = now;
        seenOurs = on;
        if (on) oursAt = now;
        return on;
    }

    private static boolean read(Screen screen, Set<String> names) {
        try {
            if (!(screen instanceof AbstractContainerScreen<?> cs)) return false;
            String t = GameUtil.strip(cs.getTitle().getString()).trim().toLowerCase(Locale.ROOT);
            if (!t.contains("auction")) return false;
            for (Slot slot : cs.getMenu().slots) {
                if (slot.hasItem() && names.contains(key(GameUtil.itemName(slot.getItem())))) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static String key(String name) {
        if (name == null) return "";
        String s = name.replaceAll("[^\\x20-\\x7e]+", " ").replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
        return LEVEL.matcher(s).replaceFirst("");
    }
}
