package com.aurorastudios.books;

/**
 * Single-character image tokens stored in Scholar page text. One Private Use
 * Area char per gallery image (slot 1..128 server-side), so an illustration is
 * a single {@code Char} in Scholar's model: it survives editing, signing, copy/
 * paste and NBT untouched, and token-aware layout can give it a real line
 * height instead of the usual 9px. Server-safe (no client classes).
 */
public final class BookTokens {

    public static final int BASE = 0xE000;
    public static final int MAX_SLOT = 128;

    private BookTokens() {}

    public static boolean isToken(char character) {
        int slot = character - BASE;
        return slot >= 1 && slot <= MAX_SLOT;
    }

    public static int slotOf(char character) {
        return character - BASE;
    }

    public static char charForSlot(int slot) {
        return (char) (BASE + slot);
    }

    public static boolean containsToken(String text) {
        if (text == null) return false;
        for (int i = 0; i < text.length(); i++) {
            if (isToken(text.charAt(i))) return true;
        }
        return false;
    }
}
