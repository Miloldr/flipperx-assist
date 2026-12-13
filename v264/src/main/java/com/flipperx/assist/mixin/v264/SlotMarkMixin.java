package com.flipperx.assist.mixin.v264;

import com.flipperx.assist.AssistState;
import com.flipperx.assist.hud.SlotMarks;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SlotWidget.class)
public abstract class SlotMarkMixin {
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void bzassist$markSlot(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        SlotWidget self = (SlotWidget) (Object) this;
        if (!self.slot().isActive()) return;
        AssistState.Mark mark = SlotMarks.markOf(self.slot());
        if (mark == null) return;
        int x = self.getX() + 1, y = self.getY() + 1;
        graphics.fill(x, y, x + 16, y + 16, mark.background());
    }
}
