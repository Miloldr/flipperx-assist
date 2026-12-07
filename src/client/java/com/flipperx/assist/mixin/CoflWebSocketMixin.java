package com.flipperx.assist.mixin;

import com.flipperx.assist.CoflPause;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Method;
import java.net.URI;
import java.util.Locale;

@Pseudo
@Mixin(targets = "com.neovisionaries.ws.client.WebSocket", remap = false)
public abstract class CoflWebSocketMixin {
    private static volatile Method uriOf;

    @Inject(method = "sendText(Ljava/lang/String;)Lcom/neovisionaries/ws/client/WebSocket;", at = @At("HEAD"),
            cancellable = true, require = 0)
    private void bzassist$send(String text, CallbackInfoReturnable<Object> cir) {
        if (CoflPause.active() && cofl(this)) cir.setReturnValue(this);
    }

    private static boolean cofl(Object socket) {
        try {
            Method m = uriOf;
            if (m == null) uriOf = m = socket.getClass().getMethod("getURI");
            Object uri = m.invoke(socket);
            String host = uri instanceof URI u ? u.getHost() : null;
            return host != null && host.toLowerCase(Locale.ROOT).contains("coflnet");
        } catch (Throwable t) {
            return false;
        }
    }
}
