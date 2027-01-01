package com.flipperx.assist.mixin;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.game.Compat;
import com.flipperx.assist.game.GotoButton;
import com.flipperx.assist.game.Locks;
import com.flipperx.assist.game.Misclick;
import com.flipperx.assist.game.MenuKeys;
import com.flipperx.assist.screen.HeldMenu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonInfo;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MouseHandler.class, priority = 100)
public abstract class GotoMouseMixin {
    private static final int PRESS = 1;
    private static final int RELEASE = 0;

    @ModifyVariable(method = "onButton", at = @At("HEAD"), argsOnly = true, require = 0)
    private MouseButtonInfo bzassist$button(MouseButtonInfo info, long window, MouseButtonInfo same, int action) {
        if (info == null || (action != PRESS && action != RELEASE)) return info;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null || window != mc.getWindow().handle()) return info;
        MouseHandler self = (MouseHandler) (Object) this;
        AbstractContainerScreen<?> menu = Compat.screen() instanceof AbstractContainerScreen<?> m ? m : null;
        int pressed = Compat.button(info.button());
        int button = Misclick.button(menu, self.getScaledXPos(mc.getWindow()), self.getScaledYPos(mc.getWindow()),
                pressed, action == PRESS);
        return button == pressed ? info : new MouseButtonInfo(Compat.rawButton(button), info.modifiers());
    }

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true, require = 0)
    private void bzassist$goto(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (action != PRESS || info == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null || window != mc.getWindow().handle()) return;
        Screen screen = Compat.screen();
        AbstractContainerScreen<?> menu = screen instanceof AbstractContainerScreen<?> m ? m
                : screen instanceof HeldMenu held ? held.menu() : null;
        MouseHandler self = (MouseHandler) (Object) this;
        int button = Compat.button(info.button());
        double x = self.getScaledXPos(mc.getWindow()), y = self.getScaledYPos(mc.getWindow());
        if (menu != null && AssistClient.gotoPress(menu, x, y, button, screen == menu ? "mouse" : "held")) {
            ci.cancel();
            return;
        }
        if (menu != null && screen == menu && button == 0 && MenuKeys.askPress(menu, x, y)) {
            ci.cancel();
            return;
        }
        if (menu != null && screen == menu && Locks.press(menu, button)) {
            ci.cancel();
            return;
        }
        if (menu != null && screen == menu && Misclick.press(menu, x, y, button)) {
            ci.cancel();
            return;
        }
        if (GotoButton.drawnUnder(x, y)) AssistClient.gotoMissed(screen, menu);
    }
}
