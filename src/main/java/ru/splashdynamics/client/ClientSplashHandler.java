package ru.splashdynamics.client;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import ru.splashdynamics.SplashDynamics;

@EventBusSubscriber(modid = SplashDynamics.MOD_ID, value = Dist.CLIENT)
public final class ClientSplashHandler {
    private static final Map<Entity, Boolean> PREVIOUSLY_IN_WATER = new WeakHashMap<>();

    private ClientSplashHandler() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;

        if (level == null) {
            PREVIOUSLY_IN_WATER.clear();
            return;
        }

        for (Entity entity : level.entitiesForRendering()) {
            if (entity.isRemoved()) {
                PREVIOUSLY_IN_WATER.remove(entity);
                continue;
            }

            boolean inWater = entity.isInWater();
            Boolean wasInWater = PREVIOUSLY_IN_WATER.put(entity, inWater);

            if (inWater && Boolean.FALSE.equals(wasInWater)) {
                createEntrySplash(level, entity);
            } else if (inWater && entity instanceof FishingHook && entity.tickCount % 16 == 0) {
                createFishingRipples(level, entity);
            }
        }
    }

    private static void createEntrySplash(ClientLevel level, Entity entity) {
        double speed = entity.getDeltaMovement().length();
        double x = entity.getX();
        double z = entity.getZ();
        double y = waterSurfaceY(level, entity);

        if (entity instanceof FishingHook) {
            spawnRing(level, entity, x, y, z, 0.30, 10, 0.045);
            spawnSpray(level, entity, x, y, z, 5, 0.12, 0.12);
            return;
        }

        if (entity instanceof ItemEntity) {
            int count = clamp(2 + (int) (speed * 12.0), 2, 8);
            spawnSpray(level, entity, x, y, z, count, 0.075, 0.10);
            if (speed > 0.18) {
                spawnRing(level, entity, x, y, z, 0.16 + speed * 0.12, 7, 0.025);
            }
            return;
        }

        if (entity instanceof Projectile) {
            int count = clamp(4 + (int) (speed * 10.0), 4, 14);
            spawnSpray(level, entity, x, y, z, count, 0.13, 0.13);
            spawnRing(level, entity, x, y, z, 0.18 + Math.min(speed, 1.2) * 0.12, 8, 0.035);
            return;
        }

        if (entity instanceof LivingEntity) {
            double size = clamp(entity.getBbWidth() * entity.getBbHeight() / 1.2, 0.45, 2.8);
            double impact = clamp(speed * 2.6, 0.25, 1.8);
            int count = clamp(5 + (int) (size * 3.0 + impact * 4.0), 5, 20);
            double radius = 0.20 + size * 0.12 + impact * 0.08;

            spawnSpray(level, entity, x, y, z, count, 0.13 + size * 0.035, 0.12 + impact * 0.045);
            spawnRing(level, entity, x, y, z, radius, clamp(8 + (int) (size * 4), 8, 18), 0.035 + impact * 0.018);
        }
    }

    private static void createFishingRipples(ClientLevel level, Entity entity) {
        double x = entity.getX();
        double z = entity.getZ();
        double y = waterSurfaceY(level, entity);
        spawnRing(level, entity, x, y, z, 0.20, 6, 0.012);
    }

    private static void spawnSpray(
            ClientLevel level,
            Entity entity,
            double x,
            double y,
            double z,
            int count,
            double horizontalSpeed,
            double verticalSpeed
    ) {
        var random = entity.getRandom();

        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double speed = horizontalSpeed * (0.45 + random.nextDouble() * 0.85);
            double dx = Math.cos(angle) * speed;
            double dz = Math.sin(angle) * speed;
            double dy = verticalSpeed * (0.45 + random.nextDouble());

            level.addParticle(
                    ParticleTypes.SPLASH,
                    x + (random.nextDouble() - 0.5) * 0.16,
                    y + 0.015,
                    z + (random.nextDouble() - 0.5) * 0.16,
                    dx, dy, dz
            );
        }

        int bubbles = Math.max(1, count / 4);
        for (int i = 0; i < bubbles; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            level.addParticle(
                    ParticleTypes.BUBBLE,
                    x + Math.cos(angle) * 0.10,
                    y - 0.04,
                    z + Math.sin(angle) * 0.10,
                    Math.cos(angle) * 0.015,
                    0.035 + random.nextDouble() * 0.025,
                    Math.sin(angle) * 0.015
            );
        }
    }

    private static void spawnRing(
            ClientLevel level,
            Entity entity,
            double x,
            double y,
            double z,
            double radius,
            int count,
            double particleSpeed
    ) {
        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0 * i) / count;
            double dx = Math.cos(angle) * particleSpeed;
            double dz = Math.sin(angle) * particleSpeed;

            level.addParticle(
                    ParticleTypes.SPLASH,
                    x + Math.cos(angle) * radius,
                    y + 0.012,
                    z + Math.sin(angle) * radius,
                    dx, 0.025, dz
            );
        }
    }

    private static double waterSurfaceY(ClientLevel level, Entity entity) {
        double x = entity.getX();
        double z = entity.getZ();
        BlockPos base = BlockPos.containing(x, entity.getY(), z);

        for (int offset = 1; offset >= -1; offset--) {
            BlockPos pos = base.offset(0, offset, 0);
            FluidState fluid = level.getFluidState(pos);
            if (fluid.is(Fluids.WATER)) {
                return pos.getY() + fluid.getHeight(level, pos);
            }
        }

        return entity.getY() + Math.min(entity.getBbHeight() * 0.25, 0.25);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
