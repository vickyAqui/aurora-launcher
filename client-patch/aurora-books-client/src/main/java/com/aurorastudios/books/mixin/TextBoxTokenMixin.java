package com.aurorastudios.books.mixin;

import io.github.mortuusars.scholar.client.gui.widget.textbox.TextBox;
import io.github.mortuusars.scholar.client.gui.widget.textbox.display.Line;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

/**
 * Up/Down navigation by real display lines instead of cursor.y ± 9px, so moving
 * across an image token (whose line is taller than 9px) lands on the right line.
 */
@Mixin(value = TextBox.class, remap = false)
public abstract class TextBoxTokenMixin {

    @Shadow
    @Final
    protected Font font;

    @Overwrite
    public void changeLine(int delta) {
        TextBox self = (TextBox) (Object) this;
        var cache = self.getDisplayCache();
        var cursor = cache.getCursor();
        List<Line> lines = cache.getLines();
        if (lines.isEmpty()) return;
        int current = cache.findLineIndexByCharIndex(self.getEditor().getCursorPos());
        int target = Math.max(0, Math.min(lines.size() - 1, current + delta));
        int index = cache.getCharIndexAtPosition(font, cursor.x, lines.get(target).y());
        self.getEditor().setCursorPos(index, Screen.hasShiftDown());
    }
}
