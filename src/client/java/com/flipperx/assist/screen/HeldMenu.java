package com.flipperx.assist.screen;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.game.Compat;
import com.flipperx.assist.mixin.AbstractContainerScreenAccessor;
import com.flipperx.assist.port.Port;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public final class HeldMenu extends Screen {
    public static final long SIGN_MS = 1500;
    private static final long DIM_AFTER_MS = 40;
    private static final long DIM_FADE_MS = 120;
    private static final int DIM_ALPHA = 0x80;

    private final long since = System.currentTimeMillis();
    private final long forMs;
    private AbstractContainerScreen<?> menu;
    private long closedAt;
    private final long dimFrom;

    public HeldMenu(AbstractContainerScreen<?> menu, long forMs, long closedAt, long dimFrom) {
        super(Component.empty());
        this.menu = menu;
        this.forMs = forMs;
        this.closedAt = closedAt;
        this.dimFrom = dimFrom;
    }

    public AbstractContainerScreen<?> menu() {
        return menu;
    }

    public void closed() {
        if (closedAt == 0) closedAt = System.currentTimeMillis();
    }

    public long closedAt() {
        return closedAt;
    }

    @Override
    public void tick() {
        if (System.currentTimeMillis() - since > forMs) Compat.setScreen(null);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (menu != null && !background(menu, graphics, delta)) menu = null;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (menu != null && !contents(menu, graphics, delta, dimFrom)) menu = null;
    }

    public void extractBackground(GuiGraphicsExtractor graphics) {
        extractBackground(graphics, 0, 0, Port.get().partialTick(graphics));
    }

    public void extractRenderState(GuiGraphicsExtractor graphics) {
        extractRenderState(graphics, 0, 0, Port.get().partialTick(graphics));
    }

    public static boolean cover(Screen self, GuiGraphicsExtractor graphics, float delta) {
        if (!(AssistClient.covering(self) instanceof AbstractContainerScreen<?> menu)) return false;
        if (!drawOver(menu, graphics, delta, AssistClient.coverSince())) {
            AssistClient.uncover();
            return false;
        }
        return true;
    }

    public static boolean drawOver(AbstractContainerScreen<?> menu, GuiGraphicsExtractor graphics, float delta,
                                   long dimFrom) {
        graphics.nextStratum();
        if (!background(menu, graphics, delta)) return false;
        graphics.nextStratum();
        return contents(menu, graphics, delta, dimFrom);
    }

    public static int dimAlpha(long dimFrom, long now) {
        if (dimFrom <= 0) return 0;
        long t = now - dimFrom - DIM_AFTER_MS;
        if (t <= 0) return 0;
        return (int) (DIM_ALPHA * Math.min(1.0, (double) t / DIM_FADE_MS));
    }

    private static boolean background(AbstractContainerScreen<?> menu, GuiGraphicsExtractor graphics, float delta) {
        try {
            Port.get().menuBackground(menu, graphics, delta);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean contents(AbstractContainerScreen<?> menu, GuiGraphicsExtractor graphics, float delta,
                                    long dimFrom) {
        try {
            Port.get().menuContents(menu, graphics, delta);
            int alpha = dimAlpha(dimFrom, System.currentTimeMillis());
            if (alpha <= 0) return true;
            AbstractContainerScreenAccessor at = (AbstractContainerScreenAccessor) menu;
            int left = at.bzassist$getLeftPos(), top = at.bzassist$getTopPos();
            graphics.nextStratum();
            graphics.fill(left, top, left + at.bzassist$getImageWidth(), top + at.bzassist$getImageHeight(), alpha << 24);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (Minecraft.getInstance().options.keyInventory.matches(event)) {
            onClose();
            return true;
        }
        if (super.keyPressed(event)) return true;
        AssistClient client = AssistClient.get();
        if (client != null) client.handleKey(event);
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean isInGameUi() {
        return true;
    }
}
