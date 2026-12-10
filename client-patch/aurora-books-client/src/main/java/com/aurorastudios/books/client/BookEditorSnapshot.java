package com.aurorastudios.books.client;

import com.aurorastudios.books.AuroraBooks;
import io.github.mortuusars.scholar.client.gui.widget.textbox.TextBox;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Guards the book edit screen against Scholar re-initializing itself when another
 * screen returns to it: {@code createWidgets()} reloads the in-memory pages from
 * the ItemStack NBT ({@code setupPages}), losing anything only present in the
 * editors — typed text is safe (it syncs on every keystroke), but inserts made
 * through the editor API (document templates, image markers) are not.
 *
 * <p>While editing, the edit mixin continuously snapshots the <em>whole</em> page
 * list here (visible editors overlaid on the screen's pages), because an insert
 * can make the overflow flow push content — including an image marker — onto
 * pages outside the visible spread. The image picker refreshes the snapshot
 * after inserting a marker. When the edit screen is recreated, the mixin
 * restores the snapshot for the same ItemStack instance.
 */
public final class BookEditorSnapshot {

    private static final Map<TextBox, Integer> INDEX_BY_BOX = new IdentityHashMap<>();

    private static ItemStack stack;
    private static List<String> pagesCopy;
    private static List<String> lastPages;
    private static boolean pending;

    private BookEditorSnapshot() {}

    /** Snapshots the whole page list with the visible editors overlaid (called every frame while editing). */
    public static synchronized void capture(ItemStack bookStack, List<String> pages, int baseIndex,
                                            TextBox left, TextBox right) {
        if (stack != bookStack) {
            stack = bookStack;
            INDEX_BY_BOX.clear();
            pagesCopy = null;
            lastPages = null;
        }
        lastPages = pages;
        pagesCopy = new ArrayList<>(pages);
        if (left != null) {
            ensureSize(baseIndex);
            pagesCopy.set(baseIndex, left.getEditor().getString().toString());
            INDEX_BY_BOX.put(left, baseIndex);
            pending = true;
        }
        if (right != null) {
            ensureSize(baseIndex + 1);
            pagesCopy.set(baseIndex + 1, right.getEditor().getString().toString());
            INDEX_BY_BOX.put(right, baseIndex + 1);
            pending = true;
        }
    }

    /** Refreshes the snapshot from the registered editors after an off-screen edit (image picker). */
    public static synchronized void updateFrom(TextBox box) {
        if (box == null || stack == null || pagesCopy == null) return;
        // Rebuild from the screen's current page list first: the insert may have
        // made the overflow flow re-chunk pages, and stale copies would resurrect
        // markers on pages they had flowed away from.
        if (lastPages != null) pagesCopy = new ArrayList<>(lastPages);
        for (Map.Entry<TextBox, Integer> entry : INDEX_BY_BOX.entrySet()) {
            int index = entry.getKey() == null ? -1 : entry.getValue();
            if (index < 0) continue;
            ensureSize(index);
            pagesCopy.set(index, entry.getKey().getEditor().getString().toString());
        }
        pending = true;
        AuroraBooks.LOGGER.info("[aurora-books] snapshot updated markerPages={}", markerPages());
    }

    /**
     * Restores the snapshot into the screen's page list.
     * Returns false when there is nothing to restore for this book.
     */
    public static synchronized boolean restoreInto(ItemStack bookStack, List<String> pages) {
        boolean attempt = pending && stack == bookStack && pagesCopy != null;
        AuroraBooks.LOGGER.info("[aurora-books] snapshot restore attempt={} pending={} stackMatch={} markerPages={}",
                attempt, pending, stack == bookStack, markerPages());
        if (!attempt) return false;
        pages.clear();
        pages.addAll(pagesCopy);
        pending = false;
        return true;
    }

    private static List<Integer> markerPages() {
        List<Integer> result = new ArrayList<>();
        if (pagesCopy != null) {
            for (int i = 0; i < pagesCopy.size(); i++) {
                if (pagesCopy.get(i) != null && pagesCopy.get(i).contains("[aurora-img:")) result.add(i);
            }
        }
        return result;
    }

    private static void ensureSize(int index) {
        while (pagesCopy.size() <= index) pagesCopy.add("");
    }
}
