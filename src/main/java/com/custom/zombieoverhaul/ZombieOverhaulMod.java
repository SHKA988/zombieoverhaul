package com.custom.zombieoverhaul;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Set;
import java.util.UUID;

@Mod(ZombieOverhaulMod.MOD_ID)
public class ZombieOverhaulMod {
    public static final String MOD_ID = "zombieoverhaul";

    private static final UUID ZOMBIE_DAMAGE_UUID = UUID.fromString("a7b8c9d0-1234-4567-89ab-cdef01234567");

    private static final Set<EntityType<?>> REPLACED_MOBS = Set.of(
            EntityType.SKELETON,
            EntityType.SPIDER,
            EntityType.WITCH,
            EntityType.CREEPER
    );

    public ZombieOverhaulMod() {
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onCheckSpawn(LivingSpawnEvent.CheckSpawn event) {
        Entity entity = event.getEntity();

        if (entity.getType() == EntityType.PHANTOM) {
            event.setResult(Event.Result.DENY);
            return;
        }

        if (!REPLACED_MOBS.contains(entity.getType())) {
            return;
        }

        if (event.getSpawnReason() == MobSpawnType.NATURAL && event.getLevel() instanceof ServerLevel serverLevel) {
            event.setResult(Event.Result.DENY);

            Zombie zombie = EntityType.ZOMBIE.create(serverLevel);
            if (zombie != null) {
                zombie.moveTo(entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot());
                zombie.finalizeSpawn(
                        serverLevel,
                        serverLevel.getCurrentDifficultyAt(zombie.blockPosition()),
                        MobSpawnType.NATURAL,
                        null,
                        null
                );
                serverLevel.addFreshEntity(zombie);
            }
        }
    }

    @SubscribeEvent
    public void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }

        if (event.getEntity() instanceof Zombie zombie && zombie.getType() != EntityType.ZOMBIFIED_PIGLIN) {
            AttributeInstance attackDamage = zombie.getAttribute(Attributes.ATTACK_DAMAGE);
            if (attackDamage != null && attackDamage.getModifier(ZOMBIE_DAMAGE_UUID) == null) {
                attackDamage.addPermanentModifier(new AttributeModifier(
                        ZOMBIE_DAMAGE_UUID,
                        "Zombie x1.4 Damage Boost",
                        0.4D,
                        AttributeModifier.Operation.MULTIPLY_TOTAL
                ));
            }
        }
    }
}
