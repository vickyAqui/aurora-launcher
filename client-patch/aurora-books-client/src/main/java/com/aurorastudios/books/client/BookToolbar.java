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
 * Unified editor dock below Scholar's open book: one leather-and-gold frame
 * matching the book width, with a tool row (typeface, ink, gallery) and — in
 * the edit screen — two parchment document rows ({@link BookDocumentToolbar})
 * plus a centered word/page counter footer.
 */
public final class BookToolbar {
    public static final int BOOK_WIDTH = 295;
    public static final int BAR_TOP = 184;
    public static final int BUTTON_TOP = 187;
    public static final int DOCK_HEIGHT = 84;
    private static final int BUTTON_HEIGHT = 16;

    private static final int FONT_WIDTH = 90;
    private static final int SIZE_WIDTH = 22;
    private static final int SIZE_GAP = 2;
    private static final int INK_WIDTH = 46;
    private static final int IMAGE_WIDTH = 40;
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
                () -> {
                    BookFontManager.Choice choice = BookFontManager.selected();
                    var label = Component.literal("Aa " + choice.label());
                    var activeFont = BookFontManager.activeFont();
                    if (activeFont != null) label = label.withStyle(style -> style.withFont(activeFont));
                    return label;
                },
                button -> {
                    BookFontManager.cycle();
                    refresh.run();
                },
                null, null,
                () -> Component.translatable("aurora_books.toolbar.font")
                        .append(" (" + BookFontManager.selected().label() + " · "
                                + (BookFontManager.activeFont() == null
                                        ? "100" : BookFontManager.sizePercent()) + "%)")));
        x += FONT_WIDTH + GAP;

        adder.accept(new AuroraBookButton(x, y, SIZE_WIDTH, BUTTON_HEIGHT,
                () -> Component.literal("A-"),
                button -> {
                    BookFontManager.stepSize(-1);
                    refresh.run();
                },
                null, null,
                () -> Component.translatable("aurora_books.toolbar.size_down_tip")
                        .append(" (" + BookFontManager.sizePercent() + "%)")));
        x += SIZE_WIDTH + SIZE_GAP;

        adder.accept(new AuroraBookButton(x, y, SIZE_WIDTH, BUTTON_HEIGHT,
                () -> Component.literal("A+"),
                button -> {
                    BookFontManager.stepSize(1);
                    refresh.run();
                },
                null, null,
                () -> Component.translatable("aurora_books.toolbar.size_up_tip")
                        .append(" (" + BookFontManager.sizePercent() + "%)")));
        x += SIZE_WIDTH + GAP;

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
        int x = leftPos;
        int y = topPos + BAR_TOP;
        int width = BOOK_WIDTH;
        int height = editing ? DOCK_HEIGHT : 28;

        // Single leather frame, aligned with the book spread.
        graphics.fill(x + 3, y + 3, x + width + 3, y + height + 3, 0x55000000);
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, 0xFF9A7432);
        graphics.fill(x, y, x + width, y + height, 0xF2241509);
        graphics.fill(x + 2, y + 2, x + width - 2, y + 4, 0xFF4A3118);
        graphics.fill(x + 2, y + height - 3, x + width - 2, y + height - 1, 0xFF140B04);
        graphics.fill(x + 2, y + 2, x + 4, y + height - 2, 0xFF3A2512);
        graphics.fill(x + width - 4, y + 2, x + width - 2, y + height - 2, 0xFF3A2512);

        // Gilded end caps / corner studs.
        graphics.fill(x - 3, y + 8, x, y + 16, 0xFF9A7432);
        graphics.fill(x + width, y + 8, x + width + 3, y + 16, 0xFF9A7432);
        graphics.fill(x - 2, y + 10, x, y + 14, 0xFFE3B44E);
        graphics.fill(x + width, y + 10, x + width + 2, y + 14, 0xFFE3B44E);
        graphics.fill(x + 3, y + 3, x + 5, y + 5, 0xFFE3B44E);
        graphics.fill(x + width - 5, y + 3, x + width - 3, y + 5, 0xFFE3B44E);

        if (editing) {
            // Hairline separating the tool row from the parchment document rows.
            graphics.fill(x + 10, y + 20, x + width - 10, y + 21, 0x806B4A);
            BookDocumentToolbar.drawBar(graphics, leftPos, topPos, counterText);
        }
    }

    private static int totalWidth(boolean editing) {
        return FONT_WIDTH + GAP + SIZE_WIDTH + SIZE_GAP + SIZE_WIDTH + GAP + INK_WIDTH
                + (editing ? GAP + IMAGE_WIDTH : 0);
    }
}
