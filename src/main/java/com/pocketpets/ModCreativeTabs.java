package com.pocketpets;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, PocketPets.MODID);

    public static final RegistryObject<CreativeModeTab> POCKET_PETS = TABS.register("pocket_pets",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.pocketpets"))
                    .icon(() -> new ItemStack(ModItems.CAGE.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.CAGE.get());
                        params.holders().lookup(Registries.ENCHANTMENT)
                                .flatMap(l -> l.get(CageItem.CONTAINMENT))
                                .ifPresent(h -> {
                                    ItemStack cage = new ItemStack(ModItems.CAGE.get());
                                    cage.enchant(h, 1);
                                    output.accept(cage);
                                    output.accept(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(h, 1)));
                                });
                        output.accept(ModItems.PET_HOME.get());
                    })
                    .build());
}
