package com.pocketpets;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Keeps track of up to 4 live pets that live in the yard around the block. */
public class PetHomeBlockEntity extends BlockEntity {
    public static final int MAX_PETS = 4;
    public static final int RADIUS = 5;

    private final List<UUID> pets = new ArrayList<>();
    private final Map<UUID, Integer> misses = new HashMap<>();

    public PetHomeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PET_HOME.get(), pos, state);
    }

    public int count() {
        return pets.size();
    }

    public boolean isFull() {
        return pets.size() >= MAX_PETS;
    }

    public void add(UUID id) {
        pets.add(id);
        setChanged();
    }

    /** Puts the first living pet of the yard into an empty ball. Returns the filled ball or EMPTY. */
    public ItemStack recall(ServerLevel level, Player player, ItemStack emptyBall) {
        Iterator<UUID> it = pets.iterator();
        while (it.hasNext()) {
            UUID id = it.next();
            Entity e = level.getEntity(id);
            if (e instanceof LivingEntity le && le.isAlive()) {
                ItemStack filled = CageItem.capture(le, emptyBall);
                if (filled.isEmpty()) continue;
                le.discard();
                it.remove();
                misses.remove(id);
                setChanged();
                return filled;
            }
        }
        return ItemStack.EMPTY;
    }

    /** Called when the block is broken: pets stay alive but are no longer kept in the yard. */
    public void releaseAll(ServerLevel level) {
        for (UUID id : pets) {
            if (level.getEntity(id) instanceof Mob mob) mob.clearRestriction();
        }
        pets.clear();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, PetHomeBlockEntity be) {
        if (level.getGameTime() % 20 != 0 || !(level instanceof ServerLevel sl)) return;
        Vec3 center = Vec3.atCenterOf(pos);
        Iterator<UUID> it = be.pets.iterator();
        while (it.hasNext()) {
            UUID id = it.next();
            Entity e = sl.getEntity(id);
            if (e == null) {
                // Not found: probably unloaded or dead. Forget it after ~10 seconds.
                if (be.misses.merge(id, 1, Integer::sum) >= 10) {
                    it.remove();
                    be.misses.remove(id);
                    be.setChanged();
                }
                continue;
            }
            be.misses.remove(id);
            if (!e.isAlive()) {
                it.remove();
                be.setChanged();
                continue;
            }
            if (e instanceof Mob mob) {
                mob.restrictTo(pos, RADIUS);
                if (mob.distanceToSqr(center) > (RADIUS + 2) * (RADIUS + 2)) {
                    mob.getNavigation().stop();
                    mob.teleportTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                }
            }
            if (e instanceof LivingEntity le && le.getHealth() < le.getMaxHealth()) {
                le.heal(0.5F);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (UUID id : pets) list.add(NbtUtils.createUUID(id));
        tag.put("Pets", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        pets.clear();
        for (Tag t : tag.getList("Pets", Tag.TAG_INT_ARRAY)) pets.add(NbtUtils.loadUUID(t));
    }
}
