package com.aurorastudios.vicky.item;

import com.aurorastudios.vicky.AuroraVicky;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

public class WinterCoatItem extends ArmorItem {
    public WinterCoatItem() {
        // m_41487_ = stacksTo(int)
        super(WinterCoatMaterial.INSTANCE, ArmorItem.Type.CHESTPLATE, new Properties().m_41487_(1));
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return AuroraVicky.MOD_ID + ":textures/models/armor/winter_coat.png";
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        try {
            Class<?> c = Class.forName("com.aurorastudios.vicky.client.WinterCoatClient");
            consumer.accept((IClientItemExtensions) c.getMethod("extensions").invoke(null));
        } catch (Throwable ignored) {
            // client-only path; safe no-op on dedicated server
        }
    }
}
