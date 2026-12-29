package com.aurorastudios.vicky.item;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * Material do Casaco de Inverno (cosm?tico/leve). Sem atributo especial.
 */
public enum WinterCoatMaterial implements ArmorMaterial {
    INSTANCE;

    // couro-like, mas "seco" (peitoral s?, sem defesa)
    private static final int[] DURABILITY = new int[] {0, 0, 240, 0};
    private static final int[] DEFENSE = new int[] {0, 0, 0, 0};

    @Override
    public int m_266425_(ArmorItem.Type type) { // getDurabilityForType
        return DURABILITY[type.ordinal()];
    }

    @Override
    public int m_7366_(ArmorItem.Type type) { // getDefenseForType
        return DEFENSE[type.ordinal()];
    }

    @Override
    public int m_6646_() { // getEnchantmentValue
        return 0;
    }

    @Override
    public SoundEvent m_7344_() { // getEquipSound
        return SoundEvents.f_11678_; // ARMOR_EQUIP_LEATHER
    }

    @Override
    public Ingredient m_6230_() { // getRepairIngredient
        return Ingredient.m_43929_(Items.f_42518_); // LEATHER (ItemLike...)
    }

    @Override
    public String m_6082_() { // getName (sem namespace para n?o quebrar path vanilla)
        return "winter_coat";
    }

    @Override
    public float m_6651_() { // getToughness
        return 0.0F;
    }

    @Override
    public float m_6649_() { // getKnockbackResistance
        return 0.0F;
    }
}
