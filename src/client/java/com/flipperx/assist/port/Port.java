package com.flipperx.assist.port;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;

import java.util.function.Consumer;

public interface Port {
    static Port get() {
        return Loader.PORT;
    }

    final class Loader {
        private Loader() {}

        private static final Port PORT = load();

        private static Port load() {
            if (!Ports.V264) return new LegacyPort();
            try {
                return (Port) Class.forName("com.flipperx.assist.v264.Port264").getDeclaredConstructor().newInstance();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    int mouseX(GuiGraphicsExtractor g);

    int mouseY(GuiGraphicsExtractor g);

    float partialTick(GuiGraphicsExtractor g);

    void renderWidgets(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta);

    void menuBackground(AbstractContainerScreen<?> menu, GuiGraphicsExtractor g, float delta);

    void menuContents(AbstractContainerScreen<?> menu, GuiGraphicsExtractor g, float delta);

    Slot hoveredSlot(AbstractContainerScreen<?> menu);

    int signLine(AbstractSignEditScreen sign);

    boolean fillSign(AbstractSignEditScreen sign, String text);

    void registerHud(Identifier id, Consumer<GuiGraphicsExtractor> draw);

    SoundInstance uiSound(Identifier id, float pitch, float volume);

    boolean blitIcon(GuiGraphicsExtractor g, Identifier icon, int x, int y, int tint);

    void registerIcon(Identifier id, String label, NativeImage image);

    default boolean slotWidget(AbstractWidget widget) { return false; }

    boolean visible(AbstractWidget widget);

    void visible(AbstractWidget widget, boolean on);
}
