package com.aurorastudios.books.client;

import java.util.List;

/** Default ink choices; Scholar's per-character formatting toolbar remains available too. */
public final class BookTextPalette {
    private static final List<Ink> COLORS = List.of(
            new Ink("Sepia", 0xFF33271B),
            new Ink("Preto", 0xFF211B17),
            new Ink("Azul", 0xFF243F69),
            new Ink("Vinho", 0xFF6D2831),
            new Ink("Verde", 0xFF31543E),
            new Ink("Violeta", 0xFF563C70),
            new Ink("Ouro", 0xFF916A17),
            new Ink("Cinza", 0xFF4F4A43)
    );
    private static int selected;

    private BookTextPalette() {}

    public record Ink(String name, int argb) {}

    public static Ink current() {
        return COLORS.get(selected);
    }

    public static Ink next() {
        selected = (selected + 1) % COLORS.size();
        return current();
    }
}
