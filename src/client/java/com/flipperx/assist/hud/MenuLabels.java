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

public final class MenuLabels {
    private static final int TOOLTIP_DROP = 20;
    private static final int INVENTORY_TITLE_UP = 94;

    private MenuLabels() {}

    public static void draw(AbstractContainerScreen<?> self, GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                            int titleLabelX, int titleLabelY) {
        if (!Location.skyBlock()) return;
        var labels = AssistClient.state().menuLabels();
        if (labels.isEmpty()) return;
        String title = GameUtil.strip(self.getTitle().getString()).trim();
        int view = System.identityHashCode(self);
        for (AssistState.MenuLabel label : labels) {
            if (label.on(title, view)) draw(self, graphics, mouseX, mouseY, titleLabelX, titleLabelY, label);
        }
    }

    private static void draw(AbstractContainerScreen<?> self, GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                             int titleLabelX, int titleLabelY, AssistState.MenuLabel label) {
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) self;
        int leftPos = acc.bzassist$getLeftPos(), topPos = acc.bzassist$getTopPos();
        int menuWidth = acc.bzassist$getImageWidth(), menuHeight = acc.bzassist$getImageHeight();
        Font font = Minecraft.getInstance().font;
        int width = font.width(label.text());
        int titleEnd = titleLabelX + font.width(self.getTitle()) + 4;
        int right = menuWidth - titleLabelX - width;
        int x, y;
        switch (label.place()) {
            case "title" -> {
                x = titleEnd;
                y = titleLabelY;
            }
            case "inventory" -> {
                x = right;
                y = menuHeight - INVENTORY_TITLE_UP;
            }
            case "above" -> {
                x = titleLabelX;
                y = -font.lineHeight - 2;
            }
            case "below" -> {
                x = titleLabelX;
                y = menuHeight + 3;
            }
            default -> {
                x = clearOfWidgets(self, leftPos, topPos, right, titleLabelY, width, font.lineHeight);
                y = titleLabelY;
                if (x < titleEnd) return;
            }
        }
        x += label.dx();
        y += label.dy();
        graphics.text(font, label.text(), x, y, label.color(), label.shadow());
        int mx = mouseX - leftPos, my = mouseY - topPos;
        if (!label.lines().isEmpty() && self.getMenu().getCarried().isEmpty()
                && mx >= x - 2 && mx < x + width + 2 && my >= y - 2 && my < y + font.lineHeight + 1) {
            graphics.setComponentTooltipForNextFrame(font, label.lines(), mouseX,
                    topPos + y + font.lineHeight + TOOLTIP_DROP);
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
