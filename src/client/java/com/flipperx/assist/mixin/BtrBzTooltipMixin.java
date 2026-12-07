package com.flipperx.assist.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Pseudo
@Mixin(targets = "com.github.lutzluca.btrbz.core.OrderTooltipProvider", remap = false)
public abstract class BtrBzTooltipMixin {
    @Inject(method = "getCachedTooltip", at = @At("HEAD"), cancellable = true, require = 0)
    private void bzassist$none(CallbackInfoReturnable<List<Object>> cir) {
        cir.setReturnValue(new ArrayList<>());
    }
}
