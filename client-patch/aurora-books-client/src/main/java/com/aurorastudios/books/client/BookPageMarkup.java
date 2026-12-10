package com.aurorastudios.books.client;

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
    private static final Pattern IMAGE = Pattern.compile("\\[aurora-img:([0-9a-f]{32})\\]");

    private BookPageMarkup() {}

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
