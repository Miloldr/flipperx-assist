package com.flipperx.assist.mixin.legacy;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.game.GotoButton;
import com.flipperx.assist.game.MenuKeys;
import com.flipperx.assist.hud.MenuOverlay;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerRenderMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void bzassist$drawOverlay(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta,
                                      CallbackInfo ci) {
        MenuOverlay.draw(graphics, (AbstractContainerScreen<?>) (Object) this, mouseX, mouseY);
    }

    @Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
    private void bzassist$gotoTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (MenuKeys.tooltip(graphics, (AbstractContainerScreen<?>) (Object) this, mouseX, mouseY)) {
            ci.cancel();
            return;
        }
        AssistClient client = AssistClient.get();
        if (client == null || !client.gotoOn()) return;
        if (GotoButton.tooltip(graphics, (AbstractContainerScreen<?>) (Object) this, mouseX, mouseY, true)) ci.cancel();
    }
}
