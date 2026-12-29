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
                // Copia pose/anima??o do modelo original; o HumanoidArmorLayer
                // ajusta a visibilidade por slot depois.
                original.m_102872_((HumanoidModel) model);
                return model;
            }
        };
    }

    public static ResourceLocation texture() {
        return TEXTURE;
    }
}
