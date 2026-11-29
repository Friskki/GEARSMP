package dev.gearsmp;

import org.bukkit.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

final class EternalDomain {
    private final GearSMP plugin;
    private final Map<UUID, Instance> active = new HashMap<>();

    EternalDomain(GearSMP plugin) { this.plugin = plugin; }

    boolean isActive(Player p) { return active.containsKey(p.getUniqueId()); }

    long remainingMs(Player p) {
        Instance i = active.get(p.getUniqueId());
        return i == null ? 0 : Math.max(0, (i.total - i.t) * 50L);
    }

    void shutdown() {
        for (Instance i : new ArrayList<>(active.values())) i.stop();
    }

    boolean cast(Player caster) {
        if (isActive(caster)) return false;
        Instance i = new Instance(caster);
        active.put(caster.getUniqueId(), i);
        Location l = caster.getLocation();
        World w = l.getWorld();
        w.playSound(l, Sound.BLOCK_END_PORTAL_SPAWN, SoundCategory.PLAYERS, 1f, 1.3f);
        w.playSound(l, Sound.ENTITY_WITHER_SPAWN, SoundCategory.PLAYERS, 0.6f, 1.5f);
        i.runTaskTimer(plugin, 0L, 2L);
        return true;
    }

    private final class Instance extends BukkitRunnable {
        final Player caster;
        final double radius, hearts;
        final int total;
        final Set<UUID> inside = new HashSet<>();
        int t = 0;

        Instance(Player caster) {
            FileConfiguration cfg = plugin.getConfig();
            this.caster = caster;
            this.radius = cfg.getDouble("abilities.eternal-domain.radius", 5);
            this.hearts = cfg.getDouble("abilities.eternal-domain.victim-hearts", 7);
            this.total = cfg.getInt("abilities.eternal-domain.duration", 15) * 20;
        }

        @Override
        public void run() {
            if (!caster.isOnline() || caster.isDead() || t >= total) {
                stop();
                return;
            }
            Location c = caster.getLocation();
            World w = c.getWorld();
            double r = t < 12 ? radius * (t + 2) / 14.0 : radius;
            visuals(w, c, r);
            if (t % 10 == 0) affect(w, c);
            t += 2;
        }

        void visuals(World w, Location c, double r) {
            double spin = t * 0.06;
            Fx.ring(w, c, r, (int) (r * 7) + 8, 0.12, spin, 0xa855f7, 0x2a0050, 1.4f);
            Fx.ring(w, c, r * 0.6, 20, 0.12, -spin * 1.5, 0xff3355, 0x2a0050, 0.9f);
            for (int i = 0; i < 6; i++) {
                double a = spin + i * Math.PI / 3;
                double x = c.getX() + Math.cos(a) * r;
                double z = c.getZ() + Math.sin(a) * r;
                for (double h = 0.2; h < 3.2; h += 0.5) {
                    w.spawnParticle(Particle.WITCH, x, c.getY() + h, z, 1, 0.05, 0.05, 0.05, 0);
                }
                w.spawnParticle(Particle.REVERSE_PORTAL, x, c.getY() + 1.5, z, 2, 0.1, 1.2, 0.1, 0.02);
            }
            w.spawnParticle(Particle.ENCHANT, c.getX(), c.getY() + 1, c.getZ(), 6, r * 0.6, 0.5, r * 0.6, 0.2);
        }

        void affect(World w, Location c) {
            Set<UUID> now = new HashSet<>();
            for (Player p : w.getNearbyPlayers(c, radius, 4, radius)) {
                if (p.equals(caster) || p.getGameMode() == GameMode.SPECTATOR) continue;
                double dx = p.getLocation().getX() - c.getX();
                double dz = p.getLocation().getZ() - c.getZ();
                if (dx * dx + dz * dz > radius * radius) continue;
                UUID id = p.getUniqueId();
                now.add(id);
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 40, 0, false, false, false));
                if (inside.add(id)) {
                    plugin.health().setOverride(p, "domain", hearts);
                    p.playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 0.8f);
                    p.sendActionBar(GearSMP.MM.deserialize("<#a855f7>You are trapped in the Eternal Domain"));
                }
            }
            Iterator<UUID> it = inside.iterator();
            while (it.hasNext()) {
                UUID id = it.next();
                if (now.contains(id)) continue;
                it.remove();
                Player p = Bukkit.getPlayer(id);
                if (p != null) plugin.health().clearOverride(p, "domain");
            }
        }

        void stop() {
            cancel();
            active.remove(caster.getUniqueId());
            for (UUID id : inside) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) plugin.health().clearOverride(p, "domain");
            }
            inside.clear();
            if (caster.isOnline()) {
                Location c = caster.getLocation();
                c.getWorld().playSound(c, Sound.BLOCK_BEACON_DEACTIVATE, SoundCategory.PLAYERS, 1f, 0.8f);
                c.getWorld().spawnParticle(Particle.REVERSE_PORTAL, c.getX(), c.getY() + 1, c.getZ(),
                        80, radius * 0.5, 1, radius * 0.5, 0.2);
            }
        }
    }
}
