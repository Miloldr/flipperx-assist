package com.flipperx.assist.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Pseudo
@Mixin(targets = {"com.github.lutzluca.btrbz.core.OrderHighlightManager",
        "com.github.lutzluca.btrbz.core.orderdisplay.OrderHighlightManager"}, remap = false)
public abstract class BtrBzHighlightMixin {
    @Inject(method = "getHighlight", at = @At("HEAD"), cancellable = true, require = 0)
    private void bzassist$none(CallbackInfoReturnable<Optional<Integer>> cir) {
        cir.setReturnValue(Optional.empty());
    }
}
