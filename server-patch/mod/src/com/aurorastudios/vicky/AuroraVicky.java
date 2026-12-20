package com.aurorastudios.vicky;

import com.aurora.totem.registry.ModParticles;
import com.aurorastudios.vicky.guard.LauncherGuardNetwork;
import com.aurorastudios.vicky.guard.LauncherGuardServer;
import com.aurorastudios.vicky.pronouns.PronounCommand;
import com.aurorastudios.vicky.pronouns.PronounNetwork;
import com.aurorastudios.vicky.pronouns.PronounStorage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;


import java.util.UUID;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Mod de recursos: carrega os assets do jar (modelo e textura do Caldeirao
 * Futuro) como pack de recursos do mod e registra a particula customizada do
 * Totem of Possession.
 *
 * Tambem cuida dos pronomes: comando /pronome, persistencia por UUID e o
 * segundo nome menor desenhado abaixo da name tag no cliente.
 *
 * O pack de mods nao aparece na tela de resource packs, entao o jogador nao
 * consegue desativar o modelo nem a particula por ali.
 */
@Mod(AuroraVicky.MOD_ID)
public final class AuroraVicky {
    public static final String MOD_ID = "aurora_vicky";
    private static final Logger LOGGER = LogManager.getLogger("AuroraPronouns");

    public AuroraVicky() {
        LOGGER.info("[aurora-pronouns] === MOD CARREGADO (aurora_vicky 1.0.12) ===");
        ModParticles.PARTICLES.register(FMLJavaModLoadingContext.get().getModEventBus());

        // The channel must be created during mod construction, before the
        // network registry is locked.
        PronounNetwork.init();
        LauncherGuardNetwork.init();
        com.aurorastudios.vicky.reviveqte.RadialQteNetwork.init();

        IEventBus forgeBus = MinecraftForge.EVENT_BUS;
        forgeBus.addListener(AuroraVicky::registerCommands);
        forgeBus.addListener(AuroraVicky::onServerStarted);
        forgeBus.addListener(AuroraVicky::onPlayerLogin);
        forgeBus.addListener(AuroraVicky::onPlayerLogout);
        forgeBus.addListener(AuroraVicky::onServerStopping);
        forgeBus.addListener(AuroraVicky::onServerTick);

        // Kill switch de emergência: -Daurora.core.guard=false no JVM do servidor desativa.
        String guardProp = System.getProperty("aurora.core.guard", "true");
        LauncherGuardServer.setEnabled(!"false".equalsIgnoreCase(guardProp));
        LOGGER.info("[aurora-core] guard ativo={}", LauncherGuardServer.isEnabled());

        if (isClientDist()) {
            com.aurorastudios.vicky.scoreboard.AuroraScoreboardClient.init(forgeBus);
            try { com.aurorastudios.vicky.guard.LauncherGuardClientEvents.init(); } catch (Throwable ignored) {}
            try { com.aurorastudios.vicky.reviveqte.RadialQteClient.init(); } catch (Throwable ignored) {}
        }
    }

    private static boolean isClientDist() {
        try {
            Object dist = Class.forName("net.minecraftforge.fml.loading.FMLEnvironment")
                    .getField("dist").get(null);
            return dist != null && "CLIENT".equals(dist.toString());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        PronounCommand.register(event.getDispatcher());
    }

    private static void onServerStarted(ServerStartedEvent event) {
        PronounStorage.load();
        // Respeita o kill switch (-Daurora.core.guard=false). Nao force-enable aqui.
        String guardProp = System.getProperty("aurora.core.guard", "true");
        com.aurorastudios.vicky.guard.LauncherGuardServer.setEnabled(!"false".equalsIgnoreCase(guardProp));
        LOGGER.info("[aurora-core] guard ativo={} (server started)", com.aurorastudios.vicky.guard.LauncherGuardServer.isEnabled());
        try { com.aurorastudios.vicky.compat.ReviveQteBridge.init(); } catch (Throwable ignored) {}
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        PronounStorage.save();
    }

    private static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        LOGGER.info("[aurora-pronouns] jogador logado: {} ({} pronomes salvos)",
                player.m_7755_().getString(), PronounStorage.all().size());
        PronounStorage.all().forEach((stored, raw) ->
                PronounNetwork.sendTo(player, UUID.fromString(stored), raw));

        // Cliente envia o token proativamente (melhor esforço) assim que loga.
        // O servidor também agenda um desafio com delay; isso cobre os dois lados.
        if (player.m_9236_().m_5776_()) {
            try { com.aurorastudios.vicky.guard.LauncherGuardClient.sendToken("login"); } catch (Throwable ignored) {}
        } else {
            LauncherGuardServer.onPlayerLogin(player);
        }
    }

    private static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LauncherGuardServer.onPlayerLogout(player);
        }
    }

    private static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            LauncherGuardServer.onServerTick(event.getServer());
            try { com.aurorastudios.vicky.compat.ReviveQteBridge.onServerTick(event.getServer()); } catch (Throwable ignored) {}
        }
    }
}
