package com.aurorastudios.books.client;

import com.aurorastudios.books.AuroraBooks;
import com.aurorastudios.books.network.BookImagePackets;
import com.aurorastudios.books.server.BookImageStore;
import io.github.mortuusars.scholar.client.gui.widget.textbox.TextBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/**
 * Illustration gallery. Imports are deliberately AWT-dialog free: Minecraft forces
 * {@code java.awt.headless=true}, so the old JFileChooser always failed. Users can
 * drag a file onto the window or drop it into config/aurora_books/imports.
 */
public final class BookImagePickerScreen extends Screen {
    private static final int PAGE_SIZE = 5;
    private static final int ROW_WIDTH = 236;
    private static final int ROW_HEIGHT = 26;
    private static final int ROW_GAP = 2;
    private static final int MAX_LOCAL_FILES = 24;

    private static BookImagePickerScreen openScreen;
    private static BookImagePickerScreen waitingForUpload;

    private final Screen parent;
    private final TextBox target;
    private final List<LocalFile> localFiles = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private boolean localsScanned;
    private String status = "";
    private int page;
    private int panelLeft;
    private int panelTop;
    private Button previousButton;
    private Button nextButton;

    private record LocalFile(Path path, String name, int width, int height) {}

    private record Prepared(String name, byte[] png) {}

    private record Entry(String name, String detail, @Nullable String galleryId,
                         @Nullable LocalFile local, @Nullable ResourceLocation texture) {}

    public BookImagePickerScreen(Screen parent, TextBox target) {
        super(Component.translatable("aurora_books.images.title"));
        this.parent = parent;
        this.target = target;
        openScreen = this;
    }

    @Override
    protected void init() {
        openScreen = this;
        panelLeft = width / 2 - 142;
        panelTop = height / 2 - 107;

        int total = 78 + 6 + 82 + 6 + 70;
        int x = width / 2 - total / 2;
        int y = panelTop + 180;
        addRenderableWidget(new AuroraBookButton(x, y, 78, 16,
                () -> Component.translatable("aurora_books.images.folder"),
                button -> openFolder(),
                Tooltip.create(Component.translatable("aurora_books.images.folder_tip")), null));
        x += 84;
        addRenderableWidget(new AuroraBookButton(x, y, 82, 16,
                () -> Component.translatable("aurora_books.images.refresh"),
                button -> rebuildRows(true),
                Tooltip.create(Component.translatable("aurora_books.images.refresh_tip")), null));
        x += 88;
        addRenderableWidget(new AuroraBookButton(x, y, 70, 16,
                () -> Component.translatable("gui.cancel"),
                button -> onClose(),
                Tooltip.create(Component.translatable("gui.cancel")), null));

        previousButton = addRenderableWidget(new AuroraBookButton(panelLeft + 2, panelTop + 92, 18, 16,
                () -> Component.literal("<"),
                button -> {
                    page = Math.max(0, page - 1);
                    rebuildRows(false);
                }, null, null));
        nextButton = addRenderableWidget(new AuroraBookButton(panelLeft + 264, panelTop + 92, 18, 16,
                () -> Component.literal(">"),
                button -> {
                    page++;
                    rebuildRows(false);
                }, null, null));

        rebuildRows(true);
        BookImagePackets.CHANNEL.sendToServer(new BookImagePackets.GalleryRequestC2S());
    }

    public static void galleryUpdated() {
        if (openScreen != null) openScreen.rebuildRows(false);
    }

    public static void imageArrived() {
        if (openScreen != null) openScreen.rebuildRows(false);
    }

    public static void uploadFinished(String id) {
        BookImagePickerScreen target = waitingForUpload;
        waitingForUpload = null;
        if (target == null || target.target == null) return;
        target.target.getEditor().insertTextAtCursor("\n[aurora-img:" + id + "]\n");
        Minecraft.getInstance().setScreen(target.parent);
        openScreen = null;
    }

    public static void uploadRejected(String reason) {
        BookImagePickerScreen target = waitingForUpload;
        waitingForUpload = null;
        if (target == null) return;
        target.status = reason;
    }

    private void rebuildRows(boolean rescan) {
        if (minecraft == null) return;
        if (rescan || !localsScanned) scanLocalFiles();
        entries.clear();
        for (LocalFile file : localFiles) {
            entries.add(new Entry(file.name(),
                    Component.translatable("aurora_books.images.local_detail",
                            file.width(), file.height()).getString(),
                    null, file, null));
        }
        for (BookImageStore.ImageInfo info : BookImageCache.gallery()) {
            entries.add(new Entry(info.name(), info.width() + " x " + info.height(),
                    info.id(), null, BookImageCache.texture(info.id())));
        }
        int pages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.min(page, pages - 1);
        if (previousButton != null) previousButton.visible = page > 0;
        if (nextButton != null) nextButton.visible = page + 1 < pages;
    }

    private void scanLocalFiles() {
        localsScanned = true;
        localFiles.clear();
        Path folder = importsFolder();
        try {
            Files.createDirectories(folder);
        } catch (IOException error) {
            AuroraBooks.LOGGER.warn("Could not create the book import folder", error);
            return;
        }
        try (Stream<Path> stream = Files.list(folder)) {
            List<Path> candidates = stream
                    .filter(Files::isRegularFile)
                    .filter(BookImagePickerScreen::isSupported)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .limit(MAX_LOCAL_FILES)
                    .toList();
            for (Path path : candidates) {
                try {
                    BufferedImage image = ImageIO.read(path.toFile());
                    if (image != null && image.getWidth() > 0 && image.getHeight() > 0) {
                        localFiles.add(new LocalFile(path, path.getFileName().toString(),
                                image.getWidth(), image.getHeight()));
                    }
                } catch (IOException error) {
                    AuroraBooks.LOGGER.debug("Could not read candidate book image {}", path, error);
                }
            }
        } catch (IOException error) {
            AuroraBooks.LOGGER.warn("Could not list the book import folder", error);
        }
    }

    private static boolean isSupported(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg");
    }

    private static Path importsFolder() {
        return Minecraft.getInstance().gameDirectory.toPath()
                .resolve("config").resolve("aurora_books").resolve("imports");
    }

    private void openFolder() {
        Path folder = importsFolder();
        try {
            Files.createDirectories(folder);
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            ProcessBuilder builder;
            if (os.contains("win")) {
                builder = new ProcessBuilder("explorer.exe", folder.toAbsolutePath().toString());
            } else if (os.contains("mac")) {
                builder = new ProcessBuilder("open", folder.toAbsolutePath().toString());
            } else {
                builder = new ProcessBuilder("xdg-open", folder.toAbsolutePath().toString());
            }
            builder.start();
            status = Component.translatable("aurora_books.images.folder_opened").getString();
        } catch (Exception error) {
            AuroraBooks.LOGGER.warn("Could not open the book import folder", error);
            status = Component.translatable("aurora_books.images.folder_error").getString();
        }
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        for (Path path : paths) {
            if (isSupported(path)) {
                upload(path);
                return;
            }
        }
        status = Component.translatable("aurora_books.images.bad_file").getString();
    }

    private void upload(Path path) {
        status = Component.translatable("aurora_books.images.uploading").getString();
        CompletableFuture.runAsync(() -> {
            try {
                Prepared prepared = prepare(path);
                if (prepared == null) {
                    setStatus(Component.translatable("aurora_books.images.size_error").getString());
                    return;
                }
                Minecraft.getInstance().execute(() -> {
                    waitingForUpload = this;
                    BookImagePackets.CHANNEL.sendToServer(
                            new BookImagePackets.UploadImageC2S(prepared.name(), prepared.png()));
                });
            } catch (Exception error) {
                AuroraBooks.LOGGER.warn("Could not prepare the selected book image", error);
                setStatus(Component.translatable("aurora_books.images.size_error").getString());
            }
        });
    }

    private void setStatus(String text) {
        Minecraft.getInstance().execute(() -> status = text);
    }

    private static Prepared prepare(Path path) throws IOException {
        if (Files.size(path) > 16L * 1024L * 1024L) return null;
        BufferedImage source = ImageIO.read(path.toFile());
        if (source == null) return null;

        BufferedImage image = source;
        int max = BookImageStore.MAX_DIMENSION;
        if (image.getWidth() > max || image.getHeight() > max) {
            double scale = Math.min((double) max / image.getWidth(), (double) max / image.getHeight());
            image = scaleImage(image,
                    Math.max(1, (int) Math.round(image.getWidth() * scale)),
                    Math.max(1, (int) Math.round(image.getHeight() * scale)));
        }

        String name = path.getFileName().toString();
        if (name.length() > 64) name = name.substring(name.length() - 64);
        for (int attempt = 0; attempt < 6; attempt++) {
            byte[] png = encodePng(image);
            if (png.length > 0 && png.length <= BookImageStore.MAX_IMAGE_BYTES) {
                return new Prepared(name, png);
            }
            int nextWidth = Math.max(32, (int) Math.round(image.getWidth() * 0.8));
            int nextHeight = Math.max(32, (int) Math.round(image.getHeight() * 0.8));
            if (nextWidth == image.getWidth() && nextHeight == image.getHeight()) break;
            image = scaleImage(image, nextWidth, nextHeight);
        }
        return null;
    }

    private static byte[] encodePng(BufferedImage image) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private static BufferedImage scaleImage(BufferedImage source, int width, int height) {
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = target.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY);
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();
        return target;
    }

    private void select(String id) {
        if (target == null) return;
        target.getEditor().insertTextAtCursor("\n[aurora-img:" + id + "]\n");
        Minecraft.getInstance().setScreen(parent);
        openScreen = null;
    }

    private int rowAt(double mouseX, double mouseY) {
        int rowsTop = panelTop + 34;
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = page * PAGE_SIZE + i;
            if (index >= entries.size()) break;
            int x = width / 2 - ROW_WIDTH / 2;
            int y = rowsTop + i * (ROW_HEIGHT + ROW_GAP);
            if (mouseX >= x && mouseX < x + ROW_WIDTH && mouseY >= y && mouseY < y + ROW_HEIGHT) {
                return index;
            }
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int index = rowAt(mouseX, mouseY);
            if (index >= 0) {
                Entry entry = entries.get(index);
                if (entry.local() != null) {
                    upload(entry.local().path());
                } else if (entry.galleryId() != null) {
                    select(entry.galleryId());
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void drawPanel(GuiGraphics graphics) {
        int x = panelLeft;
        int y = panelTop;
        int width = 284;
        int height = 214;
        graphics.fill(x + 3, y + 3, x + width + 3, y + height + 3, 0x55000000);
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, 0xFF8C6A2A);
        graphics.fill(x, y, x + width, y + height, 0xF226160A);
        graphics.fill(x + 2, y + 2, x + width - 2, y + 4, 0xFF3E2812);
        graphics.fill(x + 2, y + height - 3, x + width - 2, y + height - 1, 0xFF160C04);
        graphics.fill(x - 3, y + 10, x, y + 16, 0xFF8C6A2A);
        graphics.fill(x + width, y + 10, x + width + 3, y + 16, 0xFF8C6A2A);
    }

    private void drawThumbnail(GuiGraphics graphics, Entry entry, int x, int y, int size) {
        graphics.fill(x, y, x + size, y + size, 0xFF2B1A0B);
        ResourceLocation texture = entry.galleryId() != null
                ? BookImageCache.texture(entry.galleryId()) : entry.texture();
        BookImageStore.ImageInfo info = entry.galleryId() != null
                ? BookImageCache.info(entry.galleryId()) : null;
        if (texture != null && info != null && info.width() > 0 && info.height() > 0) {
            double scale = Math.min((double) size / info.width(), (double) size / info.height());
            int drawWidth = Math.max(1, (int) Math.round(info.width() * scale));
            int drawHeight = Math.max(1, (int) Math.round(info.height() * scale));
            graphics.blit(texture, x + (size - drawWidth) / 2, y + (size - drawHeight) / 2,
                    0, 0, drawWidth, drawHeight, info.width(), info.height());
        } else if (entry.local() != null) {
            graphics.drawString(font, "PNG", x + 2, y + 9, 0xFFD9A441, false);
        } else {
            graphics.drawString(font, "IMG", x + 2, y + 9, 0xFF8C6A2A, false);
            if (entry.galleryId() != null) BookImageCache.requestIfMissing(entry.galleryId());
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        drawPanel(graphics);

        graphics.drawCenteredString(font, Component.translatable("aurora_books.images.title"),
                width / 2, panelTop + 9, 0xFFE3B44E);
        graphics.drawCenteredString(font, Component.translatable("aurora_books.images.hint"),
                width / 2, panelTop + 21, 0xFFB7A57E);

        int rowsTop = panelTop + 34;
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = page * PAGE_SIZE + i;
            if (index >= entries.size()) break;
            Entry entry = entries.get(index);
            int x = width / 2 - ROW_WIDTH / 2;
            int y = rowsTop + i * (ROW_HEIGHT + ROW_GAP);
            boolean hovered = mouseX >= x && mouseX < x + ROW_WIDTH
                    && mouseY >= y && mouseY < y + ROW_HEIGHT;

            graphics.fill(x, y, x + ROW_WIDTH, y + ROW_HEIGHT,
                    hovered ? 0xFFE3B44E : 0xFF6B4A1E);
            graphics.fill(x + 1, y + 1, x + ROW_WIDTH - 1, y + ROW_HEIGHT - 1,
                    hovered ? 0xF23A2612 : 0xF020120A);
            drawThumbnail(graphics, entry, x + 3, y + 3, 20);
            graphics.drawString(font, trim(entry.name(), 190), x + 28, y + 4,
                    hovered ? 0xFFFFF0C4 : 0xFFF4E4B5, false);
            graphics.drawString(font, entry.detail(), x + 28, y + 14, 0xFFB7A57E, false);
        }

        if (entries.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("aurora_books.images.empty"),
                    width / 2, rowsTop + 48, 0xFFD8CCB2);
        }
        if (!status.isEmpty()) {
            graphics.drawCenteredString(font, Component.literal(trim(status, 260)),
                    width / 2, panelTop + 199, 0xFFE3B44E);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private static String trim(String text, int width) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.font.width(text) <= width) return text;
        String ellipsis = "...";
        int limit = width - minecraft.font.width(ellipsis);
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            if (minecraft.font.width(builder.toString() + text.charAt(i)) > limit) break;
            builder.append(text.charAt(i));
        }
        return builder + ellipsis;
    }

    @Override
    public void onClose() {
        openScreen = null;
        Minecraft.getInstance().setScreen(parent);
    }
}
