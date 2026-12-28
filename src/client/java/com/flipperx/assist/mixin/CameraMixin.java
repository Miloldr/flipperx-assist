package com.flipperx.assist.mixin;

import com.flipperx.assist.ui.Scene;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private Entity entity;

    @Shadow private Vec3 position;

    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Shadow protected abstract void setPosition(Vec3 pos);

    @Shadow protected abstract void move(float zoom, float dy, float dx);

    @Shadow private float getMaxZoom(float distance) { throw new AssertionError(); }

    @Inject(method = "alignWithEntity", at = @At("TAIL"), require = 0)
    private void bzassist$summary(float partial, CallbackInfo ci) {
        if (!Scene.on() || entity == null) return;
        Vec3 eye = Scene.focus(entity, entity.getEyePosition(partial).add(0, Scene.height(), 0));
        setPosition(eye);
        Scene.frame(entity, eye, entity.getViewYRot(partial) + 180f, (yaw, pitch) -> {
            setRotation(yaw, pitch);
            return Scene.walls() ? getMaxZoom(Scene.distance()) : Scene.distance();
        });
        setRotation(Scene.orbitYaw(), Scene.orbitPitch());
        move(-Scene.back(getMaxZoom(Scene.distance())), 0f, 0f);
        Scene.placed(position);
        setRotation(Scene.yaw() - Scene.turn(), Scene.pitch());
    }

    @ModifyVariable(method = "setupPerspective", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private float bzassist$cut(float near) {
        return Scene.near(near);
    }
}
