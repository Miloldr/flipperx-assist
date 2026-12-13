package com.flipperx.assist.mixin.legacy;

import com.flipperx.assist.AssistClient;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class SlotClickMixin {
    @Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
            at = @At("HEAD"), cancellable = true)
    private void bzassist$clicked(Slot slot, int index, int button, ContainerInput input, CallbackInfo ci) {
        if (slot == null) return;
        if (AssistClient.gotoClick((AbstractContainerScreen<?>) (Object) this, slot, input)) {
            ci.cancel();
            return;
        }
        AssistClient.slotClicked(slot);
    }
}
