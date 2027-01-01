package dev.lumen.mixin;

import dev.lumen.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;

@Mixin(Entity.class)
public class EntityMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void lumen$look(double dx, double dy, CallbackInfo ci) {
        if (Lumen.camera.active() && (Object) this == MinecraftClient.getInstance().player) {
            Lumen.camera.look(dx, dy);
            ci.cancel();
        }
    }
}
