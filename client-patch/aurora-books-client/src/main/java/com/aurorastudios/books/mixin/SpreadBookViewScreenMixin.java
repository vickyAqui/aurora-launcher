package com.aurorastudios.books.mixin;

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
        if (imageId == null) return;

        Font font = Minecraft.getInstance().font;
        int imageHeight = 46;
        int imageTop = y + SpreadBookScreen.TEXT_HEIGHT - imageHeight;
        int maxTextLines = Math.max(0, (imageTop - y - 4) / font.lineHeight);
        if (lines.size() > maxTextLines) {
            // Never swallow text that did not leave room for the image block.
            for (int i = 0; i < lines.size(); i++) {
                graphics.drawString(font, lines.get(i), x, y + i * font.lineHeight,
                        BookTextPalette.current().argb(), false);
            }
            return;
        }

        ci.cancel();
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(font, lines.get(i), x, y + i * font.lineHeight,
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
}
