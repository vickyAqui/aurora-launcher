package com.aurorastudios.vicky.scoreboard;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;

/** Tecla para abrir a interface interativa do painel de times. */
public final class AuroraScoreboardKeys {
    public static final KeyMapping OPEN_SCREEN = new KeyMapping(
            "Aurora: Painel de Times",
            com.mojang.blaze3d.platform.InputConstants.m_84851_("key.keyboard.f7").m_84873_(),
            "Aurora"
    );

    private AuroraScoreboardKeys() {
    }

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN_SCREEN);
    }

    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!OPEN_SCREEN.m_90859_()) return;
        Minecraft mc = Minecraft.m_91087_();
        if (mc == null) return;
        if (mc.f_91080_ instanceof AuroraScoreboardScreen screen) {
            screen.cancelAndClose();
        } else {
            mc.m_91152_(new AuroraScoreboardScreen());
        }
    }
}
