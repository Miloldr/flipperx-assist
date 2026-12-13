package com.flipperx.assist.mixin;

import net.minecraft.world.inventory.AbstractContainerMenu;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.coflnet.gui.BazaarAssist", remap = false)
public abstract class CoflBazaarAssistMixin {
    @Inject(method = "register()V", at = @At("HEAD"), cancellable = true, require = 0)
    private static void bzassist$register(CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "hasVisibleGuidance", at = @At("HEAD"), cancellable = true, require = 0)
    private static void bzassist$guidance(AbstractContainerMenu menu, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }

    @Inject(method = "outlineSlot", at = @At("HEAD"), cancellable = true, require = 0)
    private static void bzassist$outline(AbstractContainerMenu menu, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(-1);
    }

    @Inject(method = "markColor", at = @At("HEAD"), cancellable = true, require = 0)
    private static void bzassist$mark(AbstractContainerMenu menu, int slot, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(0);
    }

    @Inject(method = "expectedSignValue", at = @At("HEAD"), cancellable = true, require = 0)
    private static void bzassist$sign(String line, CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(null);
    }
}
