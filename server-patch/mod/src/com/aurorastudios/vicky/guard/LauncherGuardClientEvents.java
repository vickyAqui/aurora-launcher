package com.aurorastudios.vicky.guard;

import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * Hooks client-side: envia o token proativamente ao entrar em servidor.
 * Registrado apenas no dist CLIENT.
 */
public final class LauncherGuardClientEvents {
    private static boolean registered;

    private LauncherGuardClientEvents() {
    }

    public static void init() {
        if (registered) return;
        registered = true;
        MinecraftForge.EVENT_BUS.addListener(LauncherGuardClientEvents::onLoggingIn);
    }

    private static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        // Melhor esforço: dispara cedo e também agenda reenvios.
        // Cobre o caso em que o RequestToken do servidor se perde na corrida de login.
        LauncherGuardClient.sendToken("client-logging-in");
        scheduleRetries();
    }

    private static void scheduleRetries() {
        Thread t = new Thread(() -> {
            try {
                int[] delaysMs = {2000, 3000, 5000};
                for (int i = 0; i < delaysMs.length; i++) {
                    Thread.sleep(delaysMs[i]);
                    LauncherGuardClient.sendToken("client-retry-" + (i + 1));
                }
            } catch (Throwable ignored) {
            }
        }, "aurora-core-guard-retry");
        t.setDaemon(true);
        t.start();
    }
}
