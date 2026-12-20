package com.aurorastudios.vicky.guard;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Lado cliente: responde ao desafio do servidor com o token injetado pelo launcher. */
public final class LauncherGuardClient {
    private static final Logger LOGGER = LogManager.getLogger("AuroraCore");

    private LauncherGuardClient() {
    }

    /** Envia o token proativamente (login) e também como resposta ao desafio do servidor. */
    public static void sendToken(String reason) {
        String token = System.getProperty("aurora.launcher.token", "");
        String tsStr = System.getProperty("aurora.launcher.ts", "0");
        String uuid = System.getProperty("aurora.launcher.uuid", "");
        long ts;
        try {
            ts = Long.parseLong(tsStr);
        } catch (Throwable ignored) {
            ts = 0L;
        }
        LOGGER.info("[aurora-core] enviando token ao servidor (motivo={}, tokenPresente={}, ts={}, uuid={})",
                reason, !token.isEmpty(), ts, uuid);
        LauncherGuardNetwork.sendToServer(token, ts, uuid);
    }

    public static void handleRequest() {
        sendToken("desafio-servidor");
    }
}

