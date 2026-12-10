package com.aurorastudios.books.server;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Per-page illustration objects stored alongside the book text in the item's
 * NBT ({@code aurora:illustrations}). Each entry pins a gallery image (by token
 * slot) to a page rectangle in page-text coordinates (114x128 area): the picture
 * is an object floating over the page, not part of the text flow. The Scholar
 * screens render these entries; without this mod the book still reads as plain
 * text (sidecar lives in custom NBT that vanilla ignores).
 */
public final class BookIllustrations {

    /**
     * One placed picture: page index + gallery slot + rectangle in page-text pixels,
     * plus a normalized crop window (0..1 fractions of the source image).
     */
    public record Entry(int page, int slot, int x, int y, int width, int height,
                        float cropX, float cropY, float cropW, float cropH) {

        public Entry(int page, int slot, int x, int y, int width, int height) {
            this(page, slot, x, y, width, height, 0f, 0f, 1f, 1f);
        }
    }

    private static final String KEY = "aurora:illustrations";

    /** Client-side: Scholar view accesses don't retain their stack; remember it per access object. */
    private static final Map<Object, ItemStack> ACCESS_STACKS = new WeakHashMap<>();

    private BookIllustrations() {}

    public static synchronized void rememberAccess(Object access, ItemStack stack) {
        if (access != null && stack != null) ACCESS_STACKS.put(access, stack);
    }

    public static synchronized ItemStack stackForAccess(Object access) {
        return access == null ? null : ACCESS_STACKS.get(access);
    }

    private static float clamp01(float v) {
        return clamp01(v, 0f);
    }

    private static float clamp01(float v, float min) {
        return Math.max(min, Math.min(1f, v));
    }

    public static List<Entry> read(ItemStack stack) {
        if (stack == null || !stack.hasTag()) return List.of();
        return parse(stack.getTag());
    }

    /** Parses the sidecar list out of a tag compound (client packet payload or stack tag). */
    public static List<Entry> parse(CompoundTag tag) {
        if (tag == null || !tag.contains(KEY, ListTag.TAG_LIST)) return List.of();
        ListTag list = tag.getList(KEY, CompoundTag.TAG_COMPOUND);
        List<Entry> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            int slot = c.getInt("slot");
            int width = c.getInt("w");
            int height = c.getInt("h");
            if (slot >= 1 && slot <= BookImageStore.MAX_IMAGES && width > 0 && height > 0 && c.getInt("page") >= 0) {
                float cx = c.contains("cx") ? c.getFloat("cx") : 0f;
                float cy = c.contains("cy") ? c.getFloat("cy") : 0f;
                float cw = c.contains("cw") ? c.getFloat("cw") : 1f;
                float ch = c.contains("ch") ? c.getFloat("ch") : 1f;
                out.add(new Entry(c.getInt("page"), slot, c.getInt("x"), c.getInt("y"), width, height,
                        clamp01(cx), clamp01(cy), clamp01(cw, 0.01f), clamp01(ch, 0.01f)));
            }
        }
        return out;
    }

    /** Serializes entries into a fresh compound holding only the sidecar key. */
    public static CompoundTag toTag(List<Entry> entries) {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (Entry e : entries) {
            CompoundTag c = new CompoundTag();
            c.putInt("page", e.page());
            c.putInt("slot", e.slot());
            c.putInt("x", e.x());
            c.putInt("y", e.y());
            c.putInt("w", e.width());
            c.putInt("h", e.height());
            c.putFloat("cx", e.cropX());
            c.putFloat("cy", e.cropY());
            c.putFloat("cw", e.cropW());
            c.putFloat("ch", e.cropH());
            list.add(c);
        }
        tag.put(KEY, list);
        return tag;
    }

    public static void write(ItemStack stack, List<Entry> entries) {
        if (stack == null) return;
        if (entries.isEmpty()) {
            if (stack.hasTag()) stack.getTag().remove(KEY);
            return;
        }
        stack.getOrCreateTag().put(KEY, toTag(entries).getList(KEY, CompoundTag.TAG_COMPOUND));
    }

    public static void add(ItemStack stack, int page, int slot, int x, int y, int width, int height) {
        List<Entry> entries = new ArrayList<>(read(stack));
        entries.add(new Entry(page, slot, x, y, width, height));
        write(stack, entries);
    }

    /** Removes every illustration on one page; returns how many were removed. */
    public static int removeForPage(ItemStack stack, int page) {
        List<Entry> entries = new ArrayList<>(read(stack));
        int before = entries.size();
        entries.removeIf(e -> e.page() == page);
        write(stack, entries);
        return before - entries.size();
    }
}
