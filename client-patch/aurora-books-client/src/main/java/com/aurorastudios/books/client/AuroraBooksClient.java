package com.aurorastudios.books.client;

import com.aurorastudios.books.AuroraBooks;
import com.aurorastudios.books.network.BookImagePackets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AuroraBooks.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class AuroraBooksClient {
    private AuroraBooksClient() {}

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        BookImagePackets.CHANNEL.sendToServer(new BookImagePackets.GalleryRequestC2S());
    }
}
