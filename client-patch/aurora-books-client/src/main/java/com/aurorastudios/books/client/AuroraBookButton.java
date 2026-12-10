package com.aurorastudios.books.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Small leather-and-gold button used by the book toolbar and image gallery. */
public class AuroraBookButton extends Button {
    private final Supplier<net.minecraft.network.chat.Component> label;
    private final @Nullable IntSupplier swatch;

    public AuroraBookButton(int x, int y, int width, int height,
                            Supplier<net.minecraft.network.chat.Component> label,
                            OnPress onPress, @Nullable Tooltip tooltip,
                            @Nullable IntSupplier swatch) {
        super(x, y, width, height, label.get(), onPress, DEFAULT_NARRATION);
        this.label = label;
        this.swatch = swatch;
        if (tooltip != null) setTooltip(tooltip);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int width = getWidth();
        int height = getHeight();
        boolean hovered = active && isHoveredOrFocused();

        int border = !active ? 0xFF4A4034 : hovered ? 0xFFE3B44E : 0xFF8C6A2A;
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, border);
        graphics.fill(x, y, x + width, y + height, hovered ? 0xFF3B2712 : 0xFF25150A);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 2, 0x30FFE9B8);
        graphics.fill(x + 1, y + height - 1, x + width - 1, y + height, 0x60000000);

        Minecraft minecraft = Minecraft.getInstance();
        String text = label.get().getString();
        int reserved = swatch != null ? 12 : 0;
        int color = active ? 0xFFF4E4B5 : 0xFF8C8168;
        int textX = x + (width - reserved - minecraft.font.width(text)) / 2;
        int textY = y + (height - 8) / 2;
        graphics.drawString(minecraft.font, text, textX, textY, color, false);

        if (swatch != null) {
            int swatchX = x + width - 10;
            int swatchY = y + 5;
            graphics.fill(swatchX - 1, swatchY - 1, swatchX + 7, swatchY + 7, 0xFF8C6A2A);
            graphics.fill(swatchX, swatchY, swatchX + 6, swatchY + 6,
                    0xFF000000 | (swatch.getAsInt() & 0xFFFFFF));
        }
    }
}
