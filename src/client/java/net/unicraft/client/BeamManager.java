package net.unicraft.client;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class BeamManager {
    private static final List<Beam> BEAMS = new CopyOnWriteArrayList<>();

    public static void addBeam(Beam b) { BEAMS.add(b); }

    public static List<Beam> getBeams() { return BEAMS; }

    // Вызывать каждый клиентский тик
    public static void tick() {
        for (Beam b : BEAMS) {
            b.tick();
            if (b.isExpired()) BEAMS.remove(b);
        }
    }

    public static void clear() { BEAMS.clear(); }
}
