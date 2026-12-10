package com.aurorastudios.books.mixin;

import io.github.mortuusars.scholar.client.gui.widget.textbox.display.Line;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Mutable access to Scholar {@link Line} geometry for token-aware layout adjustments. */
@Mixin(value = Line.class, remap = false)
public interface LineAccessors {

    @Accessor("x")
    void auroraBooks$setX(int x);

    @Accessor("y")
    void auroraBooks$setY(int y);

    @Accessor("width")
    void auroraBooks$setWidth(int width);
}
