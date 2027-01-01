package com.flipperx.assist.hud;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.AssistState;
import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.game.GotoButton;
import com.flipperx.assist.game.GameUtil;
import com.flipperx.assist.config.ModConfig;
import com.flipperx.assist.port.Port;
import com.flipperx.assist.ui.Label;
import com.flipperx.assist.ui.Style;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import com.flipperx.assist.game.Location;
import com.flipperx.assist.game.Misclick;
import com.flipperx.assist.game.MenuKeys;
import com.flipperx.assist.mixin.AbstractContainerScreenAccessor;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.List;

public final class MenuOverlay {
    private MenuOverlay() {}

    public static void draw(GuiGraphicsExtractor graphics, AbstractContainerScreen<?> self, int mouseX, int mouseY) {
        AssistState state = AssistClient.state();
        com.flipperx.assist.game.BazaarMenus.open();
        Step step = state.step();
        AssistClient client = AssistClient.get();
        boolean gotoOn = client != null && client.gotoOn();
        GotoButton.draw(graphics, self, mouseX, mouseY, gotoOn);

        boolean drawn = false;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) self;
        int left = acc.bzassist$getLeftPos(), top = acc.bzassist$getTopPos();
        boolean guided = false;
        try {
            guided = GhostGrid.guide(self, step, Location.skyBlock() && state.running(),
                    state.showTarget() || "place".equals(step.kind()));
        } catch (Throwable ignored) {
        }
        if (!guided) drawn = MenuKeys.drawTarget(graphics, self);
        MenuKeys.drawAsk(graphics, self, mouseX, mouseY);
        if (!guided && !drawn && !MenuKeys.finishing(self)
                && Location.skyBlock() && state.running() && step.isClick() && step.slot() >= 0) {
            List<Slot> targets = new ArrayList<>();
            boolean exact = step.exact();
            if (!exact && state.stillLit(step.slot())) targets.addAll(Misclick.targets(self, step.slot()));
            for (Slot slot : self.getMenu().slots)
                if ((exact || slot.index != step.slot()) && state.stillLit(slot.index)) targets.add(slot);
            if (!targets.isEmpty()) {
                Slot own = targets.stream().filter(s -> s.index == step.slot()).findFirst().orElse(targets.get(0));
                List<int[]> at = new ArrayList<>();
                for (Slot slot : targets) at.add(new int[]{left + slot.x, top + slot.y});
                AssistHud.renderHighlightArea(graphics, self, left + own.x, top + own.y, at,
                        "right".equals(step.click()), step.coolStart(), step.coolEnd());
                if (targets.size() == 1 && ModConfig.get().slotLabels) {
                    label(graphics, self, own, left, top, acc.bzassist$getImageWidth(), step.above(System.currentTimeMillis()));
                }
                drawn = true;
            }
        }
        if (!drawn && Location.skyBlock()) {
            Slot found = GotoButton.found(self);
            if (found != null) {
                int x = ((AbstractContainerScreenAccessor) self).bzassist$getLeftPos() + found.x;
                int y = ((AbstractContainerScreenAccessor) self).bzassist$getTopPos() + found.y;
                AssistHud.renderHighlight(graphics, self, x, y, false);
                drawn = true;
            }
        }
        if (guided || Location.skyBlock() && state.running() && state.showTarget() && !step.ghosts().isEmpty()) {
            try {
                drawn |= GhostGrid.draw(graphics, self, step);
            } catch (Throwable ignored) {
            }
        }
        if (Location.skyBlock() && state.running() && state.showTarget()) spots(graphics, self, step, left, top);
        try {
            com.flipperx.assist.game.Locks.draw(graphics, self);
        } catch (Throwable ignored) {
        }
        if (!drawn) AssistHud.clearHighlight();
        if (Location.skyBlock()) Misclick.render(graphics, self, state.showTarget() ? step : Step.NONE);
        if (self instanceof InventoryScreen && AssistHud.showingDeposits(state)) {
            List<int[]> marked = new ArrayList<>();
            for (Slot slot : self.getMenu().slots) {
                if (slot.container instanceof Inventory
                        && AssistHud.isDeposit(step, slot.getContainerSlot(), slot.getItem())) {
                    marked.add(new int[]{left + slot.x, top + slot.y});
                }
            }
            AssistHud.renderDepositSlots(graphics, marked);
        }
        AssistHud.render(graphics, state);
        ProfitPops.render(graphics);
    }

    private static void spots(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, Step step, int left, int top) {
        for (AssistState.Spot spot : step.spots()) {
            if (spot.color() == null && spot.text().isEmpty()) continue;
            for (Slot slot : menu.getMenu().slots) {
                if (slot.index != spot.slot()) continue;
                int x = left + slot.x, y = top + slot.y;
                if (spot.color() != null) GhostGrid.ring(g, x - 1, y - 1, x + 17, y + 17, AssistHud.argb(Style.color(spot.color()), 1f));
                if (!spot.text().isEmpty()) {
                    Label base = Label.plain("{text}", spot.at()).look(spot.textColor(), 100).back(Style.size("grid_plate"));
                    Style.label(spot.style(), base).draw(g, x, y, Label.values("text", spot.text()));
                }
            }
        }
    }

    private static void label(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, Slot target,
                              int left, int top, int width, String text) {
        if (text.isBlank()) return;
        var font = Minecraft.getInstance().font;
        int w = font.width(text) + 10, h = font.lineHeight + 4;
        if (w > width - 10) return;
        int center = left + target.x + 8;
        int x = Math.clamp(center - w / 2, left + 5, left + width - 5 - w);
        int y = top + target.y - h - 4;
        if (y < top + 17 || x < 0 || x + w > g.guiWidth()) return;
        for (Slot slot : menu.getMenu().slots) {
            int sx = left + slot.x, sy = top + slot.y;
            if (sx >= x + w || sx + 16 <= x || sy >= y + h || sy + 16 <= y) continue;
            if (slot.hasItem() && (slot.getItem().getCount() > 1
                    || !GameUtil.strip(GameUtil.rawName(slot.getItem())).isBlank())) return;
        }
        for (var child : menu.children()) {
            if (child instanceof AbstractWidget v && !Port.get().slotWidget(v) && Port.get().visible(v) && v.getX() < x + w
                    && v.getX() + v.getWidth() > x && v.getY() < y + h && v.getY() + v.getHeight() > y) return;
        }
        g.fill(x, y, x + w, y + h, 0xFF0B0B0C);
        g.fill(center - 2, y + h, center + 2, y + h + 2, 0xFF0B0B0C);
        g.text(font, text, x + 5, y + 3, 0xFFF4F3EF, false);
    }
}
