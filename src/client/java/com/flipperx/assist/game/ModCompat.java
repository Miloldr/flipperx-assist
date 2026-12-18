package com.flipperx.assist.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

public final class ModCompat {
    private record Hook(String mod, String target, String mixin, String handler, String group) {
        Hook(String mod, String target, String mixin, String handler) {
            this(mod, target, mixin, handler, null);
        }
    }

    private static final String OWN_MIXINS = "com.flipperx.assist.mixin.";
    private static final int MAX = 40;
    private static final Pattern CLICKY = Pattern.compile("(?i)click|mouse|slot|button|press");
    private static final List<Hook> HOOKS = List.of(
            new Hook("btrbz", "com.github.lutzluca.btrbz.core.runtime.Activation", "BtrBzMixin", "bzassist$enabled"),
            new Hook("btrbz", "com.github.lutzluca.btrbz.core.Activation", "BtrBzMixin", "bzassist$enabled"),
            new Hook("btrbz", "com.github.lutzluca.btrbz.utils.Notifier", "BtrBzNotifyMixin", "bzassist$quiet"),
            new Hook("btrbz", "com.github.lutzluca.btrbz.core.OrderHighlightManager", "BtrBzHighlightMixin", "bzassist$none"),
            new Hook("btrbz", "com.github.lutzluca.btrbz.core.orderdisplay.OrderHighlightManager", "BtrBzHighlightMixin",
                    "bzassist$none"),
            new Hook("btrbz", "com.github.lutzluca.btrbz.core.OrderTooltipProvider", "BtrBzTooltipMixin", "bzassist$none"),
            new Hook("skycofl", "CoflCore.network.WSClient", "CoflSocketMixin", "bzassist$send"),
            new Hook("skycofl", "CoflCore.network.WSClient", "CoflSocketMixin", "bzassist$receive"),
            new Hook("skycofl", "CoflCore.network.QueryServerCommands", "CoflHttpMixin", "bzassist$post"),
            new Hook("skycofl", "CoflCore.handlers.DescriptionHandler", "CoflDescriptionMixin", "bzassist$upload"),
            new Hook("skycofl", "CoflCore.handlers.DescriptionHandler", "CoflDescriptionMixin", "bzassist$tooltip"),
            new Hook("skycofl", "CoflCore.handlers.DescriptionHandler", "CoflDescriptionMixin", "bzassist$panel"),
            new Hook("skycofl", "CoflCore.handlers.EventRegistry", "CoflChatMixin", "bzassist$read"),
            new Hook("skycofl", "com.coflnet.gui.hud.InfoDisplayRenderer", "CoflInfoDisplayMixin", "bzassist$click"),
            new Hook("skycofl", "com.coflnet.gui.bazaar.BazaarCharts", "CoflChartMixin", "bzassist$chart"),
            new Hook("skycofl", "com.neovisionaries.ws.client.WebSocket", "CoflWebSocketMixin", "bzassist$send"),
            new Hook("skycofl", "com.coflnet.CoflModClient", "CoflMessageMixin", "bzassist$message", "message"),
            new Hook("skycofl", "com.coflnet.CoflModClient", "CoflMessageMixin", "bzassist$oldMessage", "message"),
            new Hook("skycofl", "com.coflnet.CoflModClient", "CoflMessageMixin", "bzassist$price"),
            new Hook("skycofl", "com.coflnet.CoflModClient", "CoflBinGuiMixin", "bzassist$auction"),
            new Hook("skycofl", "com.coflnet.config.AngryCoopProtectionManager", "CoflGuardMixin", "bzassist$off"),
            new Hook("skycofl", "com.coflnet.config.DefaultBinPriceProtectionManager", "CoflGuardMixin", "bzassist$off"),
            new Hook("skycofl", "com.coflnet.core.SignGuidance", "CoflSignMixin", "bzassist$guide", "sign"),
            new Hook("skycofl", "com.coflnet.core.SignGuidance", "CoflSignMixin", "bzassist$guideFour", "sign"),
            new Hook("skycofl", "com.coflnet.gui.BazaarAssist", "CoflBazaarAssistMixin", "bzassist$register"),
            new Hook("skycofl", "com.coflnet.gui.BazaarAssist", "CoflBazaarAssistMixin", "bzassist$guidance"));
    private static final String[] CLICK_PATH = {
            "net.minecraft.client.MouseHandler",
            "net.minecraft.client.gui.screens.inventory.AbstractContainerScreen"};

    private static volatile JsonObject found;

    private ModCompat() {}

    public static JsonObject get() {
        JsonObject f = found;
        if (f == null) {
            f = scan();
            found = f;
        }
        return f;
    }

    private static JsonObject scan() {
        JsonObject out = new JsonObject();
        try {
            for (String mod : new String[] {"btrbz", "skycofl"}) {
                ModContainer c = FabricLoader.getInstance().getModContainer(mod).orElse(null);
                if (c == null) continue;
                JsonObject m = new JsonObject();
                m.addProperty("version", c.getMetadata().getVersion().getFriendlyString());
                JsonArray landed = new JsonArray(), missing = new JsonArray();
                Set<String> groupsLanded = new HashSet<>();
                Map<String, String> groupsMissing = new LinkedHashMap<>();
                for (Hook h : HOOKS) {
                    if (!h.mod().equals(mod)) continue;
                    Boolean on = landed(h);
                    if (on == null) continue;
                    String name = h.mixin() + "." + h.handler() + " > " + h.target();
                    if (on) {
                        landed.add(name);
                        if (h.group() != null) groupsLanded.add(h.group());
                    } else if (h.group() != null) {
                        groupsMissing.putIfAbsent(h.group(), name);
                    } else {
                        missing.add(name);
                    }
                }
                groupsMissing.forEach((group, name) -> {
                    if (!groupsLanded.contains(group)) missing.add(name);
                });
                m.add("landed", landed);
                m.add("missing", missing);
                out.add(mod, m);
            }
            out.add("click_path", clickPath());
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static Boolean landed(Hook h) {
        Class<?> type;
        try {
            type = Class.forName(h.target(), false, ModCompat.class.getClassLoader());
        } catch (Throwable e) {
            return null;
        }
        try {
            for (Method m : type.getDeclaredMethods()) {
                MixinMerged mark = m.getAnnotation(MixinMerged.class);
                if (mark != null && mark.mixin().equals(OWN_MIXINS + h.mixin()) && m.getName().endsWith(h.handler())) {
                    return true;
                }
            }
        } catch (Throwable e) {
            return false;
        }
        return false;
    }

    private static JsonArray clickPath() {
        TreeSet<String> out = new TreeSet<>();
        for (String name : CLICK_PATH) {
            try {
                Class<?> type = Class.forName(name, false, ModCompat.class.getClassLoader());
                for (Method m : type.getDeclaredMethods()) {
                    MixinMerged mark = m.getAnnotation(MixinMerged.class);
                    if (mark == null || mark.mixin().startsWith(OWN_MIXINS) || !m.getName().contains("$")) continue;
                    String mod = Hooks.modOf(mark.mixin());
                    if (mod.startsWith("fabric-") || !CLICKY.matcher(m.getName()).find()) continue;
                    out.add(mod + ": " + m.getName().replaceFirst("^[a-zA-Z]+\\$[a-z0-9]+\\$", "")
                            + " (" + mark.mixin().substring(mark.mixin().lastIndexOf('.') + 1) + ")");
                }
            } catch (Throwable ignored) {
            }
        }
        JsonArray a = new JsonArray();
        out.stream().limit(MAX).forEach(a::add);
        return a;
    }
}
