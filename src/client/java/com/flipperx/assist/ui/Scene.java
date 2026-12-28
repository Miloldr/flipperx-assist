package com.flipperx.assist.ui;

import com.flipperx.assist.config.ModConfig;
import com.flipperx.assist.game.Compat;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Scene {
    public interface Zoom {
        float at(float yaw, float pitch);
    }

    private static final int SIDES = 24;
    private static final int[] TILTS = {0, 14, 32};
    private static final float SEE = 16f, DRAG = 270f, LOWEST = -20f, HIGHEST = 60f;

    private static CameraType before;
    private static boolean hid, chosen, covered, other, culled = true;
    private static float turn, yaw, pitch, dragYaw, dragPitch;
    private static Vec3 eye = Vec3.ZERO, camera = Vec3.ZERO;
    private static Entity npc;

    private Scene() {}

    public static boolean on() {
        return before != null;
    }

    public static float yaw() { return yaw + dragYaw; }

    public static float pitch() { return pitch + dragPitch; }

    public static float orbitYaw() { return orbitYaw(yaw(), pitch()); }

    public static float orbitPitch() { return orbitPitch(pitch()); }

    private static float orbitYaw(float y, float p) {
        double side = Math.toRadians(turn);
        return y - turn + (float) Math.toDegrees(Math.atan2(Math.sin(side), Math.cos(side) * Math.cos(Math.toRadians(p))));
    }

    private static float orbitPitch(float p) {
        return (float) Math.toDegrees(Math.asin(Math.cos(Math.toRadians(turn)) * Math.sin(Math.toRadians(p))));
    }

    public static boolean drags() { return on() && Style.size("camera_drag") == 1; }

    public static void drag(double dx, double dy, int width) {
        float k = DRAG / Math.max(1, width);
        dragYaw = (dragYaw + (float) dx * k) % 360f;
        float to = pitch + dragPitch + (float) dy * k;
        dragPitch = Math.clamp(to, Math.min(LOWEST, pitch), Math.max(HIGHEST, pitch)) - pitch;
    }

    public static float turn() { return turn; }

    public static float distance() {
        float far = Style.size("camera_distance") / 10f;
        return npc == null ? far : far + Style.share("npc_distance") * npc.distanceTo(Minecraft.getInstance().player);
    }

    public static Vec3 focus(Entity self, Vec3 at) {
        if (!chosen) npc = ModConfig.get().npcAngle() ? npc(self) : null;
        return npc == null ? at : at.add(npc.position().subtract(self.position()).scale(Style.share("npc_look")));
    }

    private static Entity npc(Entity self) {
        Entity best = null;
        int range = Style.size("npc_range");
        for (Entity e : self.level().getEntities(self, self.getBoundingBox().inflate(range, 2, range)))
            if (e instanceof LivingEntity && !label(e) && e.distanceTo(self) > 1 && (best == null || e.distanceTo(self) < best.distanceTo(self))
                    && !self.level().getEntities(e, e.getBoundingBox().inflate(0.6, 3, 0.6), Scene::clicks).isEmpty()) best = e;
        return best;
    }

    private static boolean clicks(Entity e) {
        return label(e) && e.hasCustomName() && e.getCustomName().getString().contains("CLICK");
    }

    private static float toNpc() {
        Vec3 d = npc.position().subtract(Minecraft.getInstance().player.position());
        return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    public static boolean walls() { return Style.size("camera_walls") == 1; }

    public static double height() { return Style.size("camera_height") / 10.0 - 0.25; }

    public static void again() { chosen = false; }

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        if (before != null || mc.player == null || Style.size("camera") == 0) return;
        culled = mc.smartCull;
        before = mc.options.getCameraType();
        chosen = false;
        dragYaw = dragPitch = 0f;
        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
    }

    public static void hideHud() {
        if (hid || Style.size("hide_hud") == 0 || Compat.hudHidden()) return;
        hid = true;
        Compat.hideHud(true);
    }

    public static void close() {
        if (before != null) {
            Minecraft.getInstance().options.setCameraType(before);
            Minecraft.getInstance().smartCull = culled;
        }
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
        Minecraft.getInstance().smartCull = culled && walls();
        if (!chosen) {
            choose(self, front + Style.size("camera_turn"), zoom);
            chosen = true;
        }
    }

    public static float back(float free) {
        covered = free < distance() - 0.1f;
        return walls() ? free : distance();
    }

    public static void placed(Vec3 at) {
        camera = at;
    }

    public static float near(float usual) {
        if (!on() || !chosen || walls() || !covered) return usual;
        double depth = camera.distanceTo(eye) * Math.cos(Math.toRadians(turn));
        return (float) Math.max(usual, depth - Style.size("camera_keep") / 10.0);
    }

    private static void choose(Entity self, float front, Zoom zoom) {
        float base = Style.size("camera_pitch");
        yaw = front;
        pitch = base;
        if (npc != null) {
            pitch = Style.size("npc_pitch");
            float line = toNpc() + 180f, side = Style.size("npc_side"), one = line + side, two = line - side;
            other = false;
            yaw = score(self, one, pitch, room(zoom, one, pitch)) >= score(self, two, pitch, room(zoom, two, pitch)) ? one : two;
            other = yaw == two;
            return;
        }
        if (Style.size("camera_free") == 0) return;
        double best = Double.NEGATIVE_INFINITY;
        for (int tilt : TILTS) {
            for (int k = 0; k < SIDES; k++) {
                int side = (k + 1) / 2 * (k % 2 == 0 ? 1 : -1);
                float y = front + side * 360f / SIDES, p = Math.min(80f, base + tilt);
                float far = room(zoom, y, p);
                double score = score(self, y, p, far) - Math.abs(side) * 1.2 - tilt * 0.5;
                if (score > best) {
                    best = score;
                    yaw = y;
                    pitch = p;
                }
            }
        }
    }

    private static float room(Zoom zoom, float y, float p) {
        return zoom.at(orbitYaw(y, p), orbitPitch(p));
    }

    private static double score(Entity self, float y, float p, float far) {
        double room = Math.min(1, far / distance());
        if (far < 1.4f) return -200 + far * 10;
        Vec3 from = eye.subtract(way(orbitYaw(y, p), orbitPitch(p)).scale(far));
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
        if (!on() || !chosen) return false;
        Entity self = Minecraft.getInstance().player;
        if (e == null || self == null || e == self || e == self.getVehicle()) return false;
        int mode = Style.size("hide_others");
        boolean label = label(e);
        if (npc != null && mode != 2 && (e == npc || label && Style.size("hide_names") == 0
                && npc.getBoundingBox().inflate(0.6, 3, 0.6).intersects(e.getBoundingBox()))) return false;
        if (mode == 2 || label && Style.size("hide_names") == 1) return true;
        if (mode == 0) return false;
        if (!label) return blocks(e, self, 0.9);
        if (blocks(e, self, 1.3)) return true;
        for (Entity of : self.level().getEntities(e, e.getBoundingBox().inflate(0.6, 3, 0.6)))
            if (of != self && !label(of) && blocks(of, self, 0.9)) return true;
        return false;
    }

    private static boolean label(Entity e) {
        return e instanceof Display.TextDisplay || e instanceof ArmorStand && e.isInvisible() && e.hasCustomName();
    }

    private static boolean blocks(Entity e, Entity self, double reach) {
        double wide = e.getBbWidth() / 2;
        if (e.position().subtract(self.position()).horizontalDistance() < 0.9 + wide) return true;
        Vec3 at = e.position().add(0, e.getBbHeight() / 2, 0), line = eye.subtract(camera);
        double length = Math.max(0.1, line.length()), along = at.subtract(camera).dot(line) / length;
        return along > -1 && along < length
                && at.subtract(camera.add(line.scale(along / length))).horizontalDistance() < reach + wide;
    }

    public static boolean names() {
        return on() && hid && Style.size("hide_names") == 0;
    }

    public static void pose(Entity e, EntityRenderState state) {
        if (!on()) return;
        if (Style.size("hide_names") == 1) {
            state.nameTag = null;
            state.scoreText = null;
        }
        if (e == Minecraft.getInstance().player && Style.size("hide_names") == 0 && Style.size("own_name") == 1) {
            state.nameTag = e.getDisplayName();
            state.nameTagAttachment = e.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, e.getYRot());
        }
        if (e == Minecraft.getInstance().player && chosen && Style.size("turn_player") == 1
                && state instanceof LivingEntityRenderState body) {
            float side = Style.size("player_turn"), head = Math.clamp(side, -50f, 50f);
            body.bodyRot = npc != null ? toNpc() + (other ? 1 : -1) * Style.size("npc_turn") : yaw + 180f + side;
            body.yRot = npc != null ? 0f : -head;
            body.xRot = 0f;
        }
    }
}
