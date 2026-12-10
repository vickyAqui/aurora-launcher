package com.aurorastudios.books.client;

import com.aurorastudios.books.AuroraBooks;
import com.aurorastudios.books.network.BookImagePackets;
import com.aurorastudios.books.server.BookImageStore;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BookImageCache {
    private static final Map<String, ResourceLocation> TEXTURES = new HashMap<>();
    private static final Map<String, BookImageStore.ImageInfo> GALLERY = new HashMap<>();
    private static final Set<String> REQUESTED = new HashSet<>();

    private BookImageCache() {}

    public static void setGallery(List<BookImageStore.ImageInfo> entries) {
        GALLERY.clear();
        for (BookImageStore.ImageInfo entry : entries) {
            if (entry.id() != null && entry.id().matches("[0-9a-f]{32}")) {
                GALLERY.put(entry.id(), entry);
            }
        }
    }

    public static List<BookImageStore.ImageInfo> gallery() {
        List<BookImageStore.ImageInfo> entries = new ArrayList<>(GALLERY.values());
        entries.sort(java.util.Comparator.comparing(BookImageStore.ImageInfo::name,
                String.CASE_INSENSITIVE_ORDER));
        return Collections.unmodifiableList(entries);
    }

    public static ResourceLocation texture(String id) {
        return TEXTURES.get(id);
    }

    public static BookImageStore.ImageInfo info(String id) {
        return GALLERY.get(id);
    }

    public static void requestIfMissing(String id) {
        if (id == null || !id.matches("[0-9a-f]{32}") || TEXTURES.containsKey(id) || !REQUESTED.add(id)) return;
        BookImagePackets.CHANNEL.sendToServer(new BookImagePackets.ImageRequestC2S(id));
    }

    public static void receive(String id, String name, byte[] png) {
        if (id == null || !id.matches("[0-9a-f]{32}") || png == null
                || png.length == 0 || png.length > BookImageStore.MAX_IMAGE_BYTES) return;
        try (ByteArrayInputStream input = new ByteArrayInputStream(png)) {
            NativeImage image = NativeImage.read(input);
            if (image.getWidth() > BookImageStore.MAX_DIMENSION || image.getHeight() > BookImageStore.MAX_DIMENSION) {
                image.close();
                return;
            }
            ResourceLocation textureId = new ResourceLocation(AuroraBooks.MOD_ID, "image/" + id);
            Minecraft.getInstance().getTextureManager().register(textureId, new DynamicTexture(image));
            TEXTURES.put(id, textureId);
            REQUESTED.remove(id);
            GALLERY.put(id, new BookImageStore.ImageInfo(id, name, image.getWidth(), image.getHeight(), png.length));
            BookImagePickerScreen.imageArrived();
        } catch (Exception e) {
            AuroraBooks.LOGGER.warn("Could not load book image {}", id, e);
            REQUESTED.remove(id);
        }
    }
}
