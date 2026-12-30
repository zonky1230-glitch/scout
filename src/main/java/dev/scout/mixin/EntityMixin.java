package dev.scout.mixin;

import dev.scout.Scout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.entity.Entity;
import net.minecraft.client.MinecraftClient;

@Mixin(Entity.class)
public class EntityMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void scout$look(double dx, double dy, CallbackInfo ci) {
        if (Scout.freecam.active() && (Object) this == MinecraftClient.getInstance().player) {
            Scout.freecam.look(dx, dy);
            ci.cancel();
        }
    }
}
