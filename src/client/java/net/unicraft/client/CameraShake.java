package net.unicraft.client;

import net.minecraft.client.util.math.MatrixStack;

public final class CameraShake {
    private static float magnitude = 0f;
    private static int duration = 0;
    private static int age = 0;

    public static void start(float mag, int dur) {
        magnitude = Math.max(magnitude, mag); // накапливать сильнее
        duration = Math.max(duration, dur);
        age = 0;
    }

    // tick вызывается каждый клиентский тик
    public static void tick() {
        if (age < duration) age++;
        else { magnitude = 0f; duration = 0; age = 0; }
    }

    // Применяет смещение к матрице (вызывается в render)
    public static void apply(MatrixStack matrices) {
        if (age >= duration || magnitude <= 0f) return;
        float progress = (float) age / (float) duration;
        float falloff = 1f - (float) Math.pow(progress, 1.6); // ease out

        double shake = magnitude * falloff;
        double dx = (Math.sin(age * 12.34) * 0.5 + Math.cos(age * 7.21) * 0.5) * shake * 0.02;
        double dy = (Math.cos(age * 9.11) * 0.5 + Math.sin(age * 5.13) * 0.5) * shake * 0.02;

        matrices.translate(dx, dy, 0.0);
    }
}
