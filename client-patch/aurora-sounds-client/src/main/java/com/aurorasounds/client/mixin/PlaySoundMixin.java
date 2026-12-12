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
 *
 * <p>O script do servidor aurora_dominio_musica.js usa um prefixo reservado,
 * {@code dominio_musica_}, para controlar a faixa em loop do Domínio de
 * Realidade pelo mesmo canal de pacotes, sem protocolo novo:
 *
 * <ul>
 *   <li>{@code dominio_musica_tocar_<id>} — toca {@code <id>} em loop, como
 *       faixa de domínio (volume vem no pacote);</li>
 *   <li>{@code dominio_musica_pausar} / {@code dominio_musica_continuar} —
 *       pausa/retoma a faixa de domínio da mesma posição;</li>
 *   <li>{@code dominio_musica_parar} — encerra a faixa de domínio;</li>
 *   <li>{@code dominio_musica_volume<0-100>} — ajusta o volume da faixa.</li>
 * </ul>
 *
 * <p>Sem o prefixo, o comportamento antigo continua para os demais sons.
 * Como reserva (quando o servidor não reconhece o ID codificado), um
 * {@code /playsound aurora_mortis:dominio_...} toca em loop, um segundo
 * {@code /playsound} da mesma faixa pausada retoma em vez de reiniciar, um
 * segundo enquanto ela toca só ajusta o volume, e {@code /stopsound} de uma
 * faixa em loop apenas pausa.
 */
@Mixin(ClientPacketListener.class)
public abstract class PlaySoundMixin {

    private static final String DOMAIN_PREFIX = "dominio_musica_";
    private static final String DOMAIN_PLAY_PREFIX = "dominio_musica_tocar_";
    private static final String DOMAIN_VOLUME_PREFIX = "dominio_musica_volume";

    @Inject(method = "handleSoundEvent", at = @At("HEAD"), cancellable = true)
    private void auroraSounds$handlePlaySound(ClientboundSoundPacket packet, CallbackInfo ci) {
        ResourceLocation location = packet.getSound().value().getLocation();
        if (!"aurora_mortis".equals(location.getNamespace())) return;

        ci.cancel();
        String id = normalize(location.getPath());

        if (id.startsWith(DOMAIN_PLAY_PREFIX)) {
            String trackId = id.substring(DOMAIN_PLAY_PREFIX.length());
            byte[] ogg = AuroraSoundsClient.audioFor(trackId);
            if (ogg == null) {
                AuroraSoundsClient.LOGGER.warn("Som {} recebido via /playsound mas ausente na memoria.", trackId);
            } else {
                AudioPlayer.playDomainLoop(trackId, ogg, packet.getVolume(), packet.getPitch());
            }
            return;
        }
        if (id.equals(DOMAIN_PREFIX + "pausar")) {
            AudioPlayer.pauseDomain();
            return;
        }
        if (id.equals(DOMAIN_PREFIX + "continuar")) {
            AudioPlayer.resumeDomain();
            return;
        }
        if (id.equals(DOMAIN_PREFIX + "parar")) {
            AudioPlayer.stopDomain();
            return;
        }
        if (id.startsWith(DOMAIN_VOLUME_PREFIX)) {
            AudioPlayer.setDomainVolume(parseVolumePercent(id.substring(DOMAIN_VOLUME_PREFIX.length())));
            return;
        }

        // Faixa de dominio pausada: um novo /playsound retoma, nao reinicia.
        if (AudioPlayer.isPaused(id)) {
            AudioPlayer.resume(id);
            return;
        }
        // Faixa ja tocando em loop: um novo /playsound so ajusta o volume.
        if (AudioPlayer.isLooping(id)) {
            AudioPlayer.setGain(id, packet.getVolume());
            return;
        }

        byte[] ogg = AuroraSoundsClient.audioFor(id);
        if (ogg == null) {
            AuroraSoundsClient.LOGGER.warn("Som {} recebido via /playsound mas ausente na memoria.", id);
            return;
        }
        // Reserva: servidor sem o ID codificado acima manda a faixa crua.
        if (id.startsWith("dominio_")) {
            AudioPlayer.playDomainLoop(id, ogg, packet.getVolume(), packet.getPitch());
        } else {
            AudioPlayer.play(id, ogg, packet.getVolume(), packet.getPitch());
        }
    }

    @Inject(method = "handleStopSoundEvent", at = @At("HEAD"), cancellable = true)
    private void auroraSounds$handleStopSound(ClientboundStopSoundPacket packet, CallbackInfo ci) {
        ResourceLocation location = packet.getName();
        if (location == null || !"aurora_mortis".equals(location.getNamespace())) return;
        ci.cancel();
        String id = normalize(location.getPath());
        // Faixa de dominio em loop e paravel: /stopsound pausa, nao apaga.
        if (AudioPlayer.isLooping(id)) {
            AudioPlayer.pause(id);
        } else {
            AudioPlayer.stop(id);
        }
    }

    private static float parseVolumePercent(String raw) {
        try {
            int percent = Integer.parseInt(raw.trim());
            percent = Math.max(0, Math.min(100, percent));
            return percent / 100.0f;
        } catch (NumberFormatException e) {
            AuroraSoundsClient.LOGGER.warn("Volume de dominio invalido: {}", raw);
            return 1.0f;
        }
    }

    private static String normalize(String raw) {
        return raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
    }
}
