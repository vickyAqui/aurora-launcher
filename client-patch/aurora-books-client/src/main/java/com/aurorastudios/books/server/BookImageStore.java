package com.aurorastudios.books.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** Server-authoritative, bounded storage for images referenced by Scholar pages. */
public final class BookImageStore {
    public static final int MAX_IMAGES = 128;
    public static final int MAX_IMAGE_BYTES = 256 * 1024;
    public static final int MAX_DIMENSION = 256;
    private static final long MAX_TOTAL_BYTES = 16L * 1024L * 1024L;
    private static final Pattern VALID_ID = Pattern.compile("[0-9a-f]{32}");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type INDEX_TYPE = new TypeToken<Map<String, ImageInfo>>() {}.getType();
    private static final Map<String, ImageInfo> INDEX = new HashMap<>();
    private static final Map<UUID, Long> LAST_UPLOAD = new HashMap<>();
    private static boolean loaded;

    private BookImageStore() {}

    /** {@code slot} is the token slot (1..128) referencing this image from page text; 0 = unassigned. */
    public record ImageInfo(String id, String name, int width, int height, int size, int slot) {}
    public record Image(String id, String name, int width, int height, byte[] png) {}

    public static synchronized List<ImageInfo> list() {
        loadIndex();
        return INDEX.values().stream()
                .sorted(Comparator.comparing(ImageInfo::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public static synchronized Optional<Image> get(String id) {
        loadIndex();
        if (id == null || !VALID_ID.matcher(id).matches()) return Optional.empty();
        ImageInfo info = INDEX.get(id);
        if (info == null) return Optional.empty();
        Path file = imagePath(id);
        try {
            byte[] png = Files.readAllBytes(file);
            if (png.length > MAX_IMAGE_BYTES) return Optional.empty();
            return Optional.of(new Image(id, info.name(), info.width(), info.height(), png));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    public static synchronized int slotOf(String id) {
        loadIndex();
        ImageInfo info = id == null ? null : INDEX.get(id);
        return info == null ? 0 : info.slot();
    }

    public static synchronized boolean hasSlot(int slot) {
        loadIndex();
        for (ImageInfo info : INDEX.values()) {
            if (info.slot() == slot) return true;
        }
        return false;
    }

    public static synchronized Optional<Image> store(ServerPlayer player, String originalName, byte[] input) {
        return storeInternal(player, originalName, input, true);
    }

    /**
     * Same validation and storage as {@link #store}, without the per-player upload cooldown.
     * Reserved for server-trusted imports (the SmartBooks exporter), where one command may
     * legitimately import several images in the same tick.
     */
    public static synchronized Optional<Image> storeImported(ServerPlayer player, String originalName, byte[] input) {
        return storeInternal(player, originalName, input, false);
    }

    private static Optional<Image> storeInternal(ServerPlayer player, String originalName, byte[] input, boolean applyRateLimit) {
        loadIndex();
        if (player == null || input == null || input.length == 0 || input.length > MAX_IMAGE_BYTES) {
            return Optional.empty();
        }

        long now = System.currentTimeMillis();
        if (applyRateLimit) {
            Long previous = LAST_UPLOAD.get(player.getUUID());
            if (previous != null && now - previous < 1_000L) return Optional.empty();
            LAST_UPLOAD.put(player.getUUID(), now);
        }

        try {
            int[] dimensions = pngDimensions(input);
            if (dimensions == null || dimensions[0] < 1 || dimensions[1] < 1
                    || dimensions[0] > MAX_DIMENSION || dimensions[1] > MAX_DIMENSION) {
                return Optional.empty();
            }
            BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(input));
            if (decoded == null || decoded.getWidth() != dimensions[0] || decoded.getHeight() != dimensions[1]) {
                return Optional.empty();
            }
            if (INDEX.size() >= MAX_IMAGES) return Optional.empty();
            long total = INDEX.values().stream().mapToLong(ImageInfo::size).sum();
            if (total + input.length > MAX_TOTAL_BYTES) return Optional.empty();
            int slot = nextFreeSlot();
            if (slot < 0) return Optional.empty();

            String id = UUID.randomUUID().toString().replace("-", "");
            String name = sanitizeName(originalName);
            ImageInfo info = new ImageInfo(id, name, decoded.getWidth(), decoded.getHeight(), input.length, slot);
            Files.createDirectories(directory());
            Files.write(imagePath(id), input);
            INDEX.put(id, info);
            saveIndex();
            return Optional.of(new Image(id, name, info.width(), info.height(), input));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    private static int[] pngDimensions(byte[] png) {
        byte[] signature = new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        if (png.length < 24) return null;
        for (int i = 0; i < signature.length; i++) {
            if (png[i] != signature[i]) return null;
        }
        if (png[12] != 'I' || png[13] != 'H' || png[14] != 'D' || png[15] != 'R') return null;
        int width = readInt(png, 16);
        int height = readInt(png, 20);
        return new int[] {width, height};
    }

    private static int readInt(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) << 24
                | (bytes[offset + 1] & 0xFF) << 16
                | (bytes[offset + 2] & 0xFF) << 8
                | (bytes[offset + 3] & 0xFF);
    }

    private static String sanitizeName(String name) {
        if (name == null) return "illustration.png";
        String leaf = Path.of(name.replace('\\', '/')).getFileName().toString();
        leaf = leaf.replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        if (leaf.isEmpty()) leaf = "illustration.png";
        if (leaf.length() > 64) leaf = leaf.substring(0, 64);
        return leaf;
    }

    private static int nextFreeSlot() {
        Set<Integer> used = new HashSet<>();
        for (ImageInfo info : INDEX.values()) used.add(info.slot());
        return nextFreeSlot(used);
    }

    private static int nextFreeSlot(Set<Integer> used) {
        for (int slot = 1; slot <= MAX_IMAGES; slot++) {
            if (!used.contains(slot)) return slot;
        }
        return -1;
    }

    /** Old index files have no slot (or duplicates after edits): assign free ones in place. */
    private static void fixSlots() {
        Set<Integer> used = new HashSet<>();
        for (Map.Entry<String, ImageInfo> entry : new ArrayList<>(INDEX.entrySet())) {
            ImageInfo info = entry.getValue();
            int slot = info.slot();
            if (slot >= 1 && slot <= MAX_IMAGES && used.add(slot)) continue;
            int free = nextFreeSlot(used);
            used.add(Math.max(free, 0));
            INDEX.put(entry.getKey(), new ImageInfo(entry.getKey(), info.name(),
                    info.width(), info.height(), info.size(), Math.max(free, 0)));
        }
    }

    private static synchronized void loadIndex() {
        if (loaded) return;
        loaded = true;
        Path indexFile = indexPath();
        if (!Files.isRegularFile(indexFile)) return;
        try {
            Map<String, ImageInfo> saved = GSON.fromJson(Files.readString(indexFile), INDEX_TYPE);
            if (saved != null) {
                for (Map.Entry<String, ImageInfo> entry : saved.entrySet()) {
                    if (VALID_ID.matcher(entry.getKey()).matches()
                            && Files.isRegularFile(imagePath(entry.getKey()))) {
                        INDEX.put(entry.getKey(), entry.getValue());
                    }
                }
                fixSlots();
            }
        } catch (Exception ignored) {
            INDEX.clear();
        }
    }

    private static void saveIndex() throws IOException {
        Files.createDirectories(directory());
        Files.writeString(indexPath(), GSON.toJson(INDEX));
    }

    private static Path directory() {
        return FMLPaths.CONFIGDIR.get().resolve("aurora_books").resolve("images");
    }

    private static Path indexPath() {
        return directory().resolve("index.json");
    }

    private static Path imagePath(String id) {
        return directory().resolve(id + ".png");
    }
}
