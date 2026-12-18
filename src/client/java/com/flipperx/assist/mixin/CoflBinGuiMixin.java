package com.flipperx.assist.mixin;

import com.flipperx.assist.CoflPause;

import net.minecraft.client.gui.screens.inventory.ContainerScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.coflnet.CoflModClient", remap = false)
public abstract class CoflBinGuiMixin {
    @Inject(method = "isBINAuction", at = @At("HEAD"), cancellable = true, require = 0)
    private static void bzassist$auction(ContainerScreen screen, CallbackInfoReturnable<Boolean> cir) {
        if (CoflPause.active()) cir.setReturnValue(false);
    }
}
