package com.aurorastudios.books.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Vanilla-parchment button for the document toolbar: aged paper face, brown ink,
 * Minecraft font — deliberately closer to the book itself than to a modern editor.
 * An optional selected supplier renders the active state (darker face, bold label),
 * used for alignment toggles and crop mode.
 */
public class ParchmentBookButton extends Button {
    private final Supplier<Component> label;
    private final BooleanSupplier selected;

    public ParchmentBookButton(int x, int y, int width, int height,
                               Supplier<Component> label, OnPress onPress,
                               @Nullable Tooltip tooltip) {
        this(x, y, width, height, label, onPress, tooltip, () -> false);
    }

    public ParchmentBookButton(int x, int y, int width, int height,
                               Supplier<Component> label, OnPress onPress,
                               @Nullable Tooltip tooltip, BooleanSupplier selected) {
        super(x, y, width, height, label.get(), onPress, DEFAULT_NARRATION);
        this.label = label;
        this.selected = selected;
        if (tooltip != null) setTooltip(tooltip);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int width = getWidth();
        int height = getHeight();
        boolean hovered = active && isHoveredOrFocused();
        boolean isSelected = active && selected.getAsBoolean();

        int border = !active ? 0xFF6E5636 : hovered || isSelected ? 0xFF8A6D3B : 0xFF6E5636;
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, border);
        graphics.fill(x, y, x + width, y + height, isSelected ? 0xFFDDBE8B : hovered ? 0xFFD8BC85 : 0xFFC9AD72);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 2, 0x40FFF3C4);
        graphics.fill(x + 1, y + height - 1, x + width - 1, y + height, 0x40000000);

        Minecraft minecraft = Minecraft.getInstance();
        String text = label.get().getString();
        if (isSelected) text = "§l" + text;
        int color = active ? 0xFF35260F : 0xFF7A6A4D;
        int textX = x + (width - minecraft.font.width(text)) / 2;
        int textY = y + (height - 8) / 2;
        graphics.drawString(minecraft.font, text, textX, textY, color, false);
    }
}
