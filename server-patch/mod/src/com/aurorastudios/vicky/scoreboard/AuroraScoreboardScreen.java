package com.aurorastudios.vicky.scoreboard;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Interface interativa para ligar/desligar e posicionar o painel. */
public final class AuroraScoreboardScreen extends Screen {

    public AuroraScoreboardScreen() {
        super(Component.m_237113_("Aurora - Painel de Times"));
    }

    @Override
    public void m_7856_() {
        super.m_7856_();
        int cx = this.f_96543_ / 2;
        int y = this.f_96544_ / 2 - 30;

        this.m_142416_(Button.m_253074_(
                Component.m_237113_("Painel: " + (AuroraScoreboardConfig.isEnabled() ? "LIGADO" : "DESLIGADO")),
                button -> {
                    AuroraScoreboardConfig.toggleEnabled();
                    this.m_232761_();
                }
        ).m_252987_(cx - 110, y, 220, 20).m_253136_());

        this.m_142416_(Button.m_253074_(
                Component.m_237113_("Posicao: " + (AuroraScoreboardConfig.isLeftSide() ? "ESQUERDA" : "DIREITA")),
                button -> {
                    AuroraScoreboardConfig.toggleSide();
                    this.m_232761_();
                }
        ).m_252987_(cx - 110, y + 26, 220, 20).m_253136_());

        this.m_142416_(Button.m_253074_(
                Component.m_237113_("Fechar"),
                button -> this.m_7379_()
        ).m_252987_(cx - 110, y + 52, 220, 20).m_253136_());
    }

    @Override
    public void m_88315_(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.m_280273_(graphics);
        graphics.m_280653_(this.f_96547_, this.f_96539_,
                this.f_96543_ / 2, 20, 0xFFFFD86B);
        super.m_88315_(graphics, mouseX, mouseY, partialTick);
    }
}
