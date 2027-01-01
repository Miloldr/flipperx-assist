package com.flipperx.assist.mixin;

import com.flipperx.assist.game.MenuKeys;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardActionMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), require = 0)
    private void bzassist$action(long window, int action, KeyEvent event, CallbackInfo ci) {
        MenuKeys.keyboard(action);
    }
}
