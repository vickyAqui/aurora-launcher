package com.aurorastudios.books.client;

import net.minecraft.world.item.ItemStack;

/** Remembers the written book stack that the currently open Scholar view screen was created from. */
public final class BookTitleTracker {
    private static ItemStack current = ItemStack.EMPTY;

    private BookTitleTracker() {}

    public static void remember(ItemStack stack) {
        current = stack == null ? ItemStack.EMPTY : stack.copy();
    }

    public static ItemStack current() {
        return current;
    }
}
