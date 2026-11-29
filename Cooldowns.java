package dev.gearsmp;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.EnumMap;
import java.util.Map;

/** Cooldowns are stored on the player (PDC) so they survive restarts and relogs. */
final class Cooldowns {
    private final GearSMP plugin;
    private final Map<Ability, NamespacedKey> keys = new EnumMap<>(Ability.class);

    Cooldowns(GearSMP plugin) {
        this.plugin = plugin;
        for (Ability a : Ability.values()) {
            keys.put(a, new NamespacedKey(plugin, "cd_" + a.key.replace('-', '_')));
        }
    }

    long remaining(Player p, Ability a) {
        Long end = p.getPersistentDataContainer().get(keys.get(a), PersistentDataType.LONG);
        if (end == null) return 0;
        return Math.max(0, end - System.currentTimeMillis());
    }

    void start(Player p, Ability a) {
        int seconds = plugin.getConfig().getInt("abilities." + a.key + ".cooldown", 60);
        p.getPersistentDataContainer().set(keys.get(a), PersistentDataType.LONG,
                System.currentTimeMillis() + seconds * 1000L);
    }

    static String format(long ms) {
        long s = (ms + 999) / 1000;
        return String.format("%d:%02d", s / 60, s % 60);
    }
}
