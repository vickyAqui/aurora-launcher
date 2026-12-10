package com.aurorastudios.books.mixin;

import com.aurorastudios.books.server.BookIllustrations;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.BookCloningRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Carries sidecar illustrations into book copies made by the cloning recipe. */
@Mixin(BookCloningRecipe.class)
public abstract class SidecarCloneMixin {

    @Inject(method = "assemble", at = @At("RETURN"))
    private void auroraBooks$copyOnClone(CraftingContainer container, RegistryAccess access,
                                         CallbackInfoReturnable<ItemStack> cir) {
        ItemStack result = cir.getReturnValue();
        if (result == null || result.isEmpty()) return;
        if (!BookIllustrations.read(result).isEmpty()) return;
        for (int i = 0; i < container.getContainerSize(); i++) {
            var entries = BookIllustrations.read(container.getItem(i));
            if (!entries.isEmpty()) {
                BookIllustrations.write(result, entries);
                return;
            }
        }
    }
}
