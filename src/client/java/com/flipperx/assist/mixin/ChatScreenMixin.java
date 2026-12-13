package com.flipperx.assist.mixin;

import com.flipperx.assist.AssistClient;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @Shadow
    protected EditBox input;

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void bzassist$tabFill(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (!event.isCycleFocus() || input == null) return;
        AssistClient client = AssistClient.get();
        String command = client == null ? null : client.tabCommand(input.getValue());
        if (command == null) return;
        if (!command.equals(input.getValue())) {
            input.setValue(command);
            input.moveCursorToEnd(false);
            client.tabFilled();
        }
        cir.setReturnValue(true);
    }
}
