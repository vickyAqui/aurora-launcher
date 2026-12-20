package com.aurorastudios.vicky.reviveqte;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.common.MinecraftForge;

import java.util.Locale;

/**
 * Client do QTE radial: desenha a agulha girando em um círculo e a zona verde,
 * e envia o acerto quando o jogador aperta a tecla dentro da zona.
 * Registrado apenas no dist CLIENT.
 */
public final class RadialQteClient {
    private static boolean registered;
    private static volatile Active active;

    private static final int COLOR_RING = 0xFF3C3C4C;
    private static final int COLOR_ZONE = 0xFF4CE65C;
    private static final int COLOR_ZONE_BAD = 0xFFE64C4C;
    private static final int COLOR_NEEDLE = 0xFFFFE36B;
    private static final int COLOR_TEXT = 0xFFFFFFFF;
    private static final int COLOR_DIM = 0xFFB8B8C6;
    private static final int COLOR_URGENT = 0xFFFF5C5C;

    private RadialQteClient() {
    }

    public static void init() {
        if (registered) return;
        registered = true;
        MinecraftForge.EVENT_BUS.addListener(RadialQteClient::onRender);
        MinecraftForge.EVENT_BUS.addListener(RadialQteClient::onKey);
    }

    public static void onStart(RadialQteNetwork.Start pkt) {
        active = new Active(pkt.id, pkt.keyCode, pkt.keyLabel, pkt.zoneStart, pkt.zoneSize,
                pkt.speedDegPerSec, pkt.durationTicks * 50L, pkt.stage, pkt.totalStages);
        playUi("minecraft:block.note_block.hat", 0.6f, 1.2f);
    }

    public static void onStop() {
        active = null;
    }

    private static void onKey(InputEvent.Key event) {
        Active a = active;
        if (a == null || a.done) return;
        if (event.getAction() != 1) return; // GLFW_PRESS
        if (event.getKey() != a.keyCode) return;
        Minecraft mc = Minecraft.m_91087_();
        if (mc == null || mc.f_91074_ == null) return;

        float angle = currentAngle(a, System.nanoTime());
        if (insideZone(a, angle)) {
            a.done = true;
            RadialQteNetwork.press(a.id, angle);
        } else {
            a.flashUntil = System.nanoTime() + 260_000_000L;
            playUi("minecraft:block.note_block.bass", 0.5f, 0.7f);
        }
    }

    private static void onRender(RenderGuiEvent.Post event) {
        Active a = active;
        if (a == null) return;
        long now = System.nanoTime();
        long elapsed = now - a.startNanos;
        if (elapsed >= a.durationNanos) {
            active = null; // o servidor também expira; só não deixa a tela presa
            return;
        }

        int width = event.getWindow().m_85445_();
        int height = event.getWindow().m_85443_();
        int cx = width / 2;
        int cy = height / 2;
        int radius = Math.max(55, Math.min(width, height) / 5);
        float angle = currentAngle(a, now);

        GuiGraphics g = event.getGuiGraphics();
        Font font = Minecraft.m_91087_().f_91062_;

        // trilha circular
        for (float deg = 0; deg < 360; deg += 2f) {
            point(g, cx, cy, radius, deg, 3, COLOR_RING);
        }

        boolean miss = now < a.flashUntil;
        int zoneColor = miss ? COLOR_ZONE_BAD : COLOR_ZONE;
        for (float deg = a.zoneStart; deg <= a.zoneStart + a.zoneSize; deg += 1f) {
            point(g, cx, cy, radius, deg, 5, zoneColor);
            point(g, cx, cy, radius - 5, deg, 3, zoneColor);
        }

        // agulha do centro até a borda
        for (int i = 2; i <= 32; i++) {
            float r = radius * (i / 32f);
            point(g, cx, cy, r, angle, i > 26 ? 4 : 2, COLOR_NEEDLE);
        }
        g.m_280509_(cx - 4, cy - 4, cx + 4, cy + 4, COLOR_NEEDLE);

        String title = a.done ? "[REVIVE] Acerto enviado..." : "[REVIVE] Aperte " + a.keyLabel + " no verde";
        centered(g, font, title, cx, cy - radius - 34, COLOR_TEXT);
        if (a.totalStages > 1) {
            centered(g, font, "Etapa " + a.stage + "/" + a.totalStages + "  •  zona " + String.format(Locale.ROOT, "%.0f", a.zoneSize) + "°",
                    cx, cy - radius - 20, COLOR_DIM);
        }

        float remaining = Math.max(0f, (a.durationNanos - elapsed) / 1_000_000_000f);
        boolean urgent = remaining <= 1.5f;
        int timeColor = urgent && (System.nanoTime() / 150_000_000L) % 2L == 0L ? COLOR_URGENT : COLOR_DIM;
        centered(g, font, "Tempo: " + String.format(Locale.ROOT, "%.1f", remaining) + "s",
                cx, cy + radius + 14, timeColor);
        if (miss) {
            centered(g, font, "Errou! Aperte na zona verde.", cx, cy + radius + 28, COLOR_ZONE_BAD);
        }
    }

    private static void playUi(String id, float volume, float pitch) {
        try {
            Minecraft mc = Minecraft.m_91087_();
            if (mc == null || mc.m_91106_() == null) return;
            SoundEvent sound = SoundEvent.m_262824_(new ResourceLocation(id));
            mc.m_91106_().m_120367_(SimpleSoundInstance.m_119755_(sound, volume, pitch));
        } catch (Throwable ignored) {
        }
    }

    private static float currentAngle(Active a, long now) {
        double seconds = (now - a.startNanos) / 1_000_000_000.0;
        return (float) ((seconds * a.speedDegPerSec) % 360.0);
    }

    private static boolean insideZone(Active a, float angle) {
        float delta = ((angle - a.zoneStart) % 360f + 360f) % 360f;
        return delta <= a.zoneSize;
    }

    private static void point(GuiGraphics g, int cx, int cy, float radius, float deg, int size, int color) {
        double rad = Math.toRadians(deg);
        int x = cx + (int) Math.round(radius * Math.sin(rad));
        int y = cy - (int) Math.round(radius * Math.cos(rad));
        g.m_280509_(x - size / 2, y - size / 2, x + size / 2, y + size / 2, color);
    }

    private static void centered(GuiGraphics g, Font font, String text, int cx, int y, int color) {
        g.m_280056_(font, text, cx - font.m_92895_(text) / 2, y, color, true);
    }

    private static final class Active {
        final int id;
        final int keyCode;
        final String keyLabel;
        final float zoneStart;
        final float zoneSize;
        final float speedDegPerSec;
        final int stage;
        final int totalStages;
        final long startNanos = System.nanoTime();
        final long durationNanos;
        boolean done;
        long flashUntil;

        Active(int id, int keyCode, String keyLabel, float zoneStart, float zoneSize,
               float speedDegPerSec, long durationMs, int stage, int totalStages) {
            this.id = id;
            this.keyCode = keyCode;
            this.keyLabel = keyLabel;
            this.zoneStart = zoneStart;
            this.zoneSize = zoneSize;
            this.speedDegPerSec = speedDegPerSec;
            this.durationNanos = durationMs * 1_000_000L;
            this.stage = stage;
            this.totalStages = totalStages;
        }
    }
}
