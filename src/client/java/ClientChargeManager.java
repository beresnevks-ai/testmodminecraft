package net.unicraft.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.unicraft.client.Beam;
import net.unicraft.client.BeamManager;
import net.unicraft.BlasterItem;

public final class ClientChargeManager {
    private static boolean chargingLocal = false;
    private static int chargeTicks = 0; // сколько тиков держали локально
    private static final int MAX_TICKS = 60; // согласовано с BlasterItem.MAX_TICKS
    private static final int MAX_RANGE = 200;

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client));
    }

    private static void tick(MinecraftClient client) {
        if (client == null) return;
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) return;

        boolean using = player.isUsingItem();
        // Start charging locally if item is our blaster
        if (using && !chargingLocal) {
            if (player.getActiveItem().getItem() instanceof BlasterItem) {
                // require on ground locally as well — guard
                if (!player.isOnGround()) {
                    // cancel starting use visually: client will still be holding item, but we prevent movement
                    // nothing else: we do not cancel server call, server will also reject if not on ground
                    return;
                }
                chargingLocal = true;
                chargeTicks = 0;
            }
        }

        if (chargingLocal && using) {
            // increment local hold ticks
            chargeTicks = Math.min(MAX_TICKS, chargeTicks + 1);
            // force-stop movement locally: zero X/Z, prevent positive Y (jump)
            Vec3d vel = player.getVelocity();
            double vy = vel.y > 0.0 ? 0.0 : vel.y;
            player.setVelocity(0.0, vy, 0.0);
            player.velocityModified = true;
            // prevent client-side jump input (best-effort)
            try {
                if (player.input != null) player.input.jumping = false;
            } catch (Throwable ignored) {}
        }

        if (chargingLocal && !using) {
            // local release: spawn immediate visual beam for instant feedback (singleplayer responsiveness)
            int heldTicks = Math.max(0, Math.min(MAX_TICKS, chargeTicks));
            float charge = Math.min(1f, (float) heldTicks / (float) MAX_TICKS);
            boolean weakShot = heldTicks < 1;
            int visualLifetime = weakShot ? 6 : (40 + (int)(charge * 40f));
            Vec3d start = player.getCameraPosVec(1.0f).add(0.0, -0.15, 0.0);
            Vec3d dir = player.getRotationVec(1.0f);
            Vec3d end = start.add(dir.multiply(MAX_RANGE));

            BeamManager.addBeam(new Beam(start, end, charge, visualLifetime));

            // stop local charging state
            chargingLocal = false;
            chargeTicks = 0;
        }
    }

    public static void forceStop() {
        chargingLocal = false;
        chargeTicks = 0;
    }
}
