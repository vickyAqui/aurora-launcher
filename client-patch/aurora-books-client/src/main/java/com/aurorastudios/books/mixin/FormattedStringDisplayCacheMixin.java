package com.aurorastudios.books.mixin;

import com.aurorastudios.books.client.BookFontManager;
import com.aurorastudios.books.client.BookTextPalette;
import io.github.mortuusars.scholar.client.gui.widget.textbox.text.FormattedString;
import io.github.mortuusars.scholar.client.gui.widget.textbox.display.FormattedStringDisplayCache;
import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = FormattedStringDisplayCache.class, remap = false)
public abstract class FormattedStringDisplayCacheMixin {
    @Redirect(method = "updateCursor",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;width(Ljava/lang/String;)I", remap = true))
    private int auroraBooks$measureUsingSelectedFont(Font font, String text) {
        return font.width(BookFontManager.formatted(FormattedString.parse(text), BookTextPalette.current().argb()));
    }
}
