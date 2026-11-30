package com.aurorastudios.vicky.scoreboard;

import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/** Registro client-only do scoreboard. Isolado para nao carregar classes de cliente no servidor. */
public final class AuroraScoreboardClient {
    private AuroraScoreboardClient() {
    }

    public static void init(IEventBus forgeBus) {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(AuroraScoreboardKeys::register);
        forgeBus.addListener(TeamScoreboardHud::onRender);
        forgeBus.addListener(AuroraScoreboardKeys::onTick);
    }
}
