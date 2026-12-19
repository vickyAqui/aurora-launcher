package com.aurorastudios.vicky.guard;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * "Aurora Core" guard: só permite entrar quem veio pelo Aurora Launcher.
 * O launcher injeta -Daurora.launcher.{token,ts,uuid}; o mod no cliente
 * responde o desafio do servidor; aqui a gente valida.
 */
public final class LauncherGuardServer {
    private static final Logger LOGGER = LogManager.getLogger("AuroraCore");

    // Segredo compartilhado (launcher + mod). Barreira contra join direto (não é crypto militar).
    static final String SECRET = "aurora-core-v1-9f3a7c2d4b1e8f60";
    private static final int TIMEOUT_TICKS = 20 * 20; // 20s
    private static final long TS_WINDOW_MS = 10L * 24 * 60 * 60 * 1000; // 10 dias

    private static volatile boolean ENABLED = true;

    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();

    public static void setEnabled(boolean enabled) {
        ENABLED = enabled;
    }

    public static boolean isEnabled() {
        return ENABLED;
    }

    private static final class Pending {
        final String expected;
        final String name;
        final long deadlineTick;

        Pending(String expected, String name, long deadlineTick) {
            this.expected = expected;
            this.name = name;
            this.deadlineTick = deadlineTick;
        }
    }

    private LauncherGuardServer() {
    }

    public static void onPlayerLogin(ServerPlayer player) {
        if (!ENABLED) return;
        if (isLocal(player)) {
            LOGGER.info("[aurora-core] {} é local/singleplayer, liberado.", safeName(player));
            return;
        }
        String expected = tokenFor(player.m_20148_());
        int tick = getTickCount(player);
        PENDING.put(player.m_20148_(), new Pending(expected, safeName(player), (long) tick + TIMEOUT_TICKS));
        LOGGER.info("[aurora-core] desafiando {} ({})", safeName(player), player.m_20148_());
        LauncherGuardNetwork.requestFrom(player);
    }

    public static void onPlayerLogout(ServerPlayer player) {
        PENDING.remove(player.m_20148_());
    }

    public static void onServerTick(MinecraftServer server) {
        if (!ENABLED || PENDING.isEmpty()) return;
        long now = (long) getServerTickCount(server);
        for (Map.Entry<UUID, Pending> e : PENDING.entrySet()) {
            Pending p = e.getValue();
            if (now >= p.deadlineTick) {
                ServerPlayer sp = getPlayerByUuid(server, e.getKey());
                PENDING.remove(e.getKey());
                if (sp != null) {
                    LOGGER.warn("[aurora-core] timeout de verificação para {} ({})", p.name, e.getKey());
                    disconnect(sp, "§c[Aurora Core] §fLauncher Aurora Studios não detectado.\n§7Abra o jogo pelo Aurora Launcher para entrar.");
                }
            }
        }
    }

    public static void handleReply(ServerPlayer player, String token, long ts, String uuidStr) {
        Pending pending = PENDING.get(player.m_20148_());
        if (pending == null) return; // já validado ou não pendente

        String reason = validate(player, pending, token, ts, uuidStr);
        if (reason == null) {
            PENDING.remove(player.m_20148_());
            LOGGER.info("[aurora-core] {} passou na verificação.", pending.name);
            return;
        }

        PENDING.remove(player.m_20148_());
        LOGGER.warn("[aurora-core] {} reprovado: {} (uuid={}, ts={}, tokenLen={})",
                pending.name, reason, uuidStr, ts, token == null ? 0 : token.length());
        disconnect(player, "§c[Aurora Core] §fConexão recusada: launcher não verificado.\n§7Abra o jogo pelo Aurora Launcher para entrar.\n§8(" + reason + ")");
    }

    private static String validate(ServerPlayer player, Pending pending, String token, long ts, String uuidStr) {
        if (token == null || token.isEmpty()) return "sem-token";
        if (uuidStr == null || uuidStr.isEmpty()) return "sem-uuid";
        UUID sent;
        try {
            sent = UUID.fromString(uuidStr.trim());
        } catch (Throwable t) {
            return "uuid-invalido";
        }
        if (!sent.equals(player.m_20148_())) return "uuid-mismatch";

        long now = System.currentTimeMillis();
        if (ts <= 0 || Math.abs(now - ts) > TS_WINDOW_MS) return "timestamp-fora-da-janela";

        String expected = tokenFor(player.m_20148_(), ts);
        if (!constantTimeEq(expected, token)) return "token-invalido";
        return null;
    }

    static String tokenFor(UUID uuid) {
        return tokenFor(uuid, 0L);
    }

    static String tokenFor(UUID uuid, long ts) {
        return hmacSha256(SECRET, uuid.toString() + ":" + ts);
    }

    private static String hmacSha256(String key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("hmac indisponível", e);
        }
    }

    private static boolean constantTimeEq(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) return false;
        int r = 0;
        for (int i = 0; i < a.length(); i++) r |= a.charAt(i) ^ b.charAt(i);
        return r == 0;
    }

    private static boolean isLocal(ServerPlayer player) {
        try {
            MinecraftServer server = player.m_20194_();
            if (server == null) return false;
            for (String m : new String[] { "m_129919_", "isSingleplayer", "isSinglePlayer" }) {
                try {
                    Object r = server.getClass().getMethod(m).invoke(server);
                    if (r instanceof Boolean && (Boolean) r) return true;
                } catch (Throwable ignored) { }
            }
            return isSingleOwner(server, player.m_20148_());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isSingleOwner(MinecraftServer server, UUID playerUuid) {
        try {
            Object owner = server.getClass().getMethod("m_129791_").invoke(server); // getSingleplayerProfile
            if (owner == null) return false;
            Object id = owner.getClass().getMethod("getId").invoke(owner);
            return playerUuid.equals(id);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static int getTickCount(ServerPlayer player) {
        try {
            MinecraftServer server = player.m_20194_();
            return server == null ? 0 : getServerTickCount(server);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static int getServerTickCount(MinecraftServer server) {
        try {
            // SRG: m_129921_() = getTickCount()
            Object v = server.getClass().getMethod("m_129921_").invoke(server);
            if (v instanceof Integer) return (Integer) v;
        } catch (Throwable ignored) {
        }
        try {
            // mojmap fallback
            Object v = server.getClass().getMethod("getTickCount").invoke(server);
            if (v instanceof Integer) return (Integer) v;
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static ServerPlayer getPlayerByUuid(MinecraftServer server, UUID uuid) {
        try {
            // SRG: m_6846_() = getPlayerList(), m_11259_(UUID) = getPlayer(UUID)
            Object list = server.getClass().getMethod("m_6846_").invoke(server);
            if (list == null) return null;
            Object p = list.getClass().getMethod("m_11259_", UUID.class).invoke(list, uuid);
            return (p instanceof ServerPlayer) ? (ServerPlayer) p : null;
        } catch (Throwable ignored) {
        }
        try {
            Object list = server.getClass().getMethod("getPlayerList").invoke(server);
            if (list == null) return null;
            Object p = list.getClass().getMethod("getPlayer", UUID.class).invoke(list, uuid);
            return (p instanceof ServerPlayer) ? (ServerPlayer) p : null;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void disconnect(ServerPlayer player, String message) {
        try {
            player.f_8906_.m_9942_(componentLiteral(message));
        } catch (Throwable t) {
            LOGGER.error("[aurora-core] falha ao desconectar {}: {}", safeName(player), t.toString());
        }
    }

    // Usa Component.literal (mojmap) / m_237113_ (SRG) via reflection para compatibilidade.
    private static net.minecraft.network.chat.Component componentLiteral(String text) {
        try {
            return (net.minecraft.network.chat.Component) net.minecraft.network.chat.Component.class
                    .getMethod("m_237113_", String.class).invoke(null, text);
        } catch (Throwable ignored) {
        }
        try {
            return (net.minecraft.network.chat.Component) net.minecraft.network.chat.Component.class
                    .getMethod("literal", String.class).invoke(null, text);
        } catch (Throwable ignored) {
        }
        throw new RuntimeException("Component.literal/m_237113_ indisponível");
    }

    private static String safeName(ServerPlayer player) {
        try {
            Object c;
            try { c = player.getClass().getMethod("m_7755_").invoke(player); } // getName
            catch (Throwable ignored) { c = player.getClass().getMethod("getName").invoke(player); }
            try { return String.valueOf(c.getClass().getMethod("getString").invoke(c)); }
            catch (Throwable ignored) { return String.valueOf(c); }
        } catch (Throwable ignored) {
            return "<unknown>";
        }
    }
}
