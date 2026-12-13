package com.flipperx.assist.mixin;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.game.Compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.input.KeyEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractSignEditScreen.class)
public abstract class SignEditScreenMixin {
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void bzassist$coveredKey(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (AssistClient.covering((Screen) (Object) this) == null) return;
        if (event.key() == Compat.KEY_ESCAPE || Minecraft.getInstance().options.keyInventory.matches(event)) {
            AssistClient.uncover();
            Compat.setScreen(null);
        }
        cir.setReturnValue(true);
    }
}
