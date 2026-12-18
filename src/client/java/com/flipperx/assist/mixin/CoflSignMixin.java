package com.flipperx.assist.mixin;

import com.flipperx.assist.CoflPause;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.coflnet.core.SignGuidance", remap = false)
public abstract class CoflSignMixin {
    @Inject(method = "expectedValue(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void bzassist$guide(String fill, String search, String price, String line, String local,
                                       CallbackInfoReturnable<String> cir) {
        if (CoflPause.active() || com.flipperx.assist.game.BazaarMenus.signFromBazaar()) cir.setReturnValue(null);
    }

    @Inject(method = "expectedValue(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void bzassist$guideFour(String fill, String search, String price, String line,
                                           CallbackInfoReturnable<String> cir) {
        if (CoflPause.active() || com.flipperx.assist.game.BazaarMenus.signFromBazaar()) cir.setReturnValue(null);
    }
}
