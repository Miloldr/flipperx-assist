package com.flipperx.assist.hud;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.AssistState;
import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.game.Location;
import com.flipperx.assist.mixin.SignEditScreenAccessor;
import com.flipperx.assist.port.Port;
import com.flipperx.assist.ui.Draw;
import com.flipperx.assist.ui.Style;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;

import java.util.Locale;

public final class SignOverlay {
    private static final int DONE_TOP = 144;

    private SignOverlay() {}

    public static void draw(AbstractSignEditScreen screen, GuiGraphicsExtractor graphics) {
        AssistHud.clearHighlight();
        AssistHud.render(graphics, AssistClient.state());
        if (!Location.skyBlock() || !AssistClient.state().running() || !AssistClient.state().current()) return;
        Step step = AssistClient.state().step();
        if (!step.isSign() || step.text().isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        SignEditScreenAccessor sign = (SignEditScreenAccessor) screen;
        String[] lines = sign.bzassist$getMessages();
        String typed = lines != null && lines.length > 0 && lines[0] != null ? lines[0].trim() : "";
        int line = Port.get().signLine(screen);
        String want = step.text();
        AssistState.SignOf of = step.signOf();
        String what = !of.what().isEmpty() ? of.what() : want.matches("[\\d.,]+") ? "amount" : "search";
        boolean search = "search".equals(what);
        String compared = search ? typed.toLowerCase(Locale.ROOT) : typed;

        int cx = graphics.guiWidth() / 2;
        int y = Math.min(graphics.guiHeight() / 2 + 44, graphics.guiHeight() / 4 + DONE_TOP - 30);

        if (!of.opensFrom(AssistClient.get().lastMenuTitle())) {
            drawCentered(graphics, "Assist did not ask for this sign. Press Esc.", cx, y, Draw.argb("bad", 1f));
            return;
        }
        String heading = (search ? "Search: " : "price".equals(what) ? "Price per unit: " : "Amount: ") + want;
        drawScaled(graphics, heading, cx, y, AssistHud.argb(Style.color("sign", "text"), 1f), Style.share("sign_big"));
        y += Math.round(12 * Style.share("sign_big"));

        if (line != 0 && typed.isEmpty()) {
            drawCentered(graphics, "Type it on the first line of the sign", cx, y, Draw.argb("bad", 1f));
            return;
        }
        GhostText.Render render = GhostText.ofSign(compared, want);
        if (compared.equals(want)) {
            drawCentered(graphics, "Press Enter to confirm", cx, y, Draw.argb("good", 1f));
            return;
        }
        if (render.hasRed()) {
            drawCentered(graphics, "Enter " + want + " on line 1", cx, y, Draw.argb("bad", 1f));
            return;
        }
        String left = render.ghost();
        int total = mc.font.width(typed) + mc.font.width(left);
        int x = cx - total / 2;
        graphics.text(mc.font, typed, x, y, Draw.argb("text", 1f), true);
        graphics.text(mc.font, left, x + mc.font.width(typed), y, Draw.argb("dim", 1f), true);
    }

    private static void drawCentered(GuiGraphicsExtractor g, String text, int cx, int y, int color) {
        Minecraft mc = Minecraft.getInstance();
        g.text(mc.font, text, cx - mc.font.width(text) / 2, y, color, true);
    }

    private static void drawScaled(GuiGraphicsExtractor g, String text, int cx, int y, int color, float scale) {
        Minecraft mc = Minecraft.getInstance();
        g.pose().pushMatrix();
        g.pose().translate(cx - mc.font.width(text) * scale / 2f, y);
        g.pose().scale(scale, scale);
        g.text(mc.font, text, 0, 0, color, true);
        g.pose().popMatrix();
    }
}
