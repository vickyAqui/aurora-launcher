package com.aurorasounds.client;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.openal.AL10;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.MemoryUtil;

/** Toca os OGG recebidos direto no OpenAL, sem SoundManager e sem resource pack. */
public final class AudioPlayer {
    private static final Map<String, Track> TRACKS = new ConcurrentHashMap<>();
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
        if (!ready || Minecraft.getInstance() == null) return;
        Minecraft.getInstance().execute(() -> {
            stop(id);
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
                AL10.alSourcef(source, AL10.AL_GAIN, safeVolume * volume());
                AL10.alSourcef(source, AL10.AL_PITCH, safePitch);
                AL10.alSourcePlay(source);
                TRACKS.put(id, new Track(source, buffer, safeVolume, safePitch));
                AuroraSoundsClient.LOGGER.info("Tocando {} via {}, volume {}, pitch {}.",
                        id, "OpenAL", safeVolume, safePitch);
            } catch (Exception e) {
                AuroraSoundsClient.LOGGER.warn("Falha ao tocar {}: {}", id, e.getMessage());
            } finally {
                MemoryUtil.memFree(channels);
                MemoryUtil.memFree(rate);
                if (decoded != null) MemoryUtil.memFree(decoded);
            }
        });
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
    }

    static void stopAll() {
        for (String id : TRACKS.keySet().toArray(new String[0])) stop(id);
    }

    static void tick() {
        if (!ready || TRACKS.isEmpty() || Minecraft.getInstance() == null) return;
        float volume = volume();
        for (Map.Entry<String, Track> entry : TRACKS.entrySet()) {
            Track track = entry.getValue();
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

    private record Track(int source, int buffer, float gain, float pitch) {
    }
}
