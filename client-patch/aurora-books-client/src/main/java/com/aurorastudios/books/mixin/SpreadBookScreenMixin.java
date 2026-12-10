package com.aurorastudios.books.mixin;

import com.aurorastudios.books.client.BookFontManager;
import com.aurorastudios.books.client.BookTitleTracker;
import io.github.mortuusars.scholar.client.gui.screen.SpreadBookScreen;
import io.github.mortuusars.scholar.client.gui.screen.view.BookViewAccess;
import io.github.mortuusars.scholar.client.gui.screen.view.SpreadBookViewScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps Scholar's own textures untouched and only adds the book title above the
 * open spread. All theme/border artwork was removed: the generated textures were
 * noisy and replaced Scholar's clean atlas, which is what made books look broken.
 */
@Mixin(value = SpreadBookScreen.class, remap = false)
public abstract class SpreadBookScreenMixin extends Screen {
    @Shadow protected int leftPos;
    @Shadow protected int topPos;

    protected SpreadBookScreenMixin() {
        super(Component.empty());
    }

    @Inject(method = "renderBook", at = @At("TAIL"))
    private void auroraBooks$renderTitle(GuiGraphics graphics, int mouseX, int mouseY,
                                        float partialTick, CallbackInfo ci) {
        if (!((Object) this instanceof SpreadBookViewScreen view)) return;
        if (!(view.getBookAccess() instanceof BookViewAccess.WrittenBookAccess)) return;
        ItemStack stack = BookTitleTracker.current();
        if (stack.getTag() == null || !stack.getTag().contains("title")) return;
        String title = stack.getTag().getString("title").trim();
        if (title.isEmpty()) return;

        Font font = Minecraft.getInstance().font;
        int headerY = topPos - 18;
        Component titleComponent = Component.literal(title.toUpperCase(java.util.Locale.ROOT))
                .withStyle(style -> BookFontManager.style(style)
                        .withColor(net.minecraft.network.chat.TextColor.fromRgb(0xE2B344)));
        graphics.drawCenteredString(font, titleComponent, width / 2, headerY, 0xFFE2B344);
        graphics.fill(width / 2 - 46, headerY + 11, width / 2 + 46, headerY + 12, 0xFFE2B344);
    }
}
