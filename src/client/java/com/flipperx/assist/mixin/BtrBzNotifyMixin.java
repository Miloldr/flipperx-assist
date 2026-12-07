package com.flipperx.assist.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.github.lutzluca.btrbz.utils.Notifier", remap = false)
public abstract class BtrBzNotifyMixin {
    @Inject(method = {"notifyOrderStatus", "notifyGroupOrderStatus", "notifySelfUndercut"}, at = @At("HEAD"),
            cancellable = true, require = 0)
    private static void bzassist$quiet(CallbackInfo ci) {
        ci.cancel();
    }
}
