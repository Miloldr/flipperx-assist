package com.flipperx.assist.mixin.legacy;

import com.flipperx.assist.AssistState;
import com.flipperx.assist.hud.SlotMarks;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(AbstractContainerScreen.class)
public abstract class OrderMarkMixin {
    @Shadow protected Slot hoveredSlot;

    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void bzassist$markSlot(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY,
                                   CallbackInfo ci) {
        AssistState.Mark mark = SlotMarks.markOf(slot);
        if (mark != null) graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, mark.background());
    }

    @Inject(method = "getTooltipFromContainerItem", at = @At("RETURN"), cancellable = true)
    private void bzassist$markLore(ItemStack stack, CallbackInfoReturnable<List<Component>> cir) {
        if (hoveredSlot == null || hoveredSlot.getItem() != stack) return;
        List<Component> lines = cir.getReturnValue();
        List<Component> marked = SlotMarks.lore((AbstractContainerScreen<?>) (Object) this, hoveredSlot, lines);
        if (marked != lines) cir.setReturnValue(marked);
    }
}
