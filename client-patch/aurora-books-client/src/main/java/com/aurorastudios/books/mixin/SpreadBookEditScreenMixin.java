package com.aurorastudios.books.mixin;

import com.aurorastudios.books.client.BookImagePickerScreen;
import com.aurorastudios.books.client.BookPageFlow;
import com.aurorastudios.books.client.BookToolbar;
import io.github.mortuusars.scholar.book.Spread;
import io.github.mortuusars.scholar.client.gui.screen.edit.SpreadBookEditScreen;
import io.github.mortuusars.scholar.client.gui.widget.textbox.TextBox;
import io.github.mortuusars.scholar.util.Change;
import io.github.mortuusars.scholar.util.History;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Mixin(value = SpreadBookEditScreen.class, remap = false)
public abstract class SpreadBookEditScreenMixin extends io.github.mortuusars.scholar.client.gui.screen.SpreadBookScreen {
    @Shadow @Final protected ItemStack bookStack;
    @Shadow protected List<String> pages;
    @Shadow protected TextBox leftPageTextBox;
    @Shadow protected TextBox rightPageTextBox;
    @Shadow protected boolean bookModified;
    @Shadow protected abstract void setTextBoxes(boolean resetCursor);
    @Shadow public abstract History getHistory();

    /** Ultimo TextBox clicado. O botao IMG usa isto em vez do foco, que muda ao clicar no proprio botao. */
    private TextBox auroraBooks$lastPageTextBox;

    protected SpreadBookEditScreenMixin() {
        super(0);
    }

    @Inject(method = "createWidgets", at = @At("TAIL"))
    private void auroraBooks$addTools(CallbackInfo ci) {
        leftPageTextBox.getEditor().setValidator(text -> text != null && text.length() <= BookPageFlow.MAX_INPUT_CHARS);
        rightPageTextBox.getEditor().setValidator(text -> text != null && text.length() <= BookPageFlow.MAX_INPUT_CHARS);
        auroraBooks$lastPageTextBox = leftPageTextBox;

        var screen = (net.minecraft.client.gui.screens.Screen) (Object) this;
        BookToolbar.create(screen, leftPos, topPos, true,
                widget -> addRenderableWidget(widget),
                () -> auroraBooks$refreshText(screen),
                () -> {
                    TextBox target = auroraBooks$lastPageTextBox != null ? auroraBooks$lastPageTextBox : leftPageTextBox;
                    Minecraft.getInstance().setScreen(new BookImagePickerScreen(screen, target));
                });
    }

    @Inject(method = "renderBook", at = @At("TAIL"))
    private void auroraBooks$renderToolbar(GuiGraphics graphics, int mouseX, int mouseY,
                                           float partialTick, CallbackInfo ci) {
        BookToolbar.drawBar(graphics, leftPos, topPos, true);
    }

    // m_6375_ = Screen#mouseClicked (SRG). The class is remap=false and production Scholar is SRG-named.
    @Inject(method = "m_6375_", at = @At("HEAD"))
    private void auroraBooks$trackPageTarget(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if (leftPageTextBox != null && leftPageTextBox.isMouseOver(mouseX, mouseY)) {
            auroraBooks$lastPageTextBox = leftPageTextBox;
        } else if (rightPageTextBox != null && rightPageTextBox.isMouseOver(mouseX, mouseY)) {
            auroraBooks$lastPageTextBox = rightPageTextBox;
        }
    }

    private void auroraBooks$refreshText(net.minecraft.client.gui.screens.Screen screen) {
        for (GuiEventListener child : screen.children()) {
            if (child instanceof TextBox textBox) {
                textBox.getDisplayCache().scheduleUpdate();
            }
        }
    }

    @Inject(method = "setPageText", at = @At("HEAD"), cancellable = true)
    private void auroraBooks$flowOverflow(Spread.Side side, String text, CallbackInfo ci) {
        int pageIndex = side.getPageIndexFromSpread(currentSpread);
        while (pages.size() <= pageIndex && pages.size() < 100) pages.add("");
        if (pageIndex < 0 || pageIndex >= pages.size()) return;

        TextBox box = side == Spread.Side.LEFT ? leftPageTextBox : rightPageTextBox;
        if (BookPageFlow.fits(text, box.getFont(), box.getWidth(), box.getHeight())) return;

        List<String> before = new ArrayList<>(pages);
        StringBuilder continuous = new StringBuilder(text);
        for (int i = pageIndex + 1; i < before.size(); i++) {
            if (!before.get(i).isEmpty()) {
                if (!continuous.isEmpty()) continuous.append('\n');
                continuous.append(before.get(i));
            }
        }

        int availablePages = Math.max(1, 100 - pageIndex);
        List<String> flowed = BookPageFlow.split(continuous.toString(), box.getFont(),
                box.getWidth(), box.getHeight(), availablePages);
        List<String> after = new ArrayList<>(before.subList(0, pageIndex));
        after.addAll(flowed);

        Change change = Change.create(
                () -> auroraBooks$applyPages(after),
                () -> auroraBooks$applyPages(before));
        change.apply();
        getHistory().add(change);
        ci.cancel();
    }

    private void auroraBooks$applyPages(List<String> value) {
        pages.clear();
        pages.addAll(value);
        bookModified = true;
        setTextBoxes(false);
    }
}
