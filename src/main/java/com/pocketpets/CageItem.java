package com.pocketpets;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A cage has three states:
 *  - empty:    throw it at a mob to catch it
 *  - filled:   has a "Pet" tag; throw it to let the mob out
 *  - released: has a "ReleasedId" tag; right-click to call that mob back in
 */
public class CageItem extends Item {
    public static final ResourceKey<Enchantment> CONTAINMENT =
            ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath(PocketPets.MODID, "containment"));

    public CageItem(Properties properties) {
        super(properties);
    }

    // ---------- state helpers ----------

    private static CompoundTag data(ItemStack stack) {
        CustomData d = stack.get(DataComponents.CUSTOM_DATA);
        return d == null ? new CompoundTag() : d.copyTag();
    }

    public static boolean isFilled(ItemStack stack) {
        return data(stack).contains("Pet");
    }

    public static boolean isReleased(ItemStack stack) {
        return data(stack).contains("ReleasedId");
    }

    public static boolean isBoss(Entity e) {
        return e instanceof EnderDragon || e instanceof WitherBoss;
    }

    public static boolean isHostile(Entity e) {
        return e instanceof Enemy && !isBoss(e);
    }

    public static boolean hasContainment(ItemStack stack, Level level) {
        return level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(CONTAINMENT)
                .map(h -> EnchantmentHelper.getItemEnchantmentLevel(h, stack) > 0)
                .orElse(false);
    }

    /** Normal cages hold any passive mob; the Containment enchantment also allows hostile mobs. */
    public static boolean canHold(Mob mob, Player player, boolean containment) {
        if (!mob.isAlive() || isBoss(mob)) return false;
        if (mob instanceof OwnableEntity o && o.getOwnerUUID() != null && !o.getOwnerUUID().equals(player.getUUID())) {
            return false; // somebody else's pet
        }
        if (mob instanceof Enemy) return containment;
        return true;
    }

    // ---------- capture / release ----------

    /** Makes a filled copy of the cage (keeps enchantments). Caller must discard the mob. */
    public static ItemStack capture(LivingEntity mob, ItemStack cage) {
        mob.ejectPassengers();
        mob.stopRiding();
        CompoundTag tag = new CompoundTag();
        if (!mob.save(tag)) return ItemStack.EMPTY;
        tag.remove("Passengers");
        tag.remove("leash");
        tag.remove("Leash");
        tag.putBoolean("PersistenceRequired", true);

        CompoundTag d = new CompoundTag();
        d.put("Pet", tag);
        d.putString("PetType", EntityType.getKey(mob.getType()).toString());
        d.putFloat("MaxHealth", mob.getMaxHealth());

        ItemStack out = cage.copyWithCount(1);
        out.set(DataComponents.CUSTOM_DATA, CustomData.of(d));
        return out;
    }

    /** A cage with no stored data (enchantments kept). */
    public static ItemStack emptied(ItemStack cage) {
        ItemStack out = cage.copyWithCount(1);
        out.remove(DataComponents.CUSTOM_DATA);
        return out;
    }

    /** The cage that remembers which mob was let out of it. */
    public static ItemStack remembered(ItemStack filled, Entity released) {
        CompoundTag d = data(filled);
        d.remove("Pet");
        d.put("ReleasedId", NbtUtils.createUUID(released.getUUID()));
        ItemStack out = filled.copyWithCount(1);
        out.set(DataComponents.CUSTOM_DATA, CustomData.of(d));
        return out;
    }

    public static Optional<Entity> createFromBall(ServerLevel level, ItemStack stack) {
        CompoundTag d = data(stack);
        if (!d.contains("Pet")) return Optional.empty();
        return EntityType.create(d.getCompound("Pet"), level);
    }

    public static boolean place(ServerLevel level, Entity e, Vec3 pos) {
        e.moveTo(pos.x, pos.y, pos.z, level.random.nextFloat() * 360F, 0F);
        return level.addFreshEntity(e);
    }

    public static Entity releaseEntity(ServerLevel level, ItemStack stack, Vec3 pos) {
        Optional<Entity> opt = createFromBall(level, stack);
        if (opt.isEmpty()) return null;
        Entity e = opt.get();
        return place(level, e, pos) ? e : null;
    }

    public static int getColor(ItemStack stack) {
        CompoundTag t = data(stack);
        boolean filled = t.contains("Pet");
        if (!filled && !t.contains("ReleasedId")) return 0xFF5A5A6E;
        float hue = ((t.getString("PetType").hashCode() & 0x7FFFFFFF) % 360) / 360F;
        return 0xFF000000 | Mth.hsvToRgb(hue, 0.65F, filled ? 0.95F : 0.5F);
    }

    // ---------- item behaviour ----------

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (isReleased(stack)) {
            if (!level.isClientSide) {
                if (player.isShiftKeyDown()) {
                    stack.remove(DataComponents.CUSTOM_DATA);
                    player.displayClientMessage(Component.literal("The cage forgot its mob."), true);
                } else {
                    recall((ServerLevel) level, player, hand, stack);
                }
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SNOWBALL_THROW,
                SoundSource.PLAYERS, 0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        if (!level.isClientSide) {
            CageEntity cage = new CageEntity(level, player);
            cage.setItem(stack.copyWithCount(1));
            cage.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.5F, 1.0F);
            level.addFreshEntity(cage);
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        stack.shrink(1);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    private void recall(ServerLevel level, Player player, InteractionHand hand, ItemStack stack) {
        UUID id = NbtUtils.loadUUID(data(stack).get("ReleasedId"));
        Entity e = level.getEntity(id);
        if (e instanceof LivingEntity mob && mob.isAlive()) {
            ItemStack filled = capture(mob, stack);
            if (!filled.isEmpty()) {
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,
                        mob.getX(), mob.getY() + 0.5, mob.getZ(), 12, 0.3, 0.3, 0.3, 0.02);
                level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.ENDERMAN_TELEPORT,
                        SoundSource.PLAYERS, 1.0F, 1.6F);
                mob.discard();
                player.setItemInHand(hand, filled);
                return;
            }
        }
        player.displayClientMessage(Component.literal(
                "Your mob isn't nearby. Sneak + right-click to forget it."), true);
    }

    /** Stored mobs heal 1 health (half a heart) every 5 seconds. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (level.isClientSide || level.getGameTime() % 100 != 0 || !isFilled(stack)) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, d -> {
            CompoundTag pet = d.getCompound("Pet");
            float max = d.getFloat("MaxHealth");
            float hp = pet.getFloat("Health");
            if (hp < max) pet.putFloat("Health", Math.min(max, hp + 1.0F));
        });
    }

    @Override
    public Component getName(ItemStack stack) {
        CompoundTag t = data(stack);
        boolean filled = t.contains("Pet");
        if (filled || t.contains("ReleasedId")) {
            Component type = EntityType.byString(t.getString("PetType")).map(EntityType::getDescription)
                    .orElse(Component.literal("?"));
            return Component.translatable(getDescriptionId() + (filled ? ".filled" : ".out"), type);
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag t = data(stack);
        if (t.contains("Pet")) {
            float hp = t.getCompound("Pet").getFloat("Health");
            tooltip.add(Component.literal(String.format("Health: %.0f / %.0f", hp, t.getFloat("MaxHealth")))
                    .withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.literal("Throw to let it out").withStyle(ChatFormatting.DARK_GRAY));
        } else if (t.contains("ReleasedId")) {
            tooltip.add(Component.literal("Right-click to call it back").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.literal("Sneak + right-click to forget it").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tooltip.add(Component.literal("Throw at a passive mob to catch it").withStyle(ChatFormatting.GRAY));
        }
    }

    // Allow the cage to be enchanted at an enchanting table / anvil. (No @Override on purpose:
    // these signatures differ slightly between versions and are harmless if unused.)
    public boolean isEnchantable(ItemStack stack) {
        return true;
    }

    public int getEnchantmentValue() {
        return 15;
    }

    public int getEnchantmentValue(ItemStack stack) {
        return 15;
    }
}
