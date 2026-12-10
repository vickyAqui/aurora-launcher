package com.aurorastudios.books.client;

import io.github.mortuusars.scholar.client.gui.widget.textbox.text.Char;
import io.github.mortuusars.scholar.client.gui.widget.textbox.text.FormattedString;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class BookPageMarkup {
    private static final Pattern IMAGE = Pattern.compile("\\[aurora-img:([0-9a-f]{32})(?::(top|middle|bottom))?\\]");

    /** Anchor of the first image marker in {@code text}: {@code top}, {@code middle} or {@code bottom} (default). */
    public static String imageAnchor(String text) {
        if (text == null) return "bottom";
        Matcher matcher = IMAGE.matcher(text);
        return matcher.find() && matcher.group(2) != null ? matcher.group(2) : "bottom";
    }

    /** {@code [start, end]} of the first image marker in {@code text}, or {@code null}. */
    public static int[] firstImageRange(String text) {
        if (text == null) return null;
        Matcher matcher = IMAGE.matcher(text);
        return matcher.find() ? new int[]{matcher.start(), matcher.end()} : null;
    }

    private BookPageMarkup() {}

    /**
     * Approximates how many display lines {@code plain} wraps to at the given width,
     * paragraph by paragraph. Used to place the image block at its marker's line.
     */
    public static int countDisplayLines(String plain, Font font, int width) {
        if (plain == null || plain.isEmpty() || width <= 0) return 0;
        int lines = 0;
        for (String segment : plain.split("\n", -1)) {
            if (segment.isEmpty()) {
                lines += 1;
            } else {
                lines += Math.max(1, (font.width(segment) + width - 1) / width);
            }
        }
        return lines;
    }

    public static String firstImageId(String text) {
        Matcher matcher = IMAGE.matcher(text == null ? "" : text);
        return matcher.find() ? matcher.group(1) : null;
    }

    public static List<String> imageIds(String text) {
        List<String> ids = new ArrayList<>();
        Matcher matcher = IMAGE.matcher(text == null ? "" : text);
        while (matcher.find()) ids.add(matcher.group(1));
        return ids;
    }

    /**
     * Prepares Scholars display lines for rendering: line terminators are dropped
     * (the Minecraft font draws them as a pilcrow) and image markers — which may
     * wrap across several display lines — are hidden entirely. The image is an
     * object on the page, not text: its line renders blank under the picture.
     * The underlying editor text is untouched; only the drawing changes.
     */
    public static List<FormattedString> renderLines(List<FormattedString> lines) {
        List<List<Char>> perLine = new ArrayList<>();
        StringBuilder plain = new StringBuilder();
        for (FormattedString line : lines) {
            List<Char> chars = new ArrayList<>();
            for (Char character : line) {
                chars.add(character);
                plain.append(character.character());
            }
            perLine.add(chars);
        }

        List<int[]> ranges = new ArrayList<>();
        Matcher matcher = IMAGE.matcher(plain);
        while (matcher.find()) ranges.add(new int[]{matcher.start(), matcher.end()});

        List<FormattedString> out = new ArrayList<>();
        int rangeIndex = 0;
        int global = 0;
        for (List<Char> chars : perLine) {
            List<Char> kept = new ArrayList<>();
            for (Char character : chars) {
                while (rangeIndex < ranges.size() && global >= ranges.get(rangeIndex)[1]) rangeIndex++;
                boolean inMarker = rangeIndex < ranges.size()
                        && global >= ranges.get(rangeIndex)[0] && global < ranges.get(rangeIndex)[1];
                if (inMarker) {
                    // Hidden: the picture itself is drawn over this line.
                } else if (character.character() != '\n' && character.character() != '\f') {
                    kept.add(character);
                }
                global++;
            }
            out.add(new FormattedString(kept));
        }
        return out;
    }

    public static FormattedText stripImageMarkers(FormattedText text) {
        if (text == null) return FormattedText.EMPTY;
        MutableComponent output = Component.empty();
        text.visit((style, contents) -> {
            Matcher matcher = IMAGE.matcher(contents);
            int start = 0;
            while (matcher.find()) {
                if (matcher.start() > start) {
                    output.append(Component.literal(contents.substring(start, matcher.start())).setStyle(style));
                }
                start = matcher.end();
            }
            if (start < contents.length()) {
                output.append(Component.literal(contents.substring(start)).setStyle(style));
            }
            return Optional.empty();
        }, Style.EMPTY);
        return output;
    }
}
