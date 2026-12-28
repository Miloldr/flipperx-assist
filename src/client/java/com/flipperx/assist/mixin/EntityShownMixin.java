package com.flipperx.assist.mixin;

import com.flipperx.assist.ui.Scene;

import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityShownMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
    private void bzassist$clear(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) Entity entity) {
        if (Scene.on() && Scene.hides(entity)) cir.setReturnValue(false);
    }
}
