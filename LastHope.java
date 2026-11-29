package dev.gearsmp;

import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class LastHope {
    private final GearSMP plugin;
    private final Map<UUID, Instance> active = new HashMap<>();

    LastHope(GearSMP plugin) { this.plugin = plugin; }

    long remainingMs(Player p) {
        Instance i = active.get(p.getUniqueId());
        return i == null ? 0 : Math.max(0, (i.total - i.t) * 50L);
    }

    void shutdown() {
        for (Instance i : new ArrayList<>(active.values())) i.stop();
    }

    boolean cast(Player p) {
        UUID id = p.getUniqueId();
        if (active.containsKey(id)) return false;
        plugin.immortal.add(id);
        Instance i = new Instance(p);
        active.put(id, i);

        Location l = p.getLocation().add(0, 1, 0);
        World w = l.getWorld();
        w.spawnParticle(Particle.TOTEM_OF_UNDYING, l, 100, 0.4, 0.8, 0.4, 0.6);
        w.playSound(l, Sound.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 1f, 1f);
        p.showTitle(Title.title(
                GearSMP.MM.deserialize("<#ffd24a><b>LAST HOPE</b>"),
                GearSMP.MM.deserialize("<gray>You cannot fall."),
                Title.Times.times(Duration.ofMillis(150), Duration.ofSeconds(1), Duration.ofMillis(400))));
        i.runTaskTimer(plugin, 0L, 2L);
        return true;
    }

    private final class Instance extends BukkitRunnable {
        final Player p;
        final int total;
        int t = 0;

        Instance(Player p) {
            this.p = p;
            this.total = plugin.getConfig().getInt("abilities.last-hope.duration", 30) * 20;
        }

        @Override
        public void run() {
            if (!p.isOnline() || t >= total) {
                stop();
                return;
            }
            Location l = p.getLocation();
            World w = l.getWorld();
            double a = t * 0.22;
            for (int k = 0; k < 10; k++) {
                double b = a + k * Math.PI * 2 / 10;
                Fx.fade(w, l.getX() + Math.cos(b) * 0.45, l.getY() + 2.35, l.getZ() + Math.sin(b) * 0.45,
                        0xffd24a, 0xfff2b0, 0.8f);
            }
            for (int s = 0; s < 2; s++) {
                double b = a * 1.5 + s * Math.PI;
                double h = (t * 0.06 + s) % 2.2;
                w.spawnParticle(Particle.END_ROD, l.getX() + Math.cos(b) * 0.9, l.getY() + h,
                        l.getZ() + Math.sin(b) * 0.9, 1, 0, 0, 0, 0);
            }
            if (t % 4 == 0) Fx.ring(w, l, 1.3, 14, 0.1, a, 0xffd24a, 0xff9a1f, 1.0f);
            t += 2;
        }

        void stop() {
            cancel();
            UUID id = p.getUniqueId();
            plugin.immortal.remove(id);
            active.remove(id);
            if (p.isOnline()) {
                Location l = p.getLocation().add(0, 1, 0);
                l.getWorld().playSound(l, Sound.BLOCK_BEACON_DEACTIVATE, SoundCategory.PLAYERS, 1f, 1.2f);
                l.getWorld().spawnParticle(Particle.END_ROD, l, 40, 0.4, 0.8, 0.4, 0.15);
                p.sendActionBar(GearSMP.MM.deserialize("<#ffd24a>Last Hope fades..."));
            }
        }
    }
}
