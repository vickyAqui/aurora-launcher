package com.aurorasounds.client;

import java.security.MessageDigest;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.event.EventNetworkChannel;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Cliente dos sons da Aurora.
 *
 * Recebe os .ogg da host pelo canal aurora_mortis:sounds, guarda somente em
 * memoria e toca direto no OpenAL. Nao cria arquivo, nao mexe em sounds.json,
 * nao usa resource pack e nao registra sound event.
 */
@Mod(AuroraSoundsClient.MODID)
public final class AuroraSoundsClient {
    public static final String MODID = "aurora_sounds_client";
    public static final Logger LOGGER = LogManager.getLogger("AuroraSoundsClient");

    private static final ResourceLocation CHANNEL_NAME =
            new ResourceLocation("aurora_mortis", "sounds");
    private static final EventNetworkChannel CHANNEL = NetworkRegistry.ChannelBuilder
            .named(CHANNEL_NAME)
            .networkProtocolVersion(() -> "1")
            // A host e Bukkit/Arclight: ela envia plugin messages brute, sem
            // anunciar este canal no handshake do Forge. Aceitar qualquer
            // versao (inclusive ausente) evita "mismatched mod list".
            .clientAcceptedVersions(version -> true)
            .serverAcceptedVersions(version -> true)
            .eventNetworkChannel();

    private static final Map<String, String> EXPECTED_SHA1 = new ConcurrentHashMap<>();
    private static final Map<String, Pending> PENDING = new ConcurrentHashMap<>();
    private static final Map<String, byte[]> AUDIO = new ConcurrentHashMap<>();

    public AuroraSoundsClient() {
        FMLJavaModLoadingContext.get().getModEventBus().addListener(this::clientSetup);
        CHANNEL.addListener((NetworkEvent.ClientCustomPayloadEvent event) ->
                event.getSource().get().enqueueWork(() -> handle(event.getPayload())));
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.addListener((RenderGuiEvent.Post event) -> ScoreboardHud.render(event));
    }

    private void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(AudioPlayer::init);
        LOGGER.info("Aurora Sounds Client ativo: {} (somente em memoria)", CHANNEL_NAME);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) AudioPlayer.tick();
    }

    @SubscribeEvent
    public void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        AUDIO.clear();
        PENDING.clear();
        EXPECTED_SHA1.clear();
        AudioPlayer.stopAll();
    }

    private static void handle(FriendlyByteBuf buf) {
        if (buf == null || !buf.isReadable()) return;
        int type = buf.readUnsignedByte();
        try {
            switch (type) {
                case 0 -> readManifest(buf);
                case 1 -> readChunk(buf);
                case 2 -> {
                    String id = readId(buf);
                    byte[] ogg = AUDIO.get(id);
                    if (ogg == null) {
                        LOGGER.warn("Som {} nao esta na memoria do cliente.", id);
                    } else {
                        AudioPlayer.play(id, ogg);
                    }
                }
                case 3 -> AudioPlayer.stop(readId(buf));
                case 4 -> {
                    String id = readId(buf);
                    AudioPlayer.stop(id);
                    AUDIO.remove(id);
                    EXPECTED_SHA1.remove(id);
                    PENDING.remove(id);
                }
                default -> LOGGER.warn("Pacote AuroraSounds desconhecido: {}", type);
            }
        } catch (Exception e) {
            LOGGER.warn("Falha ao processar pacote AuroraSounds: {}", e.getMessage());
        }
    }

    private static void readManifest(FriendlyByteBuf buf) {
        int count = buf.readInt();
        AUDIO.clear();
        PENDING.clear();
        EXPECTED_SHA1.clear();
        AudioPlayer.stopAll();
        for (int i = 0; i < count; i++) {
            String id = readId(buf);
            buf.readInt(); // tamanho; o SHA-1 ja garante a integridade
            EXPECTED_SHA1.put(id, buf.readUtf());
            PENDING.put(id, new Pending());
        }
        LOGGER.info("Manifesto AuroraSounds recebido com {} som(s).", count);
    }

    private static void readChunk(FriendlyByteBuf buf) {
        String id = readId(buf);
        int index = buf.readInt();
        int total = buf.readInt();
        int length = buf.readInt();

        Pending pending = PENDING.get(id);
        if (pending == null) {
            pending = new Pending();
            PENDING.put(id, pending);
        }
        if (pending.chunks == null || pending.chunks.length != total) {
            pending.chunks = new byte[total][];
        }
        if (index < 0 || index >= total || pending.chunks[index] != null) return;
        byte[] chunk = new byte[length];
        buf.readBytes(chunk);
        pending.chunks[index] = chunk;

        for (byte[] part : pending.chunks) {
            if (part == null) return;
        }

        int size = 0;
        for (byte[] part : pending.chunks) size += part.length;
        byte[] ogg = new byte[size];
        int offset = 0;
        for (byte[] part : pending.chunks) {
            System.arraycopy(part, 0, ogg, offset, part.length);
            offset += part.length;
        }

        String expected = EXPECTED_SHA1.get(id);
        if (expected != null && !sha1(ogg).equalsIgnoreCase(expected)) {
            LOGGER.warn("SHA-1 divergente do som {}. Descartando.", id);
            PENDING.remove(id);
            return;
        }

        AUDIO.put(id, ogg);
        PENDING.remove(id);
        LOGGER.info("Som {} recebido em memoria ({} bytes).", id, ogg.length);
    }

    /** Usado pelo mixin de /playsound e pelo handler de PLAY. */
    public static byte[] audioFor(String id) {
        return AUDIO.get(id);
    }

    private static String readId(FriendlyByteBuf buf) {
        String id = buf.readUtf();
        return id.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]", "");
    }

    private static String sha1(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1").digest(bytes);
            StringBuilder result = new StringBuilder();
            for (byte value : digest) result.append(String.format("%02x", value));
            return result.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static final class Pending {
        private byte[][] chunks;
    }
}
