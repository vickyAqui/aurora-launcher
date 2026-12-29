package com.aurorastudios.vicky.item;

import com.aurorastudios.vicky.AuroraVicky;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

public class WinterCoatItem extends ArmorItem {
    public WinterCoatItem(ArmorItem.Type type) {
        // m_41487_ = stacksTo(int)
        super(WinterCoatMaterial.INSTANCE, type, new Properties().m_41487_(1));
    }

    public WinterCoatItem() {
        this(ArmorItem.Type.CHESTPLATE);
    }

    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return AuroraVicky.MOD_ID + ":textures/models/armor/winter_coat.png";
    }

    // Zero armor/atributos sempre (cosmético). Também evita "100 de armadura" vindo
    // de NBT AttributeModifiers injetado por outros mods (ex.: ItemEditor).
    @Override
    public Multimap<Attribute, AttributeModifier> m_7167_(EquipmentSlot slot) {
        return ImmutableMultimap.of();
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        return ImmutableMultimap.of();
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
