package net.unicraft;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.hit.EntityHitResult;

import java.util.Random;
import java.util.function.Predicate;

public class BlasterItem extends Item {

    private static final int MAX_TICKS = 60;        // 3 секунды (тиков)
    private static final int COOLDOWN = 80;        // кулдаун после выстрела (тиков)
    private static final double MAX_RANGE = 200.0;  // максимальная дальность луча
    private static final int MIN_CHARGE_TICKS = 1;  // минимальные тики для нанесения урона (0 = холостой)
    private static final int FADE_TICKS = 5;       // фиксированное затухание = 5 тиков = 0.25s
    private static final double SEND_RANGE = 256.0; // рассылка визуала в радиусе
    private static final Random RNG = new Random();

    public BlasterItem(Settings settings) {
        super(settings);
    }

    @Override
    public int getMaxUseTime(ItemStack stack) {
        return MAX_TICKS;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        // нельзя начинать заряд, если не на земле
        if (!user.isOnGround()) {
            return TypedActionResult.fail(user.getStackInHand(hand));
        }

        // серверный звук заряда
        if (!world.isClient && world instanceof ServerWorld sw) {
            sw.playSound(null, user.getBlockPos(), UniCraft.SOUND_CHARGE, SoundCategory.PLAYERS, 1.0f, 1.0f);
        }

        // начинаем заряд (ставим текущее активное положение руки)
        user.setCurrentHand(hand);

        // серверная блокировка движения во время заряда
        if (!world.isClient && user instanceof ServerPlayerEntity sp) {
            ChargingManager.startCharging(sp);
        }

        return TypedActionResult.consume(user.getStackInHand(hand));
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity userEntity, int remainingTicks) {

        // мы выполняем всю игровую логику ТОЛЬКО на сервере (без client-side вызовов)
        if (world.isClient) return;
        if (!(userEntity instanceof ServerPlayerEntity player)) return;
        if (!(world instanceof ServerWorld serverWorld)) return;

        // прекращаем состояние "charging" уже при отпуске
        ChargingManager.stopCharging(player);

        // если игрок не на земле в момент релиза — отменяем выстрел
        if (!player.isOnGround()) {
            return;
        }

        // вычисляем heldTicks корректно (если remainingTicks <= 0 => держали >= MAX_TICKS)
        int heldTicks = (remainingTicks <= 0) ? getMaxUseTime(stack) : (getMaxUseTime(stack) - remainingTicks);
        float charge = Math.min(1f, (float) heldTicks / (float) getMaxUseTime(stack));
        float damage = 15f + charge * 80f; // урон 15..95
        heldTicks = Math.min(heldTicks, getMaxUseTime(stack));
        boolean weakShot = heldTicks < MIN_CHARGE_TICKS;

        // ставим кулдаун
        player.getItemCooldownManager().set(this, COOLDOWN);

        // micro kick (легкая отдача)
        applyMicroKick(player, charge);

        // вычисляем старт (чуть ниже камеры) и направляющий вектор
        Vec3d start = player.getCameraPosVec(1.0f).add(0.0, -0.15, 0.0);
        Vec3d dir = player.getRotationVec(1.0f);
        Vec3d end = start.add(dir.multiply(MAX_RANGE));

        // raycast для блока (ограничивает длину луча стенами)
        HitResult blockHit = serverWorld.raycast(new RaycastContext(
                start, end,
                RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE,
                player
        ));
        Vec3d blockHitPos = (blockHit == null || blockHit.getType() == HitResult.Type.MISS) ? end : blockHit.getPos();

        // динамический padding для AABB поиска (чем выше заряд — тем шире)
        double padding = 0.25 + charge * 0.9; // от 0.25 до ~1.15

        // поиск сущности по AABB с использованием ProjectileUtil
        Box searchBox = new Box(Math.min(start.x, blockHitPos.x), Math.min(start.y, blockHitPos.y), Math.min(start.z, blockHitPos.z),
                Math.max(start.x, blockHitPos.x), Math.max(start.y, blockHitPos.y), Math.max(start.z, blockHitPos.z))
                .expand(padding);

        Predicate<Entity> pred = e -> e instanceof LivingEntity && e != player;
        EntityHitResult entityHit = ProjectileUtil.getEntityCollision(serverWorld, player, start, blockHitPos, searchBox, pred);

        Vec3d entityHitPos = null;
        if (entityHit != null) entityHitPos = entityHit.getPos();

        // определяем — что раньше: entity или solid block
        boolean blockHitIsSolid = false;
        BlockPos blockPos = null;
        BlockState blockState = null;
        if (blockHit != null && blockHit.getType() == HitResult.Type.BLOCK) {
            // безопасное получение блока

            blockPos = BlockPos.ofFloored(blockHitPos.x, blockHitPos.y, blockHitPos.z);
            blockState = serverWorld.getBlockState(blockPos);

            // считаем solid, если не воздух и не заменяемый
            boolean replaceable = blockState.isAir() || blockState.canPlaceAt(serverWorld, blockPos);
            if (!blockState.isAir() && !replaceable) blockHitIsSolid = true;
        }

        Vec3d finalHitPos = end;
        boolean hitEntity = false;
        LivingEntity hitLiving = null;

        double entityDistSq = (entityHitPos == null) ? Double.POSITIVE_INFINITY : start.squaredDistanceTo(entityHitPos);
        double blockDistSq = (blockHitIsSolid ? start.squaredDistanceTo(blockHitPos) : Double.POSITIVE_INFINITY);

        if (entityDistSq <= blockDistSq) {
            if (entityHit != null && entityHit.getEntity() instanceof LivingEntity living) {
                hitEntity = true;
                hitLiving = living;
                finalHitPos = entityHitPos;
            }
        } else {
            finalHitPos = blockHitPos;
        }

        // блок-эффекты (крак частицы) если финальный хит был блоком
        if (!hitEntity && blockHitIsSolid && finalHitPos != null && blockState != null) {
            serverWorld.syncWorldEvent(2001, blockPos, net.minecraft.block.Block.getRawIdFromState(blockState));
        }

        // звуки: холостой или заряженный
        if (weakShot) {
            serverWorld.playSound(null, player.getBlockPos(), UniCraft.SOUND_DRY, SoundCategory.PLAYERS, 1.0f, 1.0f);
        } else {
            serverWorld.playSound(null, player.getBlockPos(), UniCraft.SOUND_FIRE, SoundCategory.PLAYERS, 1.0f, 1.0f + charge * 0.2f);
        }

        // Нанесение урона (только если не weakShot и есть сущность)
        if (!weakShot && hitEntity && hitLiving != null) {
            try {
                hitLiving.damage(serverWorld.getDamageSources().magic(), damage);
            } catch (Throwable t) {
                // fallback: принудительно уменьшить здоровье (на крайний случай)
                try { hitLiving.setHealth(Math.max(0f, hitLiving.getHealth() - damage)); } catch (Throwable ignored) {}
            }

            // небольшой knockback
            Vec3d knock = hitLiving.getPos().subtract(player.getPos());
            if (knock.lengthSquared() > 0.0001) knock = knock.normalize().multiply(0.6);
            else knock = new Vec3d(0, 0.1, 0);
            hitLiving.addVelocity(knock.x, 0.35, knock.z);
            hitLiving.velocityModified = true;

            // звук попадания и flash-частицы
            serverWorld.playSound(null, hitLiving.getBlockPos(), UniCraft.SOUND_HIT, SoundCategory.PLAYERS, 0.9f, 1.0f);
            serverWorld.spawnParticles(ParticleTypes.FLASH,
                    finalHitPos.x, finalHitPos.y, finalHitPos.z,
                    6, 0.12, 0.12, 0.12, 0.0);
        }

        // визуальная длительность луча, отправляем клиентам
        int visualLifetime = weakShot ? 10 : (30 + (int)(charge * 20f));


        // post-shot freeze: держим игрока на месте до начала fade-а
        int freezeTicks = visualLifetime;
        if (freezeTicks > 0) {
            FreezeManager.freeze(player, freezeTicks);
        }

        // рассылаем визуал и тряску камеру игрокам в радиусе SEND_RANGE
        double sx = start.x, sy = start.y, sz = start.z;
        double sendRangeSq = SEND_RANGE * SEND_RANGE;

        for (ServerPlayerEntity p : serverWorld.getPlayers(pl -> pl.squaredDistanceTo(sx, sy, sz) < sendRangeSq)) {
            PacketByteBuf buf = PacketByteBufs.create();
            buf.writeDouble(start.x); buf.writeDouble(start.y); buf.writeDouble(start.z);
            buf.writeDouble(finalHitPos.x); buf.writeDouble(finalHitPos.y); buf.writeDouble(finalHitPos.z);
            buf.writeFloat(charge);
            buf.writeInt(visualLifetime);
            ServerPlayNetworking.send(p, net.unicraft.network.Packets.PLASMA_BEAM, buf);

            // camera shake
            PacketByteBuf shake = PacketByteBufs.create();
            float mag = 0.35f + charge * 0.9f;
            int dur = Math.max(5, FADE_TICKS); // короткая тряска, минимум 5 тиков
            shake.writeFloat(mag);
            shake.writeInt(dur);
            ServerPlayNetworking.send(p, net.unicraft.network.Packets.CAMERA_SHAKE, shake);
        }
        // Нанесение урона
        if (!weakShot && hitEntity && hitLiving != null) {
            hitLiving.damage(serverWorld.getDamageSources().magic(), damage);

            // Логируем урон в консоль
            System.out.println("[Blaster] Player " + player.getName().getString() +
                    " dealt " + damage + " damage to " + hitLiving.getName().getString());
        }

    }

    private void applyMicroKick(PlayerEntity player, float charge) {
        double ax = (RNG.nextDouble() - 0.5) * 0.06 * (0.6 + charge * 0.8);
        double az = (RNG.nextDouble() - 0.5) * 0.06 * (0.6 + charge * 0.8);
        player.addVelocity(ax, 0.03 + 0.01 * charge, az);
        player.velocityModified = true;
    }
}
