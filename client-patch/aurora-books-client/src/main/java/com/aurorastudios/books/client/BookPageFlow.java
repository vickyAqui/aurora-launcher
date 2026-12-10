package com.aurorastudios.books.client;

import io.github.mortuusars.scholar.client.gui.widget.textbox.text.FormattedString;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;

import java.util.ArrayList;
import java.util.List;

/** Splits a continuous Scholar book entry into page-sized chunks without losing formatting. */
public final class BookPageFlow {
    public static final int MAX_INPUT_CHARS = 4096;
    private static final String IMAGE_MARKER = "[aurora-img:";
    private static final int IMAGE_BLOCK_HEIGHT = 48;

    private BookPageFlow() {}

    public static boolean fits(String text, Font font, int width, int height) {
        return fits(FormattedString.parse(text), font, width, height);
    }

    public static boolean fits(FormattedString text, Font font, int width, int height) {
        if (countImageMarkers(text) > 1) return false;
        if (text.isEmpty()) return true;
        FormattedText styled = BookFontManager.formatted(text, BookTextPalette.current().argb());
        int required = font.wordWrapHeight(styled, width);
        if (text.get(text.size() - 1).character() == '\n') required += font.lineHeight;
        return pageHeight(text, height) >= required;
    }

    public static List<String> split(String text, Font font, int width, int height, int maxPages) {
        FormattedString input = FormattedString.parse(text);
        List<String> pages = new ArrayList<>();
        if (input.isEmpty()) {
            pages.add("");
            return pages;
        }

        List<int[]> markers = imageMarkerRanges(input);
        int start = 0;
        while (start < input.size()) {
            if (maxPages > 0 && pages.size() >= maxPages) {
                // Never lose text: keep the rest on the last allowed page, even if it clips.
                String rest = input.subString(start, input.size()).toString();
                if (pages.isEmpty()) pages.add(rest);
                else pages.set(pages.size() - 1, pages.get(pages.size() - 1) + rest);
                break;
            }

            int end = nextPageEnd(input, start, font, width, height);
            end = protectMarker(start, end, markers);
            if (end <= start) end = Math.min(start + 1, input.size());
            pages.add(input.subString(start, end).toString());
            start = end;
        }

        if (pages.isEmpty()) pages.add("");
        return pages;
    }

    /**
     * Finds the largest end offset (exclusive) for a page starting at {@code start}. The text between
     * breaks is only measured at word ends, which keeps long books responsive while typing.
     */
    private static int nextPageEnd(FormattedString input, int start, Font font, int width, int height) {
        int size = input.size();
        int lastBreak = -1;
        int end = start;

        while (end < size) {
            int chunkEnd = end;
            while (chunkEnd < size && !isBreak(input, chunkEnd)) chunkEnd++;
            int candidateEnd = chunkEnd < size ? chunkEnd + 1 : size;

            if (fits(input.subString(start, candidateEnd), font, width, height)) {
                end = candidateEnd;
                if (chunkEnd < size) lastBreak = chunkEnd + 1;
                if (candidateEnd >= size) return size;
                continue;
            }

            if (lastBreak > start) return lastBreak;

            // No usable break yet: fill whatever fits inside this first word.
            int refined = start;
            for (int i = start + 1; i <= candidateEnd; i++) {
                if (!fits(input.subString(start, i), font, width, height)) break;
                refined = i;
            }
            return refined > start ? refined : Math.min(start + 1, size);
        }

        return size;
    }

    private static boolean isBreak(FormattedString input, int index) {
        char character = input.get(index).character();
        return character == ' ' || character == '\n';
    }

    /** Moves a page cut so an image marker is never split between two pages. */
    private static int protectMarker(int start, int end, List<int[]> markers) {
        for (int[] range : markers) {
            int from = range[0];
            int to = range[1];
            if (start >= from && start < to) return Math.max(end, to);
            if (end > from && end < to) return from > start ? from : to;
        }
        return end;
    }

    private static int countImageMarkers(FormattedString text) {
        int count = 0;
        int from = 0;
        while ((from = indexOfMarker(text, from)) >= 0) {
            count++;
            from += IMAGE_MARKER.length();
        }
        return count;
    }

    private static int indexOfMarker(FormattedString text, int from) {
        int size = text.size();
        int limit = size - IMAGE_MARKER.length();
        outer:
        for (int i = Math.max(0, from); i <= limit; i++) {
            for (int j = 0; j < IMAGE_MARKER.length(); j++) {
                if (text.get(i + j).character() != IMAGE_MARKER.charAt(j)) continue outer;
            }
            return i;
        }
        return -1;
    }

    /** Ranges of complete (or still-being-typed) markers, so pagination never cuts them apart. */
    private static List<int[]> imageMarkerRanges(FormattedString input) {
        List<int[]> ranges = new ArrayList<>();
        int size = input.size();
        int from = 0;
        int marker;
        while ((marker = indexOfMarker(input, from)) >= 0) {
            int to = -1;
            int cursor = marker + IMAGE_MARKER.length();
            for (int i = cursor; i < size; i++) {
                char character = input.get(i).character();
                if (character == ']') {
                    to = i + 1;
                    break;
                }
                if (character == '[' || character == ' ' || character == '\n') break;
            }
            if (to < 0) {
                to = cursor;
                while (to < size) {
                    char character = input.get(to).character();
                    if (character == '[' || character == ' ' || character == '\n' || character == ']') break;
                    to++;
                }
            }
            ranges.add(new int[]{marker, to});
            from = Math.max(to, marker + 1);
        }
        return ranges;
    }

    private static int pageHeight(FormattedString text, int fullHeight) {
        // If a page contains an image marker, reserve a fixed strip below its text.
        return countImageMarkers(text) > 0 ? Math.max(24, fullHeight - IMAGE_BLOCK_HEIGHT) : fullHeight;
    }
}
