package com.aurorasounds.client;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.openal.AL10;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.MemoryUtil;

/**
 * Toca os OGG recebidos direto no OpenAL, sem SoundManager e sem resource pack.
 *
 * <p>Além do toque único de sempre, sabe tocar em loop a faixa do Domínio de
 * Realidade e pausar/retomar essa faixa sem reiniciar do começo — é o que o
 * servidor usa para a música controlável por comando de chat
 * ({@code /realidademusica pausar|continuar|parar|volume}). A faixa de
 * domínio em loop é no máximo uma por cliente: quando outra começa, a
 * anterior é substituída.
 */
public final class AudioPlayer {
    private static final Map<String, Track> TRACKS = new ConcurrentHashMap<>();
    private static volatile String domainTrackId;
    private static boolean ready;

    private AudioPlayer() {
    }

    static void init() {
        ready = true;
    }

    static void play(String id, byte[] ogg) {
        play(id, ogg, 1.0f, 1.0f);
    }

    public static void play(String id, byte[] ogg, float volume, float pitch) {
        playInternal(id, ogg, volume, pitch, false, false);
    }

    /** Toca a faixa de domínio em loop até ser parada ou pausada de vez. */
    public static void playDomainLoop(String id, byte[] ogg, float volume, float pitch) {
        playInternal(id, ogg, volume, pitch, true, true);
    }

    /** Toca em loop sem virar a faixa de domínio (reserva para loops futuros). */
    public static void playLoop(String id, byte[] ogg, float volume, float pitch) {
        playInternal(id, ogg, volume, pitch, true, false);
    }

    private static void playInternal(String id, byte[] ogg, float volume, float pitch,
                                     boolean loop, boolean domain) {
        if (!ready || Minecraft.getInstance() == null) return;
        Minecraft.getInstance().execute(() -> {
            stop(id);
            startPlaying(id, ogg, volume, pitch, loop, domain);
        });
    }

    /**
     * Toca em loop um som que já existe num mod do pack, lendo o .ogg de
     * dentro do jar dele (assets/&lt;ns&gt;/sounds/&lt;path&gt;.ogg, ou o arquivo
     * que o sounds.json do mod apontar). Nenhum arquivo é enviado pela host:
     * os bytes já estão no cliente com o modpack.
     */
    public static void playDomainLoopFromMod(String fullId, String namespace, String soundPath,
                                             float volume, float pitch) {
        if (!ready || Minecraft.getInstance() == null) return;
        Minecraft.getInstance().execute(() -> {
            stop(fullId);
            byte[] ogg = readModSoundOgg(namespace, soundPath);
            if (ogg == null) {
                AuroraSoundsClient.LOGGER.warn("Sem .ogg mapeavel para {}, faixa de dominio nao tocada em loop.", fullId);
                return;
            }
            startPlaying(fullId, ogg, volume, pitch, true, true);
        });
    }

    /**
     * true se este som de mod tem .ogg legível (direto ou via sounds.json).
     * O mixin consulta antes de cancelar o pacote: sem .ogg, o SoundManager
     * vanilla toca o som uma vez, como sempre.
     */
    public static boolean canPlayModSoundLoop(String namespace, String soundPath) {
        if (!ready || Minecraft.getInstance() == null) return false;
        try {
            ResourceManager manager = Minecraft.getInstance().getResourceManager();
            if (manager.getResource(new ResourceLocation(namespace, "sounds/" + soundPath + ".ogg")).isPresent()) {
                return true;
            }
            String[] mapped = mappedSoundFile(manager, namespace, soundPath);
            if (mapped == null) return false;
            return manager.getResource(new ResourceLocation(mapped[0], "sounds/" + mapped[1] + ".ogg")).isPresent();
        } catch (Exception e) {
            return false;
        }
    }

    private static byte[] readModSoundOgg(String namespace, String soundPath) {
        if (Minecraft.getInstance() == null) return null;
        ResourceManager manager = Minecraft.getInstance().getResourceManager();
        byte[] direct = readResourceBytes(manager, namespace, "sounds/" + soundPath + ".ogg");
        if (direct != null) return direct;
        String[] mapped = mappedSoundFile(manager, namespace, soundPath);
        if (mapped == null) return null;
        return readResourceBytes(manager, mapped[0], "sounds/" + mapped[1] + ".ogg");
    }

    private static byte[] readResourceBytes(ResourceManager manager, String namespace, String path) {
        try {
            Optional<Resource> resource = manager.getResource(new ResourceLocation(namespace, path));
            if (resource.isEmpty()) return null;
            try (InputStream input = resource.get().open()) {
                return input.readAllBytes();
            }
        } catch (Exception e) {
            AuroraSoundsClient.LOGGER.warn("Falha ao ler {}/{}: {}", namespace, path, e.getMessage());
            return null;
        }
    }

    /**
     * Resolve o arquivo real de um evento pelo sounds.json do mod (há eventos
     * cujo arquivo tem outro nome, ex. criatividade5 -&gt; criatividade_5.ogg).
     * Devolve { namespace, arquivoSemExtensao } ou null.
     */
    private static String[] mappedSoundFile(ResourceManager manager, String namespace, String soundPath) {
        try {
            Optional<Resource> soundsJson = manager.getResource(new ResourceLocation(namespace, "sounds.json"));
            if (soundsJson.isEmpty()) return null;
            JsonObject root;
            try (InputStream input = soundsJson.get().open();
                 InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                root = JsonParser.parseReader(reader).getAsJsonObject();
            }
            if (!root.has(soundPath)) return null;
            JsonArray sounds = root.getAsJsonObject(soundPath).getAsJsonArray("sounds");
            if (sounds == null || sounds.size() == 0) return null;
            String name = sounds.get(0).getAsJsonObject().get("name").getAsString();
            int colon = name.indexOf(':');
            if (colon >= 0) {
                return new String[]{name.substring(0, colon), name.substring(colon + 1)};
            }
            return new String[]{namespace, name};
        } catch (Exception e) {
            AuroraSoundsClient.LOGGER.warn("Falha ao ler sounds.json de {}: {}", namespace, e.getMessage());
            return null;
        }
    }

    private static void startPlaying(String id, byte[] ogg, float volume, float pitch,
                                     boolean loop, boolean domain) {
            ShortBuffer decoded = null;
            IntBuffer channels = MemoryUtil.memAllocInt(1);
            IntBuffer rate = MemoryUtil.memAllocInt(1);
            try {
                decoded = STBVorbis.stb_vorbis_decode_memory(ByteBuffer.wrap(ogg), channels, rate);
                if (decoded == null) {
                    AuroraSoundsClient.LOGGER.warn("Nao foi possivel decodificar o OGG de {}.", id);
                    return;
                }

                int format = channels.get(0) == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16;
                int buffer = AL10.alGenBuffers();
                AL10.alBufferData(buffer, format, decoded, rate.get(0));

                int source = AL10.alGenSources();
                if (AL10.alGetError() != AL10.AL_NO_ERROR) {
                    AL10.alDeleteBuffers(buffer);
                    AuroraSoundsClient.LOGGER.warn("Sem fonte OpenAL livre para {}.", id);
                    return;
                }

                float safeVolume = Math.max(0.0f, Math.min(1.0f, volume));
                float safePitch = Math.max(0.5f, Math.min(2.0f, pitch));
                AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
                AL10.alSourcei(source, AL10.AL_LOOPING, loop ? AL10.AL_TRUE : AL10.AL_FALSE);
                AL10.alSourcef(source, AL10.AL_GAIN, safeVolume * volume());
                AL10.alSourcef(source, AL10.AL_PITCH, safePitch);
                AL10.alSourcePlay(source);
                TRACKS.put(id, new Track(source, buffer, safeVolume, safePitch, loop));
                if (domain) {
                    String previous = domainTrackId;
                    domainTrackId = id;
                    if (previous != null && !previous.equals(id)) stop(previous);
                }
                AuroraSoundsClient.LOGGER.info("Tocando {} via {}, volume {}, pitch {}, loop {}.",
                        id, "OpenAL", safeVolume, safePitch, loop);
            } catch (Exception e) {
                AuroraSoundsClient.LOGGER.warn("Falha ao tocar {}: {}", id, e.getMessage());
            } finally {
                MemoryUtil.memFree(channels);
                MemoryUtil.memFree(rate);
                if (decoded != null) MemoryUtil.memFree(decoded);
            }
    }

    public static void stop(String id) {
        Track track = TRACKS.remove(id);
        if (track == null) return;
        try {
            AL10.alSourceStop(track.source);
            AL10.alDeleteSources(track.source);
            AL10.alDeleteBuffers(track.buffer);
        } catch (Exception e) {
            AuroraSoundsClient.LOGGER.warn("Falha ao parar {}: {}", id, e.getMessage());
        }
        if (id.equals(domainTrackId)) domainTrackId = null;
    }

    static void stopAll() {
        for (String id : TRACKS.keySet().toArray(new String[0])) stop(id);
        domainTrackId = null;
    }

    /** Pausa sem apagar a faixa: continuar retoma da mesma posição. */
    public static void pause(String id) {
        Track track = TRACKS.get(id);
        if (track == null || track.paused) return;
        try {
            AL10.alSourcePause(track.source);
            track.paused = true;
        } catch (Exception e) {
            AuroraSoundsClient.LOGGER.warn("Falha ao pausar {}: {}", id, e.getMessage());
        }
    }

    /** Retoma uma faixa pausada da mesma posição em que parou. */
    public static void resume(String id) {
        Track track = TRACKS.get(id);
        if (track == null || !track.paused) return;
        try {
            AL10.alSourcePlay(track.source);
            track.paused = false;
        } catch (Exception e) {
            AuroraSoundsClient.LOGGER.warn("Falha ao continuar {}: {}", id, e.getMessage());
        }
    }

    /** Ajusta o ganho (0..1) de uma faixa em andamento, sem reiniciá-la. */
    public static void setGain(String id, float gain) {
        Track track = TRACKS.get(id);
        if (track == null) return;
        track.gain = Math.max(0.0f, Math.min(1.0f, gain));
        try {
            AL10.alSourcef(track.source, AL10.AL_GAIN, track.gain * volume());
        } catch (Exception e) {
            AuroraSoundsClient.LOGGER.warn("Falha ao ajustar volume de {}: {}", id, e.getMessage());
        }
    }

    public static void pauseDomain() {
        if (domainTrackId != null) pause(domainTrackId);
    }

    public static void resumeDomain() {
        if (domainTrackId != null) resume(domainTrackId);
    }

    /** Para de vez a faixa de domínio (não é pausa: apaga a fonte). */
    public static void stopDomain() {
        if (domainTrackId != null) stop(domainTrackId);
    }

    public static void setDomainVolume(float gain) {
        if (domainTrackId != null) setGain(domainTrackId, gain);
    }

    public static boolean isPaused(String id) {
        Track track = TRACKS.get(id);
        return track != null && track.paused;
    }

    /** true se a faixa existe e está em loop (faixa de domínio ou loop futuro). */
    public static boolean isLooping(String id) {
        Track track = TRACKS.get(id);
        return track != null && track.loop;
    }

    public static boolean isDomainPaused() {
        return domainTrackId != null && isPaused(domainTrackId);
    }

    static void tick() {
        if (!ready || TRACKS.isEmpty() || Minecraft.getInstance() == null) return;
        float volume = volume();
        for (Map.Entry<String, Track> entry : TRACKS.entrySet()) {
            Track track = entry.getValue();
            if (track.paused) continue;
            AL10.alSourcef(track.source, AL10.AL_GAIN, track.gain * volume);
            int state = AL10.alGetSourcei(track.source, AL10.AL_SOURCE_STATE);
            if (state == AL10.AL_STOPPED || state == AL10.AL_INITIAL) {
                stop(entry.getKey());
            }
        }
    }

    private static float volume() {
        try {
            return Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER);
        } catch (Exception e) {
            return 1.0f;
        }
    }

    private static final class Track {
        private final int source;
        private final int buffer;
        private volatile float gain;
        private final float pitch;
        private final boolean loop;
        private volatile boolean paused;

        private Track(int source, int buffer, float gain, float pitch, boolean loop) {
            this.source = source;
            this.buffer = buffer;
            this.gain = gain;
            this.pitch = pitch;
            this.loop = loop;
        }
    }
}
