package com.aurorastudios.vicky.reviveqte;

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

/**
 * Canal do QTE radial próprio do Aurora (skill check estilo DBD: agulha girando
 * em um círculo com zona verde). Não depende do mod QuickTime Events.
 */
public final class RadialQteNetwork {
    private static final Logger LOGGER = LogManager.getLogger("AuroraCore");
    private static final String VERSION = "1";
    private static SimpleChannel channel;

    private RadialQteNetwork() {
    }

    public static void init() {
        channel = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(AuroraVicky.MOD_ID, "revive_qte"),
                () -> VERSION,
                remote -> VERSION.equals(remote) || NetworkRegistry.ABSENT.equals(remote) || NetworkRegistry.ACCEPTVANILLA.equals(remote),
                remote -> VERSION.equals(remote) || NetworkRegistry.ABSENT.equals(remote) || NetworkRegistry.ACCEPTVANILLA.equals(remote)
        );
        channel.messageBuilder(Start.class, 0)
                .encoder(Start::encode)
                .decoder(Start::decode)
                .consumerMainThread(Start::handle)
                .add();
        channel.messageBuilder(Stop.class, 1)
                .encoder(Stop::encode)
                .decoder(Stop::decode)
                .consumerMainThread(Stop::handle)
                .add();
        channel.messageBuilder(Press.class, 2)
                .encoder(Press::encode)
                .decoder(Press::decode)
                .consumerMainThread(Press::handle)
                .add();
    }

    /** S -> C: inicia o QTE no cliente do helper. */
    public static void start(ServerPlayer player, int id, int keyCode, String keyLabel,
                             float zoneStart, float zoneSize, float speedDegPerSec, int durationTicks,
                             int stage, int totalStages) {
        try {
            channel.send(PacketDistributor.PLAYER.with(() -> player),
                    new Start(id, keyCode, keyLabel, zoneStart, zoneSize, speedDegPerSec,
                            durationTicks, stage, totalStages));
        } catch (Throwable t) {
            LOGGER.warn("[aurora-revive-qte] falha ao enviar início do QTE: {}", t.toString());
        }
    }

    /** S -> C: encerra/remove o overlay (sucesso, falha, timeout, desconexão). */
    public static void stop(ServerPlayer player) {
        try {
            channel.send(PacketDistributor.PLAYER.with(() -> player), new Stop());
        } catch (Throwable t) {
            LOGGER.warn("[aurora-revive-qte] falha ao enviar fim do QTE: {}", t.toString());
        }
    }

    /** C -> S: jogador acertou a zona. O servidor decide se o revive acontece. */
    public static void press(int id, float angle) {
        try {
            channel.sendToServer(new Press(id, angle));
        } catch (Throwable t) {
            LOGGER.warn("[aurora-revive-qte] falha ao enviar acerto do QTE: {}", t.toString());
        }
    }

    public static final class Start {
        final int id;
        final int keyCode;
        final String keyLabel;
        final float zoneStart;
        final float zoneSize;
        final float speedDegPerSec;
        final int durationTicks;
        final int stage;
        final int totalStages;

        Start(int id, int keyCode, String keyLabel, float zoneStart, float zoneSize,
              float speedDegPerSec, int durationTicks, int stage, int totalStages) {
            this.id = id;
            this.keyCode = keyCode;
            this.keyLabel = keyLabel;
            this.zoneStart = zoneStart;
            this.zoneSize = zoneSize;
            this.speedDegPerSec = speedDegPerSec;
            this.durationTicks = durationTicks;
            this.stage = stage;
            this.totalStages = totalStages;
        }

        static void encode(Start pkt, FriendlyByteBuf buf) {
            buf.writeInt(pkt.id);
            buf.writeInt(pkt.keyCode);
            buf.m_130070_(pkt.keyLabel);
            buf.writeFloat(pkt.zoneStart);
            buf.writeFloat(pkt.zoneSize);
            buf.writeFloat(pkt.speedDegPerSec);
            buf.writeInt(pkt.durationTicks);
            buf.writeInt(pkt.stage);
            buf.writeInt(pkt.totalStages);
        }

        static Start decode(FriendlyByteBuf buf) {
            return new Start(buf.readInt(), buf.readInt(), buf.m_130277_(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readInt(),
                    buf.readInt(), buf.readInt());
        }

        static void handle(Start pkt, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context context = ctx.get();
            context.setPacketHandled(true);
            context.enqueueWork(() -> RadialQteClient.onStart(pkt));
        }
    }

    public static final class Stop {
        static void encode(Stop pkt, FriendlyByteBuf buf) {
        }

        static Stop decode(FriendlyByteBuf buf) {
            return new Stop();
        }

        static void handle(Stop pkt, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context context = ctx.get();
            context.setPacketHandled(true);
            context.enqueueWork(RadialQteClient::onStop);
        }
    }

    public static final class Press {
        final int id;
        final float angle;

        Press(int id, float angle) {
            this.id = id;
            this.angle = angle;
        }

        static void encode(Press pkt, FriendlyByteBuf buf) {
            buf.writeInt(pkt.id);
            buf.writeFloat(pkt.angle);
        }

        static Press decode(FriendlyByteBuf buf) {
            return new Press(buf.readInt(), buf.readFloat());
        }

        static void handle(Press pkt, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context context = ctx.get();
            context.setPacketHandled(true);
            ServerPlayer sender = context.getSender();
            if (sender == null) return;
            context.enqueueWork(() -> com.aurorastudios.vicky.compat.ReviveQteBridge.onPress(sender, pkt.id, pkt.angle));
        }
    }
}
