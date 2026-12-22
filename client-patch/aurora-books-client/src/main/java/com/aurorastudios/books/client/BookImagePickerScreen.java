package com.aurorastudios.books.client;

import com.aurorastudios.books.AuroraBooks;
import com.aurorastudios.books.BookTokens;
import com.aurorastudios.books.network.BookImagePackets;
import com.aurorastudios.books.server.BookIllustrations;
import com.aurorastudios.books.server.BookImageStore;
import io.github.mortuusars.scholar.client.gui.widget.textbox.TextBox;
import io.github.mortuusars.scholar.client.gui.widget.textbox.text.Char;
import io.github.mortuusars.scholar.client.gui.widget.textbox.text.FormattedString;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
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
    private static final int PAGE_SIZE = 4;
    private static final int PANEL_WIDTH = 284;
    private static final int PANEL_HEIGHT = 226;
    private static final int ROW_WIDTH = 244;
    private static final int ROW_HEIGHT = 26;
    private static final int ROW_GAP = 3;
    private static final int THUMB_SIZE = 22;
    private static final int MAX_LOCAL_FILES = 24;

    private static BookImagePickerScreen openScreen;
    private static BookImagePickerScreen waitingForUpload;

    private final Screen parent;
    private final TextBox target;
    private final ItemStack bookStack;
    private final int pageIndex;
    private final List<LocalFile> localFiles = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private boolean localsScanned;
    private String status = "";
    private int page;
    private int panelLeft;
    private int panelTop;
    private Button previousButton;
    private Button nextButton;
    private Placement placement = Placement.MEIO;

    /** Where the picture object is anchored on the page (top / middle / bottom band). */
    private enum Placement {
        TOPO("aurora_books.images.position_start"),
        MEIO("aurora_books.images.position_middle"),
        FIM("aurora_books.images.position_end");

        final String labelKey;

        Placement(String labelKey) {
            this.labelKey = labelKey;
        }

        Placement next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    private record LocalFile(Path path, String name, int width, int height) {}

    private record Prepared(String name, byte[] png) {}

    private record Entry(String name, String detail, @Nullable String galleryId,
                         @Nullable LocalFile local, @Nullable ResourceLocation texture) {}

    public BookImagePickerScreen(Screen parent, TextBox target, ItemStack bookStack, int pageIndex) {
        super(Component.translatable("aurora_books.images.title"));
        this.parent = parent;
        this.target = target;
        this.bookStack = bookStack;
        this.pageIndex = pageIndex;
        openScreen = this;
    }

    @Override
    protected void init() {
        openScreen = this;
        panelLeft = width / 2 - PANEL_WIDTH / 2;
        panelTop = height / 2 - PANEL_HEIGHT / 2;

        boolean hasImage = target != null
                && (BookIllustrations.read(bookStack).stream().anyMatch(e -> e.page() == pageIndex)
                || BookTokens.containsToken(target.getEditor().getString().toStringWithoutFormatting())
                || target.getEditor().getString().toStringWithoutFormatting().contains("[aurora-img:"));
        addRenderableWidget(new AuroraBookButton(hasImage ? width / 2 - 122 : width / 2 - 65,
                panelTop + 156, 130, 16,
                () -> Component.translatable("aurora_books.images.position",
                        Component.translatable(placement.labelKey)).append(" »"),
                button -> placement = placement.next(),
                null, null,
                () -> Component.translatable("aurora_books.images.position_tip").append("\n")
                        .append(Component.translatable("aurora_books.images.position",
                                Component.translatable(placement.labelKey)))));
        if (hasImage) {
            addRenderableWidget(new AuroraBookButton(width / 2 + 12, panelTop + 156, 100, 16,
                    () -> Component.translatable("aurora_books.images.remove"),
                    button -> removeImage(),
                    Tooltip.create(Component.translatable("aurora_books.images.remove_tip")), null));
        }

        int total = 78 + 6 + 82 + 6 + 70;
        int x = width / 2 - total / 2;
        int y = panelTop + 188;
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

    public static void uploadFinished(String id, int slot) {
        BookImagePickerScreen target = waitingForUpload;
        waitingForUpload = null;
        if (target == null || target.target == null) return;
        target.addSidecarAndClose(slot);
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

    /**
     * Places a picture object on the target page at the chosen preset anchor
     * (top / middle / bottom band, horizontally centered), then returns to the book.
     * The page text is untouched — the illustration lives in the sidecar NBT.
     */
    private void addSidecarAndClose(int slot) {
        int[] size = BookImageCache.displaySize(slot);
        int x = Math.max(0, (114 - size[0]) / 2);
        int y = switch (placement) {
            case TOPO -> 2;
            case MEIO -> Math.max(0, (128 - size[1]) / 2);
            case FIM -> Math.max(0, 128 - 2 - size[1]);
        };
        BookIllustrations.add(bookStack, pageIndex, slot, x, y, size[0], size[1]);
        AuroraBooks.LOGGER.info("[aurora-books] placed illustration slot={} page={} at ({},{}) {}x{} preset={}",
                slot, pageIndex, x, y, size[0], size[1], placement);
        Minecraft.getInstance().setScreen(parent);
        openScreen = null;
    }

    private void removeImage() {
        if (target == null) return;
        int removed = BookIllustrations.removeForPage(bookStack, pageIndex);
        if (removed == 0) {
            removeImageMarker(target);
            BookDocumentToolbar.notifyChanged(target);
        }
        AuroraBooks.LOGGER.info("[aurora-books] removed {} illustration(s) from page {} (present now: {})",
                removed, pageIndex,
                target.getEditor().getString().toStringWithoutFormatting().contains("[aurora-img:")
                        || BookTokens.containsToken(target.getEditor().getString().toStringWithoutFormatting()));
        Minecraft.getInstance().setScreen(parent);
        openScreen = null;
    }

    /** Removes the first image marker and its blank spacer lines from a page editor. */
    private static void removeImageMarker(TextBox box) {
        var editor = box.getEditor();
        FormattedString current = editor.getString();
        String plain = current.toStringWithoutFormatting();
        int start = -1;
        int end = -1;
        for (int i = 0; i < plain.length(); i++) {
            if (BookTokens.isToken(plain.charAt(i))) { start = i; break; }
        }
        if (start >= 0) {
            end = start + 1;
            while (end < plain.length() && plain.charAt(end) == '\n') end++;
        } else {
            start = plain.indexOf("[aurora-img:");
            if (start < 0) return;
            end = plain.indexOf(']', start);
            if (end < 0) return;
            end++; // past ']'
            while (end < plain.length() && plain.charAt(end) == '\n') end++;
        }
        List<Char> chars = new ArrayList<>();
        for (Char character : current) chars.add(character);
        int from = Math.min(start, chars.size());
        int to = Math.min(end, chars.size());
        if (to > from) chars.subList(from, to).clear();
        editor.setString(new FormattedString(chars));
        editor.setCursorPos(Math.min(from, chars.size()), false);
    }

    private void select(String id) {
        if (target == null) return;
        int slot = BookImageCache.slotForId(id);
        if (slot <= 0) {
            AuroraBooks.LOGGER.warn("[aurora-books] selected image {} has no token slot yet", id);
            return;
        }
        addSidecarAndClose(slot);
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
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int pages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        if (pages <= 1) return super.mouseScrolled(mouseX, mouseY, delta);
        int next = Math.max(0, Math.min(pages - 1, page + (delta < 0 ? 1 : -1)));
        if (next != page) {
            page = next;
            rebuildRows(false);
        }
        return true;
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
        int width = PANEL_WIDTH;
        int height = PANEL_HEIGHT;
        graphics.fill(x + 3, y + 3, x + width + 3, y + height + 3, 0x55000000);
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, 0xFF8C6A2A);
        graphics.fill(x, y, x + width, y + height, 0xF226160A);
        graphics.fill(x + 2, y + 2, x + width - 2, y + 4, 0xFF3E2812);
        graphics.fill(x + 2, y + height - 3, x + width - 2, y + height - 1, 0xFF160C04);
        graphics.fill(x - 3, y + 10, x, y + 16, 0xFF8C6A2A);
        graphics.fill(x + width, y + 10, x + width + 3, y + 16, 0xFF8C6A2A);
        graphics.fill(x - 2, y + 12, x, y + 14, 0xFFE3B44E);
        graphics.fill(x + width, y + 12, x + width + 2, y + 14, 0xFFE3B44E);
        graphics.fill(x + 6, y + 6, x + width - 6, y + 7, 0xFF6B4A1E);
        graphics.fill(x + 6, y + height - 7, x + width - 6, y + height - 6, 0xFF6B4A1E);
        graphics.fill(x + 6, y + 6, x + 7, y + height - 6, 0xFF6B4A1E);
        graphics.fill(x + width - 7, y + 6, x + width - 6, y + height - 6, 0xFF6B4A1E);
        // Header / footer hairlines give the gallery a clear section structure.
        graphics.fill(x + 10, y + 29, x + width - 10, y + 30, 0xFF6B4A1E);
        graphics.fill(x + 10, y + 150, x + width - 10, y + 151, 0xFF6B4A1E);
        graphics.fill(x + 10, y + 206, x + width - 10, y + 207, 0x804E3616);
    }

    private void drawThumbnail(GuiGraphics graphics, Entry entry, int x, int y, int size) {
        graphics.fill(x, y, x + size, y + size, 0xFF2B1A0B);
        graphics.fill(x, y, x + size, y + 1, 0xFF8C6A2A);
        graphics.fill(x, y + size - 1, x + size, y + size, 0xFF8C6A2A);
        graphics.fill(x, y, x + 1, y + size, 0xFF8C6A2A);
        graphics.fill(x + size - 1, y, x + size, y + size, 0xFF8C6A2A);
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
            graphics.drawString(font, "PNG", x + (size - font.width("PNG")) / 2,
                    y + (size - 8) / 2, 0xFFD9A441, false);
        } else {
            graphics.drawString(font, "IMG", x + (size - font.width("IMG")) / 2,
                    y + (size - 8) / 2, 0xFF8C6A2A, false);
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
        int hoveredRow = -1;
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = page * PAGE_SIZE + i;
            if (index >= entries.size()) break;
            Entry entry = entries.get(index);
            int x = width / 2 - ROW_WIDTH / 2;
            int y = rowsTop + i * (ROW_HEIGHT + ROW_GAP);
            boolean hovered = mouseX >= x && mouseX < x + ROW_WIDTH
                    && mouseY >= y && mouseY < y + ROW_HEIGHT;
            if (hovered) hoveredRow = index;

            boolean local = entry.local() != null;
            graphics.fill(x, y, x + ROW_WIDTH, y + ROW_HEIGHT,
                    hovered ? 0xFFE3B44E : 0xFF6B4A1E);
            graphics.fill(x + 1, y + 1, x + ROW_WIDTH - 1, y + ROW_HEIGHT - 1,
                    hovered ? 0xF23A2612 : (i % 2 == 0 ? 0xF020120A : 0xF01A0F08));
            if (hovered) graphics.fill(x, y, x + 3, y + ROW_HEIGHT, 0xFFE3B44E);
            drawThumbnail(graphics, entry, x + 3, y + 2, THUMB_SIZE);
            graphics.drawString(font, trim(entry.name(), 138), x + 30, y + 4,
                    hovered ? 0xFFFFF0C4 : 0xFFF4E4B5, false);
            graphics.drawString(font, trim(entry.detail(), 138), x + 30, y + 14, 0xFFB7A57E, false);

            String badge = Component.translatable(local
                    ? "aurora_books.images.local_badge" : "aurora_books.images.gallery_badge").getString();
            graphics.drawString(font, badge,
                    x + ROW_WIDTH - 6 - font.width(badge), y + 9,
                    local ? 0xFFE3B44E : 0xFFB7A57E, false);
        }

        if (entries.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("aurora_books.images.empty"),
                    width / 2, rowsTop + 52, 0xFFD8CCB2);
        } else if (hoveredRow >= 0) {
            Entry hovered = entries.get(hoveredRow);
            graphics.renderTooltip(font, Component.translatable(hovered.local() != null
                    ? "aurora_books.images.local_action_tip" : "aurora_books.images.gallery_action_tip"),
                    mouseX, mouseY);
        }
        int pageCount = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        graphics.drawCenteredString(font, Component.translatable("aurora_books.images.page", page + 1, pageCount),
                width / 2, panelTop + 176, 0xFFC2B28C);
        String count = Component.translatable("aurora_books.images.count", entries.size()).getString();
        graphics.drawString(font, count, panelLeft + PANEL_WIDTH - 12 - font.width(count),
                panelTop + 176, 0xFF8C8168, false);
        if (!status.isEmpty()) {
            graphics.drawCenteredString(font, Component.literal(trim(status, PANEL_WIDTH - 20)),
                    width / 2, panelTop + 210, 0xFFE3B44E);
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
