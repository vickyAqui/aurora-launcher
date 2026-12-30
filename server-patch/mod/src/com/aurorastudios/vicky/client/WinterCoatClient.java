package com.aurorastudios.vicky.client;

import com.aurorastudios.vicky.AuroraVicky;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

public final class WinterCoatClient {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(AuroraVicky.MOD_ID, "textures/models/armor/winter_coat.png");

    private WinterCoatClient() {}

    public static IClientItemExtensions extensions() {
        return new IClientItemExtensions() {
            private WinterCoatModel model;

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity living, ItemStack stack,
                                                           EquipmentSlot slot, HumanoidModel<?> original) {
                if (model == null) {
                    model = new WinterCoatModel(WinterCoatModel.createBodyLayer().m_171564_());
                }
                // Copia pose/animacao e visibilidade por slot do modelo original.
                original.m_102872_((HumanoidModel) model);
                model.f_102808_.f_104207_ = original.f_102808_.f_104207_;
                model.f_102809_.f_104207_ = original.f_102809_.f_104207_;
                model.f_102810_.f_104207_ = original.f_102810_.f_104207_;
                model.f_102811_.f_104207_ = original.f_102811_.f_104207_;
                model.f_102812_.f_104207_ = original.f_102812_.f_104207_;
                model.f_102813_.f_104207_ = original.f_102813_.f_104207_;
                model.f_102814_.f_104207_ = original.f_102814_.f_104207_;
                // Nota: o ajuste vertical das mangas/ombros (ARM_Y_NUDGE) fica no
                // osso-filho left_arm_adj/right_arm_adj do WinterCoatModel, porque
                // a animacao do HumanoidModel sobrescreve a pose do osso principal.
                return model;
            }
        };
    }

    public static ResourceLocation texture() {
        return TEXTURE;
    }
}
