package com.flipperx.assist.hud;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.game.Location;
import com.flipperx.assist.mixin.EditBoxAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;

public final class ChatGhost {
    private static final String TAB = "Tab";

    private ChatGhost() {}

    public static boolean owned(Screen screen, EditBox input) {
        if (!(screen instanceof ChatScreen) || input == null) return false;
        AssistClient client = AssistClient.get();
        return client != null && client.tabCommand(input.getValue()) != null;
    }

    public static void quietVanilla(EditBox input, CommandSuggestions suggestions) {
        if (input == null || suggestions == null) return;
        AssistClient client = AssistClient.get();
        if (client == null || client.tabCommand(input.getValue()) == null) return;
        suggestions.hide();
        input.setSuggestion(null);
    }

    public static void draw(GuiGraphicsExtractor graphics, EditBox input) {
        if (input == null || !Location.skyBlock() || !AssistClient.state().running()
                || !AssistClient.state().current()) return;
        Step step = AssistClient.state().step();
        if (!step.isCommand()) return;

        Minecraft mc = Minecraft.getInstance();
        String typed = input.getValue();
        GhostText.Render render = GhostText.of(typed, step.text());
        if (!render.hasGhost() && !render.hasRed()) return;

        EditBoxAccessor box = (EditBoxAccessor) input;
        int shown = Math.clamp(box.bzassist$getDisplayPos(), 0, typed.length());
        String visible = typed.substring(shown);
        int originX = box.bzassist$getTextX();
        int y = box.bzassist$getTextY();

        if (render.hasGhost()) {
            int ghostX = originX + mc.font.width(visible);
            graphics.text(mc.font, render.ghost(), ghostX, y, 0xFF6E6E6E, false);
            AssistClient client = AssistClient.get();
            if (client != null && client.tabChip()) {
                graphics.text(mc.font, TAB, ghostX + mc.font.width(render.ghost()) + 6, y, 0xFF8A8A8A, false);
            }
        } else {
            int from = Math.max(render.redFrom(), shown);
            if (from >= typed.length()) return;
            String wrong = typed.substring(from);
            int wrongX = originX + mc.font.width(typed.substring(shown, from));
            graphics.text(mc.font, wrong, wrongX, y, 0xFFD9534F, false);
        }
    }
}
