package dev.scout.mixin;

import dev.scout.Scout;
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
    private void scout$freecam(World area, Entity focused, boolean third, boolean inverse, float tickDelta, CallbackInfo ci) {
        if (!Scout.freecam.active()) return;
        Scout.freecam.move();
        setRotation(Scout.freecam.yaw, Scout.freecam.pitch);
        setPos(Scout.freecam.pos.x, Scout.freecam.pos.y, Scout.freecam.pos.z);
        thirdPerson = true; // draw your own body
    }
}
