package com.flipperx.assist.mixin.legacy;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.hud.SignOverlay;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.input.CharacterEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractSignEditScreen.class)
public abstract class SignEditScreenRenderMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void bzassist$drawAmount(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta,
                                     CallbackInfo ci) {
        SignOverlay.draw((AbstractSignEditScreen) (Object) this, graphics);
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void bzassist$coveredChar(CharacterEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (AssistClient.covering((Screen) (Object) this) != null) cir.setReturnValue(true);
    }
}
