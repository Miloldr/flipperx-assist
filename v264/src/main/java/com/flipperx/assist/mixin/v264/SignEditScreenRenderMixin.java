package com.flipperx.assist.mixin.v264;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.hud.SignOverlay;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;

@Mixin(AbstractSignEditScreen.class)
public abstract class SignEditScreenRenderMixin extends Screen {
    protected SignEditScreenRenderMixin(Component title) {
        super(title);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        SignOverlay.draw((AbstractSignEditScreen) (Object) this, graphics);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (AssistClient.covering(this) != null) return true;
        return super.charTyped(event);
    }
}
