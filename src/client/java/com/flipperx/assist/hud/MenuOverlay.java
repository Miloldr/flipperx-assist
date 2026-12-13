package com.flipperx.assist.hud;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.AssistState;
import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.game.GotoButton;
import com.flipperx.assist.game.Location;
import com.flipperx.assist.game.Misclick;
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
        if (Location.skyBlock() && state.running() && state.current() && step.isClick() && step.slot() >= 0) {
            List<Slot> targets = Misclick.targets(self, step.slot());
            if (!targets.isEmpty()) {
                Slot own = targets.stream().filter(s -> s.index == step.slot()).findFirst().orElse(targets.get(0));
                List<int[]> at = new ArrayList<>();
                for (Slot slot : targets) at.add(new int[]{left + slot.x, top + slot.y});
                AssistHud.renderHighlightArea(graphics, self, left + own.x, top + own.y, at,
                        "right".equals(step.click()), step.coolStart(), step.coolEnd());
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
        if (Location.skyBlock() && state.running() && state.current() && !step.ghosts().isEmpty()) {
            try {
                GhostGrid.draw(graphics, self, step);
            } catch (Throwable ignored) {
            }
        }
        try {
            com.flipperx.assist.game.Locks.draw(graphics, self);
        } catch (Throwable ignored) {
        }
        if (!drawn) AssistHud.clearHighlight();
        if (Location.skyBlock()) Misclick.render(graphics, self, step);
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
}
