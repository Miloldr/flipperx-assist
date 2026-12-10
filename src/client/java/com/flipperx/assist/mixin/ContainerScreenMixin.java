package com.flipperx.assist.mixin;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.AssistState;
import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.game.GotoButton;
import com.flipperx.assist.game.Location;
import com.flipperx.assist.game.Misclick;
import com.flipperx.assist.hud.AssistHud;
import com.flipperx.assist.hud.ProfitPops;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void bzassist$drawOverlay(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta,
                                      CallbackInfo ci) {
        AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;
        AssistState state = AssistClient.state();
        Step step = state.step();
        AssistClient client = AssistClient.get();
        boolean gotoOn = client != null && client.gotoOn();
        GotoButton.draw(graphics, self, mouseX, mouseY, gotoOn);

        boolean drawn = false;
        if (Location.skyBlock() && state.running() && state.current() && step.isClick() && step.slot() >= 0) {
            for (Slot slot : self.getMenu().slots) {
                if (slot.index != step.slot()) continue;
                int x = ((AbstractContainerScreenAccessor) self).bzassist$getLeftPos() + slot.x;
                int y = ((AbstractContainerScreenAccessor) self).bzassist$getTopPos() + slot.y;
                AssistHud.renderHighlight(graphics, self, x, y, "right".equals(step.click()),
                        step.coolStart(), step.coolEnd());
                drawn = true;
                break;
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
        if (!drawn) AssistHud.clearHighlight();
        if (Location.skyBlock()) Misclick.render(graphics, self, step);
        if (self instanceof InventoryScreen && AssistHud.showingDeposits(state)) {
            int left = ((AbstractContainerScreenAccessor) self).bzassist$getLeftPos();
            int top = ((AbstractContainerScreenAccessor) self).bzassist$getTopPos();
            for (Slot slot : self.getMenu().slots) {
                if (slot.container instanceof Inventory) {
                    AssistHud.renderDepositSlot(graphics, step, slot.getContainerSlot(), slot.getItem(),
                            left + slot.x, top + slot.y);
                }
            }
        }
        AssistHud.render(graphics, state);
        ProfitPops.render(graphics);
    }

    @Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
    private void bzassist$gotoTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        AssistClient client = AssistClient.get();
        if (client == null || !client.gotoOn()) return;
        if (GotoButton.tooltip(graphics, (AbstractContainerScreen<?>) (Object) this, mouseX, mouseY, true)) ci.cancel();
    }
}
