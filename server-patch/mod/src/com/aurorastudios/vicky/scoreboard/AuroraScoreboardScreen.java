package com.aurorastudios.vicky.scoreboard;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Interface interativa para ligar/desligar e posicionar o painel. */
public final class AuroraScoreboardScreen extends Screen {
    private final boolean initialEnabled;
    private final boolean initialLeftSide;
    private boolean enabled;
    private boolean leftSide;
    private boolean dirty;

    public AuroraScoreboardScreen() {
        super(Component.m_237113_("Aurora - Painel de Times"));
        this.initialEnabled = AuroraScoreboardConfig.isEnabled();
        this.initialLeftSide = AuroraScoreboardConfig.isLeftSide();
        this.enabled = initialEnabled;
        this.leftSide = initialLeftSide;
    }

    @Override
    public void m_7856_() {
        super.m_7856_();
        rebuildButtons();
    }

    private void rebuildButtons() {
        this.m_169413_();
        int cx = this.f_96543_ / 2;
        int y = this.f_96544_ / 2 - 42;

        this.m_142416_(Button.m_253074_(
                Component.m_237113_("Painel: " + (enabled ? "LIGADO" : "DESLIGADO")),
                button -> {
                    enabled = !enabled;
                    rebuildButtons();
                }
        ).m_252987_(cx - 110, y, 220, 20).m_253136_());

        this.m_142416_(Button.m_253074_(
                Component.m_237113_("Posicao: " + (leftSide ? "ESQUERDA" : "DIREITA")),
                button -> {
                    leftSide = !leftSide;
                    rebuildButtons();
                }
        ).m_252987_(cx - 110, y + 26, 220, 20).m_253136_());

        this.m_142416_(Button.m_253074_(
                Component.m_237113_("Restaurar padrao"),
                button -> {
                    enabled = true;
                    leftSide = false;
                    rebuildButtons();
                }
        ).m_252987_(cx - 110, y + 52, 220, 20).m_253136_());

        this.m_142416_(Button.m_253074_(
                Component.m_237113_("Salvar"),
                button -> saveAndClose()
        ).m_252987_(cx - 110, y + 78, 106, 20).m_253136_());

        this.m_142416_(Button.m_253074_(
                Component.m_237113_("Cancelar"),
                button -> cancelAndClose()
        ).m_252987_(cx + 4, y + 78, 106, 20).m_253136_());
    }

    private void saveAndClose() {
        AuroraScoreboardConfig.setEnabled(enabled);
        AuroraScoreboardConfig.setLeftSide(leftSide);
        AuroraScoreboardConfig.save();
        this.dirty = false;
        this.m_7379_();
    }

    public void cancelAndClose() {
        AuroraScoreboardConfig.setEnabled(initialEnabled);
        AuroraScoreboardConfig.setLeftSide(initialLeftSide);
        this.dirty = false;
        this.m_7379_();
    }

    @Override
    public void m_7379_() {
        if (this.f_96541_ != null) {
            this.f_96541_.m_91152_(null);
        }
    }

    @Override
    public boolean m_6913_() {
        return false;
    }

    @Override
    public boolean m_7933_(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) { // ESC
            cancelAndClose();
            return true;
        }
        return super.m_7933_(keyCode, scanCode, modifiers);
    }

    @Override
    public void m_88315_(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.m_280273_(graphics);
        graphics.m_280653_(this.f_96547_, this.f_96539_,
                this.f_96543_ / 2, 20, 0xFFFFD86B);
        String hint = dirtyState() ? "Alteracoes pendentes" : "F7 para abrir/fechar";
        graphics.m_280653_(this.f_96547_, Component.m_237113_(hint),
                this.f_96543_ / 2, 34, dirtyState() ? 0xFFFFAA55 : 0xFFB0B0B0);
        super.m_88315_(graphics, mouseX, mouseY, partialTick);
    }

    private boolean dirtyState() {
        return enabled != initialEnabled || leftSide != initialLeftSide;
    }
}
