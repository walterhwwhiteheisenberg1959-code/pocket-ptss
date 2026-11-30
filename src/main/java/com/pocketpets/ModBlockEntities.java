package com.pocketpets;

import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, PocketPets.MODID);

    public static final RegistryObject<BlockEntityType<PetHomeBlockEntity>> PET_HOME =
            BLOCK_ENTITIES.register("pet_home", () ->
                    BlockEntityType.Builder.of(PetHomeBlockEntity::new, ModBlocks.PET_HOME.get()).build(null));
}
