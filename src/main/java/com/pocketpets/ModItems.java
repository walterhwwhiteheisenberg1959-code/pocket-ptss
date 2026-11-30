package com.pocketpets;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, PocketPets.MODID);

    public static final RegistryObject<Item> CAGE = ITEMS.register("cage",
            () -> new CageItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> PET_HOME = ITEMS.register("pet_home",
            () -> new BlockItem(ModBlocks.PET_HOME.get(), new Item.Properties()));
}
