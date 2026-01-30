package net.unicraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import net.minecraft.util.math.MathHelper;
import java.util.List;

public final class BeamRenderer {

    // 20 тиков = 1 секунды
    private static final int FADE_TICKS = 15;

    public static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.world == null) return;

        MatrixStack matrices = context.matrixStack();
        Vec3d camPos = context.camera().getPos();

        List<Beam> beams = BeamManager.getBeams();
        if (beams.isEmpty()) return;

        // Если есть хоть один серверный луч, рендерим только серверные (убираем дубли)
        boolean anyServer = beams.stream().anyMatch(b -> b.fromServer);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();

        VertexConsumerProvider.Immediate provider =
                MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers();

        for (Beam beam : beams) {
            if (!beam.fromServer && beam.age > 2) continue; // игнорируем старые локальные

            // плавное возрастание с учётом рендера между тиками
            float smoothAge = beam.age + context.tickDelta();
            int life = beam.lifetime;

            // начало fade — FADE_TICKS до конца жизни
            int fadeStart = Math.max(life - FADE_TICKS, 0);

            float alpha;
            if (smoothAge <= fadeStart) {
                alpha = 1.0f; // до fade — полная яркость
            } else {
                float t = (smoothAge - fadeStart) / (float) FADE_TICKS;
                alpha = 1.0f - MathHelper.clamp(t, 0f, 1f); // плавное линейное затухание
            }

            // толщина луча (зависит от заряда)
            float width = 0.12f + beam.charge * 0.25f;

            Vec3d start = beam.start.subtract(camPos);
            Vec3d end   = beam.end.subtract(camPos);

            drawBeam(
                    matrices,
                    provider.getBuffer(RenderLayer.getLightning()),
                    start,
                    end,
                    width,
                    1.0f, 1.0f, 1.0f,
                    alpha
            );
        }

        provider.draw();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void drawBeam(
            MatrixStack matrices,
            VertexConsumer vc,
            Vec3d start,
            Vec3d end,
            float halfWidth,
            float r, float g, float b,
            float a
    ) {
        Vec3d dir = end.subtract(start);
        if (dir.lengthSquared() < 0.0001) return;
        dir = dir.normalize();

        Vec3d up = new Vec3d(0, 1, 0);
        Vec3d right = dir.crossProduct(up);
        if (right.lengthSquared() < 0.0001) {
            up = new Vec3d(1, 0, 0);
            right = dir.crossProduct(up);
        }
        right = right.normalize().multiply(halfWidth);

        Vec3d up2 = dir.crossProduct(right).normalize().multiply(halfWidth);

        MatrixStack.Entry entry = matrices.peek();
        Matrix4f mat = entry.getPositionMatrix();

        // два пересекающихся квадрата (крест) — даёт объёмный луч
        quad(vc, mat, start, end, right, r, g, b, a);
        quad(vc, mat, start, end, up2, r, g, b, a);
    }

    private static void quad(
            VertexConsumer vc,
            Matrix4f mat,
            Vec3d s,
            Vec3d e,
            Vec3d off,
            float r, float g, float b, float a
    ) {
        vc.vertex(mat, (float)(s.x - off.x), (float)(s.y - off.y), (float)(s.z - off.z))
                .color(r, g, b, a).next();
        vc.vertex(mat, (float)(s.x + off.x), (float)(s.y + off.y), (float)(s.z + off.z))
                .color(r, g, b, a).next();
        vc.vertex(mat, (float)(e.x + off.x), (float)(e.y + off.y), (float)(e.z + off.z))
                .color(r, g, b, a).next();
        vc.vertex(mat, (float)(e.x - off.x), (float)(e.y - off.y), (float)(e.z - off.z))
                .color(r, g, b, a).next();
    }
}
