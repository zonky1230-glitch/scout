package dev.lumen.mixin;

import dev.lumen.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private boolean thirdPerson;
    @Shadow protected abstract void setPos(double x, double y, double z);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update", at = @At("TAIL"))
    private void lumen$camera(World area, Entity focused, boolean third, boolean inverse, float tickDelta, CallbackInfo ci) {
        CameraControl cam = Lumen.camera;
        if (!cam.active()) return;
        cam.frame(tickDelta);
        setRotation(cam.yaw(), cam.pitch());
        setPos(cam.pos().x, cam.pos().y, cam.pos().z);
        thirdPerson = true;
    }
}
