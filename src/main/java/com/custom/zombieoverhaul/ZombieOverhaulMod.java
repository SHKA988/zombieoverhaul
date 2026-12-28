package com.custom.zombieoverhaul;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Mod(ZombieOverhaulMod.MOD_ID)
public class ZombieOverhaulMod {
    public static final String MOD_ID = "zombieoverhaul";

    private static final UUID ZOMBIE_DAMAGE_UUID = UUID.fromString("a7b8c9d0-1234-4567-89ab-cdef01234567");
    private static final UUID ZOMBIE_HEALTH_UUID = UUID.fromString("b8c9d0e1-2345-5678-9abc-def012345678");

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
            spawnZombieAt(serverLevel, entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot());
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

            AttributeInstance maxHealth = zombie.getAttribute(Attributes.MAX_HEALTH);
            if (maxHealth != null && maxHealth.getModifier(ZOMBIE_HEALTH_UUID) == null) {
                maxHealth.addPermanentModifier(new AttributeModifier(
                        ZOMBIE_HEALTH_UUID,
                        "Zombie 15 Hearts Boost",
                        10.0D,
                        AttributeModifier.Operation.ADDITION
                ));
                zombie.setHealth(zombie.getMaxHealth());
            }
        }
    }

    @SubscribeEvent
    public void onZombieDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Zombie zombie) || zombie.getType() == EntityType.ZOMBIFIED_PIGLIN) {
            return;
        }

        RandomSource random = zombie.getRandom();
        double x = zombie.getX();
        double y = zombie.getY();
        double z = zombie.getZ();

        // Уголь: шанс 20%, от 1 до 3 штук
        if (random.nextFloat() < 0.20F) {
            int count = 1 + random.nextInt(3);
            event.getDrops().add(new ItemEntity(zombie.level, x, y, z, new ItemStack(Items.COAL, count)));
        }

        // Нить: шанс 17%, от 1 до 3 штук
        if (random.nextFloat() < 0.17F) {
            int count = 1 + random.nextInt(3);
            event.getDrops().add(new ItemEntity(zombie.level, x, y, z, new ItemStack(Items.STRING, count)));
        }

        // Порох: шанс 10%, от 1 до 2 штук
        if (random.nextFloat() < 0.10F) {
            int count = 1 + random.nextInt(2);
            event.getDrops().add(new ItemEntity(zombie.level, x, y, z, new ItemStack(Items.GUNPOWDER, count)));
        }
    }

    @SubscribeEvent
    public void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel serverLevel)) {
            return;
        }

        // Только днём и в обычном мире, проверка раз в 10 секунд (200 тиков)
        if (!serverLevel.isDay() || serverLevel.getGameTime() % 200 != 0) {
            return;
        }

        List<ServerPlayer> players = serverLevel.players();
        if (players.isEmpty()) {
            return;
        }

        RandomSource random = serverLevel.getRandom();
        ServerPlayer player = players.get(random.nextInt(players.size()));

        // Ограничиваем общее количество зомби рядом, чтобы не перегружать мир
        long nearbyZombies = serverLevel.getEntitiesOfClass(
                Zombie.class,
                player.getBoundingBox().inflate(64.0D)
        ).size();
        if (nearbyZombies >= 18) {
            return;
        }

        double angle = random.nextDouble() * Math.PI * 2.0D;
        double distance = 24.0D + random.nextDouble() * 32.0D;
        int baseX = (int) (player.getX() + Math.cos(angle) * distance);
        int baseZ = (int) (player.getZ() + Math.sin(angle) * distance);
        BlockPos surfacePos = serverLevel.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(baseX, 0, baseZ));

        if (!serverLevel.getBlockState(surfacePos.below()).getMaterial().isSolid()) {
            return;
        }

        // С вероятностью 40% спавнится группа от 2 до 4 зомби, иначе 1 зомби
        int groupSize = random.nextFloat() < 0.40F ? (2 + random.nextInt(3)) : 1;

        for (int i = 0; i < groupSize; i++) {
            int offsetX = i == 0 ? 0 : (random.nextInt(5) - 2);
            int offsetZ = i == 0 ? 0 : (random.nextInt(5) - 2);
            BlockPos spawnPos = serverLevel.getHeightmapPos(
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    new BlockPos(baseX + offsetX, 0, baseZ + offsetZ)
            );
            spawnZombieAt(serverLevel, spawnPos.getX() + 0.5D, spawnPos.getY(), spawnPos.getZ() + 0.5D, random.nextFloat() * 360.0F, 0.0F);
        }
    }

    private void spawnZombieAt(ServerLevel serverLevel, double x, double y, double z, float yRot, float xRot) {
        Zombie zombie = EntityType.ZOMBIE.create(serverLevel);
        if (zombie != null) {
            zombie.moveTo(x, y, z, yRot, xRot);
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
