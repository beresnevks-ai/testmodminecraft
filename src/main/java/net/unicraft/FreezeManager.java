package net.unicraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class FreezeManager {

    private static final Map<UUID, Integer> FROZEN = new ConcurrentHashMap<>();

    private FreezeManager() {}

    public static void freeze(ServerPlayerEntity player, int ticks) {
        if (player == null || ticks <= 0) return;

        FROZEN.put(player.getUuid(), ticks);

        player.setVelocity(0.0, Math.min(player.getVelocity().y, 0.0), 0.0);
        player.velocityModified = true;
        player.setSprinting(false);
    }

    public static void unfreeze(UUID uuid) {
        FROZEN.remove(uuid);
    }

    public static void tick(MinecraftServer server) {
        if (FROZEN.isEmpty()) return;

        for (UUID uuid : FROZEN.keySet().toArray(new UUID[0])) {
            Integer remaining = FROZEN.get(uuid);
            if (remaining == null) continue;

            ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);
            if (player == null || !player.isAlive()) {
                FROZEN.remove(uuid);
                continue;
            }

            if (remaining <= 1) {
                FROZEN.remove(uuid);
                continue;
            }

            FROZEN.put(uuid, remaining - 1);

            Vec3d vel = player.getVelocity();
            double vy = vel.y > 0 ? 0 : vel.y; // запрет прыжка

            player.setVelocity(0.0, vy, 0.0);
            player.velocityModified = true;
            player.setSprinting(false);
        }
    }
}
