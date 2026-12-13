package com.flipperx.assist.mixin;

import com.flipperx.assist.CoflPause;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"com.coflnet.config.AngryCoopProtectionManager", "com.coflnet.config.DefaultBinPriceProtectionManager"},
        remap = false)
public abstract class CoflGuardMixin {
    @Inject(method = "isEnabled()Z", at = @At("HEAD"), cancellable = true, require = 0)
    private static void bzassist$off(CallbackInfoReturnable<Boolean> cir) {
        if (CoflPause.active()) cir.setReturnValue(false);
    }
}
