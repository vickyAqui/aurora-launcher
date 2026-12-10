package com.aurorastudios.books.mixin;

import com.aurorastudios.books.client.BookFontManager;
import com.aurorastudios.books.client.BookTextPalette;
import io.github.mortuusars.scholar.client.gui.widget.textbox.TextBox;
import io.github.mortuusars.scholar.client.gui.widget.textbox.display.Line;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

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
        for (Line line : lines) {
            graphics.drawString(font, BookFontManager.visual(line.getString(), ink),
                    ((TextBox) (Object) this).getX() + line.x(),
                    ((TextBox) (Object) this).getY() + line.y(), ink, false);
        }
    }
}
