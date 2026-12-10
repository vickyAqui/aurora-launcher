package com.aurorastudios.books.mixin;

import com.aurorastudios.books.AuroraBooks;
import com.aurorastudios.books.client.BookEditorSnapshot;
import com.aurorastudios.books.client.BookImageCache;
import com.aurorastudios.books.client.BookImagePickerScreen;
import com.aurorastudios.books.client.BookPageFlow;
import com.aurorastudios.books.client.BookPageMarkup;
import com.aurorastudios.books.client.BookToolbar;
import com.aurorastudios.books.network.BookImagePackets;
import com.aurorastudios.books.server.BookIllustrations;
import io.github.mortuusars.scholar.book.Spread;
import io.github.mortuusars.scholar.client.gui.screen.edit.SpreadBookEditScreen;
import io.github.mortuusars.scholar.client.gui.widget.textbox.TextBox;
import io.github.mortuusars.scholar.util.Change;
import io.github.mortuusars.scholar.util.History;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Mixin(value = SpreadBookEditScreen.class, remap = false)
public abstract class SpreadBookEditScreenMixin extends io.github.mortuusars.scholar.client.gui.screen.SpreadBookScreen
        implements com.aurorastudios.books.client.SidecarDraggable {
    @Shadow @Final protected ItemStack bookStack;
    @Shadow protected InteractionHand hand;
    @Shadow protected List<String> pages;
    @Shadow protected TextBox leftPageTextBox;
    @Shadow protected TextBox rightPageTextBox;
    @Shadow protected boolean bookModified;
    @Shadow protected abstract void setTextBoxes(boolean resetCursor);
    @Shadow public abstract History getHistory();

    /** Ultimo TextBox clicado. O botao IMG usa isto em vez do foco, que muda ao clicar no proprio botao. */
    private TextBox auroraBooks$lastPageTextBox;

    @Unique
    private final Set<String> auroraBooks$loggedImages = new HashSet<>();

    /** Sidecar drag state: index into BookIllustrations.read(bookStack), -1 when idle. */
    @Unique
    private int auroraBooks$dragIndex = -1;

    @Unique
    private int auroraBooks$dragOffsetX;

    @Unique
    private int auroraBooks$dragOffsetY;

    /** 0=move, 1=resize corner, 2=crop pan, 3=crop resize. */
    @Unique
    private int auroraBooks$dragMode;

    /** Corner grabbed for resize: 0=NW, 1=NE, 2=SW, 3=SE. */
    @Unique
    private int auroraBooks$dragCorner = -1;

    /** Entry index in crop mode (double-clicked), -1 when off. */
    @Unique
    private int auroraBooks$cropIndex = -1;

    @Unique
    private int auroraBooks$lastClickIndex = -1;

    @Unique
    private long auroraBooks$lastClickTime;

    @Unique
    private int auroraBooks$dragStartX;

    @Unique
    private int auroraBooks$dragStartY;

    @Unique
    private int auroraBooks$origX;

    @Unique
    private int auroraBooks$origY;

    @Unique
    private int auroraBooks$origW;

    @Unique
    private int auroraBooks$origH;

    @Unique
    private float auroraBooks$origCropX;

    @Unique
    private float auroraBooks$origCropY;

    @Unique
    private float auroraBooks$origCropW;

    @Unique
    private float auroraBooks$origCropH;

    /** Last sidecar state sent to the server (record-list signature). */
    @Unique
    private String auroraBooks$lastSyncedSidecar;

    protected SpreadBookEditScreenMixin() {
        super(0);
    }

    @Inject(method = "createWidgets", at = @At("TAIL"))
    private void auroraBooks$addTools(CallbackInfo ci) {
        // Scholar reloads pages from the stack whenever this screen is recreated
        // (e.g. returning from the image picker), losing editor-only inserts.
        // Restore the snapshot taken while editing before anything reads editors.
        boolean restored = BookEditorSnapshot.restoreInto(bookStack, pages);
        if (restored) {
            setTextBoxes(false);
            AuroraBooks.LOGGER.info("[aurora-books] after restore editors leftMarker={} rightMarker={}",
                    leftPageTextBox.getEditor().getString().toStringWithoutFormatting().contains("[aurora-img:"),
                    rightPageTextBox.getEditor().getString().toStringWithoutFormatting().contains("[aurora-img:"));
        }
        BookEditorSnapshot.capture(bookStack, pages, currentSpread * 2, leftPageTextBox, rightPageTextBox);
        leftPageTextBox.getEditor().setValidator(text -> text != null && text.length() <= BookPageFlow.MAX_INPUT_CHARS);
        rightPageTextBox.getEditor().setValidator(text -> text != null && text.length() <= BookPageFlow.MAX_INPUT_CHARS);
        auroraBooks$lastPageTextBox = leftPageTextBox;

        var screen = (net.minecraft.client.gui.screens.Screen) (Object) this;
        java.util.function.Supplier<TextBox> pageTarget = () -> auroraBooks$lastPageTextBox != null ? auroraBooks$lastPageTextBox : leftPageTextBox;
        BookToolbar.create(screen, leftPos, topPos, true,
                widget -> addRenderableWidget(widget),
                () -> auroraBooks$refreshText(screen),
                () -> {
                    TextBox target = pageTarget.get();
                    int pageIndex = currentSpread * 2 + (target == rightPageTextBox ? 1 : 0);
                    Minecraft.getInstance().setScreen(new BookImagePickerScreen(screen, target, bookStack, pageIndex));
                },
                pageTarget, () -> pages, () -> auroraBooks$toggleCrop(), () -> auroraBooks$cropIndex >= 0);
    }

    @Inject(method = "renderBook", at = @At("TAIL"))
    private void auroraBooks$renderToolbar(GuiGraphics graphics, int mouseX, int mouseY,
                                           float partialTick, CallbackInfo ci) {
        BookEditorSnapshot.capture(bookStack, pages, currentSpread * 2, leftPageTextBox, rightPageTextBox);
        auroraBooks$syncSidecar();
        auroraBooks$drawPageImage(graphics, leftPageTextBox);
        auroraBooks$drawPageImage(graphics, rightPageTextBox);
        auroraBooks$drawSidecars(graphics, mouseX, mouseY);
        BookToolbar.drawBar(graphics, leftPos, topPos, true, auroraBooks$counterText());
    }

    /** Edit-screen preview of the shared image: same bottom block as the reading screen. */
    private void auroraBooks$drawPageImage(GuiGraphics graphics, TextBox box) {
        if (box == null) return;
        String rawText = box.getEditor().getString().toString();
        String imageId = BookPageMarkup.firstImageId(rawText);
        if (imageId == null) {
            String plain = box.getEditor().getString().toStringWithoutFormatting();
            int at = plain.indexOf("aurora-img");
            if (at >= 0 && auroraBooks$loggedImages.add("broken-marker")) {
                AuroraBooks.LOGGER.warn("[aurora-books] image marker present but unparsable near: {}",
                        plain.substring(Math.max(0, at - 10), Math.min(plain.length(), at + 60)));
            }
            return;
        }
        if (auroraBooks$loggedImages.add(imageId)) {
            AuroraBooks.LOGGER.info("[aurora-books] drawing image {} texture={} info={} box=({},{} {}x{}) rawHasMarker={}",
                    imageId, BookImageCache.texture(imageId) != null, BookImageCache.info(imageId),
                    box.getX(), box.getY(), box.getWidth(), box.getHeight(), rawText.contains("[aurora-img:"));
        }

        int blockWidth = 100;
        int blockHeight = 42;
        String plainAll = box.getEditor().getString().toStringWithoutFormatting();
        int[] range = BookPageMarkup.firstImageRange(plainAll);
        int markerLine = range != null
                ? BookPageMarkup.countDisplayLines(plainAll.substring(0, range[0]), box.getFont(), box.getWidth())
                : 0;
        String anchor = BookPageMarkup.imageAnchor(plainAll);
        int imageTop = switch (anchor) {
            case "top" -> box.getY();
            case "middle" -> Math.min(box.getY() + markerLine * box.getFont().lineHeight,
                    box.getY() + box.getHeight() - 46);
            default -> box.getY() + box.getHeight() - 46;
        };
        int imageX = box.getX() + (box.getWidth() - blockWidth) / 2;
        var texture = BookImageCache.texture(imageId);
        var info = BookImageCache.info(imageId);
        if (texture != null && info != null) {
            double scale = Math.min((double) blockWidth / info.width(), (double) blockHeight / info.height());
            int drawWidth = Math.max(1, (int) Math.round(info.width() * scale));
            int drawHeight = Math.max(1, (int) Math.round(info.height() * scale));
            graphics.blit(texture, box.getX() + (box.getWidth() - drawWidth) / 2,
                    imageTop + 1 + (blockHeight - drawHeight) / 2, 0, 0,
                    drawWidth, drawHeight, drawWidth, drawHeight);
        } else {
            BookImageCache.requestIfMissing(imageId);
            graphics.fill(imageX, imageTop + 1, imageX + blockWidth, imageTop + 1 + blockHeight, 0x55332211);
            graphics.drawCenteredString(Minecraft.getInstance().font, Component.literal("imagem"),
                    box.getX() + box.getWidth() / 2, imageTop + 17, 0xFFE2B344);
        }
    }

    /** Draws this spread's sidecar illustration objects over the text. */
    private void auroraBooks$drawSidecars(GuiGraphics graphics, double mouseX, double mouseY) {
        var entries = BookIllustrations.read(bookStack);
        int hovered = -1;
        for (int i = entries.size() - 1; i >= 0; i--) {
            var entry = entries.get(i);
            TextBox box = auroraBooks$boxFor(entry);
            if (box != null && mouseX >= box.getX() + entry.x() && mouseX < box.getX() + entry.x() + entry.width()
                    && mouseY >= box.getY() + entry.y() && mouseY < box.getY() + entry.y() + entry.height()) {
                hovered = i;
                break;
            }
        }
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            TextBox box = auroraBooks$boxFor(entry);
            if (box != null) auroraBooks$drawIllustration(graphics, box, entry, i, i == hovered);
        }
    }

    private void auroraBooks$drawIllustration(GuiGraphics graphics, TextBox box,
                                              BookIllustrations.Entry entry, int fullIndex, boolean hovered) {
        int x = box.getX() + entry.x();
        int y = box.getY() + entry.y();
        int w = entry.width();
        int h = entry.height();
        var info = BookImageCache.infoBySlot(entry.slot());
        var texture = BookImageCache.textureForSlot(entry.slot());
        if (texture != null && info != null) {
            int srcW = Math.max(1, (int) Math.round(info.width() * entry.cropW()));
            int srcH = Math.max(1, (int) Math.round(info.height() * entry.cropH()));
            double scale = Math.min((double) w / srcW, (double) h / srcH);
            int drawWidth = Math.max(1, (int) Math.round(srcW * scale));
            int drawHeight = Math.max(1, (int) Math.round(srcH * scale));
            int u = (int) Math.round(entry.cropX() * info.width());
            int v = (int) Math.round(entry.cropY() * info.height());
            graphics.blit(texture, x + (w - drawWidth) / 2, y + (h - drawHeight) / 2,
                    drawWidth, drawHeight, u, v, srcW, srcH, info.width(), info.height());
        } else {
            BookImageCache.requestSlot(entry.slot());
            graphics.fill(x, y, x + w, y + h, 0x55332211);
            graphics.drawCenteredString(Minecraft.getInstance().font, Component.literal("imagem"),
                    x + w / 2, y + h / 2 - 4, 0xFFE2B344);
        }
        boolean selected = fullIndex == auroraBooks$dragIndex || fullIndex == auroraBooks$cropIndex;
        if (selected) {
            int selectionColor = 0xFF0077FF;
            graphics.fill(x, y, x + w, y + 2, selectionColor);
            graphics.fill(x, y + h - 2, x + w, y + h, selectionColor);
            graphics.fill(x, y, x + 2, y + h, selectionColor);
            graphics.fill(x + w - 2, y, x + w, y + h, selectionColor);
        }
        if (selected || hovered) {
            int[][] corners = {{x, y}, {x + w, y}, {x, y + h}, {x + w, y + h}};
            for (int[] corner : corners) {
                graphics.fill(corner[0] - 3, corner[1] - 3, corner[0] + 4, corner[1] + 4, 0xFF0077FF);
            }
        }
    }

    // Sidecar dragging (driven by SidecarDragEvents via Forge screen events):
    // move a picture, resize it by its corners (aspect locked), double-click to
    // crop (drag pans the crop window, corners resize it; click outside exits).
    @Override
    public boolean auroraBooks$tryStartDrag(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        var entries = BookIllustrations.read(bookStack);
        if (auroraBooks$cropIndex >= 0 && auroraBooks$cropIndex < entries.size()) {
            var cropEntry = entries.get(auroraBooks$cropIndex);
            TextBox cropBox = auroraBooks$boxFor(cropEntry);
            if (cropBox != null) {
                int rx = cropBox.getX() + cropEntry.x();
                int ry = cropBox.getY() + cropEntry.y();
                int corner = auroraBooks$hitCorner(mouseX, mouseY, rx, ry, cropEntry.width(), cropEntry.height());
                if (corner >= 0) {
                    auroraBooks$beginDrag(auroraBooks$cropIndex, 3, corner, mouseX, mouseY, cropEntry);
                    return true;
                }
                if (mouseX >= rx && mouseX < rx + cropEntry.width()
                        && mouseY >= ry && mouseY < ry + cropEntry.height()) {
                    auroraBooks$beginDrag(auroraBooks$cropIndex, 2, -1, mouseX, mouseY, cropEntry);
                    return true;
                }
            }
            auroraBooks$cropIndex = -1;
        }
        for (int i = entries.size() - 1; i >= 0; i--) {
            var entry = entries.get(i);
            TextBox box = auroraBooks$boxFor(entry);
            if (box == null) continue;
            int rx = box.getX() + entry.x();
            int ry = box.getY() + entry.y();
            if (mouseX < rx || mouseX >= rx + entry.width() || mouseY < ry || mouseY >= ry + entry.height()) continue;
            long now = System.currentTimeMillis();
            if (i == auroraBooks$lastClickIndex && now - auroraBooks$lastClickTime < 300) {
                auroraBooks$cropIndex = i;
                auroraBooks$lastClickIndex = -1;
                return true;
            }
            auroraBooks$lastClickIndex = i;
            auroraBooks$lastClickTime = now;
            int corner = auroraBooks$hitCorner(mouseX, mouseY, rx, ry, entry.width(), entry.height());
            auroraBooks$beginDrag(i, corner >= 0 ? 1 : 0, corner, mouseX, mouseY, entry);
            auroraBooks$dragOffsetX = (int) mouseX - rx;
            auroraBooks$dragOffsetY = (int) mouseY - ry;
            return true;
        }
        return false;
    }

    @Override
    public boolean auroraBooks$dragTo(double mouseX, double mouseY) {
        if (auroraBooks$dragIndex < 0) return false;
        var entries = new ArrayList<>(BookIllustrations.read(bookStack));
        if (auroraBooks$dragIndex >= entries.size()) {
            auroraBooks$dragIndex = -1;
            return false;
        }
        var entry = entries.get(auroraBooks$dragIndex);
        TextBox box = auroraBooks$boxFor(entry);
        if (box == null) {
            auroraBooks$dragIndex = -1;
            return false;
        }
        int mx = (int) mouseX;
        int my = (int) mouseY;
        BookIllustrations.Entry updated = entry;
        switch (auroraBooks$dragMode) {
            case 2 -> {
                float ncx = clamp01(auroraBooks$origCropX
                        - (mx - auroraBooks$dragStartX) / (float) entry.width() * auroraBooks$origCropW,
                        0f, 1f - auroraBooks$origCropW);
                float ncy = clamp01(auroraBooks$origCropY
                        - (my - auroraBooks$dragStartY) / (float) entry.height() * auroraBooks$origCropH,
                        0f, 1f - auroraBooks$origCropH);
                updated = new BookIllustrations.Entry(entry.page(), entry.slot(), entry.x(), entry.y(),
                        entry.width(), entry.height(), ncx, ncy, auroraBooks$origCropW, auroraBooks$origCropH);
            }
            case 3 -> {
                float ncw = clamp01(auroraBooks$origCropW
                        + (mx - auroraBooks$dragStartX) / (float) entry.width() * auroraBooks$origCropW,
                        0.08f, 1f - auroraBooks$origCropX);
                float nch = auroraBooks$origCropH;
                var info = com.aurorastudios.books.client.BookImageCache.infoBySlot(entry.slot());
                if (info != null && info.width() > 0 && info.height() > 0) {
                    nch = ncw * info.width() * entry.height() / (float) (info.height() * entry.width());
                    if (nch > 1f - auroraBooks$origCropY) {
                        nch = 1f - auroraBooks$origCropY;
                        ncw = nch * info.height() * entry.width() / (float) (info.width() * entry.height());
                    }
                    nch = Math.max(0.08f, nch);
                }
                updated = new BookIllustrations.Entry(entry.page(), entry.slot(), entry.x(), entry.y(),
                        entry.width(), entry.height(), auroraBooks$origCropX, auroraBooks$origCropY, ncw, nch);
            }
            case 1 -> {
                int ow = auroraBooks$origW;
                int oh = auroraBooks$origH;
                int ox = auroraBooks$origX;
                int oy = auroraBooks$origY;
                float aspect = (float) oh / ow;
                int nw = ow;
                int nh = oh;
                int nx = ox;
                int ny = oy;
                switch (auroraBooks$dragCorner) {
                    case 0 -> {
                        int anchorRight = ox + ow;
                        int anchorBottom = oy + oh;
                        nw = clampInt(anchorRight - (mx - box.getX()), 16, anchorRight);
                        nh = Math.max(12, Math.round(nw * aspect));
                        if (nh > anchorBottom) { nh = anchorBottom; nw = Math.max(16, Math.round(nh / aspect)); }
                        nx = anchorRight - nw;
                        ny = anchorBottom - nh;
                    }
                    case 1 -> {
                        int anchorBottom = oy + oh;
                        nw = clampInt(ow + (mx - auroraBooks$dragStartX), 16, box.getWidth() - ox);
                        nh = Math.max(12, Math.round(nw * aspect));
                        if (nh > anchorBottom) { nh = anchorBottom; nw = Math.max(16, Math.round(nh / aspect)); }
                        ny = anchorBottom - nh;
                    }
                    case 2 -> {
                        int anchorRight = ox + ow;
                        nw = clampInt(anchorRight - (mx - box.getX()), 16, anchorRight);
                        nh = Math.max(12, Math.round(nw * aspect));
                        if (oy + nh > 128) { nh = 128 - oy; nw = Math.max(16, Math.round(nh / aspect)); }
                        nx = anchorRight - nw;
                    }
                    default -> {
                        nw = clampInt(ow + (mx - auroraBooks$dragStartX), 16, box.getWidth() - ox);
                        nh = Math.max(12, Math.round(nw * aspect));
                        if (oy + nh > 128) { nh = 128 - oy; nw = Math.max(16, Math.round(nh / aspect)); }
                    }
                }
                updated = new BookIllustrations.Entry(entry.page(), entry.slot(), nx, ny, nw, nh,
                        entry.cropX(), entry.cropY(), entry.cropW(), entry.cropH());
            }
            default -> {
                int nx = Math.max(0, Math.min(Math.max(0, box.getWidth() - entry.width()),
                        mx - box.getX() - auroraBooks$dragOffsetX));
                int ny = Math.max(0, Math.min(Math.max(0, box.getHeight() - entry.height()),
                        my - box.getY() - auroraBooks$dragOffsetY));
                updated = new BookIllustrations.Entry(entry.page(), entry.slot(), nx, ny,
                        entry.width(), entry.height(),
                        entry.cropX(), entry.cropY(), entry.cropW(), entry.cropH());
            }
        }
        entries.set(auroraBooks$dragIndex, updated);
        BookIllustrations.write(bookStack, entries);
        return true;
    }

    @Override
    public boolean auroraBooks$endDrag() {
        if (auroraBooks$dragIndex < 0) return false;
        auroraBooks$dragIndex = -1;
        auroraBooks$dragMode = 0;
        return true;
    }

    private TextBox auroraBooks$boxFor(BookIllustrations.Entry entry) {
        return entry.page() == currentSpread * 2 ? leftPageTextBox
                : entry.page() == currentSpread * 2 + 1 ? rightPageTextBox : null;
    }

    private void auroraBooks$beginDrag(int index, int mode, int corner, double mouseX, double mouseY,
                                       BookIllustrations.Entry entry) {
        auroraBooks$dragIndex = index;
        auroraBooks$dragMode = mode;
        auroraBooks$dragCorner = corner;
        auroraBooks$dragStartX = (int) mouseX;
        auroraBooks$dragStartY = (int) mouseY;
        auroraBooks$origX = entry.x();
        auroraBooks$origY = entry.y();
        auroraBooks$origW = entry.width();
        auroraBooks$origH = entry.height();
        auroraBooks$origCropX = entry.cropX();
        auroraBooks$origCropY = entry.cropY();
        auroraBooks$origCropW = entry.cropW();
        auroraBooks$origCropH = entry.cropH();
    }

    private static int auroraBooks$hitCorner(double mouseX, double mouseY, int rx, int ry, int w, int h) {
        int[][] corners = {{rx, ry}, {rx + w, ry}, {rx, ry + h}, {rx + w, ry + h}};
        for (int i = 0; i < corners.length; i++) {
            double dx = mouseX - corners[i][0];
            double dy = mouseY - corners[i][1];
            if (dx * dx + dy * dy <= 121) return i;
        }
        return -1;
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(Math.max(min, max), value));
    }

    private static float clamp01(float value, float min, float max) {
        return Math.max(min, Math.min(Math.max(min, max), value));
    }

    /** Toggles crop mode for the first illustration on the focused page (toolbar Cortar button). */
    private void auroraBooks$toggleCrop() {
        TextBox target = auroraBooks$lastPageTextBox != null ? auroraBooks$lastPageTextBox : leftPageTextBox;
        int page = currentSpread * 2 + (target == rightPageTextBox ? 1 : 0);
        var entries = BookIllustrations.read(bookStack);
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).page() == page) {
                auroraBooks$cropIndex = auroraBooks$cropIndex == i ? -1 : i;
                return;
            }
        }
    }

    /**
     * Syncs sidecar changes to the server copy of this book (the client writes its
     * local stack copy; the saved/authoritative stack lives server-side). Sent once
     * per change while not dragging; the final state goes out after release.
     */
    private void auroraBooks$syncSidecar() {
        if (auroraBooks$dragIndex >= 0) return;
        var entries = BookIllustrations.read(bookStack);
        String signature = entries.toString();
        if (signature.equals(auroraBooks$lastSyncedSidecar)) return;
        auroraBooks$lastSyncedSidecar = signature;
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        int slot = hand == InteractionHand.OFF_HAND ? 40 : player.getInventory().selected;
        var held = slot == 40 ? player.getOffhandItem() : player.getInventory().getItem(slot);
        if (held != bookStack && !ItemStack.isSameItemSameTags(held, bookStack)) return;
        BookImagePackets.CHANNEL.sendToServer(
                new BookImagePackets.SidecarSyncC2S(slot, BookIllustrations.toTag(entries)));
    }

    /** "3 páginas · 412 palavras" for the document bar, trailing blank pages excluded. */
    private String auroraBooks$counterText() {
        int effectivePages = pages.size();
        while (effectivePages > 1 && pages.get(effectivePages - 1).isBlank()) effectivePages--;
        int words = 0;
        for (String page : pages) {
            for (String token : page.replaceAll("§.", "").split("\\s+")) {
                if (!token.isBlank()) words++;
            }
        }
        String pagesLabel = effectivePages == 1 ? "1 página" : effectivePages + " páginas";
        String wordsLabel = words == 1 ? "1 palavra" : words + " palavras";
        return pagesLabel + " · " + wordsLabel;
    }

    // m_6375_ = Screen#mouseClicked (SRG). The class is remap=false and production Scholar is SRG-named.
    @Inject(method = "m_6375_", at = @At("HEAD"))
    private void auroraBooks$trackPageTarget(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if (leftPageTextBox != null && leftPageTextBox.isMouseOver(mouseX, mouseY)) {
            auroraBooks$lastPageTextBox = leftPageTextBox;
        } else if (rightPageTextBox != null && rightPageTextBox.isMouseOver(mouseX, mouseY)) {
            auroraBooks$lastPageTextBox = rightPageTextBox;
        }
    }

    private void auroraBooks$refreshText(net.minecraft.client.gui.screens.Screen screen) {
        for (GuiEventListener child : screen.children()) {
            if (child instanceof TextBox textBox) {
                textBox.getDisplayCache().scheduleUpdate();
            }
        }
    }

    @Inject(method = "setPageText", at = @At("HEAD"), cancellable = true)
    private void auroraBooks$flowOverflow(Spread.Side side, String text, CallbackInfo ci) {
        int pageIndex = side.getPageIndexFromSpread(currentSpread);
        while (pages.size() <= pageIndex && pages.size() < 100) pages.add("");
        if (pageIndex < 0 || pageIndex >= pages.size()) return;

        TextBox box = side == Spread.Side.LEFT ? leftPageTextBox : rightPageTextBox;
        if (!text.contains("\f") && BookPageFlow.fits(text, box.getFont(), box.getWidth(), box.getHeight())) return;

        List<String> before = new ArrayList<>(pages);
        StringBuilder continuous = new StringBuilder(text);
        for (int i = pageIndex + 1; i < before.size(); i++) {
            if (!before.get(i).isEmpty()) {
                if (!continuous.isEmpty()) continuous.append('\n');
                continuous.append(before.get(i));
            }
        }

        int availablePages = Math.max(1, 100 - pageIndex);
        List<String> flowed = BookPageFlow.split(continuous.toString(), box.getFont(),
                box.getWidth(), box.getHeight(), availablePages);
        List<String> after = new ArrayList<>(before.subList(0, pageIndex));
        after.addAll(flowed);

        Change change = Change.create(
                () -> auroraBooks$applyPages(after),
                () -> auroraBooks$applyPages(before));
        change.apply();
        getHistory().add(change);
        ci.cancel();
    }

    private void auroraBooks$applyPages(List<String> value) {
        pages.clear();
        pages.addAll(value);
        bookModified = true;
        setTextBoxes(false);
    }
}
