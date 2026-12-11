package com.flipperx.assist.game;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.screen.HeldMenu;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.properties.Property;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public final class GameUtil {
    private GameUtil() {}

    private static final Pattern COLOR_CODES = Pattern.compile("§.");

    public static Minecraft mc() {
        return Minecraft.getInstance();
    }

    public static <T> T call(Supplier<T> supplier) {
        Minecraft mc = mc();
        if (mc.isSameThread()) return supplier.get();
        CompletableFuture<T> fut = new CompletableFuture<>();
        mc.execute(() -> {
            try { fut.complete(supplier.get()); }
            catch (Throwable t) { fut.completeExceptionally(t); }
        });
        try { return fut.get(); } catch (Exception e) { return null; }
    }

    public static String strip(String s) {
        return s == null ? "" : COLOR_CODES.matcher(s).replaceAll("");
    }

    public static Screen currentScreen() {
        Screen s = Compat.screen();
        return s instanceof HeldMenu ? null : s;
    }

    public static Screen shownScreen() {
        Screen s = Compat.screen();
        if (s instanceof HeldMenu held) return held.menu();
        Screen covering = AssistClient.covering(s);
        return covering == null ? s : covering;
    }

    public static AbstractContainerMenu handler() {
        Screen s = currentScreen();
        return s instanceof AbstractContainerScreen<?> cs ? cs.getMenu() : null;
    }

    public static String screenTitle() {
        Screen s = currentScreen();
        return s == null ? "" : strip(s.getTitle().getString()).trim();
    }

    public static String rawName(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        if (name == null) name = stack.getHoverName();
        return name == null ? "" : name.getString();
    }

    public static List<String> lore(ItemStack stack) {
        List<String> out = new ArrayList<>();
        if (stack == null || stack.isEmpty()) return out;
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return out;
        for (Component line : lore.lines()) out.add(line.getString());
        return out;
    }

    public static String itemType(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    public static String itemModel(ItemStack stack) {
        Identifier model = stack.get(DataComponents.ITEM_MODEL);
        if (model == null) return null;
        String m = model.toString();
        return m.equals(itemType(stack)) ? null : m;
    }

    public static String skin(ItemStack stack) {
        ResolvableProfile profile = stack.get(DataComponents.PROFILE);
        if (profile == null) return null;
        for (Property p : profile.partialProfile().properties().get("textures")) {
            try {
                String json = new String(Base64.getMimeDecoder().decode(p.value()), StandardCharsets.UTF_8);
                JsonObject textures = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("textures");
                String url = textures.getAsJsonObject("SKIN").get("url").getAsString();
                return url.substring(url.lastIndexOf('/') + 1);
            } catch (RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    public static void describe(JsonObject o, ItemStack stack) {
        o.addProperty("type", itemType(stack));
        String model = itemModel(stack);
        if (model != null) o.addProperty("model", model);
        String skin = skin(stack);
        if (skin != null) o.addProperty("skin", skin);
    }

    public static String itemName(ItemStack st) {
        String name = strip(rawName(st)).trim();
        if (name.equals("Enchanted Book")) {
            List<String> l = lore(st);
            if (l.size() > 2) return strip(l.get(2)).trim();
        }
        return name;
    }

    public static boolean sameItem(ItemStack a, ItemStack b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty() || a.getItem() != b.getItem()) return false;
        String name = itemName(a);
        return !name.isEmpty() && name.equals(itemName(b));
    }
}
