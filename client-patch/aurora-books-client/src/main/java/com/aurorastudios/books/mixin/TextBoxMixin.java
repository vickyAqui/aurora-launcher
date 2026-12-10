package com.aurorastudios.books.mixin;

import com.aurorastudios.books.BookTokens;
import com.aurorastudios.books.client.BookFontManager;
import com.aurorastudios.books.client.BookImageCache;
import com.aurorastudios.books.client.BookPageMarkup;
import com.aurorastudios.books.client.BookTextPalette;
import io.github.mortuusars.scholar.client.gui.widget.textbox.TextBox;
import io.github.mortuusars.scholar.client.gui.widget.textbox.display.Line;
import io.github.mortuusars.scholar.client.gui.widget.textbox.text.FormattedString;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = TextBox.class, remap = false)
public abstract class TextBoxMixin {
    @Shadow @Final protected Font font;

    /**
     * Keep the selected ink color for unformatted text; Scholar's color codes still override it.
     *
     * @author Aurora Studios
     * @reason Apply the book ink palette and selectable font at render time.
     */
    @Overwrite
    public void renderLines(GuiGraphics graphics, int mouseX, int mouseY, float partialTick,
                           List<Line> lines, int ignoredColor) {
        int ink = BookTextPalette.current().argb();
        List<FormattedString> lineTexts = new ArrayList<>();
        for (Line line : lines) lineTexts.add(line.getString());
        List<FormattedString> prepared = BookPageMarkup.renderLines(lineTexts);
        TextBox self = (TextBox) (Object) this;
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            int drawX = self.getX() + line.x();
            int drawY = self.getY() + line.y();
            String plain = prepared.get(i).toStringWithoutFormatting();
            if (plain.length() == 1 && BookTokens.isToken(plain.charAt(0))) {
                int slot = BookTokens.slotOf(plain.charAt(0));
                int[] size = BookImageCache.displaySize(slot);
                var info = BookImageCache.infoBySlot(slot);
                var texture = BookImageCache.textureForSlot(slot);
                if (texture != null && info != null) {
                    double scale = Math.min((double) size[0] / info.width(), (double) size[1] / info.height());
                    int drawWidth = Math.max(1, (int) Math.round(info.width() * scale));
                    int drawHeight = Math.max(1, (int) Math.round(info.height() * scale));
                    graphics.blit(texture, drawX + (size[0] - drawWidth) / 2, drawY + (size[1] - drawHeight) / 2,
                            drawWidth, drawHeight, 0, 0, info.width(), info.height(), info.width(), info.height());
                } else {
                    BookImageCache.requestSlot(slot);
                    graphics.fill(drawX, drawY, drawX + size[0], drawY + size[1], 0x55332211);
                    graphics.drawCenteredString(font, Component.literal("imagem"),
                            drawX + size[0] / 2, drawY + size[1] / 2 - 4, 0xFFE2B344);
                }
                continue;
            }
            graphics.drawString(font, BookFontManager.visual(prepared.get(i), ink), drawX, drawY, ink, false);
        }
    }
}
