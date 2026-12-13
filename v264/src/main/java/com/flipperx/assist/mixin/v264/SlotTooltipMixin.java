package com.flipperx.assist.mixin.v264;

import com.flipperx.assist.game.Compat;
import com.flipperx.assist.hud.SlotMarks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

@Mixin(targets = "net.minecraft.client.gui.components.inventory.SlotWidget$TooltipProvider$WithDefaultFilledSlot")
public abstract class SlotTooltipMixin {
    @Redirect(method = "forFilledSlot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;getTooltipFromItem(Lnet/minecraft/client/Minecraft;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"))
    private List<Component> bzassist$markLore(Minecraft minecraft, ItemStack stack, Slot slot, ItemStack contents) {
        List<Component> lines = Screen.getTooltipFromItem(minecraft, stack);
        if (!(Compat.screen() instanceof AbstractContainerScreen<?> screen)) return lines;
        return SlotMarks.lore(screen, slot, lines);
    }
}
