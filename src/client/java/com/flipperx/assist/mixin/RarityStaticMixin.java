package com.flipperx.assist.mixin;

import com.flipperx.assist.AssistClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"com.github.noamm9.features.impl.general.ItemRarityFeature",
        "me.owdding.skyocean.features.item.RarityOutlines"}, remap = false)
public abstract class RarityStaticMixin {
    @Inject(method = {"onSlotDraw", "attachData"}, at = @At("HEAD"), cancellable = true, require = 0)
    private static void bzassist$plain(CallbackInfo ci) {
        if (AssistClient.state().running()) ci.cancel();
    }
}
