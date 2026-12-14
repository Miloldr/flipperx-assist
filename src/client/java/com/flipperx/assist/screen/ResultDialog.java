package com.flipperx.assist.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class ResultDialog {
    private String title, accept, first, second;
    private Runnable confirm;
    private int x, y;
    private static final int W = 264;

    boolean open() {
        return confirm != null;
    }

    void show(String title, String first, String second, String accept, Runnable action) {
        this.title = title;
        this.first = first;
        this.second = second;
        this.accept = accept;
        confirm = action;
    }

    void post(Flex.Offer offer, Runnable post) {
        if (!Flex.pressable(offer)) return;
        if (offer.id() == null) {
            Flex.press(offer);
            return;
        }
        show(offer.label(), "Discord will receive a screenshot of the", "game window with chat hidden.", "Post", post);
    }

    void close() {
        confirm = null;
    }

    void draw(GuiGraphicsExtractor g, Font f, int mx, int my) {
        if (!open()) return;
        g.nextStratum();
        int w = g.guiWidth(), h = g.guiHeight();
        x = (w - W) / 2;
        y = (h - 104) / 2;
        g.fill(0, 0, w, h, 0xBD000000);
        g.fill(x - 11, y - 1, x + W + 11, y + 105, 0xFF565659);
        g.fill(x - 10, y, x + W + 10, y + 104, 0xFF131416);
        g.text(f, title, x, y + 11, 0xFFE8A33D, false);
        g.text(f, first, x, y + 32, 0xFFF4F3EF, false);
        g.text(f, second, x, y + 47, 0xFFF4F3EF, false);
        for (int i = 0; i < 2; i++) {
            int l = x + i * 135;
            boolean hover = mx >= l && mx < l + 129 && my >= y + 73 && my < y + 93;
            g.fill(l, y + 73, l + 129, y + 93, i == 1 ? hover ? 0xFFFFCA74 : 0xFFE8A33D
                    : hover ? 0xFF45454A : 0xFF2D2D30);
            String label = i == 1 ? accept : "Back";
            g.text(f, label, l + (129 - f.width(label)) / 2, y + 79, i == 1 ? 0xFF101010 : 0xFFF4F3EF, false);
        }
    }

    void click(double mx, double my) {
        if (my < y + 73 || my >= y + 93) return;
        if (mx >= x && mx < x + 129) close();
        if (mx >= x + 135 && mx < x + W) {
            Runnable action = confirm;
            close();
            action.run();
        }
    }
}
