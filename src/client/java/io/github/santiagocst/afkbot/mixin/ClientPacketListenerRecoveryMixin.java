package io.github.santiagocst.afkbot.mixin;

import io.github.santiagocst.afkbot.BotEngine;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerRecoveryMixin {
    @Inject(method = "handleMovePlayer", at = @At("TAIL"))
    private void afkbot$recordTeleport(ClientboundPlayerPositionPacket packet, CallbackInfo info) {
        BotEngine.recordPlayerTeleport();
    }
}
