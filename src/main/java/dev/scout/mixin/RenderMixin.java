package dev.scout.mixin;

import dev.scout.WorldDraw;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugRenderer.class)
public class RenderMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void scout$render(Frustum frustum, double x, double y, double z, float tickDelta, CallbackInfo ci) {
        WorldDraw.draw();
    }
}
