package dev.scout.mixin;

import dev.scout.Scout;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.BlockBreakingProgressS2CPacket;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// TAIL injections run once, on the client thread.
@Mixin(ClientPlayNetworkHandler.class)
public class NetworkMixin {
    @Inject(method = "onBlockBreakingProgress", at = @At("TAIL"))
    private void scout$breaking(BlockBreakingProgressS2CPacket packet, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && packet.getEntityId() == client.player.getId()) return;
        BlockPos p = packet.getPos();
        Scout.detector.signal("breaking", p.getX(), p.getY(), p.getZ(), 6);
    }

    @Inject(method = "onPlaySound", at = @At("TAIL"))
    private void scout$sound(PlaySoundS2CPacket packet, CallbackInfo ci) {
        String id = packet.getSound().value().id().getPath();
        boolean container = id.startsWith("block.chest.") || id.startsWith("block.barrel.")
                || id.startsWith("block.ender_chest.") || id.startsWith("block.shulker_box.");
        boolean work = id.startsWith("block.")
                && (id.endsWith(".break") || id.endsWith(".place") || id.endsWith(".step") || id.endsWith(".hit"));
        boolean player = id.startsWith("entity.player.");
        if (!container && !work && !player) return;
        Scout.detector.signal("sound " + id, packet.getX(), packet.getY(), packet.getZ(), container ? 6 : 3);
    }

    @Inject(method = "onBlockUpdate", at = @At("TAIL"))
    private void scout$block(BlockUpdateS2CPacket packet, CallbackInfo ci) {
        if (!packet.getState().getFluidState().isEmpty()) return;
        BlockPos p = packet.getPos();
        Scout.detector.signal("block update", p.getX(), p.getY(), p.getZ(), 1);
    }

    @Inject(method = "onChunkDeltaUpdate", at = @At("TAIL"))
    private void scout$blocks(ChunkDeltaUpdateS2CPacket packet, CallbackInfo ci) {
        packet.visitUpdates((p, state) -> {
            if (state.getFluidState().isEmpty()) {
                Scout.detector.signal("block update", p.getX(), p.getY(), p.getZ(), 0.5);
            }
        });
    }
}
