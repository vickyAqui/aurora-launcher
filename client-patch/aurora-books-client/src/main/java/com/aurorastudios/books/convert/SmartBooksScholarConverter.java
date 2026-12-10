package com.aurorastudios.books.convert;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Converts a SmartBooks document (the JSON the SmartBooks editor saves, see
 * {@code BookData}/{@code BookPage}/{@code BookElement}) into Scholar page strings:
 * plain writable-book pages carrying {@code §} formatting codes, which is exactly how
 * the Scholar editor stores text. Image elements become sidecar picture objects
 * (page + gallery slot in the result), resolved through the caller's importer
 * (the server-side command wires it to the Aurora Books image gallery).
 *
 * <p>Deliberately free of Minecraft/server types so it can be exercised from the
 * self-test with a synthetic document. Known v1 simplifications: absolute positioning
 * collapses to reading order (top-to-bottom, then left-to-right), font sizes map to
 * plain/bold headings (Scholar has no font sizes), element fonts are the reader's
 * whole-book choice in Aurora Books, and a formatting run split across converted
 * pages does not re-apply its codes on the next page.
 */
public final class SmartBooksScholarConverter {

    /** Scholar caps a book at 100 pages. */
    public static final int MAX_PAGES = 100;

    /** Visible characters per converted page (the default book font fits ~250). */
    static final int CHARS_PER_PAGE = 240;

    /** Approximate characters across one Scholar text line, for alignment padding. */
    private static final int LINE_CHARS = 28;

    private static final String SECTION = "§";

    /** Nearest-color table (ChatFormatting codes and their RGB values). */
    private static final Object[][] COLORS = {
            {'0', 0x000000}, {'1', 0x0000AA}, {'2', 0x00AA00}, {'3', 0x00AAAA},
            {'4', 0xAA0000}, {'5', 0xAA00AA}, {'6', 0xFFAA00}, {'7', 0xAAAAAA},
            {'8', 0x555555}, {'9', 0x5555FF}, {'a', 0x55FF55}, {'b', 0x55FFFF},
            {'c', 0xFF5555}, {'d', 0xFF55FF}, {'e', 0xFFFF55}, {'f', 0xFFFFFF}
    };

    private SmartBooksScholarConverter() {}

    /** Imports one SmartBooks image source; returns its gallery slot or {@code null} to skip it. */
    @FunctionalInterface
    public interface ImageImporter {
        Integer importImage(String imageSource);
    }

    /** One placed picture in the converted book: output page index + gallery slot. */
    public record ConvertedImage(int page, int slot) {}

    public record Result(List<String> pages, String title, String author,
                         int imagesImported, int imagesSkipped, boolean overflowMerged,
                         List<ConvertedImage> images) {}

    private static final java.util.regex.Pattern TEMP_IMAGE = java.util.regex.Pattern.compile("@IMG(\\d+)@");

    private record Element(String type, float x, float y, String text, String fontColor,
                           boolean bold, boolean italic, boolean underline, boolean strikethrough,
                           int fontSize, String align, String imageSource, boolean hidden) {}

    private record Block(String text, boolean marker, boolean heading) {}

    private static final class Counters {
        int imported;
        int skipped;
    }

    public static Result convert(JsonObject document, ImageImporter importer) {
        String title = string(document, "title", "Documento");
        String author = string(document, "author", "Aurora Books");
        if (title.isBlank()) title = "Documento";
        if (author.isBlank()) author = "Aurora Books";

        Counters counters = new Counters();
        List<String> allPages = new ArrayList<>();

        JsonArray pages = document.has("pages") && document.get("pages").isJsonArray()
                ? document.getAsJsonArray("pages") : new JsonArray();
        for (JsonElement pageElement : pages) {
            if (!pageElement.isJsonObject()) continue;
            List<Block> blocks = pageBlocks(pageElement.getAsJsonObject(), importer, counters);
            String joined = joinBlocks(blocks);
            allPages.addAll(splitIntoPages(joined));
        }
        if (allPages.isEmpty()) allPages.add("");

        boolean overflow = false;
        if (allPages.size() > MAX_PAGES) {
            overflow = true;
            List<String> capped = new ArrayList<>(allPages.subList(0, MAX_PAGES - 1));
            String rest = String.join("", allPages.subList(MAX_PAGES - 1, allPages.size()));
            capped.add(rest);
            allPages = capped;
        }
        // Pictures become sidecar objects: strip the temp markers used for
        // positioning and record (output page, slot) for each one.
        List<ConvertedImage> images = new ArrayList<>();
        List<String> cleaned = new ArrayList<>();
        for (int i = 0; i < allPages.size(); i++) {
            String page = allPages.get(i);
            StringBuilder sb = new StringBuilder();
            java.util.regex.Matcher m = TEMP_IMAGE.matcher(page);
            int last = 0;
            while (m.find()) {
                images.add(new ConvertedImage(i, Integer.parseInt(m.group(1))));
                sb.append(page, last, m.start());
                int end = m.end();
                if (end < page.length() && page.charAt(end) == '\n') end++;
                last = end;
            }
            sb.append(page.substring(last));
            cleaned.add(sb.toString());
        }
        return new Result(List.copyOf(cleaned), title, author, counters.imported, counters.skipped, overflow,
                List.copyOf(images));
    }

    private static List<Block> pageBlocks(JsonObject page, ImageImporter importer, Counters counters) {
        List<Element> elements = new ArrayList<>();
        JsonArray array = page.has("elements") && page.get("elements").isJsonArray()
                ? page.getAsJsonArray("elements") : new JsonArray();
        for (JsonElement node : array) {
            if (!node.isJsonObject()) continue;
            JsonObject el = node.getAsJsonObject();
            elements.add(new Element(
                    string(el, "type", "text"),
                    number(el, "x"), number(el, "y"),
                    string(el, "text", ""),
                    string(el, "fontColor", ""),
                    bool(el, "bold"), bool(el, "italic"), bool(el, "underline"), bool(el, "strikethrough"),
                    (int) number(el, "fontSize", 14),
                    string(el, "align", "left"),
                    string(el, "imageSource", ""),
                    bool(el, "hidden")));
        }
        elements.sort(Comparator.comparingDouble(Element::y).thenComparingDouble(Element::x));

        List<Block> blocks = new ArrayList<>();
        for (Element el : elements) {
            if (el.hidden()) continue;
            if ("image".equalsIgnoreCase(el.type())) {
                Integer slot = importer == null ? null : importer.importImage(el.imageSource());
                if (slot != null && slot >= 1) {
                    counters.imported++;
                    blocks.add(new Block("@IMG" + slot + "@", true, false));
                } else {
                    counters.skipped++;
                    blocks.add(new Block(SECTION + "8[imagem]", false, false));
                }
            } else if (!el.text().isBlank()) {
                blocks.add(new Block(formatText(el), false, isHeading(el)));
            }
        }
        return blocks;
    }

    private static String joinBlocks(List<Block> blocks) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < blocks.size(); i++) {
            if (i > 0) {
                boolean markerAdjacent = blocks.get(i).marker() || blocks.get(i - 1).marker();
                out.append(markerAdjacent ? "\n" : "\n\n");
            }
            out.append(blocks.get(i).text());
        }
        return out.toString();
    }

    private static boolean isHeading(Element el) {
        return el.fontSize() >= 18;
    }

    private static String formatText(Element el) {
        String text = el.text().replace("\r", "").trim();
        StringBuilder out = new StringBuilder(SECTION + "r");
        Character color = nearestColorCode(el.fontColor());
        if (color != null) out.append(SECTION).append(color.charValue());
        if (el.bold() || isHeading(el)) out.append(SECTION).append('l');
        if (el.italic()) out.append(SECTION).append('o');
        if (el.underline()) out.append(SECTION).append('n');
        if (el.strikethrough()) out.append(SECTION).append('m');

        // Alignment padding is approximate (Scholar wraps at font widths, not chars)
        // and only applied to short single lines, which covers headings.
        if (!text.contains("\n")) {
            int pad = switch (el.align() == null ? "left" : el.align().toLowerCase(Locale.ROOT)) {
                case "center" -> Math.max(0, (LINE_CHARS - text.length()) / 2);
                case "right" -> Math.max(0, LINE_CHARS - text.length());
                default -> 0;
            };
            out.append(" ".repeat(pad));
        }
        out.append(text).append(SECTION).append('r');
        return out.toString();
    }

    private static Character nearestColorCode(String fontColor) {
        if (fontColor == null || fontColor.isBlank()) return null;
        String hex = fontColor.trim().replace("#", "");
        if (hex.length() != 6) return null;
        int rgb;
        try {
            rgb = Integer.parseInt(hex, 16);
        } catch (NumberFormatException e) {
            return null;
        }
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        Character best = null;
        int bestDist = Integer.MAX_VALUE;
        for (Object[] row : COLORS) {
            int candidate = (Integer) row[1];
            int dr = r - ((candidate >> 16) & 0xFF);
            int dg = g - ((candidate >> 8) & 0xFF);
            int db = b - (candidate & 0xFF);
            int dist = dr * dr + dg * dg + db * db;
            if (dist < bestDist) {
                bestDist = dist;
                best = (Character) row[0];
            }
        }
        return best;
    }

    /** Splits one SmartBooks page's joined text into Scholar-sized pages on word boundaries. */
    private static List<String> splitIntoPages(String joined) {
        List<String> pages = new ArrayList<>();
        if (joined == null || joined.isEmpty()) return pages;

        StringBuilder current = new StringBuilder();
        int currentVisible = 0;
        for (String rawLine : joined.split("\n", -1)) {
            for (String unit : wrapLine(rawLine)) {
                int visible = visibleLength(unit);
                // A picture block costs vertical space (~7 text lines), not characters.
                if (unit.contains("@IMG")) visible += 190;
                boolean fits = current.isEmpty()
                        || currentVisible + 1 + visible <= CHARS_PER_PAGE;
                if (!fits) {
                    pages.add(current.toString());
                    current = new StringBuilder();
                    currentVisible = 0;
                }
                if (!current.isEmpty()) {
                    current.append('\n');
                    currentVisible++;
                }
                current.append(unit);
                currentVisible += visible;
            }
        }
        if (!current.isEmpty() || pages.isEmpty()) pages.add(current.toString());
        return pages;
    }

    private static List<String> wrapLine(String line) {
        if (visibleLength(line) <= CHARS_PER_PAGE) return List.of(line);
        List<String> out = new ArrayList<>();
        String rest = line;
        while (visibleLength(rest) > CHARS_PER_PAGE) {
            int cut = lastVisibleSpace(rest, CHARS_PER_PAGE);
            if (cut < 0) {
                cut = indexAtVisible(rest, CHARS_PER_PAGE);
                if (cut <= 0) break;
                out.add(rest.substring(0, cut));
                rest = rest.substring(cut);
            } else {
                out.add(rest.substring(0, cut));
                rest = rest.substring(cut + 1);
            }
        }
        if (!rest.isEmpty()) out.add(rest);
        return out;
    }

    static int visibleLength(String s) {
        int visible = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '§') { i++; continue; }
            visible++;
        }
        return visible;
    }

    /** Index of the space ending at or before {@code maxVisible} visible chars, or -1. */
    private static int lastVisibleSpace(String s, int maxVisible) {
        int visible = 0;
        int last = -1;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§') { i++; continue; }
            visible++;
            if (visible > maxVisible) break;
            if (c == ' ') last = i;
        }
        return last;
    }

    /** String index where {@code visible} visible characters have been consumed. */
    private static int indexAtVisible(String s, int visibleLimit) {
        int visible = 0;
        for (int i = 0; i < s.length(); i++) {
            if (visible >= visibleLimit) return i;
            if (s.charAt(i) == '§') { i++; continue; }
            visible++;
        }
        return s.length();
    }

    private static String string(JsonObject obj, String key, String fallback) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : fallback;
    }

    private static float number(JsonObject obj, String key) {
        return number(obj, key, 0f);
    }

    private static float number(JsonObject obj, String key, float fallback) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsFloat() : fallback;
    }

    private static boolean bool(JsonObject obj, String key) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsBoolean();
    }
}
