package com.flipperx.assist.mixin.v264;

import com.flipperx.assist.hud.OrdersTotalLabel;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class OrdersTotalMixin {
    @Shadow protected int titleLabelX;
    @Shadow protected int titleLabelY;

    @Inject(method = "extractLabels", at = @At("TAIL"))
    private void bzassist$ordersTotal(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        OrdersTotalLabel.draw((AbstractContainerScreen<?>) (Object) this, graphics, graphics.mouseX(), graphics.mouseY(),
                titleLabelX, titleLabelY);
    }
}
