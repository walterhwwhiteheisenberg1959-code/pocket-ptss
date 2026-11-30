package com.pocketpets;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class CageEntity extends ThrowableItemProjectile {
    public CageEntity(EntityType<? extends CageEntity> type, Level level) {
        super(type, level);
    }

    public CageEntity(Level level, LivingEntity shooter) {
        super(ModEntities.CAGE.get(), shooter, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.CAGE.get();
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (level().isClientSide) return;
        ServerLevel level = (ServerLevel) level();
        ItemStack stack = getItem();
        Player player = getOwner() instanceof Player p ? p : null;
        Vec3 pos = result.getLocation();

        if (CageItem.isFilled(stack)) {
            // let the mob out; the cage remembers it
            if (result instanceof BlockHitResult b) {
                pos = Vec3.atBottomCenterOf(b.getBlockPos().relative(b.getDirection()));
            }
            Entity out = CageItem.releaseEntity(level, stack, pos);
            if (out != null) {
                level.sendParticles(ParticleTypes.POOF, pos.x, pos.y + 0.5, pos.z, 12, 0.3, 0.3, 0.3, 0.02);
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.2F);
                give(level, player, CageItem.remembered(stack, out), pos);
            } else {
                give(level, player, stack, pos);
            }
        } else if (result instanceof EntityHitResult e && player != null && e.getEntity() instanceof Mob mob) {
            boolean containment = CageItem.hasContainment(stack, level);
            if (CageItem.canHold(mob, player, containment)) {
                ItemStack filled = CageItem.capture(mob, stack);
                if (filled.isEmpty()) {
                    give(level, player, stack, pos);
                } else {
                    level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY() + 0.5, mob.getZ(), 12, 0.3, 0.3, 0.3, 0.02);
                    level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.6F);
                    mob.discard();
                    give(level, player, filled, pos);
                }
            } else {
                if (mob instanceof Enemy && !CageItem.isBoss(mob) && !containment) {
                    player.displayClientMessage(Component.literal(
                            "This cage can't hold hostile mobs. Enchant it with Containment."), true);
                }
                give(level, player, stack, pos);
            }
        } else {
            give(level, player, stack, pos);
        }
        discard();
    }

    /** Returns the cage to the player, preferably into the slot they are holding. */
    private void give(ServerLevel level, Player player, ItemStack stack, Vec3 pos) {
        if (player != null) {
            Inventory inv = player.getInventory();
            if (inv.getItem(inv.selected).isEmpty()) {
                inv.setItem(inv.selected, stack);
                return;
            }
            if (inv.add(stack)) return;
        }
        level.addFreshEntity(new ItemEntity(level, pos.x, pos.y, pos.z, stack));
    }
}
