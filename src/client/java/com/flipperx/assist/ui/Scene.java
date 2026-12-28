package com.flipperx.assist.ui;

import com.flipperx.assist.game.Compat;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

public final class Scene {
    public static final float PITCH = 8f;
    public static final float DISTANCE = 3.6f;

    private static CameraType before;
    private static boolean hid;
    private static float turn;

    private Scene() {}

    public static boolean on() {
        return before != null;
    }

    public static float turn() {
        return turn;
    }

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        if (before != null || mc.player == null || Style.size("camera") == 0) return;
        before = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
    }

    public static void hideHud() {
        if (hid || Style.size("hide_hud") == 0 || Compat.hudHidden()) return;
        hid = true;
        Compat.hideHud(true);
    }

    public static void close() {
        if (before != null) Minecraft.getInstance().options.setCameraType(before);
        before = null;
        if (hid) Compat.hideHud(false);
        hid = false;
    }

    public static void aim(int columnEnd, int width, int height) {
        double half = width / 2.0, target = Math.min(columnEnd + 125, (columnEnd + width) / 2.0);
        double fov = Math.tan(Math.toRadians(Minecraft.getInstance().options.fov().get() / 2.0)) * width / Math.max(1, height);
        turn = (float) Math.clamp(Math.toDegrees(Math.atan((target - half) / half * fov)), 0, Style.size("camera_side"));
    }
}
