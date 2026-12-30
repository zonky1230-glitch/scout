package dev.scout.mixin;

import dev.scout.Scout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.Mouse;
import net.minecraft.client.MinecraftClient;

@Mixin(Mouse.class)
public class MouseMixin {
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void scout$scroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (Scout.freecam.active() && MinecraftClient.getInstance().currentScreen == null) {
            Scout.freecam.scroll(vertical);
            ci.cancel();
        }
    }
}
