package com.aurorastudios.vicky.guard;

import com.aurorastudios.vicky.AuroraVicky;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.function.Supplier;

/** Canal ponta a ponta launcher <-> servidor para o Aurora Core guard. */
public final class LauncherGuardNetwork {
    private static final Logger LOGGER = LogManager.getLogger("AuroraCore");
    private static final String VERSION = "1";
    private static SimpleChannel channel;

    private LauncherGuardNetwork() {
    }

    public static void init() {
        channel = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(AuroraVicky.MOD_ID, "core_guard"),
                () -> VERSION,
                // Aceita se a versão bater OU se o outro lado não tiver o canal.
                // Sem isso, o login pode falhar com "missing required channel" quando
                // o servidor/cliente ainda não está com o guard carregado.
                remote -> VERSION.equals(remote) || NetworkRegistry.ABSENT.equals(remote) || NetworkRegistry.ACCEPTVANILLA.equals(remote),
                remote -> VERSION.equals(remote) || NetworkRegistry.ABSENT.equals(remote) || NetworkRegistry.ACCEPTVANILLA.equals(remote)
        );
        channel.messageBuilder(TokenReply.class, 0)
                .encoder(TokenReply::encode)
                .decoder(TokenReply::decode)
                .consumerMainThread(TokenReply::handle)
                .add();
        channel.messageBuilder(RequestToken.class, 1)
                .encoder(RequestToken::encode)
                .decoder(RequestToken::decode)
                .consumerMainThread(RequestToken::handle)
                .add();
    }
    public static void requestFrom(ServerPlayer player) {
        try {
            channel.send(PacketDistributor.PLAYER.with(() -> player), new RequestToken());
        } catch (Throwable t) {
            LOGGER.warn("[aurora-core] falha ao pedir token ao jogador: {}", t.toString());
        }
    }

    public static void sendToServer(String token, long ts, String uuid) {
        try {
            channel.sendToServer(new TokenReply(token, ts, uuid));
        } catch (Throwable t) {
            LOGGER.warn("[aurora-core] falha ao enviar token ao servidor: {}", t.toString());
        }
    }

    /** S -> C: servidor pede prova do launcher. */
    public static final class RequestToken {
        public RequestToken() {
        }

        public static void encode(RequestToken pkt, FriendlyByteBuf buf) {
            // vazio
        }

        public static RequestToken decode(FriendlyByteBuf buf) {
            return new RequestToken();
        }

        public static void handle(RequestToken pkt, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context context = ctx.get();
            context.setPacketHandled(true);
            context.enqueueWork(LauncherGuardClient::handleRequest);
        }
    }

    /** C -> S: cliente responde com o token injetado pelo launcher. */
    public static final class TokenReply {
        private final String token;
        private final long ts;
        private final String uuid;

        public TokenReply(String token, long ts, String uuid) {
            this.token = token == null ? "" : token;
            this.ts = ts;
            this.uuid = uuid == null ? "" : uuid;
        }

        public static void encode(TokenReply pkt, FriendlyByteBuf buf) {
            buf.m_130070_(pkt.token);
            buf.writeLong(pkt.ts);
            buf.m_130070_(pkt.uuid);
        }

        public static TokenReply decode(FriendlyByteBuf buf) {
            String token = buf.m_130277_();
            long ts = buf.readLong();
            String uuid = buf.m_130277_();
            return new TokenReply(token, ts, uuid);
        }

        public static void handle(TokenReply pkt, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context context = ctx.get();
            context.setPacketHandled(true);
            ServerPlayer sender = context.getSender();
            if (sender == null) return;
            context.enqueueWork(() -> LauncherGuardServer.handleReply(sender, pkt.token, pkt.ts, pkt.uuid));
        }
    }
}
