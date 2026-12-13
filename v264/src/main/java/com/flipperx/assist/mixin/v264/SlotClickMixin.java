package com.flipperx.assist.mixin.v264;

import com.flipperx.assist.AssistClient;

import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class SlotClickMixin {
    @Inject(method = "slotClicked(Lnet/minecraft/client/gui/components/inventory/SlotWidget;IILnet/minecraft/world/inventory/ContainerInput;)V",
            at = @At("HEAD"), cancellable = true)
    private void bzassist$clicked(SlotWidget widget, int index, int button, ContainerInput input, CallbackInfo ci) {
        AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;
        Slot slot = widget != null ? widget.slot()
                : index >= 0 && index < self.getMenu().slots.size() ? self.getMenu().getSlot(index) : null;
        if (slot == null) return;
        if (AssistClient.gotoClick(self, slot, input)) {
            ci.cancel();
            return;
        }
        AssistClient.slotClicked(slot);
    }
}
