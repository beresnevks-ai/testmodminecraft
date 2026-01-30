package net.unicraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Управляет состоянием "зарядка" на сервере: пока игрок заряжает — каждое окончание тика гасим скорость
 * и запрещаем прыжок (по сути: обнуляем X/Z, блокируем положительную Y).
 */
public final class ChargingManager {
    private static final Set<UUID> CHARGING = ConcurrentHashMap.newKeySet();

    private ChargingManager() {}

    public static void startCharging(ServerPlayerEntity player) {
        if (player == null) return;
        CHARGING.add(player.getUuid());
        // первый срез скорости
        player.setVelocity(0.0, Math.min(player.getVelocity().y, 0.0), 0.0);
        player.velocityModified = true;
        player.setSprinting(false);
    }

    public static void stopCharging(ServerPlayerEntity player) {
        if (player == null) return;
        CHARGING.remove(player.getUuid());
    }

    public static void unfreeze(UUID uuid) {
        CHARGING.remove(uuid);
    }

    // Вызывается из ServerTickEvents.END_SERVER_TICK
    public static void tick(MinecraftServer server) {
        if (CHARGING.isEmpty()) return;
        // Преобразуем в массив чтобы не ConcurrentModificationException (хотя set concurrent)
        for (UUID uuid : CHARGING.toArray(new UUID[0])) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);
            if (player == null || !player.isAlive()) {
                CHARGING.remove(uuid);
                continue;
            }

            // обнуляем горизонтальную скорость и запрещаем положительную Y (прыжок)
            Vec3d vel = player.getVelocity();
            double vy = vel.y > 0.0 ? 0.0 : vel.y;
            player.setVelocity(0.0, vy, 0.0);
            player.velocityModified = true;
            player.setSprinting(false);
        }
    }
}
