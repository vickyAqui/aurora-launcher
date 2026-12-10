package com.aurorastudios.books.mixin;

import com.aurorastudios.books.server.BookIllustrations;
import io.github.mortuusars.scholar.client.gui.screen.view.BookViewAccess;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Scholar view accesses discard their ItemStack; remember it (keyed by the
 * access object) so the view screen can render the book's sidecar illustrations.
 */
@Mixin(value = {BookViewAccess.WrittenBookAccess.class, BookViewAccess.WritableBookAccess.class}, remap = false)
public abstract class BookViewAccessMixin {

    @Inject(method = "<init>", at = @At("RETURN"))
    private void auroraBooks$rememberStack(ItemStack stack, CallbackInfo ci) {
        BookIllustrations.rememberAccess(this, stack);
    }
}
