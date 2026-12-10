package com.aurorastudios.books.mixin;

import com.aurorastudios.books.client.BookFontManager;
import io.github.mortuusars.scholar.client.gui.widget.textbox.text.Char;
import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(value = Char.class, remap = false)
public abstract class ScholarCharMixin {
    /**
     * Match cursor and wrapping measurements to the selectable book typeface.
     *
     * @author Aurora Studios
     * @reason Measure glyphs with the book typeface instead of Scholar's default font.
     */
    @Overwrite
    public int getWidth(Font font, boolean ignoreNewLine) {
        return BookFontManager.width(font, (Char) (Object) this, ignoreNewLine);
    }
}
