package dev.gearsmp;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;

/** Small particle helpers. DUST particles always need data, so they live here. */
final class Fx {
    private Fx() {}

    static void dust(World w, double x, double y, double z, int rgb, float size) {
        w.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0,
                new Particle.DustOptions(Color.fromRGB(rgb), size));
    }

    static void fade(World w, double x, double y, double z, int from, int to, float size) {
        w.spawnParticle(Particle.DUST_COLOR_TRANSITION, x, y, z, 1, 0, 0, 0, 0,
                new Particle.DustTransition(Color.fromRGB(from), Color.fromRGB(to), size));
    }

    static void ring(World w, Location c, double r, int points, double yOff, double rot,
                     int from, int to, float size) {
        for (int i = 0; i < points; i++) {
            double a = rot + i * Math.PI * 2 / points;
            fade(w, c.getX() + Math.cos(a) * r, c.getY() + yOff, c.getZ() + Math.sin(a) * r, from, to, size);
        }
    }

    static void ring(World w, Location c, double r, int points, double yOff, Particle p) {
        for (int i = 0; i < points; i++) {
            double a = i * Math.PI * 2 / points;
            w.spawnParticle(p, c.getX() + Math.cos(a) * r, c.getY() + yOff, c.getZ() + Math.sin(a) * r,
                    1, 0, 0, 0, 0);
        }
    }
}
