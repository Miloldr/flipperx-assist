package com.flipperx.assist.mixin;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.game.Compat;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AbstractContainerScreen.class, priority = 100)
public abstract class GotoClickMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void bzassist$goto(MouseButtonEvent event, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        if (AssistClient.gotoPress((AbstractContainerScreen<?>) (Object) this, event.x(), event.y(), Compat.button(event.button()), "screen")) {
            cir.setReturnValue(true);
        }
    }
}
