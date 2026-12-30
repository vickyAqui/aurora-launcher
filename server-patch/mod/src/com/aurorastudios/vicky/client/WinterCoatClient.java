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
                // Ajuste fino das mangas/ombros (pedido no print):
                //  ARM_LIFT: abertura rotativa para cima/fora (radianos)
                //  ARM_Y:    descida vertical no espaco do modelo (pixels, +Y = baixo)
                // Valores absolutos sobre o original -> idempotente entre frames.
                float armLift = (float) Math.toRadians(10.0);
                float armY = 3.0F;
                model.f_102811_.f_104205_ = original.f_102811_.f_104205_ + armLift;
                model.f_102812_.f_104205_ = original.f_102812_.f_104205_ - armLift;
                model.f_102811_.f_104201_ = original.f_102811_.f_104201_ + armY;
                model.f_102812_.f_104201_ = original.f_102812_.f_104201_ + armY;
                return model;
            }
        };
    }

    public static ResourceLocation texture() {
        return TEXTURE;
    }
}
