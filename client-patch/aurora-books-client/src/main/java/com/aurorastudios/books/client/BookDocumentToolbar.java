package com.aurorastudios.books.client;

import io.github.mortuusars.scholar.client.gui.widget.textbox.TextBox;
import io.github.mortuusars.scholar.client.gui.widget.textbox.display.HorizontalAlignment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Vanilla-styled document rows for the Scholar edit screen: parchment buttons that
 * insert ready-made PT-BR document blocks (title, section heading, letter, minutes,
 * list, quote), generate an index from bold headings, stamp today's date, force a
 * page break, and align the current page. Everything is plain Scholar text with
 * {@code §} codes on the parchment spread — no separate editor window — and the
 * existing page flow spreads overflow (and honors {@code \f} page breaks) across pages.
 */
public final class BookDocumentToolbar {

    private static final int BUTTON_HEIGHT = 16;
    private static final int GAP = 4;
    private static final int GROUP_GAP = 10;

    private static final int TITLE_WIDTH = 42;
    private static final int SECTION_WIDTH = 42;
    private static final int LETTER_WIDTH = 38;
    private static final int MINUTES_WIDTH = 34;
    private static final int LIST_WIDTH = 36;
    private static final int ALIGN_LEFT_WIDTH = 28;
    private static final int ALIGN_CENTER_WIDTH = 40;
    private static final int ALIGN_RIGHT_WIDTH = 28;

    private static final int TOTAL_WIDTH = TITLE_WIDTH + SECTION_WIDTH + LETTER_WIDTH
            + MINUTES_WIDTH + LIST_WIDTH + ALIGN_LEFT_WIDTH + ALIGN_CENTER_WIDTH + ALIGN_RIGHT_WIDTH
            + GAP * 6 + GROUP_GAP;

    private static final int INDEX_WIDTH = 44;
    private static final int DATE_WIDTH = 36;
    private static final int QUOTE_WIDTH = 50;
    private static final int BREAK_WIDTH = 52;
    private static final int CROP_WIDTH = 48;
    private static final int ROW2_WIDTH = INDEX_WIDTH + DATE_WIDTH + QUOTE_WIDTH + BREAK_WIDTH + CROP_WIDTH + GAP * 4;

    private static final Pattern CHAPTER_PATTERN = Pattern.compile("Capítulo\\s+[IVXLCDM]+");

    // Placeholder lines stay short: the default font is wider than a char count
    // suggests, and long padded lines wrap mid-title on the page.
    private static final String TITLE_BLOCK =
            "\n§r§l§0          Título§r\n§r§8     Aurora Studios§r\n\n";
    private static final String LETTER_BLOCK =
            "\n§r§8         Aurora, 2026§r\n"
                    + "\n§rQuerido amigo,§r\n"
                    + "\n§rEscreva aqui a sua mensagem e continue esta carta com as suas próprias palavras.§r\n"
                    + "\n§rAtenciosamente,§r\n"
                    + "\n§r§8_________________________§r\n";
    private static final String MINUTES_BLOCK =
            "\n§r§l§0          ATA§r\n"
                    + "\n§rAos ____ dias do mês de ____________ de 2026, reuniram-se para tratar dos assuntos desta obra.§r\n"
                    + "\n§rFicou decidido o seguinte:§r\n"
                    + "§r- Primeiro item;§r\n"
                    + "§r- Segundo item.§r\n"
                    + "\n§r§8_________________________§r\n"
                    + "§r§8Assinatura§r\n";
    private static final String LIST_BLOCK =
            "\n§r- Primeiro item§r\n§r- Segundo item§r\n§r- Terceiro item§r\n";
    private static final String QUOTE_BLOCK =
            "\n§r§o§8    \"Texto da citação.\"§r\n§r§8    — Autor, Obra§r\n";

    private BookDocumentToolbar() {}

    /**
     * Tells the edit screen the textbox content changed, exactly like typing does.
     * {@code insertTextAtCursor} alone bypasses that notification, leaving the
     * screen's page list stale (no overflow flow, and signing would save the old
     * pages). Shared with the image picker, which inserts markers the same way.
     */
    public static void notifyChanged(TextBox box) {
        if (box == null) return;
        var changed = box.onTextChanged();
        if (changed != null) changed.accept(box.getEditor().getString());
        BookEditorSnapshot.updateFrom(box);
    }

    public static void create(int leftPos, int topPos, Consumer<AbstractWidget> adder,
                              Runnable refresh, Supplier<TextBox> target,
                              @Nullable Supplier<List<String>> pagesSupplier,
                              @Nullable Runnable cropAction,
                              @Nullable BooleanSupplier cropActive) {
        int x = leftPos + (BookToolbar.BOOK_WIDTH - TOTAL_WIDTH) / 2;
        int y = topPos + BookToolbar.BUTTON_TOP + 20;

        x = insertButton(adder, refresh, target, x, y, TITLE_WIDTH,
                "aurora_books.document.title", TITLE_BLOCK);
        x = insertButtonDynamic(adder, refresh, target, x, y, SECTION_WIDTH,
                "aurora_books.document.section",
                () -> sectionTemplate(allPages(pagesSupplier, target)));
        x = insertButton(adder, refresh, target, x, y, LETTER_WIDTH,
                "aurora_books.document.letter", LETTER_BLOCK);
        x = insertButton(adder, refresh, target, x, y, MINUTES_WIDTH,
                "aurora_books.document.minutes", MINUTES_BLOCK);
        x = insertButton(adder, refresh, target, x, y, LIST_WIDTH,
                "aurora_books.document.list", LIST_BLOCK);
        x += GROUP_GAP;

        x = alignButton(adder, refresh, target, x, y, ALIGN_LEFT_WIDTH,
                "aurora_books.document.align_left", HorizontalAlignment.LEFT);
        x = alignButton(adder, refresh, target, x, y, ALIGN_CENTER_WIDTH,
                "aurora_books.document.align_center", HorizontalAlignment.CENTER);
        alignButton(adder, refresh, target, x, y, ALIGN_RIGHT_WIDTH,
                "aurora_books.document.align_right", HorizontalAlignment.RIGHT);

        int x2 = leftPos + (BookToolbar.BOOK_WIDTH - ROW2_WIDTH) / 2;
        int y2 = topPos + BookToolbar.BUTTON_TOP + 44;
        x2 = actionButton(adder, x2, y2, INDEX_WIDTH, "aurora_books.document.index",
                () -> insertInto(target, refresh, buildIndex(allPages(pagesSupplier, target))));
        x2 = actionButton(adder, x2, y2, DATE_WIDTH, "aurora_books.document.date_today",
                () -> insertInto(target, refresh, "§r§8" + todayText() + "§r"));
        x2 = insertButton(adder, refresh, target, x2, y2, QUOTE_WIDTH,
                "aurora_books.document.quote", QUOTE_BLOCK);
        x2 = actionButton(adder, x2, y2, BREAK_WIDTH, "aurora_books.document.page_break",
                () -> insertInto(target, refresh, "\f"));
        if (cropAction != null) {
            actionButton(adder, x2, y2, CROP_WIDTH, "aurora_books.document.crop", cropAction,
                    cropActive == null ? () -> false : cropActive);
        }
    }

    public static void drawBar(GuiGraphics graphics, int leftPos, int topPos) {
        drawBar(graphics, leftPos, topPos, null);
    }

    public static void drawBar(GuiGraphics graphics, int leftPos, int topPos, @Nullable String counterText) {
        int x = leftPos + (BookToolbar.BOOK_WIDTH - TOTAL_WIDTH) / 2 - 6;
        int y = topPos + BookToolbar.BUTTON_TOP + 20 - 3;
        int width = TOTAL_WIDTH + 12;

        graphics.fill(x + 2, y + 3, x + width + 2, y + 25, 0x55000000);
        graphics.fill(x, y, x + width, y + 22, 0xFF6E5636);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 21, 0xFFB99B67);
        graphics.fill(x + 2, y + 2, x + width - 2, y + 4, 0xFFC9AD72);
        // Thin divider between the insert-template group and the alignment group.
        int dividerX = x + 6 + TITLE_WIDTH + GAP + SECTION_WIDTH + GAP + LETTER_WIDTH
                + GAP + MINUTES_WIDTH + GAP + LIST_WIDTH + GAP + GROUP_GAP / 2;
        graphics.fill(dividerX, y + 5, dividerX + 1, y + 18, 0x806B4A);

        int counterWidth = counterText == null ? 0 : Minecraft.getInstance().font.width(counterText);
        int x2 = leftPos + (BookToolbar.BOOK_WIDTH - ROW2_WIDTH) / 2 - 6;
        int y2 = topPos + BookToolbar.BUTTON_TOP + 44 - 3;
        int width2 = ROW2_WIDTH + 12 + (counterText == null ? 0 : counterWidth + 10);

        graphics.fill(x2 + 2, y2 + 3, x2 + width2 + 2, y2 + 25, 0x55000000);
        graphics.fill(x2, y2, x2 + width2, y2 + 22, 0xFF6E5636);
        graphics.fill(x2 + 1, y2 + 1, x2 + width2 - 1, y2 + 21, 0xFFB99B67);
        graphics.fill(x2 + 2, y2 + 2, x2 + width2 - 2, y2 + 4, 0xFFC9AD72);
        if (counterText != null) {
            graphics.fill(x2 + ROW2_WIDTH + 10, y2 + 5, x2 + ROW2_WIDTH + 11, y2 + 18, 0x806B4A);
            graphics.drawString(Minecraft.getInstance().font, counterText,
                    x2 + ROW2_WIDTH + 16, y2 + 7, 0xFF35260F, false);
        }
    }

    private static void insertInto(Supplier<TextBox> target, Runnable refresh, String text) {
        TextBox box = target.get();
        if (box != null && box.getEditor().insertTextAtCursor(text)) {
            notifyChanged(box);
            refresh.run();
        }
    }

    private static int insertButton(Consumer<AbstractWidget> adder, Runnable refresh,
                                    Supplier<TextBox> target, int x, int y, int width,
                                    String key, String template) {
        return insertButtonDynamic(adder, refresh, target, x, y, width, key, () -> template);
    }

    private static int insertButtonDynamic(Consumer<AbstractWidget> adder, Runnable refresh,
                                           Supplier<TextBox> target, int x, int y, int width,
                                           String key, Supplier<String> template) {
        adder.accept(new ParchmentBookButton(x, y, width, BUTTON_HEIGHT,
                () -> Component.translatable(key),
                button -> insertInto(target, refresh, template.get()),
                Tooltip.create(Component.translatable(key + "_tip"))));
        return x + width + GAP;
    }

    private static int actionButton(Consumer<AbstractWidget> adder, int x, int y, int width,
                                    String key, Runnable action) {
        return actionButton(adder, x, y, width, key, action, () -> false);
    }

    private static int actionButton(Consumer<AbstractWidget> adder, int x, int y, int width,
                                    String key, Runnable action, BooleanSupplier selected) {
        adder.accept(new ParchmentBookButton(x, y, width, BUTTON_HEIGHT,
                () -> Component.translatable(key),
                button -> action.run(),
                Tooltip.create(Component.translatable(key + "_tip")), selected));
        return x + width + GAP;
    }

    private static int alignButton(Consumer<AbstractWidget> adder, Runnable refresh,
                                   Supplier<TextBox> target, int x, int y, int width,
                                   String key, HorizontalAlignment alignment) {
        adder.accept(new ParchmentBookButton(x, y, width, BUTTON_HEIGHT,
                () -> Component.translatable(key),
                button -> {
                    TextBox box = target.get();
                    if (box != null) {
                        box.setHorizontalAlignment(alignment);
                        refresh.run();
                    }
                },
                Tooltip.create(Component.translatable(key + "_tip")),
                () -> {
                    TextBox box = target.get();
                    return box != null && box.getHorizontalAlignment() == alignment;
                }));
        return x + width + GAP;
    }

    private static List<String> allPages(@Nullable Supplier<List<String>> pagesSupplier,
                                         Supplier<TextBox> target) {
        if (pagesSupplier != null) {
            List<String> pages = pagesSupplier.get();
            if (pages != null && !pages.isEmpty()) return pages;
        }
        TextBox box = target.get();
        return box == null ? List.of() : List.of(box.getEditor().getString().toString());
    }

    private static String sectionTemplate(List<String> pages) {
        int count = 0;
        for (String page : pages) {
            count += CHAPTER_PATTERN.matcher(page.replaceAll("§.", "")).results().count();
        }
        return "\n§r§l§0Capítulo " + toRoman(count + 1) + "§r\n";
    }

    private static String buildIndex(List<String> pages) {
        StringBuilder out = new StringBuilder("\n§r§l§0Índice§r\n\n");
        int entries = 0;
        for (int i = 0; i < pages.size(); i++) {
            for (String line : pages.get(i).split("\n", -1)) {
                if (!line.contains("§l")) continue;
                String title = line.replaceAll("§.", "").trim();
                if (title.isEmpty() || title.equalsIgnoreCase("Índice")) continue;
                if (title.length() > 22) title = title.substring(0, 22);
                out.append("§r").append(title)
                        .append(" ".repeat(Math.max(1, 24 - title.length())))
                        .append(i + 1).append("§r\n");
                entries++;
            }
        }
        if (entries == 0) {
            out.append("§r§8Nenhum título em negrito encontrado.§r\n");
        }
        return out.toString();
    }

    private static String todayText() {
        return LocalDate.now().format(
                DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("pt-BR")));
    }

    private static String toRoman(int value) {
        int[] values = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] symbols = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder out = new StringBuilder();
        int remaining = Math.max(1, value);
        for (int i = 0; i < values.length; i++) {
            while (remaining >= values[i]) {
                out.append(symbols[i]);
                remaining -= values[i];
            }
        }
        return out.toString();
    }
}
