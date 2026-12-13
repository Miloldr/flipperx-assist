package com.flipperx.assist.hud;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.AssistState;
import com.flipperx.assist.game.GameUtil;
import com.flipperx.assist.game.Location;
import com.flipperx.assist.mixin.AbstractContainerScreenAccessor;
import com.flipperx.assist.port.Port;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;

public final class OrdersTotalLabel {
    private static final int TOOLTIP_DROP = 20;

    private OrdersTotalLabel() {}

    public static void draw(AbstractContainerScreen<?> self, GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                            int titleLabelX, int titleLabelY) {
        if (!(self instanceof ContainerScreen) || !Location.skyBlock()) return;
        AssistState.OrdersTotal total = AssistClient.state().ordersTotal(
                GameUtil.strip(self.getTitle().getString()).trim());
        if (total == null) return;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) self;
        int leftPos = acc.bzassist$getLeftPos(), topPos = acc.bzassist$getTopPos();
        Font font = Minecraft.getInstance().font;
        int width = font.width(total.text());
        int x = clearOfWidgets(self, leftPos, topPos, acc.bzassist$getImageWidth() - titleLabelX - width,
                titleLabelY, width, font.lineHeight);
        if (x < titleLabelX + font.width(self.getTitle()) + 4) return;
        graphics.text(font, total.text(), x, titleLabelY, total.color(), false);
        int mx = mouseX - leftPos, my = mouseY - topPos;
        if (!total.lines().isEmpty() && self.getMenu().getCarried().isEmpty()
                && mx >= x - 2 && mx < x + width + 2 && my >= titleLabelY - 2 && my < titleLabelY + font.lineHeight + 1) {
            graphics.setComponentTooltipForNextFrame(font, total.lines(), mouseX,
                    topPos + titleLabelY + font.lineHeight + TOOLTIP_DROP);
        }
    }

    private static int clearOfWidgets(AbstractContainerScreen<?> self, int leftPos, int topPos, int x, int y,
                                      int width, int height) {
        for (int pass = 0; pass < 4; pass++) {
            int moved = x;
            for (var child : self.children()) {
                if (!(child instanceof AbstractWidget w) || !Port.get().visible(w)) continue;
                int wx = w.getX() - leftPos, wy = w.getY() - topPos;
                if (wy >= y + height || wy + w.getHeight() <= y) continue;
                if (wx >= moved + width + 2 || wx + w.getWidth() <= moved - 2) continue;
                moved = Math.min(moved, wx - 3 - width);
            }
            if (moved == x) return x;
            x = moved;
        }
        return x;
    }
}
