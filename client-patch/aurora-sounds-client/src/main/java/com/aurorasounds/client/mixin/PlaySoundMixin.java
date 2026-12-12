package com.aurorasounds.client.mixin;

import java.util.Locale;

import com.aurorasounds.client.AudioPlayer;
import com.aurorasounds.client.AuroraSoundsClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Faz o /playsound vanilla funcionar para aurora_mortis:<id> sem SoundManager,
 * redirecionando o pacote para o player em memoria deste mod.
 */
@Mixin(ClientPacketListener.class)
public abstract class PlaySoundMixin {

    @Inject(method = "handleSoundEvent", at = @At("HEAD"), cancellable = true)
    private void auroraSounds$handlePlaySound(ClientboundSoundPacket packet, CallbackInfo ci) {
        ResourceLocation location = packet.getSound().value().getLocation();
        if (!"aurora_mortis".equals(location.getNamespace())) return;

        ci.cancel();
        String id = normalize(location.getPath());
        byte[] ogg = AuroraSoundsClient.audioFor(id);
        if (ogg == null) {
            AuroraSoundsClient.LOGGER.warn("Som {} recebido via /playsound mas ausente na memoria.", id);
            return;
        }
        AudioPlayer.play(id, ogg, packet.getVolume(), packet.getPitch());
    }

    @Inject(method = "handleStopSoundEvent", at = @At("HEAD"), cancellable = true)
    private void auroraSounds$handleStopSound(ClientboundStopSoundPacket packet, CallbackInfo ci) {
        ResourceLocation location = packet.getName();
        if (location == null || !"aurora_mortis".equals(location.getNamespace())) return;
        ci.cancel();
        AudioPlayer.stop(normalize(location.getPath()));
    }

    private static String normalize(String raw) {
        return raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
    }
}
