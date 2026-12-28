package com.flipperx.assist.screen;

import com.flipperx.assist.hud.AssistHud;
import com.flipperx.assist.ui.Draw;
import com.flipperx.assist.ui.Style;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

final class ResultDialog {
    private static final int MAX_W = 260, PAD = 12, GAP = 4, LINE = 11;
    private String title, accept, text;
    private Runnable confirm;
    private int x0, x1, mid, y0;

    boolean open() {
        return confirm != null;
    }

    void show(String title, String first, String second, String accept, Runnable action) {
        this.title = title;
        this.text = (first + " " + second).trim();
        if (first.indexOf(' ') < 0 && !second.isEmpty()) this.text = first + ". " + second;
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
        int w = Math.min(MAX_W, g.guiWidth() - 16), left = (g.guiWidth() - w) / 2;
        List<FormattedCharSequence> lines = f.split(Component.literal(text), w - PAD * 2);
        int h = PAD + LINE + 5 + lines.size() * LINE + 9 + Draw.BUTTON_H + PAD;
        int top = (g.guiHeight() - h) / 2, y = top + PAD;
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), AssistHud.argb(Style.color("shade"), 0.6f));
        Draw.block(g, left, top, left + w, top + h, Draw.argb("panel", 1f));
        g.text(f, title, left + PAD, y, Draw.argb("text", 1f), true);
        y += LINE + 5;
        for (FormattedCharSequence line : lines) {
            g.text(f, line, left + PAD, y, Draw.argb("dim", 1f), true);
            y += LINE;
        }
        y0 = y + 9;
        x0 = left + PAD;
        x1 = left + w - PAD;
        mid = (x0 + x1) / 2;
        Draw.button(g, f, "Back", x0, y0, mid - GAP / 2, y0 + Draw.BUTTON_H, false, true, over(mx, my) == 1, 1f);
        Draw.button(g, f, accept, mid + GAP / 2, y0, x1, y0 + Draw.BUTTON_H, true, true, over(mx, my) == 2, 1f);
    }

    private int over(double mx, double my) {
        if (my < y0 || my >= y0 + Draw.BUTTON_H) return 0;
        return mx >= x0 && mx < mid - GAP / 2 ? 1 : mx >= mid + GAP / 2 && mx < x1 ? 2 : 0;
    }

    void click(double mx, double my) {
        int at = over(mx, my);
        if (at == 1) close();
        if (at == 2) {
            Runnable action = confirm;
            close();
            action.run();
        }
    }
}
