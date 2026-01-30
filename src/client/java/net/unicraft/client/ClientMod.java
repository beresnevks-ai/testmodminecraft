package net.unicraft.client;

import net.unicraft.network.Packets;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.Vec3d;

public class ClientMod implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        // рендер после сущностей
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> BeamRenderer.render(ctx));
        net.unicraft.client.ClientChargeManager.register();
        // client tick: апдейт менеджера и тряски
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world != null) {
                BeamManager.tick();
                CameraShake.tick();
            }
        });

        // пакеты от сервера
        ClientPlayNetworking.registerGlobalReceiver(Packets.PLASMA_BEAM, (client, handler, buf, responseSender) -> {
            double sx = buf.readDouble();
            double sy = buf.readDouble();
            double sz = buf.readDouble();
            double ex = buf.readDouble();
            double ey = buf.readDouble();
            double ez = buf.readDouble();
            float charge = buf.readFloat();
            int lifetime = buf.readInt();

            client.execute(() -> {
                Vec3d start = new Vec3d(sx, sy, sz);
                Vec3d end = new Vec3d(ex, ey, ez);
                BeamManager.addBeam(new Beam(start, end, charge, lifetime));
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(Packets.CAMERA_SHAKE, (client, handler, buf, responseSender) -> {
            float mag = buf.readFloat();
            int dur = buf.readInt();
            client.execute(() -> CameraShake.start(mag, dur));
        });
    }
}
