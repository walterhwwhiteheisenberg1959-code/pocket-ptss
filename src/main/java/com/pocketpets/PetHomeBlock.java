package com.pocketpets;

import java.util.Optional;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class PetHomeBlock extends Block implements EntityBlock {
    public static final MapCodec<PetHomeBlock> CODEC = simpleCodec(PetHomeBlock::new);

    public PetHomeBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PetHomeBlockEntity(pos, state);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlockEntities.PET_HOME.get()) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<PetHomeBlockEntity>) PetHomeBlockEntity::serverTick;
    }

    private static void say(Player player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof CageItem)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof PetHomeBlockEntity home)) return ItemInteractionResult.FAIL;
        ServerLevel sl = (ServerLevel) level;

        if (CageItem.isFilled(stack)) {
            if (home.isFull()) {
                say(player, "The Pet Home is full (" + PetHomeBlockEntity.MAX_PETS + " pets).");
                return ItemInteractionResult.CONSUME;
            }
            Optional<Entity> opt = CageItem.createFromBall(sl, stack);
            if (opt.isEmpty()) return ItemInteractionResult.CONSUME;
            Entity pet = opt.get();
            if (pet instanceof Enemy) {
                say(player, "Hostile mobs can't live in a Pet Home.");
                return ItemInteractionResult.CONSUME;
            }
            RandomSource r = level.getRandom();
            Vec3 spot = new Vec3(pos.getX() + 0.5 + (r.nextDouble() - 0.5) * 4, pos.getY() + 1,
                    pos.getZ() + 0.5 + (r.nextDouble() - 0.5) * 4);
            CageItem.place(sl, pet, spot);
            home.add(pet.getUUID());
            player.setItemInHand(hand, CageItem.emptied(stack));
            say(player, "Pet moved in (" + home.count() + "/" + PetHomeBlockEntity.MAX_PETS + ").");
        } else {
            ItemStack filled = home.recall(sl, player, stack);
            if (filled.isEmpty()) {
                say(player, "No pets to call back right now.");
            } else {
                stack.shrink(1);
                if (!player.getInventory().add(filled)) player.drop(filled, false);
                say(player, "Pet called back (" + home.count() + "/" + PetHomeBlockEntity.MAX_PETS + " left).");
            }
        }
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof PetHomeBlockEntity home) {
            say(player, "Pet Home: " + home.count() + "/" + PetHomeBlockEntity.MAX_PETS
                    + " pets. Use a filled ball to add one, an empty ball to call one back.");
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl
                && level.getBlockEntity(pos) instanceof PetHomeBlockEntity home) {
            home.releaseAll(sl);
        }
        super.onRemove(state, level, pos, newState, moving);
    }
}
