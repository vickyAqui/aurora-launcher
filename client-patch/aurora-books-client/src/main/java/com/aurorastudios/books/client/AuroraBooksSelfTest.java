package com.aurorastudios.books.client;

import com.aurorastudios.books.AuroraBooks;
import io.github.mortuusars.scholar.client.gui.screen.SpreadBookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.List;

/**
 * Optional smoke test used during development: set AURORA_BOOKS_SELFTEST=1 to force
 * every mixed-in Scholar class to load at client startup so mixin apply errors end
 * up in the log instead of surfacing only when a player opens a book. Once the first
 * screen opens (resources loaded, real font available) it also checks pagination.
 */
@Mod.EventBusSubscriber(modid = AuroraBooks.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class AuroraBooksSelfTest {
    private static final String[] MIXED_CLASSES = {
            "io.github.mortuusars.scholar.client.gui.screen.SpreadBookScreen",
            "io.github.mortuusars.scholar.client.gui.screen.view.SpreadBookViewScreen",
            "io.github.mortuusars.scholar.client.gui.screen.view.BookViewAccess$WrittenBookAccess",
            "io.github.mortuusars.scholar.client.gui.screen.edit.SpreadBookEditScreen",
            "io.github.mortuusars.scholar.client.gui.widget.textbox.TextBox",
            "io.github.mortuusars.scholar.client.gui.widget.textbox.text.Char",
            "io.github.mortuusars.scholar.client.gui.widget.textbox.display.FormattedStringDisplayCache"
    };

    private static boolean flowChecked;

    private AuroraBooksSelfTest() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        if (System.getenv("AURORA_BOOKS_SELFTEST") == null) return;
        for (String name : MIXED_CLASSES) {
            try {
                Class.forName(name);
                AuroraBooks.LOGGER.info("[selftest] loaded {}", name);
            } catch (Throwable error) {
                AuroraBooks.LOGGER.error("[selftest] failed to load {}", name, error);
            }
        }
        MinecraftForge.EVENT_BUS.addListener(AuroraBooksSelfTest::onScreenInit);
    }

    private static void onScreenInit(ScreenEvent.Init.Post event) {
        if (flowChecked) return;
        flowChecked = true;
        try {
            checkPagination();
        } catch (Throwable error) {
            AuroraBooks.LOGGER.error("[selftest] pagination check crashed", error);
        }
        checkSmartBooks();
        AuroraBooks.LOGGER.info("[selftest] done");
    }

    /**
     * SmartBooks is the document editor recommended to players. It is optional, so
     * this check is reflective and simply verifies the item and editor screen can be
     * constructed alongside Scholar without a hard dependency.
     */
    private static void checkSmartBooks() {
        try {
            Class<?> modItems = Class.forName("io.bay4lly.smartbooks.item.ModItems");
            Object item = modItems.getField("SMART_BOOK").get(null);
            Class.forName("io.bay4lly.smartbooks.client.SmartBookEditorScreen");
            if (item instanceof Item) {
                AuroraBooks.LOGGER.info("[selftest] smartbooks item + editor classes loaded");
            } else {
                AuroraBooks.LOGGER.warn("[selftest] smartbooks item not registered");
            }
        } catch (ClassNotFoundException notInstalled) {
            AuroraBooks.LOGGER.info("[selftest] smartbooks not installed");
        } catch (Throwable error) {
            AuroraBooks.LOGGER.error("[selftest] smartbooks check failed", error);
        }
    }

    private static void checkPagination() {
        Font font = Minecraft.getInstance().font;
        String unit = "A noite cai sobre o dominio e os sinos calem ao longe. ";
        StringBuilder builder = new StringBuilder();
        while (builder.length() < 3000) builder.append(unit);
        String marker = "[aurora-img:0123456789abcdef0123456789abcdef]";
        builder.insert(builder.length() / 2, marker);
        String text = builder.toString();

        List<String> pages = BookPageFlow.split(text, font,
                SpreadBookScreen.TEXT_WIDTH, SpreadBookScreen.TEXT_HEIGHT, 100);
        String joined = String.join("", pages);
        boolean preserved = joined.equals(text);
        boolean fits = pages.stream().allMatch(page -> BookPageFlow.fits(page, font,
                SpreadBookScreen.TEXT_WIDTH, SpreadBookScreen.TEXT_HEIGHT));
        boolean markerIntact = joined.contains(marker)
                && pages.stream().noneMatch(page -> page.contains("[aurora-img:") && !page.contains(marker));

        AuroraBooks.LOGGER.info("[selftest] flow pages={} preserved={} fits={} marker={}",
                pages.size(), preserved, fits, markerIntact);
        if (!preserved || !fits || !markerIntact) {
            AuroraBooks.LOGGER.error("[selftest] flow FAILED: preserved={} fits={} marker={}",
                    preserved, fits, markerIntact);
        }
    }
}
