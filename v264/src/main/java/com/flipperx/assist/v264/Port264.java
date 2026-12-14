package com.flipperx.assist.v264;

import com.flipperx.assist.mixin.v264.HoveredSlotInvoker;
import com.flipperx.assist.port.Port;
import com.mojang.blaze3d.platform.NativeImage;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.inventory.Slot;

import java.util.function.Consumer;

public final class Port264 implements Port {
    @Override
    public int mouseX(GuiGraphicsExtractor g) {
        return g.mouseX();
    }

    @Override
    public int mouseY(GuiGraphicsExtractor g) {
        return g.mouseY();
    }

    @Override
    public float partialTick(GuiGraphicsExtractor g) {
        return g.partialTicks();
    }

    @Override
    public void renderWidgets(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        for (var child : screen.children()) {
            if (child instanceof Renderable r) r.extractRenderState(g);
        }
    }

    @Override
    public void menuBackground(AbstractContainerScreen<?> menu, GuiGraphicsExtractor g, float delta) {
        g.extractWithoutMouse(() -> menu.extractBackground(g));
    }

    @Override
    public void menuContents(AbstractContainerScreen<?> menu, GuiGraphicsExtractor g, float delta) {
        g.extractWithoutMouse(() -> menu.extractRenderState(g));
    }

    @Override
    public Slot hoveredSlot(AbstractContainerScreen<?> menu) {
        SlotWidget widget = ((HoveredSlotInvoker) menu).bzassist$getHoveredSlot();
        return widget == null ? null : widget.slot();
    }

    @Override
    public int signLine(AbstractSignEditScreen sign) {
        int line = 0;
        for (var child : sign.children()) {
            if (!(child instanceof EditBox box)) continue;
            if (box.isFocused()) return line;
            line++;
        }
        return -1;
    }

    @Override
    public boolean fillSign(AbstractSignEditScreen sign, String text) {
        EditBox box = null;
        for (var child : sign.children()) {
            if (child instanceof EditBox b && b.isFocused()) {
                box = b;
                break;
            }
        }
        if (box == null) return false;
        box.moveCursorToEnd(false);
        box.setHighlightPos(0);
        box.insertText(text);
        return true;
    }

    @Override
    public void registerHud(Identifier id, Consumer<GuiGraphicsExtractor> draw) {
        HudElementRegistry.addLast(id, draw::accept);
    }

    @Override
    public SoundInstance uiSound(Identifier id, float pitch, float volume) {
        return SimpleSoundInstance.forUI(Holder.direct(SoundEvent.createVariableRangeEvent(id)), pitch, volume);
    }

    @Override
    public boolean blitIcon(GuiGraphicsExtractor g, Identifier icon, int x, int y, int tint) {
        g.blit(GuiPipeline.TEXTURED, icon, x, y, 0f, 0f, 16, 16, 16, 16, tint);
        return true;
    }

    @Override
    public void registerIcon(Identifier id, String label, NativeImage image) {
        try (image) {
            TextureResources texture = TextureResources.from2dImage(() -> label, image);
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
        }
    }

    @Override
    public boolean slotWidget(AbstractWidget widget) {
        return widget instanceof SlotWidget;
    }

    @Override
    public boolean visible(AbstractWidget widget) {
        return widget.isVisible();
    }

    @Override
    public void visible(AbstractWidget widget, boolean on) {
        widget.setVisible(on);
    }
}
