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
 * Faz o /playsound vanilla funcionar para aurora_mortis:&lt;id&gt; sem SoundManager,
 * redirecionando o pacote para o player em memoria deste mod.
 *
 * <p>O script do servidor aurora_dominio_musica.js controla a faixa em loop
 * do Dominio de Realidade pelo mesmo canal de pacotes, sem protocolo novo:
 *
 * <ul>
 *   <li>{@code dominio_musica_tocar/<ns>/<path>} — toca o som de mod
 *       {@code <ns>:<path>}, que ja existe no jar do mod, em loop, como faixa
 *       de dominio (volume vem no pacote). Se o mod nao tiver .ogg mapeavel
 *       para esse som, o pacote NAO e interceptado e o SoundManager vanilla
 *       toca o som uma vez, como sempre;</li>
 *   <li>{@code dominio_musica_pausar} / {@code dominio_musica_continuar} —
 *       pausa/retoma a faixa de dominio da mesma posicao;</li>
 *   <li>{@code dominio_musica_parar} — encerra a faixa de dominio;</li>
 *   <li>{@code dominio_musica_volume<0-100>} — ajusta o volume da faixa.</li>
 * </ul>
 *
 * <p>Fora o prefixo reservado, sons de outros mods passam pelo SoundManager
 * vanilla sem interceptacao — exceto um novo {@code /playsound} da propria
 * faixa de dominio (pausada: retoma; tocando: so ajusta o volume) e um
 * {@code /stopsound} dela (pausa em vez de apagar). Os sons antigos do
 * painel (namespace aurora_mortis, bytes em memoria) seguem como antes.
 */
@Mixin(ClientPacketListener.class)
public abstract class PlaySoundMixin {

    private static final String DOMAIN_PREFIX = "dominio_musica_";
    private static final String DOMAIN_PLAY_PREFIX = "dominio_musica_tocar_";
    private static final String DOMAIN_PLAY_MOD_PREFIX = "dominio_musica_tocar/";
    private static final String DOMAIN_VOLUME_PREFIX = "dominio_musica_volume";

    @Inject(method = "handleSoundEvent", at = @At("HEAD"), cancellable = true)
    private void auroraSounds$handlePlaySound(ClientboundSoundPacket packet, CallbackInfo ci) {
        ResourceLocation location = packet.getSound().value().getLocation();
        String namespace = location.getNamespace();
        String rawPath = location.getPath();

        // Faixa de dominio que e um som de mod ja existente no pack.
        if ("aurora_mortis".equals(namespace) && rawPath.startsWith(DOMAIN_PLAY_MOD_PREFIX)) {
            String rest = rawPath.substring(DOMAIN_PLAY_MOD_PREFIX.length());
            int slash = rest.indexOf('/');
            if (slash <= 0 || slash == rest.length() - 1) {
                ci.cancel();
                AuroraSoundsClient.LOGGER.warn("Faixa de dominio invalida: {}", rawPath);
                return;
            }
            String soundNamespace = rest.substring(0, slash);
            String soundPath = rest.substring(slash + 1);
            if (AudioPlayer.canPlayModSoundLoop(soundNamespace, soundPath)) {
                ci.cancel();
                AudioPlayer.playDomainLoopFromMod(soundNamespace + ":" + soundPath,
                        soundNamespace, soundPath, packet.getVolume(), packet.getPitch());
            }
            // Sem .ogg mapeavel neste mod: deixa o vanilla tocar uma vez.
            return;
        }

        if ("aurora_mortis".equals(namespace)) {
            ci.cancel();
            handleAuroraSound(packet, normalize(rawPath));
            return;
        }

        // Sons de outros mods: so intercepta a propria faixa de dominio.
        String fullId = namespace + ":" + rawPath;
        if (AudioPlayer.isPaused(fullId)) {
            ci.cancel();
            AudioPlayer.resume(fullId);
        } else if (AudioPlayer.isLooping(fullId)) {
            ci.cancel();
            AudioPlayer.setGain(fullId, packet.getVolume());
        }
        // Resto: vanilla toca normalmente, sem interceptacao.
    }

    /** Sons do namespace aurora_mortis (painel) e o controle codificado antigo. */
    private void handleAuroraSound(ClientboundSoundPacket packet, String id) {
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
        if (location == null) return;
        String namespace = location.getNamespace();
        String rawPath = location.getPath();
        String fullId = namespace + ":" + rawPath;

        // Faixa de dominio em loop e paravel: /stopsound pausa, nao apaga.
        if (AudioPlayer.isLooping(fullId)) {
            ci.cancel();
            AudioPlayer.pause(fullId);
            return;
        }
        if (!"aurora_mortis".equals(namespace)) return; // vanilla para sons de mods

        ci.cancel();
        String id = normalize(rawPath);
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
