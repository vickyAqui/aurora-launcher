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
        int required = tokenAwareHeight(text, font, width);
        // Legacy text markers have no layout height of their own: keep the reserve.
        if (countImageMarkers(text) > 0 && !containsToken(text)) required += IMAGE_BLOCK_HEIGHT;
        return required <= height;
    }

    private static boolean containsToken(FormattedString text) {
        for (int i = 0; i < text.size(); i++) {
            if (com.aurorastudios.books.BookTokens.isToken(text.get(i).character())) return true;
        }
        return false;
    }

    /** Height in px: wrapped text lines at 9px, token lines at their image height. */
    private static int tokenAwareHeight(FormattedString text, Font font, int width) {
        int total = 0;
        int start = 0;
        for (int i = 0; i < text.size(); i++) {
            char c = text.get(i).character();
            if (!com.aurorastudios.books.BookTokens.isToken(c)) continue;
            total += segmentHeight(text.subString(start, i), font, width);
            total += com.aurorastudios.books.client.BookImageCache.displaySize(
                    com.aurorastudios.books.BookTokens.slotOf(c))[1];
            start = i + 1;
            if (start < text.size() && text.get(start).character() == '\n') start++;
        }
        total += segmentHeight(text.subString(start, text.size()), font, width);
        return total;
    }

    private static int segmentHeight(FormattedString segment, Font font, int width) {
        if (segment.isEmpty()) return 0;
        FormattedText styled = BookFontManager.formatted(segment, BookTextPalette.current().argb());
        int h = font.wordWrapHeight(styled, width);
        if (segment.get(segment.size() - 1).character() == '\n') h += font.lineHeight;
        return h;
    }

    public static List<String> split(String text, Font font, int width, int height, int maxPages) {
        // Form feed is the explicit page-break marker (document toolbar): each
        // segment becomes its own run of pages, empty segments stay blank pages.
        if (text.contains("\f")) {
            List<String> out = new ArrayList<>();
            for (String segment : text.split("\f", -1)) {
                out.addAll(split(segment, font, width, height, maxPages));
            }
            if (maxPages > 0 && out.size() > maxPages) {
                String rest = String.join("", out.subList(maxPages - 1, out.size()));
                out = new ArrayList<>(out.subList(0, maxPages - 1));
                out.add(rest);
            }
            return out;
        }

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
}
