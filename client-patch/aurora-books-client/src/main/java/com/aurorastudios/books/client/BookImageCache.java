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
    private static final Map<Integer, String> ID_BY_SLOT = new HashMap<>();
    private static final Map<String, Integer> SLOT_BY_ID = new HashMap<>();
    private static final Set<String> REQUESTED = new HashSet<>();
    private static boolean galleryRequested;

    /** Token display bounds on the page (fits the 114px text width, capped height). */
    public static final int TOKEN_MAX_WIDTH = 100;
    public static final int TOKEN_MAX_HEIGHT = 72;
    private static final int[] FALLBACK_SIZE = {TOKEN_MAX_WIDTH, 42};

    private BookImageCache() {}

    public static void setGallery(List<BookImageStore.ImageInfo> entries) {
        GALLERY.clear();
        ID_BY_SLOT.clear();
        SLOT_BY_ID.clear();
        galleryRequested = false;
        for (BookImageStore.ImageInfo entry : entries) {
            if (entry.id() != null && entry.id().matches("[0-9a-f]{32}")) {
                GALLERY.put(entry.id(), entry);
                if (entry.slot() >= 1 && entry.slot() <= BookImageStore.MAX_IMAGES) {
                    ID_BY_SLOT.put(entry.slot(), entry.id());
                    SLOT_BY_ID.put(entry.id(), entry.slot());
                }
            }
        }
    }

    public static int slotForId(String id) {
        return id == null ? 0 : SLOT_BY_ID.getOrDefault(id, 0);
    }

    public static String idForSlot(int slot) {
        return ID_BY_SLOT.get(slot);
    }

    public static BookImageStore.ImageInfo infoBySlot(int slot) {
        String id = idForSlot(slot);
        return id == null ? null : GALLERY.get(id);
    }

    public static ResourceLocation textureForSlot(int slot) {
        String id = idForSlot(slot);
        return id == null ? null : TEXTURES.get(id);
    }

    /** Display size {width, height} for a token slot, aspect-fit into the token bounds. */
    public static int[] displaySize(int slot) {
        BookImageStore.ImageInfo info = infoBySlot(slot);
        if (info == null || info.width() <= 0 || info.height() <= 0) return FALLBACK_SIZE.clone();
        double scale = Math.min((double) TOKEN_MAX_WIDTH / info.width(),
                (double) TOKEN_MAX_HEIGHT / info.height());
        return new int[]{
                Math.max(1, (int) Math.round(info.width() * scale)),
                Math.max(1, (int) Math.round(info.height() * scale))};
    }

    /** Ensures the texture for a token slot is on its way (gallery sync first, then the image itself). */
    public static void requestSlot(int slot) {
        String id = idForSlot(slot);
        if (id != null) {
            requestIfMissing(id);
        } else if (!galleryRequested) {
            galleryRequested = true;
            BookImagePackets.CHANNEL.sendToServer(new BookImagePackets.GalleryRequestC2S());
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

    public static void receive(String id, String name, byte[] png, int slot) {
        if (id == null || !id.matches("[0-9a-f]{32}") || png == null
                || png.length == 0 || png.length > BookImageStore.MAX_IMAGE_BYTES) return;
        try (ByteArrayInputStream input = new ByteArrayInputStream(png)) {
            NativeImage image = NativeImage.read(input);
            if (image.getWidth() > BookImageStore.MAX_DIMENSION || image.getHeight() > BookImageStore.MAX_DIMENSION) {
                image.close();
                return;
            }
            ResourceLocation textureId = new ResourceLocation(AuroraBooks.MOD_ID, "image/" + id);
            DynamicTexture dynamicTexture = new DynamicTexture(image);
            dynamicTexture.upload();
            Minecraft.getInstance().getTextureManager().register(textureId, dynamicTexture);
            TEXTURES.put(id, textureId);
            REQUESTED.remove(id);
            GALLERY.put(id, new BookImageStore.ImageInfo(id, name, image.getWidth(), image.getHeight(), png.length, slot));
            if (slot >= 1 && slot <= BookImageStore.MAX_IMAGES) {
                ID_BY_SLOT.put(slot, id);
                SLOT_BY_ID.put(id, slot);
            }
            BookImagePickerScreen.imageArrived();
        } catch (Exception e) {
            AuroraBooks.LOGGER.warn("Could not load book image {}", id, e);
            REQUESTED.remove(id);
        }
    }
}
