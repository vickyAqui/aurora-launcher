package com.aurorastudios.vicky.scoreboard.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Esconde a sidebar vanilla do canto direito; o painel do aurora_vicky e o unico placar.
 * O objetivo aurora_kills continua preso no display slot sidebar no servidor apenas para
 * o cliente receber os objetivos/placares no login (ver aurora_team_scoreboard.js).
 */
@Mixin(Gui.class)
public class VanillaScoreboardMixin {

    @Inject(
            method = "m_280030_(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/scores/Objective;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void aurora$hideVanillaTeamSidebar(GuiGraphics graphics, Objective objective, CallbackInfo ci) {
        ci.cancel();
    }
}
