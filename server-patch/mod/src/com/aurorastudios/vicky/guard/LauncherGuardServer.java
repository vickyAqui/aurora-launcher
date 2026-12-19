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
    // Segredo compartilhado (launcher + mod). Manter em sincronia com electron/launcherGuard.ts.
    static final String SECRET = "AuroraCore-v1-9fK2mP7qR4sT8wX1zB6nH3jL5cV0yD";
    private static final int TIMEOUT_TICKS = 20 * 20; // 20s
    private static final long TS_WINDOW_SEC = 10L * 24 * 60 * 60; // 10 dias (segundos, igual ao launcher)

    private static volatile boolean ENABLED = true;

    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();

    public static void setEnabled(boolean enabled) {
        ENABLED = enabled;
        if (!enabled) PENDING.clear();
    }

    public static boolean isEnabled() {
        return ENABLED;
    }

    private static final class Pending {
        final String name;
        final long deadlineTick;
        int attempts;

        Pending(String name, long deadlineTick) {
            this.name = name;
            this.deadlineTick = deadlineTick;
            this.attempts = 0;
        }
    }

    private LauncherGuardServer() {
    }

    // Delay antes do primeiro desafio: dá tempo do canal Forge registrar no cliente.
    private static final int FIRST_CHALLENGE_DELAY_TICKS = 40; // 2s

    public static void onPlayerLogin(ServerPlayer player) {
        if (!ENABLED) return;
        if (isLocal(player)) {
            LOGGER.info("[aurora-core] {} é local/singleplayer, liberado.", safeName(player));
            return;
        }
        int tick = getTickCount(player);
        // agenda: primeiro desafio em FIRST_CHALLENGE_DELAY_TICKS; deadline conta a partir dali
        Pending pending = new Pending(safeName(player), (long) tick + FIRST_CHALLENGE_DELAY_TICKS + TIMEOUT_TICKS);
        pending.attempts = -1; // ainda não enviou
        PENDING.put(player.m_20148_(), pending);
        LOGGER.info("[aurora-core] {} entrou; desafio agendado em {} ticks ({})", safeName(player), FIRST_CHALLENGE_DELAY_TICKS, player.m_20148_());
    }

    public static void onPlayerLogout(ServerPlayer player) {
        PENDING.remove(player.m_20148_());
    }

    public static void onServerTick(MinecraftServer server) {
        if (!ENABLED || PENDING.isEmpty()) return;
        long now = (long) getServerTickCount(server);
        for (Map.Entry<UUID, Pending> e : PENDING.entrySet()) {
            Pending p = e.getValue();
            ServerPlayer sp = getPlayerByUuid(server, e.getKey());
            if (sp == null) {
                PENDING.remove(e.getKey());
                continue;
            }
            // Envia o primeiro desafio após o delay inicial, depois reenvia a cada 5s.
            long ticksUntilDeadline = p.deadlineTick - now;
            long sinceScheduled = ((long) TIMEOUT_TICKS + FIRST_CHALLENGE_DELAY_TICKS) - ticksUntilDeadline;
            if (sinceScheduled >= FIRST_CHALLENGE_DELAY_TICKS) {
                if (p.attempts < 0) {
                    p.attempts = 0;
                    LOGGER.info("[aurora-core] desafiando {} ({})", p.name, e.getKey());
                    LauncherGuardNetwork.requestFrom(sp);
                } else if (p.attempts < 3 && (sinceScheduled - FIRST_CHALLENGE_DELAY_TICKS) > 0
                        && (sinceScheduled - FIRST_CHALLENGE_DELAY_TICKS) % 100 == 0) {
                    p.attempts++;
                    LOGGER.info("[aurora-core] reenviando desafio para {} (tentativa {})", p.name, p.attempts + 1);
                    LauncherGuardNetwork.requestFrom(sp);
                }
            }
            if (now >= p.deadlineTick) {
                PENDING.remove(e.getKey());
                LOGGER.warn("[aurora-core] timeout de verificação para {} ({})", p.name, e.getKey());
                disconnect(sp, "§c[Aurora Core] §fLauncher Aurora Studios não detectado.\n§7Abra o jogo pelo Aurora Launcher para entrar.\n§8Se você abriu pelo launcher, atualize e tente de novo.");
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
        LOGGER.warn("[aurora-core] {} reprovado: {} (uuidEnviado={}, uuidReal={}, ts={}, tokenLen={})",
                pending.name, reason, uuidStr, player.m_20148_(), ts, token == null ? 0 : token.length());
        disconnect(player, "§c[Aurora Core] §fConexão recusada: launcher não verificado.\n§7Abra o jogo pelo Aurora Launcher para entrar.\n§8(" + reason + ")");
    }

    private static String validate(ServerPlayer player, Pending pending, String token, long ts, String uuidStr) {
        if (token == null || token.isEmpty()) return "sem-token";
        if (uuidStr == null || uuidStr.isEmpty()) return "sem-uuid";

        long nowSec = System.currentTimeMillis() / 1000L;
        // aceita ts em segundos (formato novo) ou millis (legado)
        long tsSec = ts > 100000000000L ? (ts / 1000L) : ts;
        if (tsSec <= 0) return "timestamp-invalido";
        long skew = Math.abs(nowSec - tsSec);
        if (skew > TS_WINDOW_SEC) return "timestamp-fora-da-janela(" + skew + "s)";

        String sentId = normalizeUuid(uuidStr);
        String playerId = normalizeUuid(player.m_20148_().toString());

        // aceita token pelo uuid enviado pelo launcher OU pelo uuid real do player (compat)
        String expectedSent = tokenForId(sentId, tsSec);
        String expectedPlayer = tokenForId(playerId, tsSec);
        if (constantTimeEq(expectedSent, token) || constantTimeEq(expectedPlayer, token)) {
            return null;
        }

        // compat: launcher antigo que mandava UUID com casing/format variado já coberto,
        // mas também tenta sem hífens
        String sentNoDash = sentId.replace("-", "");
        String playerNoDash = playerId.replace("-", "");
        if (!sentNoDash.equals(sentId) && constantTimeEq(tokenForId(sentNoDash, tsSec), token)) return null;
        if (!playerNoDash.equals(playerId) && constantTimeEq(tokenForId(playerNoDash, tsSec), token)) return null;

        // compat legado (formato antigo: uuid:tsMillis)
        String legacy1 = hmacSha256(SECRET, player.m_20148_().toString() + ":" + ts);
        String legacy2 = hmacSha256("aurora-core-v1-9f3a7c2d4b1e8f60", player.m_20148_().toString() + ":" + ts);
        if (constantTimeEq(legacy1, token) || constantTimeEq(legacy2, token)) return null;

        LOGGER.warn("[aurora-core] token invalido para {} (sentId={}, playerId={}, ts={}, tsSec={}, skewSec={}, nowSec={}, tokenPrefix={})",
                pending.name, sentId, playerId, ts, tsSec, skew, nowSec, token.substring(0, Math.min(8, token.length())));
        return "token-invalido";
    }

    private static String normalizeUuid(String raw) {
        String v = raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.ROOT);
        // mantém formato canônico se já for UUID; senão só lowercase/trim
        return v;
    }

    static String tokenFor(UUID uuid) {
        return tokenForId(uuid.toString().toLowerCase(java.util.Locale.ROOT), System.currentTimeMillis() / 1000L);
    }

    static String tokenForId(String id, long tsSec) {
        // Formato igual ao launcher (electron/launcherGuard.ts): ${uuid}||v1
        return hmacSha256(SECRET, id + "|" + tsSec + "|v1");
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
