package com.aurorastudios.books.mixin;

import com.aurorastudios.books.BookTokens;
import com.aurorastudios.books.client.BookImageCache;
import io.github.mortuusars.scholar.client.gui.widget.textbox.display.FormattedStringDisplayCache;
import io.github.mortuusars.scholar.client.gui.widget.textbox.display.HorizontalAlignment;
import io.github.mortuusars.scholar.client.gui.widget.textbox.display.Line;
import io.github.mortuusars.scholar.client.gui.widget.textbox.text.FormattedString;
import io.github.mortuusars.scholar.client.gui.widget.textbox.text.FormattedStringEditor;
import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Objects;

/**
 * Makes image tokens real layout lines in Scholar's display cache: after the
 * vanilla split, token lines get their image height/width (centered per current
 * alignment) and every following line shifts down accordingly. Click hit-testing
 * then maps screen Y through the same ranges, so cursor, selection and clicks
 * stay coherent with what is drawn.
 */
@Mixin(value = FormattedStringDisplayCache.class, remap = false)
public abstract class TokenLineLayoutMixin {

    private static final int auroraBooks$LINE_HEIGHT = 9;

    @Shadow
    protected FormattedStringEditor editor;

    @Inject(method = "splitLines", at = @At("RETURN"))
    private void auroraBooks$adjustTokenLines(FormattedString text, Font font, int width,
                                              HorizontalAlignment alignment,
                                              CallbackInfoReturnable<List<Line>> cir) {
        List<Line> lines = cir.getReturnValue();
        int cumY = 0;
        for (Line line : lines) {
            LineAccessors accessors = (LineAccessors) (Object) line;
            String plain = line.getString().toStringWithoutFormatting().replace("\n", "");
            if (plain.length() == 1 && BookTokens.isToken(plain.charAt(0))) {
                int[] size = BookImageCache.displaySize(BookTokens.slotOf(plain.charAt(0)));
                accessors.auroraBooks$setWidth(size[0]);
                accessors.auroraBooks$setX(alignment.align(width, size[0]));
                accessors.auroraBooks$setY(cumY);
                cumY += size[1];
            } else {
                accessors.auroraBooks$setY(cumY);
                cumY += auroraBooks$LINE_HEIGHT;
            }
        }
    }

    @Overwrite
    public int getCharIndexAtPosition(Font font, int x, int y) {
        Objects.requireNonNull(font);
        if (y < 0) return 0;
        List<Line> lines = ((FormattedStringDisplayCache) (Object) this).getLines();
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            int bottom = i + 1 < lines.size() ? lines.get(i + 1).y() : line.y() + auroraBooks$lineHeight(line);
            if (y < bottom) return line.indexAtWidth(font, x - line.x());
        }
        return editor.length();
    }

    private int auroraBooks$lineHeight(Line line) {
        String plain = line.getString().toStringWithoutFormatting().replace("\n", "");
        if (plain.length() == 1 && BookTokens.isToken(plain.charAt(0))) {
            return BookImageCache.displaySize(BookTokens.slotOf(plain.charAt(0)))[1];
        }
        return auroraBooks$LINE_HEIGHT;
    }
}
