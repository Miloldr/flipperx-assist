package com.flipperx.assist.port;

import com.flipperx.assist.mixin.legacy.HoveredSlotAccessor;
import com.flipperx.assist.mixin.legacy.SignFieldAccessor;
import com.mojang.blaze3d.platform.NativeImage;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.inventory.Slot;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Consumer;

final class LegacyPort implements Port {
    private static final int OFF = -10_000;

    private static final Object TEXTURED = staticField("net.minecraft.client.renderer.RenderPipelines", "GUI_TEXTURED");
    private static final MethodHandle BLIT = blit();

    @Override
    public int mouseX(GuiGraphicsExtractor g) {
        return OFF;
    }

    @Override
    public int mouseY(GuiGraphicsExtractor g) {
        return OFF;
    }

    @Override
    public float partialTick(GuiGraphicsExtractor g) {
        return 0f;
    }

    @Override
    public void renderWidgets(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        for (var child : screen.children()) {
            if (child instanceof Renderable r) r.extractRenderState(g, mouseX, mouseY, delta);
        }
    }

    @Override
    public void menuBackground(AbstractContainerScreen<?> menu, GuiGraphicsExtractor g, float delta) {
        menu.extractBackground(g, OFF, OFF, delta);
    }

    @Override
    public void menuContents(AbstractContainerScreen<?> menu, GuiGraphicsExtractor g, float delta) {
        menu.extractRenderState(g, OFF, OFF, delta);
    }

    @Override
    public Slot hoveredSlot(AbstractContainerScreen<?> menu) {
        return ((HoveredSlotAccessor) menu).bzassist$getHoveredSlot();
    }

    @Override
    public int signLine(AbstractSignEditScreen sign) {
        return ((SignFieldAccessor) sign).bzassist$getLine();
    }

    @Override
    public boolean fillSign(AbstractSignEditScreen sign, String text) {
        var field = ((SignFieldAccessor) sign).bzassist$getSignField();
        if (field == null) return false;
        field.selectAll();
        field.insertText(text);
        return true;
    }

    @Override
    public void registerHud(Identifier id, Consumer<GuiGraphicsExtractor> draw) {
        HudElementRegistry.addLast(id, (graphics, tickCounter) -> draw.accept(graphics));
    }

    @Override
    public SoundInstance uiSound(Identifier id, float pitch, float volume) {
        return SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id), pitch, volume);
    }

    @Override
    public boolean blitIcon(GuiGraphicsExtractor g, Identifier icon, int x, int y, int tint) {
        if (BLIT == null) return false;
        try {
            BLIT.invoke(g, TEXTURED, icon, x, y, 0f, 0f, 16, 16, 16, 16, tint);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public void registerIcon(Identifier id, String label, NativeImage image) {
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> label, image));
    }

    @Override
    public boolean visible(AbstractWidget widget) {
        return widget.visible;
    }

    @Override
    public void visible(AbstractWidget widget, boolean on) {
        widget.visible = on;
    }

    private static MethodHandle blit() {
        if (TEXTURED == null) return null;
        try {
            for (Method m : GuiGraphicsExtractor.class.getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getName().equals("blit") && p.length == 11 && p[0].isInstance(TEXTURED)
                        && p[1] == Identifier.class && p[4] == float.class) {
                    return MethodHandles.publicLookup().unreflect(m);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object staticField(String owner, String name) {
        try {
            Field f = Class.forName(owner).getField(name);
            return f.get(null);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
