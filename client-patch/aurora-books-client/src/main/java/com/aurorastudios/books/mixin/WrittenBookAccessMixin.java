package com.aurorastudios.books.mixin;

import com.aurorastudios.books.client.BookTitleTracker;
import io.github.mortuusars.scholar.client.gui.screen.view.BookViewAccess;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BookViewAccess.WrittenBookAccess.class, remap = false)
public abstract class WrittenBookAccessMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void auroraBooks$rememberBookStack(ItemStack stack, CallbackInfo ci) {
        BookTitleTracker.remember(stack);
    }
}
