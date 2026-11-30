package com.aurorastudios.vicky.scoreboard.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Esconde a sidebar vanilla apenas do objetivo do placel de times da Aurora. */
@Mixin(Gui.class)
public class VanillaScoreboardMixin {

    @Inject(
            method = "m_280030_(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/scores/Objective;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void aurora$hideVanillaTeamSidebar(GuiGraphics graphics, Objective objective, CallbackInfo ci) {
        if (objective != null && "aurora_kills".equals(objective.m_83320_())) {
            ci.cancel();
        }
    }
}
