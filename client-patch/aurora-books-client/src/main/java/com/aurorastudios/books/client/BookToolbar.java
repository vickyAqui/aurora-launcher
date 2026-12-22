package com.aurorastudios.books.client;

import io.github.mortuusars.scholar.client.gui.widget.textbox.TextBox;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Small utility toolbar under Scholar's open book: typeface, ink colour and the
 * illustration gallery. In the edit screen a second, parchment document row
 * ({@link BookDocumentToolbar}) adds vanilla-styled templates and alignment.
 */
public final class BookToolbar {
    public static final int BOOK_WIDTH = 295;
    public static final int BAR_TOP = 184;
    public static final int BUTTON_TOP = 187;
    private static final int BUTTON_HEIGHT = 16;

    private static final int FONT_WIDTH = 60;
    private static final int INK_WIDTH = 46;
    private static final int IMAGE_WIDTH = 32;
    private static final int GAP = 4;

    private BookToolbar() {}

    public static void create(Screen screen, int leftPos, int topPos, boolean editing,
                              Consumer<AbstractWidget> adder, Runnable refresh,
                              @Nullable Runnable imageAction) {
        create(screen, leftPos, topPos, editing, adder, refresh, imageAction, null, null, null, null);
    }

    public static void create(Screen screen, int leftPos, int topPos, boolean editing,
                              Consumer<AbstractWidget> adder, Runnable refresh,
                              @Nullable Runnable imageAction,
                              @Nullable Supplier<TextBox> documentTarget,
                              @Nullable Supplier<List<String>> pagesSupplier,
                              @Nullable Runnable cropAction,
                              @Nullable BooleanSupplier cropActive) {
        int total = totalWidth(editing);
        int x = leftPos + (BOOK_WIDTH - total) / 2;
        int y = topPos + BUTTON_TOP;

        adder.accept(new AuroraBookButton(x, y, FONT_WIDTH, BUTTON_HEIGHT,
                () -> Component.literal("Aa " + BookFontManager.selected().label()),
                button -> {
                    BookFontManager.cycle();
                    refresh.run();
                },
                null, null,
                () -> Component.translatable("aurora_books.toolbar.font")
                        .append(" (" + BookFontManager.selected().label() + ")")));
        x += FONT_WIDTH + GAP;

        adder.accept(new AuroraBookButton(x, y, INK_WIDTH, BUTTON_HEIGHT,
                () -> Component.translatable("aurora_books.toolbar.ink_short"),
                button -> {
                    BookTextPalette.next();
                    refresh.run();
                },
                null,
                () -> BookTextPalette.current().argb(),
                () -> Component.translatable("aurora_books.toolbar.ink")
                        .append(" (" + BookTextPalette.current().name() + ")")));
        x += INK_WIDTH + GAP;

        if (editing && imageAction != null) {
            adder.accept(new AuroraBookButton(x, y, IMAGE_WIDTH, BUTTON_HEIGHT,
                    () -> Component.literal("IMG"),
                    button -> imageAction.run(),
                    Tooltip.create(Component.translatable("aurora_books.toolbar.image")),
                    null));
        }

        if (editing && documentTarget != null) {
            BookDocumentToolbar.create(leftPos, topPos, adder, refresh, documentTarget, pagesSupplier, cropAction, cropActive);
        }
    }

    public static void drawBar(GuiGraphics graphics, int leftPos, int topPos, boolean editing) {
        drawBar(graphics, leftPos, topPos, editing, null);
    }

    public static void drawBar(GuiGraphics graphics, int leftPos, int topPos, boolean editing,
                               @Nullable String counterText) {
        int total = totalWidth(editing);
        int x = leftPos + (BOOK_WIDTH - total) / 2 - 8;
        int y = topPos + BAR_TOP;
        int width = total + 16;

        graphics.fill(x + 2, y + 3, x + width + 2, y + 25, 0x55000000);
        graphics.fill(x, y, x + width, y + 22, 0xFF8C6A2A);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 21, 0xFF2A1809);
        graphics.fill(x + 2, y + 2, x + width - 2, y + 4, 0xFF3E2812);
        graphics.fill(x + 2, y + 18, x + width - 2, y + 20, 0xFF1B0F05);

        // Gilded end caps.
        graphics.fill(x - 3, y + 8, x, y + 14, 0xFF8C6A2A);
        graphics.fill(x + width, y + 8, x + width + 3, y + 14, 0xFF8C6A2A);
        graphics.fill(x - 2, y + 10, x, y + 12, 0xFFE3B44E);
        graphics.fill(x + width, y + 10, x + width + 2, y + 12, 0xFFE3B44E);

        if (editing) {
            BookDocumentToolbar.drawBar(graphics, leftPos, topPos, counterText);
        }
    }

    private static int totalWidth(boolean editing) {
        return FONT_WIDTH + GAP + INK_WIDTH + (editing ? GAP + IMAGE_WIDTH : 0);
    }
}
