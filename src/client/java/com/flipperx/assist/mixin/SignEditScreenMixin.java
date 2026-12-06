package com.flipperx.assist.mixin;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.AssistState;
import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.game.Compat;
import com.flipperx.assist.game.Location;
import com.flipperx.assist.hud.AssistHud;
import com.flipperx.assist.hud.GhostText;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Locale;

@Mixin(AbstractSignEditScreen.class)
public abstract class SignEditScreenMixin {
    private static final int AMBER = 0xFFE8A33D;
    private static final int WHITE = 0xFFF2F2F2;
    private static final int GREY = 0xFF7A7A7A;
    private static final int GREEN = 0xFF7CCB6B;
    private static final int RED = 0xFFD9534F;
    private static final int DONE_TOP = 144;

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void bzassist$drawAmount(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta,
                                     CallbackInfo ci) {
        AssistHud.clearHighlight();
        AssistHud.render(graphics, AssistClient.state());
        if (!Location.skyBlock() || !AssistClient.state().running() || !AssistClient.state().current()) return;
        Step step = AssistClient.state().step();
        if (!step.isSign() || step.text().isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        SignEditScreenAccessor sign = (SignEditScreenAccessor) this;
        String[] lines = sign.bzassist$getMessages();
        String typed = lines != null && lines.length > 0 && lines[0] != null ? lines[0].trim() : "";
        int line = sign.bzassist$getLine();
        String want = step.text();
        AssistState.SignOf of = step.signOf();
        String what = !of.what().isEmpty() ? of.what() : want.matches("[\\d.,]+") ? "amount" : "search";
        boolean search = "search".equals(what);
        String compared = search ? typed.toLowerCase(Locale.ROOT) : typed;

        int cx = graphics.guiWidth() / 2;
        int y = Math.min(graphics.guiHeight() / 2 + 44, graphics.guiHeight() / 4 + DONE_TOP - 30);

        if (!of.opensFrom(AssistClient.get().lastMenuTitle())) {
            drawCentered(graphics, "Assist did not ask for this sign. Press Esc.", cx, y, RED);
            return;
        }
        String heading = (search ? "Search: " : "price".equals(what) ? "Price per unit: " : "Amount: ") + want;
        drawScaled(graphics, heading, cx, y, AMBER, 1.5f);
        y += 18;

        if (line != 0 && typed.isEmpty()) {
            drawCentered(graphics, "Type it on the first line of the sign", cx, y, RED);
            return;
        }
        GhostText.Render render = GhostText.ofSign(compared, want);
        if (compared.equals(want)) {
            drawCentered(graphics, want + "  done, press Enter", cx, y, GREEN);
            return;
        }
        if (render.hasRed()) {
            drawCentered(graphics, "You typed " + typed + ", it should be " + want
                    + ". Clear the line and type it again.", cx, y, RED);
            return;
        }
        String left = render.ghost();
        int total = mc.font.width(typed) + mc.font.width(left);
        int x = cx - total / 2;
        graphics.text(mc.font, typed, x, y, WHITE, true);
        graphics.text(mc.font, left, x + mc.font.width(typed), y, GREY, true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void bzassist$coveredKey(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (AssistClient.covering((Screen) (Object) this) == null) return;
        if (event.key() == Compat.KEY_ESCAPE || Minecraft.getInstance().options.keyInventory.matches(event)) {
            AssistClient.uncover();
            Compat.setScreen(null);
        }
        cir.setReturnValue(true);
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void bzassist$coveredChar(CharacterEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (AssistClient.covering((Screen) (Object) this) != null) cir.setReturnValue(true);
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
