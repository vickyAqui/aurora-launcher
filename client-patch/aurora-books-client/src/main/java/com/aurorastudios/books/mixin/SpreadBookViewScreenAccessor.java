package com.aurorastudios.books.mixin;

import io.github.mortuusars.scholar.client.gui.screen.view.SpreadBookViewScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = SpreadBookViewScreen.class, remap = false)
public interface SpreadBookViewScreenAccessor {
    @Accessor("cachedSpread")
    void auroraBooks$setCachedSpread(int spread);
}
