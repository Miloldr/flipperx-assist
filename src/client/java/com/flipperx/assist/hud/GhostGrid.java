package com.flipperx.assist.hud;

import com.flipperx.assist.AssistState.Ghost;
import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.game.GameUtil;
import com.flipperx.assist.mixin.AbstractContainerScreenAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class GhostGrid {
    private GhostGrid() {}

    private static final int FADE = 0xA88B8B8B;
    private static final int RED = 0xE5484D;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int AMBER = 0xFFFFB13B;

    public static boolean draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, Step step) {
        List<Ghost> ghosts = step.ghosts();
        if (ghosts.isEmpty()) return false;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) menu;
        int left = acc.bzassist$getLeftPos(), top = acc.bzassist$getTopPos();
        List<int[]> faded = new ArrayList<>();
        List<int[]> wrong = new ArrayList<>();
        List<Object[]> counts = new ArrayList<>();
        Set<String> wanted = new HashSet<>();
        for (Ghost ghost : ghosts) {
            Slot slot = menuSlot(menu, ghost.slot());
            if (slot == null) continue;
            int x = left + slot.x, y = top + slot.y;
            ItemStack have = slot.getItem();
            if (have.isEmpty()) {
                ItemIcon.draw(g, ghost.look(), ghost.itemId(), ghost.icon(), x, y, 0xFFFFFFFF);
                faded.add(new int[]{x, y});
                if (ghost.count() > 1) counts.add(new Object[]{x, y, ghost.count(), WHITE});
                wanted.add(key(ghost.name()));
            } else if (!key(GameUtil.itemName(have)).equals(key(ghost.name()))) {
                wrong.add(new int[]{x, y});
            } else if (have.getCount() < ghost.count() && have.getCount() < have.getMaxStackSize()) {
                counts.add(new Object[]{x, y, ghost.count(), AMBER});
                wanted.add(key(ghost.name()));
            }
        }
        g.nextStratum();
        for (int[] f : faded) g.fill(f[0], f[1], f[0] + 16, f[1] + 16, FADE);
        for (int[] w : wrong) ring(g, w[0] - 1, w[1] - 1, w[0] + 17, w[1] + 17, AssistHud.argb(RED, 1f));
        var font = Minecraft.getInstance().font;
        for (Object[] c : counts) {
            String text = Integer.toString((Integer) c[2]);
            int x = (Integer) c[0] + 17 - font.width(text), y = (Integer) c[1] + 9;
            g.text(font, text, x, y, (Integer) c[3], true);
        }
        List<int[]> from = new ArrayList<>();
        if (!wanted.isEmpty()) {
            for (Slot slot : menu.getMenu().slots) {
                if (!(slot.container instanceof Inventory) || slot.getContainerSlot() >= 36) continue;
                ItemStack st = slot.getItem();
                if (!st.isEmpty() && wanted.contains(key(GameUtil.itemName(st)))) {
                    from.add(new int[]{left + slot.x, top + slot.y});
                }
            }
        }
        if (!from.isEmpty()) AssistHud.renderDepositSlots(g, from);
        return true;
    }

    private static Slot menuSlot(AbstractContainerScreen<?> menu, int index) {
        for (Slot slot : menu.getMenu().slots) {
            if (slot.index == index && !(slot.container instanceof Inventory)) return slot;
        }
        return null;
    }

    private static String key(String name) {
        if (name == null) return "";
        return name.replaceAll("[^\\x20-\\x7e]+", " ").replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    private static void ring(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y0 + 1, argb);
        g.fill(x0, y1 - 1, x1, y1, argb);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, argb);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, argb);
    }
}
