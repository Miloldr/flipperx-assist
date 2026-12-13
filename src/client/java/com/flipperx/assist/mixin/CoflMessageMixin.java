package com.flipperx.assist.mixin;

import com.flipperx.assist.CoflPause;
import com.flipperx.assist.game.BazaarMenus;

import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.coflnet.CoflModClient", remap = false)
public abstract class CoflMessageMixin {
    @Inject(method = "displayModMessage(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private static void bzassist$message(Component message, CallbackInfo ci) {
        if (CoflPause.active() || (message != null && BazaarMenus.about(message.getString()))) ci.cancel();
    }

    @Inject(method = "sendChatMessage(Ljava/lang/String;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private static void bzassist$oldMessage(String message, CallbackInfo ci) {
        if (CoflPause.active() || BazaarMenus.about(message)) ci.cancel();
    }

    @Inject(method = "findPriceSuggestion()Ljava/lang/String;", at = @At("HEAD"), cancellable = true, require = 0)
    private static void bzassist$price(CallbackInfoReturnable<String> cir) {
        if (CoflPause.active() || BazaarMenus.signFromBazaar()) cir.setReturnValue(null);
    }
}
