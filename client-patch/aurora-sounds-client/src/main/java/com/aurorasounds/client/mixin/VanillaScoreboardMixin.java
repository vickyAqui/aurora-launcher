package com.aurorasounds.client.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Esconde a sidebar vanilla apenas do nosso objetivo, para nao duplicar o painel. */
@Mixin(Gui.class)
public abstract class VanillaScoreboardMixin {

    @Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void auroraSounds$hideVanillaSidebar(GuiGraphics graphics, Objective objective, CallbackInfo ci) {
        if (objective != null && "aurora_kills".equals(objective.getName())) ci.cancel();
    }
}
