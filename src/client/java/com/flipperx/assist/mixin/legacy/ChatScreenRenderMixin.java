package com.flipperx.assist.mixin.legacy;

import com.flipperx.assist.hud.ChatGhost;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatScreen.class)
public abstract class ChatScreenRenderMixin {
    @Shadow
    protected EditBox input;

    @Shadow
    private CommandSuggestions commandSuggestions;

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void bzassist$quietVanilla(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta,
                                       CallbackInfo ci) {
        ChatGhost.quietVanilla(input, commandSuggestions);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void bzassist$drawGhost(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta,
                                    CallbackInfo ci) {
        ChatGhost.draw(graphics, input);
    }
}
