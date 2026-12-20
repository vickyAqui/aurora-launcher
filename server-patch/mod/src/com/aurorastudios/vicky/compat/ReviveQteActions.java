package com.aurorastudios.vicky.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Gatilhos estilo "events" da wiki do Quick Time Events, adaptados ao QTE radial do Aurora.
 *
 * Configuracao por JVM (separe varias acoes com ';'):
 *   -Daurora.revive.actions.on_start=actionbar: ...;sound: ...
 *   -Daurora.revive.actions.on_stage_clear=...
 *   -Daurora.revive.actions.on_success=...
 *   -Daurora.revive.actions.on_fail=...
 *   -Daurora.revive.actions.on_timeout=...
 *
 * Acoes aceitas: message:, actionbar:, title:, sound: <id> <volume> <pitch>,
 * console_command: e (sem prefixo) comando de console.
 * Placeholders: %player%, %uuid%, %stage%, %total%, %zone%, %zone_start%.
 */
public final class ReviveQteActions {
    private static final Logger LOGGER = LogManager.getLogger("AuroraCore");

    private static final Map<String, List<String>> ACTIONS = defaults();

    private ReviveQteActions() {
    }

    private static Map<String, List<String>> defaults() {
        Map<String, List<String>> map = new HashMap<>();
        map.put("on_start", parse("aurora.revive.actions.on_start",
                "actionbar: §a[REVIVE] §fAperte E no verde"));
        map.put("on_stage_clear", parse("aurora.revive.actions.on_stage_clear",
                "actionbar: §aBoa! Próxima etapa §6%stage%§f/§6%total%"));
        map.put("on_success", parse("aurora.revive.actions.on_success",
                "title: §a§lREVIVIDO|§fVocê concluiu o QTE|5|30|10;"
                        + "sound: minecraft:entity.player.levelup 0.7 1.4;"
                        + "message: §a[Revive] §fVocê reviveu o jogador!"));
        map.put("on_fail", parse("aurora.revive.actions.on_fail",
                "title: §c§lFALHOU|§fSolte e tente de novo|5|30|10;"
                        + "sound: minecraft:block.note_block.bass 0.9 0.6;"
                        + "message: §c[Revive] §fVocê errou o QTE. Solte e tente reviver de novo."));
        map.put("on_timeout", parse("aurora.revive.actions.on_timeout",
                "title: §c§lTEMPO|§fSolte e tente de novo|5|30|10;"
                        + "sound: minecraft:block.note_block.bass 0.9 0.6;"
                        + "message: §c[Revive] §fQTE expirou. Solte e tente novamente."));
        return Collections.unmodifiableMap(map);
    }

    private static List<String> parse(String property, String fallback) {
        String raw = System.getProperty(property, fallback);
        if (raw == null || raw.isBlank()) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (String part : raw.split(";", -1)) {
            String line = part.trim();
            if (!line.isEmpty()) out.add(line);
        }
        return out;
    }

    public static void run(String trigger, ServerPlayer player, int stage, int total, float zoneStart, float zoneSize) {
        List<String> lines = ACTIONS.get(trigger);
        if (lines == null || lines.isEmpty() || player == null) return;
        for (String raw : lines) {
            String line = replace(raw, player, stage, total, zoneStart, zoneSize);
            try {
                execute(player, line);
            } catch (Throwable t) {
                LOGGER.warn("[aurora-revive-qte] acao '{}' falhou ({}): {}", trigger, line, t.toString());
            }
        }
    }

    private static String replace(String raw, ServerPlayer player, int stage, int total, float zoneStart, float zoneSize) {
        return raw
                .replace("%player%", player.m_7755_().getString())
                .replace("%uuid%", player.m_20148_().toString())
                .replace("%stage%", String.valueOf(stage))
                .replace("%total%", String.valueOf(total))
                .replace("%zone_start%", String.format(Locale.ROOT, "%.0f", zoneStart))
                .replace("%zone%", String.format(Locale.ROOT, "%.0f", zoneSize));
    }

    private static void execute(ServerPlayer player, String line) {
        if (startsWith(line, "message:")) {
            text(player, line.substring("message:".length()).trim(), false);
            return;
        }
        if (startsWith(line, "actionbar:")) {
            text(player, line.substring("actionbar:".length()).trim(), true);
            return;
        }
        if (startsWith(line, "sound:")) {
            String[] parts = line.substring("sound:".length()).trim().split("\\s+");
            if (parts.length < 1) return;
            float volume = parts.length > 1 ? readFloat(parts[1], 0.7f) : 0.7f;
            float pitch = parts.length > 2 ? readFloat(parts[2], 1f) : 1f;
            SoundEvent sound = SoundEvent.m_262824_(new ResourceLocation(parts[0]));
            player.m_5496_(sound, volume, pitch);
            return;
        }
        if (startsWith(line, "title:")) {
            title(player, line.substring("title:".length()).trim());
            return;
        }

        String command = startsWith(line, "console_command:") || startsWith(line, "console:")
                ? line.substring(line.indexOf(':') + 1).trim()
                : line;
        if (!command.isEmpty()) {
            player.m_20194_().m_129892_().m_230957_(player.m_20194_().m_129893_(), command);
        }
    }

    private static void text(ServerPlayer player, String value, boolean actionBar) {
        if (value.isEmpty()) return;
        Component component = Component.m_237113_(value);
        if (actionBar) player.m_5661_(component, true);
        else player.m_213846_(component);
    }

    private static void title(ServerPlayer player, String value) {
        String[] parts = value.split("\\|", -1);
        if (parts.length == 0 || parts[0].isEmpty()) return;
        int fadeIn = parts.length > 2 ? readInt(parts[2], 5) : 5;
        int stay = parts.length > 3 ? readInt(parts[3], 30) : 30;
        int fadeOut = parts.length > 4 ? readInt(parts[4], 10) : 10;
        player.f_8906_.m_9829_(new ClientboundSetTitlesAnimationPacket(fadeIn, stay, fadeOut));
        player.f_8906_.m_9829_(new ClientboundSetTitleTextPacket(Component.m_237113_(parts[0])));
        if (parts.length > 1 && !parts[1].isEmpty()) {
            player.f_8906_.m_9829_(new ClientboundSetSubtitleTextPacket(Component.m_237113_(parts[1])));
        }
    }

    private static boolean startsWith(String line, String prefix) {
        return line.regionMatches(true, 0, prefix, 0, prefix.length());
    }

    private static float readFloat(String raw, float fallback) {
        try {
            return Float.parseFloat(raw.trim());
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int readInt(String raw, int fallback) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
