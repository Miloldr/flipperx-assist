package com.flipperx.assist.mixin;

import com.flipperx.assist.AssistClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "de.hysky.skyblocker.skyblock.item.background.adders.ItemRarityBackground", remap = false)
public abstract class RarityOffMixin {
    @Inject(method = "isEnabled", at = @At("HEAD"), cancellable = true, require = 0)
    private void bzassist$plain(CallbackInfoReturnable<Boolean> cir) {
        if (AssistClient.state().running()) cir.setReturnValue(false);
    }
}
