package com.aurorastudios.books.client;

import com.aurorastudios.books.AuroraBooks;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Routes mouse events to sidecar illustration dragging on the book edit screen. */
@Mod.EventBusSubscriber(modid = AuroraBooks.MOD_ID, value = net.minecraftforge.api.distmarker.Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SidecarDragEvents {

    private SidecarDragEvents() {}

    @SubscribeEvent
    public static void onMouseClicked(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getScreen() instanceof SidecarDraggable drag
                && drag.auroraBooks$tryStartDrag(event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMouseDragged(ScreenEvent.MouseDragged.Pre event) {
        if (event.getScreen() instanceof SidecarDraggable drag
                && drag.auroraBooks$dragTo(event.getMouseX(), event.getMouseY())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
        if (event.getScreen() instanceof SidecarDraggable drag
                && drag.auroraBooks$endDrag()) {
            event.setCanceled(true);
        }
    }
}
