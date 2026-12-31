package com.flipperx.assist.game;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.AssistState;
import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.hud.AssistHud;
import com.flipperx.assist.mixin.AbstractContainerScreenAccessor;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.List;

public final class Misclick {
    public static final int OVERRIDE_CLICKS = 3;
    private static final long OVERRIDE_WINDOW_MS = 4000;
    private static final long SHOW_MS = 900;
    private static final long BLINK_MS = 150;
    private static final int RED = 0xE5484D;

    private static int lastSlot = -1;
    private static int count;
    private static long lastAt;
    private static Step lastStep;
    private static int shownSlot = -1;
    private static long shownAt;
    private static AbstractContainerScreen<?> shownMenu;
    private static int swapped = -1;
    private static Step toldSoft;
    private static final long EXTRA_HOLD_MS = 3000;
    private static String budgetId = "";
    private static int used;
    private static long usedAt;

    private Misclick() {}

    public static int button(AbstractContainerScreen<?> menu, double x, double y, int button, boolean press) {
        if (!press) {
            if (button != swapped) return button;
            swapped = -1;
            return 1 - button;
        }
        if (button == swapped) swapped = -1;
        if (menu == null || (button != 0 && button != 1) || !menu.getMenu().getCarried().isEmpty()) return button;
        AssistClient client = AssistClient.get();
        AssistState state = AssistClient.state();
        if (client == null || !Location.skyBlock() || !state.running() || !state.current()) return button;
        Step step = state.step();
        if (!step.isClick() || step.slot() < 0 || !swaps(step, step.slot(), button)) return button;
        Slot slot = slotAt(menu, x, y);
        if (slot == null || slot.index != step.slot()) return button;
        swapped = button;
        client.reportMisclick(slot.index, step, button, true, "swap");
        return 1 - button;
    }

    public static boolean swaps(Step step, int slot, int button) {
        return step.guard().swap() && slot == step.slot() && wrong(step, slot, button);
    }

    public static boolean press(AbstractContainerScreen<?> menu, double x, double y, int button) {
        AssistClient client = AssistClient.get();
        if (client == null || !Location.skyBlock() || (button != 0 && button != 1)) return false;
        AssistState state = AssistClient.state();
        if (!state.running()) return false;
        Step step = state.step();
        if (step.guard().empty() || (step.isClick() && !state.current())) return false;
        Slot slot = slotAt(menu, x, y);
        if (slot == null) return false;
        if (client.misclickOn() && extra(step, slot.index, System.currentTimeMillis())) {
            client.reportMisclick(slot.index, step, button, false, "extra");
            lastStep = step;
            shownSlot = slot.index;
            shownAt = System.currentTimeMillis();
            shownMenu = menu;
            return true;
        }
        if (!step.isClick() || step.slot() < 0) return false;
        if (!wrong(step, slot.index, button) || (slot.index != step.slot() && sameStack(menu, step.slot(), slot))) {
            lastSlot = -1;
            return false;
        }
        if (slot.index == step.slot() && (step.guard().swap() || step.guard().soft() || !client.misclickOn())) {
            if (!step.guard().swap() && !step.reads(toldSoft)) {
                toldSoft = step;
                client.reportMisclick(slot.index, step, button, true, "soft");
            }
            return false;
        }
        if (!client.misclickOn()) return false;
        long now = System.currentTimeMillis();
        if (slot.index == lastSlot && step.reads(lastStep) && now - lastAt <= OVERRIDE_WINDOW_MS) count++;
        else count = 1;
        lastSlot = slot.index;
        lastAt = now;
        lastStep = step;
        boolean pass = count >= OVERRIDE_CLICKS;
        client.reportMisclick(slot.index, step, button, pass, "block");
        if (pass) {
            lastSlot = -1;
            shownSlot = -1;
            return false;
        }
        shownSlot = slot.index;
        shownAt = now;
        shownMenu = menu;
        return true;
    }

    public static boolean extra(Step step, int slot, long now) {
        AssistState.Guard guard = step.guard();
        if (!step.isClick()) return guard.block().contains(slot) && now < guard.heldUntil();
        if (guard.clicks() == 0 || slot != step.slot()) return false;
        if (!guard.id().equals(budgetId)) {
            budgetId = guard.id();
            used = 0;
        }
        if (used >= guard.clicks() && now - usedAt < EXTRA_HOLD_MS) return true;
        used = Math.min(used + 1, guard.clicks());
        usedAt = now;
        return false;
    }

    public static List<Slot> targets(AbstractContainerScreen<?> menu, int index) {
        Slot target = null;
        for (Slot slot : menu.getMenu().slots) {
            if (slot.index == index) target = slot;
        }
        if (target == null) return List.of();
        if (!inventory(target) || target.getItem().isEmpty()) return List.of(target);
        List<Slot> out = new ArrayList<>();
        for (Slot slot : menu.getMenu().slots) {
            if (slot == target || (slot.isActive() && inventory(slot) && GameUtil.sameItem(slot.getItem(), target.getItem()))) {
                out.add(slot);
            }
        }
        return out;
    }

    private static boolean sameStack(AbstractContainerScreen<?> menu, int index, Slot clicked) {
        if (!inventory(clicked)) return false;
        for (Slot slot : menu.getMenu().slots) {
            if (slot.index == index) return inventory(slot) && GameUtil.sameItem(slot.getItem(), clicked.getItem());
        }
        return false;
    }

    private static boolean inventory(Slot slot) {
        return slot.container instanceof Inventory && slot.getContainerSlot() < 36;
    }

    public static boolean wrong(Step step, int slot, int button) {
        if (!step.isClick() || step.slot() < 0 || slot != step.slot() && step.takes(slot)) return false;
        if (slot == step.slot()) {
            return step.guard().button() != null && !step.guard().button().equals(button == 1 ? "right" : "left");
        }
        return step.guard().block().contains(slot);
    }

    public static boolean blocked(Step step) {
        return shownSlot >= 0 && shownSlot == step.slot() && step.reads(lastStep)
                && shownMenu == GameUtil.currentScreen() && System.currentTimeMillis() - shownAt < SHOW_MS;
    }

    public static void render(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, Step step) {
        long since = System.currentTimeMillis() - shownAt;
        if (shownSlot < 0 || menu != shownMenu || since > SHOW_MS) return;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) menu;
        int left = acc.bzassist$getLeftPos(), top = acc.bzassist$getTopPos();
        float fade = 1f - since / (float) SHOW_MS;
        for (Slot slot : menu.getMenu().slots) {
            if (slot.index == shownSlot) cross(g, left + slot.x, top + slot.y, fade);
            if (step.isClick() && slot.index == step.slot() && (since / BLINK_MS) % 2 == 0) {
                flash(g, left + slot.x, top + slot.y, fade);
            }
        }
    }

    private static void cross(GuiGraphicsExtractor g, int x, int y, float fade) {
        g.fill(x, y, x + 16, y + 16, AssistHud.argb(RED, 0.35f * fade));
        int line = AssistHud.argb(RED, fade);
        for (int i = 0; i < 16; i++) {
            g.fill(x + i, y + i, x + Math.min(16, i + 2), y + i + 1, line);
            g.fill(x + Math.max(0, 14 - i), y + i, x + 16 - i, y + i + 1, line);
        }
    }

    private static void flash(GuiGraphicsExtractor g, int x, int y, float fade) {
        int c = AssistHud.argb(0xFFFFFF, 0.9f * fade);
        g.fill(x - 2, y - 2, x + 18, y, c);
        g.fill(x - 2, y + 16, x + 18, y + 18, c);
        g.fill(x - 2, y, x, y + 16, c);
        g.fill(x + 16, y, x + 18, y + 16, c);
    }

    private static Slot slotAt(AbstractContainerScreen<?> menu, double x, double y) {
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) menu;
        int left = acc.bzassist$getLeftPos(), top = acc.bzassist$getTopPos();
        for (Slot slot : menu.getMenu().slots) {
            if (!slot.isActive()) continue;
            int sx = left + slot.x, sy = top + slot.y;
            if (x >= sx - 1 && x < sx + 17 && y >= sy - 1 && y < sy + 17) return slot;
        }
        return null;
    }
}
