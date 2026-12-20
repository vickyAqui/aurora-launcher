package com.aurorastudios.vicky.compat;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Compat PlayerRevive + QuickTime Events.
 * Quando um helper tenta reviver um jogador caído, pausamos o revive vanilla e
 * rodamos 5 etapas de QTE para o helper. Sucesso nas 5 = revive. Falha = volta 1 etapa;
 * se já estava na 1ª, reinicia. Sem dependência hard (reflexão).
 */
public final class ReviveQteBridge {
    private static final Logger LOGGER = LogManager.getLogger("AuroraCore");
    // Quantas vezes o QTE precisa ser concluído para reviver (1 = um único QTE).
    private static final int TOTAL_STAGES = Math.max(1, Integer.getInteger("aurora.revive.stages", 1));
    private static final String DEFAULT_QTE = System.getProperty("aurora.revive.qte", "revive");

    private static final class Session {
        final UUID helper;
        final UUID target;
        int stage = 1; // 1..TOTAL_STAGES
        boolean waiting; // QTE em andamento
        long lastActionMs;

        Session(UUID helper, UUID target) { this.helper = helper; this.target = target; this.lastActionMs = System.currentTimeMillis(); }
    }

    // key = helper UUID (um helper revive um alvo por vez)
    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    // Depois que o QTE termina/falha, nao reabre enquanto o jogador continuar segurando o revive.
    // Isso evita loop e evita prender o HUD 0/100 do PlayerRevive.
    private static final java.util.Set<UUID> HANDLED_UNTIL_RELEASE = java.util.Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static volatile boolean hooked = false;
    private static volatile boolean available = true; // desliga se mods ausentes

    private ReviveQteBridge() {}

    public static void init() {
        if (hooked) return;
        hooked = true;
        tryHookQteListener();
    }

    public static void onServerTick(MinecraftServer server) {
        if (!available) return;
        try { tick(server); } catch (Throwable t) { available = false; LOGGER.warn("[aurora-revive-qte] desativado: {}", t.toString()); }
    }

    private static void tick(MinecraftServer server) throws Exception {
        Class<?> prs = Class.forName("team.creative.playerrevive.server.PlayerReviveServer");
        Method isBleeding = prs.getMethod("isBleeding", net.minecraft.world.entity.player.Player.class);
        Method getBleeding = prs.getMethod("getBleeding", net.minecraft.world.entity.player.Player.class);
        Method revive = prs.getMethod("revive", net.minecraft.world.entity.player.Player.class);
        Method removeHelper = prs.getMethod("removePlayerAsHelper", net.minecraft.world.entity.player.Player.class);

        List<ServerPlayer> players = server.m_6846_().m_11314_();

        // quando soltar o revive (nao for mais helper), libera nova tentativa de QTE
        if (!HANDLED_UNTIL_RELEASE.isEmpty()) {
            java.util.Set<UUID> stillHelping = new java.util.HashSet<>();
            for (ServerPlayer target : players) {
                try {
                    if (!((Boolean) isBleeding.invoke(null, target))) continue;
                    Object bleeding = getBleeding.invoke(null, target);
                    if (bleeding == null) continue;
                    Method revivingPlayers = bleeding.getClass().getMethod("revivingPlayers");
                    @SuppressWarnings("unchecked")
                    List<net.minecraft.world.entity.player.Player> helpers = (List<net.minecraft.world.entity.player.Player>) revivingPlayers.invoke(bleeding);
                    if (helpers == null) continue;
                    for (net.minecraft.world.entity.player.Player raw : helpers) {
                        if (raw instanceof ServerPlayer sp) stillHelping.add(sp.m_20148_());
                    }
                } catch (Throwable ignored) {}
            }
            HANDLED_UNTIL_RELEASE.removeIf(uuid -> !stillHelping.contains(uuid));
        }
        // limpa sessões órfãs
        long now = System.currentTimeMillis();
        SESSIONS.entrySet().removeIf(e -> {
            Session s = e.getValue();
            ServerPlayer h = server.m_6846_().m_11259_(s.helper);
            ServerPlayer t = server.m_6846_().m_11259_(s.target);
            if (h == null || t == null) return true;
            try { if (!((Boolean) isBleeding.invoke(null, t))) return true; } catch (Throwable ignored) { return true; }
            // timeout de seguranca (30s sem evento): aborta para nao travar/reabrir em loop
            if (s.waiting && now - s.lastActionMs > 30_000L) {
                s.waiting = false;
                SESSIONS.remove(s.helper);
                HANDLED_UNTIL_RELEASE.add(s.helper);
                ServerPlayer hp = server.m_6846_().m_11259_(s.helper);
                if (hp != null) {
                    try {
                        Class<?> prs2 = Class.forName("team.creative.playerrevive.server.PlayerReviveServer");
                        Method removeHelperT = prs2.getMethod("removePlayerAsHelper", net.minecraft.world.entity.player.Player.class);
                        removeHelperT.invoke(null, hp);
                    } catch (Throwable ignored) {}
                    // revive() nao roda neste caminho: ninguem envia o HelperPacket(start=false).
                    clearHelperHud(hp);
                    notify(hp, "§c[Revive] §fQTE expirou. Solte e tente novamente.");
                }
                return true;
            }
            return false;
        });

        for (ServerPlayer target : players) {
            if (!((Boolean) isBleeding.invoke(null, target))) continue;
            Object bleeding = getBleeding.invoke(null, target);
            if (bleeding == null) continue;
            Method revivingPlayers = bleeding.getClass().getMethod("revivingPlayers");
            @SuppressWarnings("unchecked")
            List<net.minecraft.world.entity.player.Player> helpers = (List<net.minecraft.world.entity.player.Player>) revivingPlayers.invoke(bleeding);
            if (helpers == null || helpers.isEmpty()) continue;

            for (net.minecraft.world.entity.player.Player raw : new ArrayList<>(helpers)) {
                if (!(raw instanceof ServerPlayer helper)) continue;

                if (HANDLED_UNTIL_RELEASE.contains(helper.m_20148_())) {
                    // Tentativa ja tratada: nao reabre QTE. Deixa o fluxo do PlayerRevive seguir
                    // normalmente para nao prender o HUD em 0/100.
                    continue;
                }

                Session s = SESSIONS.get(helper.m_20148_());
                if (s == null || !s.target.equals(target.m_20148_())) {
                    // pausa o revive vanilla apenas ao iniciar uma nova sessao de QTE
                    try { removeHelper.invoke(null, helper); } catch (Throwable ignored) {}
                    clearHelperHud(helper);
                    s = new Session(helper.m_20148_(), target.m_20148_());
                    SESSIONS.put(helper.m_20148_(), s);
                    if (TOTAL_STAGES <= 1) {
                        notify(helper, "§e[Revive] §fComplete o QTE para reviver...");
                    } else {
                        notify(helper, "§e[Revive] §fIniciando QTE §7(etapa 1/" + TOTAL_STAGES + ")§f...");
                    }
                    startStage(server, helper, s, prs, revive);
                } else if (!s.waiting) {
                    // pronto para proxima etapa
                    try { removeHelper.invoke(null, helper); } catch (Throwable ignored) {}
                    clearHelperHud(helper);
                    startStage(server, helper, s, prs, revive);
                }
                // se waiting=true, nao mexe: evita spam de removeHelper que prende HUD em 0/100
            }
        }
    }

    private static void startStage(MinecraftServer server, ServerPlayer helper, Session s, Class<?> prs, Method revive) throws Exception {
        // se alvo morreu/levantou entre ticks
        ServerPlayer target = server.m_6846_().m_11259_(s.target);
        if (target == null) { SESSIONS.remove(s.helper); return; }
        Method isBleeding = prs.getMethod("isBleeding", net.minecraft.world.entity.player.Player.class);
        if (!((Boolean) isBleeding.invoke(null, target))) { SESSIONS.remove(s.helper); return; }

        if (s.stage > TOTAL_STAGES) {
            // conclui revive: NAO remove o helper antes, senao revive()->resetPlayer() nao
            // encontra o helper e nunca envia o HelperPacket(start=false) que limpa a HUD.
            revive.invoke(null, target);
            SESSIONS.remove(s.helper);
            HANDLED_UNTIL_RELEASE.add(s.helper);
            notify(helper, "§a[Revive] §fVocê reviveu o jogador!");
            return;
        }

        String qteName = pickQteName();
        if (qteName == null) {
            // sem QTE disponível: fallback para revive vanilla (não bloquear)
            LOGGER.warn("[aurora-revive-qte] Nenhum QTE salvo encontrado; liberando revive vanilla.");
            available = false;
            return;
        }
        boolean started = startSavedQte(helper, qteName);
        if (!started) {
            // cliente sem mod QTE / falha: não travar o jogador
            LOGGER.warn("[aurora-revive-qte] Não foi possível iniciar QTE para {}. Liberando revive vanilla.", helper.m_7755_().getString());
            SESSIONS.remove(s.helper);
            available = false; // evita loop spam; reativa em reinício
            return;
        }
        s.waiting = true;
        s.lastActionMs = System.currentTimeMillis();
        if (TOTAL_STAGES > 1) {
            notify(helper, "§e[Revive] §fQTE etapa §6" + s.stage + "§f/§6" + TOTAL_STAGES + "§f...");
        }
    }

    private static void onFinish(ServerPlayer player, boolean success) {
        Session s = SESSIONS.get(player.m_20148_());
        if (s == null || !s.waiting) return;
        s.waiting = false;
        s.lastActionMs = System.currentTimeMillis();
        if (success) {
            s.stage++;
            if (s.stage > TOTAL_STAGES) {
                tryComplete(player.m_20194_(), s);
                return;
            }
            notify(player, "§a[Revive] §fBoa! Próxima etapa: §6" + s.stage + "§f/§6" + TOTAL_STAGES);
        } else {
            // Falhou: encerra a sessao e nao reabre QTE automaticamente (evita loop/HUD preso).
            try {
                Class<?> prs = Class.forName("team.creative.playerrevive.server.PlayerReviveServer");
                Method removeHelper = prs.getMethod("removePlayerAsHelper", net.minecraft.world.entity.player.Player.class);
                removeHelper.invoke(null, player);
            } catch (Throwable ignored) {}
            // Sem revive(), ninguem envia o HelperPacket(start=false): fazemos isso aqui.
            clearHelperHud(player);
            SESSIONS.remove(s.helper);
            HANDLED_UNTIL_RELEASE.add(s.helper);
            notify(player, "§c[Revive] §fVocê errou o QTE. Solte e tente reviver de novo.");
        }
    }

    private static void tryComplete(MinecraftServer server, Session s) {
        try {
            ServerPlayer target = server.m_6846_().m_11259_(s.target);
            ServerPlayer helper = server.m_6846_().m_11259_(s.helper);
            if (target == null) { SESSIONS.remove(s.helper); return; }
            Class<?> prs = Class.forName("team.creative.playerrevive.server.PlayerReviveServer");
            Method isBleeding = prs.getMethod("isBleeding", net.minecraft.world.entity.player.Player.class);
            if (!((Boolean) isBleeding.invoke(null, target))) { SESSIONS.remove(s.helper); return; }
            Method revive = prs.getMethod("revive", net.minecraft.world.entity.player.Player.class);
            // revive()->resetPlayer() limpa revivingPlayers e envia HelperPacket(null,false)
            // ao cliente do helper. Remover antes esvaziaria a lista e prenderia a HUD.
            revive.invoke(null, target);
            SESSIONS.remove(s.helper);
            HANDLED_UNTIL_RELEASE.add(s.helper);
            if (helper != null) notify(helper, "§a[Revive] §fVocê reviveu o jogador!");
                } catch (Throwable t) {
            LOGGER.warn("[aurora-revive-qte] falha ao concluir revive: {}", t.toString());
        }
    }

    private static void tryHookQteListener() {
        try {
            Class<?> api = Class.forName("com.cotii.api.QuickTimeEventsServerApi");
            Class<?> listenerClass = Class.forName("com.cotii.api.ServerQuickTimeListener");
            Object proxy = java.lang.reflect.Proxy.newProxyInstance(listenerClass.getClassLoader(), new Class<?>[]{listenerClass}, (p, m, args) -> {
                String name = m.getName();
                if ("onFinish".equals(name) && args != null && args.length == 2) {
                    Object playerObj = args[0];
                    Object eventObj = args[1];
                    if (playerObj instanceof ServerPlayer sp) {
                        boolean success = (Boolean) eventObj.getClass().getMethod("success").invoke(eventObj);
                        serverExecute(sp, () -> onFinish(sp, success));
                    }
                }
                // default methods: no-op
                if (m.getReturnType() == boolean.class) return false;
                if (m.getReturnType() == int.class) return 0;
                return null;
            });
            api.getMethod("addListener", listenerClass).invoke(null, proxy);
            LOGGER.info("[aurora-revive-qte] Listener QTE registrado.");
        } catch (Throwable t) {
            LOGGER.info("[aurora-revive-qte] QTE API não encontrada (ok sem o mod): {}", t.toString());
        }
    }

    private static String pickQteName() {
        try {
            Class<?> api = Class.forName("com.cotii.api.QuickTimeEventsServerApi");
            @SuppressWarnings("unchecked")
            List<String> names = (List<String>) api.getMethod("savedNames").invoke(null);
            if (names == null || names.isEmpty()) return null;
            for (String n : names) { if (DEFAULT_QTE.equalsIgnoreCase(n)) return n; }
            // prefere nomes que pareçam revive
            for (String n : names) { String l = n.toLowerCase(Locale.ROOT); if (l.contains("revive") || l.contains("rescue")) return n; }
            return names.get(0);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean startSavedQte(ServerPlayer player, String name) {
        try {
            Class<?> api = Class.forName("com.cotii.api.QuickTimeEventsServerApi");
            Object r = api.getMethod("startSaved", net.minecraft.server.level.ServerPlayer.class, String.class).invoke(null, player, name);
            return (r instanceof Boolean) ? (Boolean) r : false;
        } catch (Throwable t) {
            LOGGER.warn("[aurora-revive-qte] startSaved falhou: {}", t.toString());
            return false;
        }
    }

    private static void serverExecute(ServerPlayer player, Runnable r) {
        try {
            MinecraftServer server = player.m_20194_();
            if (server != null) server.execute(r);
            else r.run();
        } catch (Throwable t) { r.run(); }
    }

    /**
     * Avisa o cliente do helper que ele nao esta mais ajudando, limpando a HUD do PlayerRevive
     * (progresso 0/100 + "Time left"). O PlayerReviveServer.removePlayerAsHelper so mexe na
     * lista do servidor; o HelperPacket(start=false) normalmente e enviado por revive()->
     * resetPlayer(). Nos caminhos sem revive (falha/timeout) temos que enviar na mao.
     */
    private static void clearHelperHud(ServerPlayer helper) {
        try {
            Class<?> pr = Class.forName("team.creative.playerrevive.PlayerRevive");
            Object network = pr.getField("NETWORK").get(null);
            Class<?> packetClass = Class.forName("team.creative.playerrevive.packet.HelperPacket");
            Object packet = packetClass.getConstructor(UUID.class, boolean.class).newInstance(null, false);
            for (Method m : network.getClass().getMethods()) {
                if (!"sendToClient".equals(m.getName()) || m.getParameterCount() != 2) continue;
                if (!m.getParameterTypes()[1].equals(net.minecraft.server.level.ServerPlayer.class)) continue;
                m.invoke(network, packet, helper);
                return;
            }
            LOGGER.warn("[aurora-revive-qte] sendToClient do PlayerRevive nao encontrado (HUD pode ficar presa).");
        } catch (Throwable t) {
            LOGGER.warn("[aurora-revive-qte] falha ao limpar HUD do helper: {}", t.toString());
        }
    }

    private static void notify(ServerPlayer player, String msg) {
        try {
            // Component.literal (mojmap) / m_237113_ (srg) - tentativa dupla
            Object comp;
            try { comp = net.minecraft.network.chat.Component.class.getMethod("m_237113_", String.class).invoke(null, msg); }
            catch (Throwable e) { comp = net.minecraft.network.chat.Component.class.getMethod("literal", String.class).invoke(null, msg); }
            // sendSystemMessage(Component) / m_213846_
            for (String m : new String[]{"m_213846_", "sendSystemMessage"}) {
                try { player.getClass().getMethod(m, net.minecraft.network.chat.Component.class).invoke(player, comp); return; } catch (Throwable ignored) {}
            }
            // fallback displayClientMessage
            for (String m : new String[]{"m_5661_", "displayClientMessage"}) {
                try { player.getClass().getMethod(m, net.minecraft.network.chat.Component.class, boolean.class).invoke(player, comp, true); return; } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }
}
