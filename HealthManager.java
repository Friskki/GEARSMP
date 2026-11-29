package dev.gearsmp;

import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * Single owner of max-health changes. Everything is one transient modifier, so a crash
 * can never leave someone stuck on 7 hearts. Overrides (caps) beat the sword's bonus.
 */
final class HealthManager {
    private final GearSMP plugin;
    private final NamespacedKey key;
    private final Map<UUID, Map<String, Double>> overrides = new HashMap<>();
    private final Set<UUID> boosted = new HashSet<>();

    HealthManager(GearSMP plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "max_health");
    }

    void setOverride(Player p, String source, double hearts) {
        overrides.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>()).put(source, hearts * 2.0);
        refresh(p, plugin.item().isCarrying(p));
    }

    void clearOverride(Player p, String source) {
        Map<String, Double> m = overrides.get(p.getUniqueId());
        if (m == null) return;
        m.remove(source);
        if (m.isEmpty()) overrides.remove(p.getUniqueId());
        refresh(p, plugin.item().isCarrying(p));
    }

    void clearAll(UUID id) {
        overrides.remove(id);
        boosted.remove(id);
    }

    void shutdown(Player p) {
        clearAll(p.getUniqueId());
        refresh(p, false);
    }

    void refresh(Player p, boolean carrying) {
        if (p.isDead()) return;
        AttributeInstance attr = p.getAttribute(Attribute.MAX_HEALTH);
        if (attr == null) return;
        UUID id = p.getUniqueId();

        boolean heal = false;
        if (carrying) heal = boosted.add(id);
        else boosted.remove(id);

        Double target = null;
        Map<String, Double> map = overrides.get(id);
        if (map != null && !map.isEmpty()) target = Collections.min(map.values());
        else if (carrying) target = plugin.getConfig().getDouble("hearts", 20) * 2.0;

        AttributeModifier existing = null;
        for (AttributeModifier m : attr.getModifiers()) {
            if (key.equals(m.getKey())) { existing = m; break; }
        }

        if (target == null) {
            if (existing != null) attr.removeModifier(existing);
        } else {
            double amount = target - attr.getBaseValue();
            if (existing == null || Math.abs(existing.getAmount() - amount) > 1e-6) {
                if (existing != null) attr.removeModifier(existing);
                attr.addTransientModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_NUMBER));
            }
        }

        double max = attr.getValue();
        if (heal && target != null) p.setHealth(Math.min(max, 1024.0));
        else if (p.getHealth() > max) p.setHealth(max);
    }
}
