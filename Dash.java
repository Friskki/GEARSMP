package dev.gearsmp;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Double-jump dash. Velocity based (5 ticks), so the client handles wall collisions. */
final class Dash {
    private static final int TICKS = 5;

    private final GearSMP plugin;
    private final Map<UUID, Long> readyAt = new HashMap<>();

    Dash(GearSMP plugin) { this.plugin = plugin; }

    boolean ready(Player p) { return remainingMs(p) == 0; }

    long remainingMs(Player p) {
        return Math.max(0, readyAt.getOrDefault(p.getUniqueId(), 0L) - System.currentTimeMillis());
    }

    void forget(UUID id) { readyAt.remove(id); }

    void perform(Player p) {
        UUID id = p.getUniqueId();
        long now = System.currentTimeMillis();
        readyAt.put(id, now + (long) (plugin.getConfig().getDouble("dash.cooldown", 3.0) * 1000));
        plugin.noFallUntil.put(id, now + 4000);

        double distance = plugin.getConfig().getDouble("dash.distance", 10.0);
        double speed = Math.min(3.5, distance / TICKS);

        Location loc = p.getLocation();
        double yaw = Math.toRadians(loc.getYaw());
        double pitch = Math.toRadians(Math.max(-10, Math.min(25, -loc.getPitch())));
        Vector v = new Vector(-Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch))
                .multiply(speed);

        World w = p.getWorld();
        w.playSound(loc, Sound.ITEM_TRIDENT_RIPTIDE_3, SoundCategory.PLAYERS, 0.9f, 1.3f);
        w.playSound(loc, Sound.ENTITY_ENDER_DRAGON_FLAP, SoundCategory.PLAYERS, 0.8f, 1.6f);
        w.spawnParticle(Particle.SWEEP_ATTACK, loc.getX(), loc.getY() + 1, loc.getZ(), 1, 0, 0, 0, 0);
        w.spawnParticle(Particle.CLOUD, loc.getX(), loc.getY() + 0.1, loc.getZ(), 15, 0.3, 0.05, 0.3, 0.08);

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead() || t >= TICKS) {
                    if (p.isOnline() && !p.isDead()) {
                        p.setVelocity(v.clone().multiply(0.12));
                        p.setFallDistance(0f);
                    }
                    cancel();
                    return;
                }
                p.setVelocity(v);
                p.setFallDistance(0f);
                trail(p);
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void trail(Player p) {
        World w = p.getWorld();
        Location l = p.getLocation().add(0, 0.9, 0);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 8; i++) {
            Fx.fade(w, l.getX() + r.nextDouble(-0.5, 0.5), l.getY() + r.nextDouble(-0.7, 0.8),
                    l.getZ() + r.nextDouble(-0.5, 0.5), 0xa855f7, 0xff3355, 1.3f);
        }
        w.spawnParticle(Particle.REVERSE_PORTAL, l, 6, 0.3, 0.5, 0.3, 0.1);
        w.spawnParticle(Particle.END_ROD, l, 2, 0.2, 0.4, 0.2, 0.02);
    }
}
