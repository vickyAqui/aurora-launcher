package com.aurorastudios.books.mixin;

import com.aurorastudios.books.BookTokens;
import com.aurorastudios.books.server.BookIllustrations;
import com.aurorastudios.books.client.BookFontManager;
import com.aurorastudios.books.client.BookImageCache;
import com.aurorastudios.books.client.BookPageMarkup;
import com.aurorastudios.books.client.BookTextPalette;
import com.aurorastudios.books.client.BookTitleTracker;
import io.github.mortuusars.scholar.client.gui.screen.SpreadBookScreen;
import io.github.mortuusars.scholar.client.gui.screen.view.BookViewAccess;
import io.github.mortuusars.scholar.client.gui.screen.view.SpreadBookViewScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Locale;

@Mixin(value = SpreadBookViewScreen.class, remap = false)
public abstract class SpreadBookViewScreenMixin extends SpreadBookScreen {
    @Shadow protected BookViewAccess bookAccess;

    protected SpreadBookViewScreenMixin() {
        super(0);
    }

    @org.spongepowered.asm.mixin.injection.Redirect(
            method = "updateAndCacheContentsIfNeeded",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;", remap = true)
    )
    private List<FormattedCharSequence> auroraBooks$splitWithBookStyle(
            Font originalFont, net.minecraft.network.chat.FormattedText text, int width) {
        return originalFont.split(BookFontManager.apply(BookPageMarkup.stripImageMarkers(text)), width);
    }

    @Inject(method = "renderPageContents", at = @At("HEAD"), cancellable = true)
    private void auroraBooks$renderImageBlock(GuiGraphics graphics, List<FormattedCharSequence> lines,
                                               int x, int y, CallbackInfo ci) {
        int rightTextX = leftPos + SpreadBookScreen.TEXT_RIGHT_X;
        int pageIndex = currentSpread * 2 + (x >= rightTextX ? 1 : 0);
        String pageText = bookAccess.getPage(pageIndex).getString();
        String imageId = BookPageMarkup.firstImageId(pageText);
        if (imageId == null) {
            if (BookTokens.containsToken(pageText)) {
                auroraBooks$renderTokenBlock(graphics, lines, x, y, ci);
            }
            return;
        }

        Font font = Minecraft.getInstance().font;
        int imageHeight = 46;
        int maxTextLines = Math.max(0, (SpreadBookScreen.TEXT_HEIGHT - imageHeight) / font.lineHeight);
        if (lines.size() > maxTextLines) {
            // Never swallow text that did not leave room for the image block.
            ci.cancel();
            for (int i = 0; i < lines.size(); i++) {
                graphics.drawString(font, lines.get(i), x, y + i * font.lineHeight,
                        BookTextPalette.current().argb(), false);
            }
            return;
        }

        // Anchored picture object: text before the marker and after it are two
        // segments around the image band (top: everything below the band;
        // middle: band at the split line; bottom: text untouched, band last).
        int[] range = BookPageMarkup.firstImageRange(pageText);
        String beforeMarker = range != null ? pageText.substring(0, range[0]) : "";
        int markerLine = Math.min(lines.size(),
                BookPageMarkup.countDisplayLines(beforeMarker, font, SpreadBookScreen.TEXT_WIDTH));
        String anchor = BookPageMarkup.imageAnchor(pageText);
        int imageTop = switch (anchor) {
            case "top" -> y;
            case "middle" -> Math.min(y + markerLine * font.lineHeight,
                    y + SpreadBookScreen.TEXT_HEIGHT - imageHeight);
            default -> y + SpreadBookScreen.TEXT_HEIGHT - imageHeight;
        };
        int beforeOffset = "top".equals(anchor) ? imageHeight : 0;
        int afterOffset = "bottom".equals(anchor) ? 0 : imageHeight;

        ci.cancel();
        for (int i = 0; i < lines.size(); i++) {
            int drawY = y + i * font.lineHeight + (i < markerLine ? beforeOffset : afterOffset);
            graphics.drawString(font, lines.get(i), x, drawY,
                    BookTextPalette.current().argb(), false);
        }

        int blockWidth = 100;
        int blockHeight = 42;
        int imageX = x + (SpreadBookScreen.TEXT_WIDTH - blockWidth) / 2;
        int imageY = imageTop + 1;
        var texture = BookImageCache.texture(imageId);
        var info = BookImageCache.info(imageId);
        if (texture != null && info != null) {
            double scale = Math.min((double) blockWidth / info.width(), (double) blockHeight / info.height());
            int drawWidth = Math.max(1, (int) Math.round(info.width() * scale));
            int drawHeight = Math.max(1, (int) Math.round(info.height() * scale));
            graphics.blit(texture, x + (SpreadBookScreen.TEXT_WIDTH - drawWidth) / 2,
                    imageY + (blockHeight - drawHeight) / 2, 0, 0,
                    drawWidth, drawHeight, drawWidth, drawHeight);
        } else {
            BookImageCache.requestIfMissing(imageId);
            graphics.fill(imageX, imageY, imageX + blockWidth, imageY + blockHeight, 0x55332211);
            graphics.drawCenteredString(font, Component.literal("imagem"),
                    x + SpreadBookScreen.TEXT_WIDTH / 2, imageY + 16, 0xFFE2B344);
        }
    }

    /** Sidecar illustration objects float over the rendered text of their page. */
    @Inject(method = "renderPageContents", at = @At("RETURN"))
    private void auroraBooks$drawSidecarsOnView(GuiGraphics graphics, List<FormattedCharSequence> lines,
                                                int x, int y, CallbackInfo ci) {
        var stack = BookIllustrations.stackForAccess(bookAccess);
        if (stack == null) return;
        int rightTextX = leftPos + SpreadBookScreen.TEXT_RIGHT_X;
        int pageIndex = currentSpread * 2 + (x >= rightTextX ? 1 : 0);
        for (var entry : BookIllustrations.read(stack)) {
            if (entry.page() != pageIndex) continue;
            int ex = x + entry.x();
            int ey = y + entry.y();
            var info = BookImageCache.infoBySlot(entry.slot());
            var texture = BookImageCache.textureForSlot(entry.slot());
            if (texture != null && info != null) {
                int srcW = Math.max(1, (int) Math.round(info.width() * entry.cropW()));
                int srcH = Math.max(1, (int) Math.round(info.height() * entry.cropH()));
                double scale = Math.min((double) entry.width() / srcW,
                        (double) entry.height() / srcH);
                int drawWidth = Math.max(1, (int) Math.round(srcW * scale));
                int drawHeight = Math.max(1, (int) Math.round(srcH * scale));
                int u = (int) Math.round(entry.cropX() * info.width());
                int v = (int) Math.round(entry.cropY() * info.height());
                graphics.blit(texture, ex + (entry.width() - drawWidth) / 2, ey + (entry.height() - drawHeight) / 2,
                        drawWidth, drawHeight, u, v, srcW, srcH, info.width(), info.height());
            } else {
                BookImageCache.requestSlot(entry.slot());
                graphics.fill(ex, ey, ex + entry.width(), ey + entry.height(), 0x55332211);
                graphics.drawCenteredString(Minecraft.getInstance().font, Component.literal("imagem"),
                        ex + entry.width() / 2, ey + entry.height() / 2 - 4, 0xFFE2B344);
            }
        }
    }

    /** Token pages: cumulative Y where token lines take their real image height. */
    private void auroraBooks$renderTokenBlock(GuiGraphics graphics, List<FormattedCharSequence> lines,
                                             int x, int y, CallbackInfo ci) {
        Font font = Minecraft.getInstance().font;
        ci.cancel();
        int cumY = y;
        int bottom = y + SpreadBookScreen.TEXT_HEIGHT;
        for (FormattedCharSequence seq : lines) {
            StringBuilder plain = new StringBuilder();
            seq.accept((index, style, codePoint) -> {
                plain.appendCodePoint(codePoint);
                return true;
            });
            String text = plain.toString();
            if (text.length() == 1 && BookTokens.isToken(text.charAt(0))) {
                int slot = BookTokens.slotOf(text.charAt(0));
                int[] size = BookImageCache.displaySize(slot);
                if (cumY + size[1] > bottom) break;
                var info = BookImageCache.infoBySlot(slot);
                var texture = BookImageCache.textureForSlot(slot);
                if (texture != null && info != null) {
                    double scale = Math.min((double) size[0] / info.width(), (double) size[1] / info.height());
                    int drawWidth = Math.max(1, (int) Math.round(info.width() * scale));
                    int drawHeight = Math.max(1, (int) Math.round(info.height() * scale));
                    graphics.blit(texture, x + (SpreadBookScreen.TEXT_WIDTH - drawWidth) / 2,
                            cumY + (size[1] - drawHeight) / 2, 0, 0,
                            drawWidth, drawHeight, info.width(), info.height());
                } else {
                    BookImageCache.requestSlot(slot);
                    int rectX = x + (SpreadBookScreen.TEXT_WIDTH - size[0]) / 2;
                    graphics.fill(rectX, cumY, rectX + size[0], cumY + size[1], 0x55332211);
                    graphics.drawCenteredString(font, Component.literal("imagem"),
                            x + SpreadBookScreen.TEXT_WIDTH / 2, cumY + size[1] / 2 - 4, 0xFFE2B344);
                }
                cumY += size[1];
                continue;
            }
            if (cumY + font.lineHeight > bottom) break;
            graphics.drawString(font, seq, x, cumY, BookTextPalette.current().argb(), false);
            cumY += font.lineHeight;
        }
    }
}
