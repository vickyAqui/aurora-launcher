package com.aurorastudios.books.network;

import com.aurorastudios.books.AuroraBooks;
import com.aurorastudios.books.client.BookImageCache;
import com.aurorastudios.books.server.BookImageStore;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public final class BookImagePackets {
    private static final String PROTOCOL = "1";
    private static final int MAX_IMAGE_BYTES = 256 * 1024;
    private static final Pattern ID_PATTERN = Pattern.compile("[0-9a-f]{32}");
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(AuroraBooks.MOD_ID, "main"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals
    );
    private static int nextId;

    private BookImagePackets() {}

    public static void register() {
        CHANNEL.messageBuilder(GalleryRequestC2S.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> {})
                .decoder(buffer -> new GalleryRequestC2S())
                .consumerMainThread(GalleryRequestC2S::handle)
                .add();
        CHANNEL.messageBuilder(UploadImageC2S.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(UploadImageC2S::encode)
                .decoder(UploadImageC2S::decode)
                .consumerMainThread(UploadImageC2S::handle)
                .add();
        CHANNEL.messageBuilder(ImageRequestC2S.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ImageRequestC2S::encode)
                .decoder(ImageRequestC2S::decode)
                .consumerMainThread(ImageRequestC2S::handle)
                .add();
        CHANNEL.messageBuilder(GalleryS2C.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(GalleryS2C::encode)
                .decoder(GalleryS2C::decode)
                .consumerMainThread(GalleryS2C::handle)
                .add();
        CHANNEL.messageBuilder(ImageS2C.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ImageS2C::encode)
                .decoder(ImageS2C::decode)
                .consumerMainThread(ImageS2C::handle)
                .add();
        CHANNEL.messageBuilder(ImageStoredS2C.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ImageStoredS2C::encode)
                .decoder(ImageStoredS2C::decode)
                .consumerMainThread(ImageStoredS2C::handle)
                .add();
        CHANNEL.messageBuilder(UploadRejectedS2C.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(UploadRejectedS2C::encode)
                .decoder(UploadRejectedS2C::decode)
                .consumerMainThread(UploadRejectedS2C::handle)
                .add();
    }

    public record GalleryRequestC2S() {
        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            ServerPlayer player = context.getSender();
            if (player != null) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                        new GalleryS2C(BookImageStore.list()));
            }
            context.setPacketHandled(true);
        }
    }

    public record UploadImageC2S(String name, byte[] png) {
        private static void encode(UploadImageC2S message, FriendlyByteBuf buffer) {
            buffer.writeUtf(message.name, 64);
            buffer.writeByteArray(message.png);
        }

        private static UploadImageC2S decode(FriendlyByteBuf buffer) {
            String name = buffer.readUtf(64);
            byte[] png = buffer.readByteArray(MAX_IMAGE_BYTES);
            return new UploadImageC2S(name, png);
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            ServerPlayer player = context.getSender();
            if (player != null) {
                BookImageStore.store(player, name, png).ifPresentOrElse(
                        image -> CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                                new ImageStoredS2C(image.id(), image.name(), image.png())),
                        () -> CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                                new UploadRejectedS2C("Falha no upload: PNG invalida, limite 256 KiB / 256x256, galeria cheia ou envio muito rapido."))
                );
            }
            context.setPacketHandled(true);
        }
    }

    public record ImageRequestC2S(String id) {
        private static void encode(ImageRequestC2S message, FriendlyByteBuf buffer) {
            buffer.writeUtf(message.id, 32);
        }

        private static ImageRequestC2S decode(FriendlyByteBuf buffer) {
            return new ImageRequestC2S(buffer.readUtf(32));
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            ServerPlayer player = context.getSender();
            if (player != null && ID_PATTERN.matcher(id).matches()) {
                BookImageStore.get(id).ifPresent(image -> CHANNEL.send(
                        PacketDistributor.PLAYER.with(() -> player),
                        new ImageS2C(image.id(), image.name(), image.png())));
            }
            context.setPacketHandled(true);
        }
    }

    public record GalleryS2C(List<BookImageStore.ImageInfo> entries) {
        private static void encode(GalleryS2C message, FriendlyByteBuf buffer) {
            int count = Math.min(message.entries.size(), BookImageStore.MAX_IMAGES);
            buffer.writeVarInt(count);
            for (int i = 0; i < count; i++) {
                BookImageStore.ImageInfo entry = message.entries.get(i);
                buffer.writeUtf(entry.id(), 32);
                buffer.writeUtf(entry.name(), 64);
                buffer.writeVarInt(entry.width());
                buffer.writeVarInt(entry.height());
            }
        }

        private static GalleryS2C decode(FriendlyByteBuf buffer) {
            int count = Math.min(buffer.readVarInt(), BookImageStore.MAX_IMAGES);
            java.util.ArrayList<BookImageStore.ImageInfo> entries = new java.util.ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                String id = buffer.readUtf(32);
                String name = buffer.readUtf(64);
                int width = buffer.readVarInt();
                int height = buffer.readVarInt();
                entries.add(new BookImageStore.ImageInfo(id, name, width, height, 0));
            }
            return new GalleryS2C(entries);
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> BookImageCache.setGallery(entries)));
            context.setPacketHandled(true);
        }
    }

    public record ImageS2C(String id, String name, byte[] png) {
        private static void encode(ImageS2C message, FriendlyByteBuf buffer) {
            buffer.writeUtf(message.id, 32);
            buffer.writeUtf(message.name, 64);
            buffer.writeByteArray(message.png);
        }

        private static ImageS2C decode(FriendlyByteBuf buffer) {
            return new ImageS2C(buffer.readUtf(32), buffer.readUtf(64),
                    buffer.readByteArray(MAX_IMAGE_BYTES));
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> BookImageCache.receive(id, name, png)));
            context.setPacketHandled(true);
        }
    }

    public record ImageStoredS2C(String id, String name, byte[] png) {
        private static void encode(ImageStoredS2C message, FriendlyByteBuf buffer) {
            buffer.writeUtf(message.id, 32);
            buffer.writeUtf(message.name, 64);
            buffer.writeByteArray(message.png);
        }

        private static ImageStoredS2C decode(FriendlyByteBuf buffer) {
            return new ImageStoredS2C(buffer.readUtf(32), buffer.readUtf(64),
                    buffer.readByteArray(MAX_IMAGE_BYTES));
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                BookImageCache.receive(id, name, png);
                com.aurorastudios.books.client.BookImagePickerScreen.uploadFinished(id);
                com.aurorastudios.books.client.BookImagePickerScreen.galleryUpdated();
            }));
            context.setPacketHandled(true);
        }
    }

    public record UploadRejectedS2C(String reason) {
        private static void encode(UploadRejectedS2C message, FriendlyByteBuf buffer) {
            buffer.writeUtf(message.reason, 256);
        }

        private static UploadRejectedS2C decode(FriendlyByteBuf buffer) {
            return new UploadRejectedS2C(buffer.readUtf(256));
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.aurorastudios.books.client.BookImagePickerScreen.uploadRejected(reason)));
            context.setPacketHandled(true);
        }
    }
}
