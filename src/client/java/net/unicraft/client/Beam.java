package net.unicraft.client;

import net.minecraft.util.math.Vec3d;

public class Beam {
    public final Vec3d start;
    public final Vec3d end;
    public final float charge; // 0..1
    public int age;            // тики, инкрементятся каждый клиентский тик
    public final int lifetime; // тики
    public boolean fromServer;


    public Beam(Vec3d start, Vec3d end, float charge, int lifetime) {
        this.start = start;
        this.end = end;
        this.charge = charge;
        this.age = 0;
        this.lifetime = Math.max(1, lifetime);
    }

    public void tick() { age++; }

    public float progress() { return Math.min(1.0f, (float) age / (float) lifetime); }

    public boolean isExpired() { return age >= lifetime; }
}

