package com.aurorastudios.books.client;

import io.github.mortuusars.scholar.client.gui.widget.textbox.text.Char;
import io.github.mortuusars.scholar.client.gui.widget.textbox.text.FormattedString;
import io.github.mortuusars.scholar.client.gui.widget.textbox.text.Formatting;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.locale.Language;

import java.util.List;
import java.util.Optional;

public final class BookFontManager {
    /** Five calibrated sizes; index 2 (100%) maps to the original serif/gothic ids. */
    private static final int[] SIZE_PERCENT = {85, 92, 100, 112, 125};
    private static final int DEFAULT_SIZE_INDEX = 2;

    private static final List<Choice> CHOICES = List.of(
            new Choice("MC", null, null),
            new Choice("Serifa", font("serif"), new ResourceLocation[]{
                    font("serif_0"), font("serif_1"), font("serif"), font("serif_3"), font("serif_4")}),
            new Choice("Gótica", font("gothic"), new ResourceLocation[]{
                    font("gothic_0"), font("gothic_1"), font("gothic"), font("gothic_3"), font("gothic_4")})
    );
    private static int selected;
    private static int sizeIndex = DEFAULT_SIZE_INDEX;

    private BookFontManager() {}

    public record Choice(String label, ResourceLocation id, ResourceLocation[] sizes) {
        public Choice(String label, ResourceLocation id) {
            this(label, id, id == null ? null : new ResourceLocation[]{id});
        }
    }

    private static ResourceLocation font(String name) {
        return new ResourceLocation("aurora_books", name);
    }

    public static Choice selected() {
        return CHOICES.get(selected);
    }

    public static Choice cycle() {
        selected = (selected + 1) % CHOICES.size();
        return selected();
    }

    public static int sizePercent() {
        return SIZE_PERCENT[sizeIndex];
    }

    public static boolean canIncreaseSize() {
        return sizeIndex < SIZE_PERCENT.length - 1;
    }

    public static boolean canDecreaseSize() {
        return sizeIndex > 0;
    }

    public static void stepSize(int delta) {
        sizeIndex = Math.max(0, Math.min(SIZE_PERCENT.length - 1, sizeIndex + delta));
    }

    private static @org.jetbrains.annotations.Nullable ResourceLocation activeFont() {
        ResourceLocation[] sizes = selected().sizes();
        return sizes == null ? null : sizes[sizeIndex];
    }

    public static Style style(Style base) {
        Style result = base;
        ResourceLocation active = activeFont();
        if (active != null) result = result.withFont(active);
        if (result.getColor() == null) result = result.withColor(TextColor.fromRgb(BookTextPalette.current().argb() & 0xFFFFFF));
        return result;
    }

    public static FormattedText apply(FormattedText text) {
        if (text == null) return FormattedText.EMPTY;
        MutableComponent output = Component.empty();
        text.visit((base, contents) -> {
            if (!contents.isEmpty()) output.append(Component.literal(contents).setStyle(style(base)));
            return Optional.empty();
        }, Style.EMPTY);
        return output;
    }

    public static FormattedText formatted(FormattedString text, int baseColor) {
        MutableComponent output = Component.empty();
        StringBuilder run = new StringBuilder();
        Formatting runFormatting = null;
        for (Char character : text) {
            if (runFormatting != null && !character.formatting().equals(runFormatting)) {
                output.append(Component.literal(run.toString()).setStyle(style(styleFor(runFormatting, baseColor))));
                run.setLength(0);
            }
            run.append(character.character());
            runFormatting = character.formatting();
        }
        if (run.length() > 0) {
            output.append(Component.literal(run.toString()).setStyle(style(styleFor(runFormatting, baseColor))));
        }
        return output;
    }

    public static FormattedCharSequence visual(FormattedString text, int baseColor) {
        return Language.getInstance().getVisualOrder(formatted(text, baseColor));
    }

    public static int width(net.minecraft.client.gui.Font font, Char character, boolean ignoreNewLine) {
        if (ignoreNewLine && character.character() == '\n') return 0;
        return font.width(visual(new FormattedString(List.of(character)), BookTextPalette.current().argb()));
    }

    private static Style styleFor(Formatting formatting, int baseColor) {
        Style style = Style.EMPTY.withColor(TextColor.fromRgb(baseColor & 0xFFFFFF));
        if (formatting.color() != null) {
            ChatFormatting color = formatting.color().asChatFormatting();
            if (color.getColor() != null) style = style.withColor(TextColor.fromRgb(color.getColor()));
        }
        for (Formatting.Format format : formatting.format()) {
            style = switch (format) {
                case BOLD -> style.withBold(true);
                case ITALIC -> style.withItalic(true);
                case UNDERLINE -> style.withUnderlined(true);
                case STRIKETHROUGH -> style.withStrikethrough(true);
                case OBFUSCATED -> style.withObfuscated(true);
            };
        }
        return style;
    }
}
