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
    private final @Nullable Supplier<net.minecraft.network.chat.Component> tooltipSupplier;
    private boolean pressed;

    public AuroraBookButton(int x, int y, int width, int height,
                            Supplier<net.minecraft.network.chat.Component> label,
                            OnPress onPress, @Nullable Tooltip tooltip,
                            @Nullable IntSupplier swatch) {
        this(x, y, width, height, label, onPress, tooltip, swatch, null);
    }

    /** Tooltip variant whose text refreshes on hover (font, ink colour, placement). */
    public AuroraBookButton(int x, int y, int width, int height,
                            Supplier<net.minecraft.network.chat.Component> label,
                            OnPress onPress, @Nullable Tooltip tooltip,
                            @Nullable IntSupplier swatch,
                            @Nullable Supplier<net.minecraft.network.chat.Component> tooltipSupplier) {
        super(x, y, width, height, label.get(), onPress, DEFAULT_NARRATION);
        this.label = label;
        this.swatch = swatch;
        this.tooltipSupplier = tooltipSupplier;
        if (tooltip != null) setTooltip(tooltip);
    }

    @Override
    public @Nullable Tooltip getTooltip() {
        return tooltipSupplier != null ? Tooltip.create(tooltipSupplier.get()) : super.getTooltip();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        if (handled && isValidClickButton(button)) pressed = true;
        return handled;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        pressed = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int width = getWidth();
        int height = getHeight();
        boolean hovered = active && isHoveredOrFocused();
        boolean isPressed = active && pressed;

        int border = !active ? 0xFF4A4034 : hovered ? 0xFFE3B44E : 0xFF8C6A2A;
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, border);
        graphics.fill(x, y, x + width, y + height,
                !active ? 0xFF1B120A : isPressed ? 0xFF4A3218 : hovered ? 0xFF3B2712 : 0xFF25150A);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 2, 0x30FFE9B8);
        graphics.fill(x + 1, y + height - 1, x + width - 1, y + height, 0x60000000);
        if (hovered && active) {
            graphics.fill(x, y, x + 2, y + 2, 0xFFE3B44E);
            graphics.fill(x + width - 2, y, x + width, y + 2, 0xFFE3B44E);
        }

        Minecraft minecraft = Minecraft.getInstance();
        net.minecraft.network.chat.Component component = label.get();
        boolean styled = component.getStyle().getFont() != null;
        String text = component.getString();
        int reserved = swatch != null ? 12 : 0;
        int color = active ? 0xFFF4E4B5 : 0xFF8C8168;
        int labelWidth = styled ? minecraft.font.width(component) : minecraft.font.width(text);
        int textX = x + (width - reserved - labelWidth) / 2;
        int textY = y + (height - 8) / 2;
        graphics.enableScissor(x + 1, y, x + width - 1, y + height);
        if (styled) {
            graphics.drawString(minecraft.font, component, textX, textY, color, false);
        } else {
            graphics.drawString(minecraft.font, text, textX, textY, color, false);
        }
        graphics.disableScissor();

        if (swatch != null) {
            int swatchX = x + width - 10;
            int swatchY = y + 5;
            graphics.fill(swatchX - 1, swatchY - 1, swatchX + 7, swatchY + 7, 0xFF8C6A2A);
            graphics.fill(swatchX, swatchY, swatchX + 6, swatchY + 6,
                    0xFF000000 | (swatch.getAsInt() & 0xFFFFFF));
        }
    }
}
