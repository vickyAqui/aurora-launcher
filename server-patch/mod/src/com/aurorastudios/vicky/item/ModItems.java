package com.aurorastudios.vicky.item;

import com.aurorastudios.vicky.AuroraVicky;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, AuroraVicky.MOD_ID);

    // Casaco de Inverno (cosmético) - modelo da Ivy.
    public static final RegistryObject<Item> WINTER_COAT = ITEMS.register("winter_coat",
            () -> new WinterCoatItem(ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> WINTER_HOOD = ITEMS.register("winter_hood",
            () -> new WinterCoatItem(ArmorItem.Type.HELMET));

    private ModItems() {}

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }
}
