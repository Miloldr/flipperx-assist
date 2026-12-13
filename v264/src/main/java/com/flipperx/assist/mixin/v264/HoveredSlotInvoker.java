package com.flipperx.assist.mixin.v264;

import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContainerScreen.class)
public interface HoveredSlotInvoker {
    @Invoker("getHoveredSlot")
    SlotWidget bzassist$getHoveredSlot();
}
