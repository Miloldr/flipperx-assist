package com.flipperx.assist.ui;

import com.flipperx.assist.game.Compat;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Scene {
    public interface Zoom {
        float at(float yaw, float pitch);
    }

    private static final int SIDES = 24;
    private static final int[] TILTS = {0, 14, 32};
    private static final float SEE = 16f, POSE = 16f;

    private static CameraType before;
    private static boolean hid, chosen;
    private static float turn, yaw, pitch;
    private static Vec3 eye = Vec3.ZERO, camera = Vec3.ZERO;

    private Scene() {}

    public static boolean on() {
        return before != null;
    }

    public static float yaw() { return yaw; }

    public static float pitch() { return pitch; }

    public static float turn() { return turn; }

    public static float distance() { return Style.size("camera_distance") / 10f; }

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        if (before != null || mc.player == null || Style.size("camera") == 0) return;
        before = mc.options.getCameraType();
        chosen = false;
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

    public static void frame(Entity self, Vec3 at, float front, Zoom zoom) {
        eye = at;
        if (!chosen) {
            choose(self, front, zoom);
            chosen = true;
        }
    }

    public static void placed(Vec3 at) {
        camera = at;
    }

    private static void choose(Entity self, float front, Zoom zoom) {
        float base = Style.size("camera_pitch");
        yaw = front;
        pitch = base;
        if (Style.size("camera_free") == 0) return;
        double best = Double.NEGATIVE_INFINITY;
        for (int tilt : TILTS) {
            for (int k = 0; k < SIDES; k++) {
                int side = (k + 1) / 2 * (k % 2 == 0 ? 1 : -1);
                float y = front + side * 360f / SIDES, p = Math.min(80f, base + tilt);
                float far = zoom.at(y, p);
                double score = score(self, y, p, far) - Math.abs(side) * 1.2 - tilt * 0.5;
                if (score > best) {
                    best = score;
                    yaw = y;
                    pitch = p;
                }
            }
        }
    }

    private static double score(Entity self, float y, float p, float far) {
        double room = Math.min(1, far / distance());
        if (far < 1.4f) return -200 + far * 10;
        Vec3 from = eye.subtract(way(y, p).scale(far));
        double open = (sees(self, from, y - turn, p) + sees(self, eye, y, 0) + sees(self, from, y + 14, p)) / 3;
        int near = 0;
        for (Entity e : self.level().getEntities(self, new AABB(from, eye).inflate(1.2))) if (!(e instanceof Display)) near++;
        return room * 60 + open * 30 - Math.min(5, near) * 4;
    }

    private static double sees(Entity self, Vec3 from, float y, float p) {
        Vec3 to = from.add(way(y, p).scale(SEE));
        Vec3 hit = self.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, self)).getLocation();
        return hit.distanceTo(from) / SEE;
    }

    private static Vec3 way(float y, float p) {
        return Vec3.directionFromRotation(p, y);
    }

    public static boolean hides(Entity e) {
        if (!on() || !chosen || Style.size("hide_near") == 0) return false;
        Entity self = Minecraft.getInstance().player;
        if (e == null || self == null || e == self || e == self.getVehicle()) return false;
        if (e instanceof Display.TextDisplay) return true;
        Vec3 at = e.position().add(0, e.getBbHeight() / 2, 0);
        Vec3 line = eye.subtract(camera);
        double length = Math.max(0.1, line.length()), along = at.subtract(camera).dot(line) / length;
        double aside = at.subtract(camera.add(line.scale(along / length))).horizontalDistance();
        double wide = e.getBbWidth() / 2;
        if (along > -1 && along < length && aside < 0.9 + wide) return true;
        return e.position().subtract(self.position()).horizontalDistance() < 0.9 + wide;
    }

    public static void pose(Entity e, EntityRenderState state) {
        if (!on()) return;
        if (Style.size("hide_names") == 1) {
            state.nameTag = null;
            state.scoreText = null;
        }
        if (e == Minecraft.getInstance().player && chosen && Style.size("turn_player") == 1
                && state instanceof LivingEntityRenderState body) {
            body.bodyRot = yaw + 180f + POSE;
            body.yRot = -POSE;
            body.xRot = 0f;
        }
    }
}
