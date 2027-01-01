package dev.lumen.mixin;

import dev.lumen.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;

@Mixin(ClientPlayNetworkHandler.class)
public class NetworkMixin {
    @Inject(method = "onChunkData", at = @At("TAIL"))
    private void lumen$chunk(ChunkDataS2CPacket packet, CallbackInfo ci) {
        Lumen.scanner.dirty(packet.getChunkX(), packet.getChunkZ());
    }

    @Inject(method = "onBlockUpdate", at = @At("TAIL"))
    private void lumen$block(BlockUpdateS2CPacket packet, CallbackInfo ci) {
        Lumen.scanner.dirty(packet.getPos().getX() >> 4, packet.getPos().getZ() >> 4);
    }

    @Inject(method = "onChunkDeltaUpdate", at = @At("TAIL"))
    private void lumen$blocks(ChunkDeltaUpdateS2CPacket packet, CallbackInfo ci) {
        packet.visitUpdates((pos, state) -> Lumen.scanner.dirty(pos.getX() >> 4, pos.getZ() >> 4));
    }
}
