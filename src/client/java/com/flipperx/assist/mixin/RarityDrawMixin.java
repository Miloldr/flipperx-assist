package com.flipperx.assist.mixin;

import com.flipperx.assist.AssistClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"com.github.synnerz.devonian.features.misc.inventory.ItemRarityBackground",
        "moe.nea.firmament.features.inventory.ItemRarityCosmetics",
        "foo.starred.athen.modules.impl.render.ItemRarityBackground"}, remap = false)
public abstract class RarityDrawMixin {
    @Inject(method = {"render", "drawItemStackRarity", "fn"}, at = @At("HEAD"), cancellable = true, require = 0)
    private void bzassist$plain(CallbackInfo ci) {
        if (AssistClient.state().running()) ci.cancel();
    }
}
