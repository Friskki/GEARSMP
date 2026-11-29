package dev.gearsmp;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;

import java.util.UUID;

final class WeaponListener implements Listener {
    private final GearSMP plugin;

    WeaponListener(GearSMP plugin) { this.plugin = plugin; }

    // ---------------------------------------------------------- using abilities

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action act = e.getAction();
        if (act != Action.RIGHT_CLICK_AIR && act != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        if (!plugin.item().isWeapon(p.getInventory().getItemInMainHand())) return;

        // don't hijack chests, doors, etc.
        if (act == Action.RIGHT_CLICK_BLOCK && !p.isSneaking()
                && e.getClickedBlock() != null && e.getClickedBlock().getType().isInteractable()) return;

        e.setCancelled(true);
        if (p.isSneaking()) cycle(p);
        else use(p);
    }

    private void cycle(Player p) {
        Ability next = plugin.selected.getOrDefault(p.getUniqueId(), Ability.FINAL_EXECUTION).next();
        plugin.selected.put(p.getUniqueId(), next);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1f, 1.4f);
        p.sendActionBar(GearSMP.MM.deserialize("<gray>Selected: <b><color:" + next.hex + ">" + next.display + "</color></b>"));
    }

    private void use(Player p) {
        Ability a = plugin.selected.getOrDefault(p.getUniqueId(), Ability.FINAL_EXECUTION);
        long rem = plugin.cooldowns().remaining(p, a);
        if (rem > 0) {
            p.sendActionBar(GearSMP.MM.deserialize("<red>" + a.display + " is recharging <gray>(" + Cooldowns.format(rem) + ")"));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.6f, 1f);
            return;
        }
        boolean ok = switch (a) {
            case FINAL_EXECUTION -> plugin.finalExecution().cast(p);
            case ETERNAL_DOMAIN -> plugin.domain().cast(p);
            case LAST_HOPE -> plugin.lastHope().cast(p);
        };
        if (ok) plugin.cooldowns().start(p, a);
    }

    // ---------------------------------------------------------- double jump dash

    @EventHandler
    public void onToggleFlight(PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        if (!e.isFlying()) return;
        GameMode gm = p.getGameMode();
        if (gm != GameMode.SURVIVAL && gm != GameMode.ADVENTURE) return;
        if (!plugin.hasDoubleJump(p)) return;

        e.setCancelled(true);
        p.setAllowFlight(false);   // re-enabled by the passive loop once the dash is ready again
        p.setFlying(false);
        if (plugin.item().isCarrying(p) && plugin.dash().ready(p)) plugin.dash().perform(p);
    }

    // ---------------------------------------------------------- freeze

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!plugin.frozen.contains(e.getPlayer().getUniqueId())) return;
        if (!e.hasChangedPosition()) return;
        Location to = e.getFrom().clone();
        to.setYaw(e.getTo().getYaw());
        to.setPitch(e.getTo().getPitch());
        e.setTo(to);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (!plugin.frozen.contains(e.getPlayer().getUniqueId())) return;
        PlayerTeleportEvent.TeleportCause c = e.getCause();
        if (c == PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                || c == PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT) e.setCancelled(true);
    }

    // ---------------------------------------------------------- immortality

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        UUID id = p.getUniqueId();

        if (plugin.immortal.contains(id)) {
            if (e.getCause() == EntityDamageEvent.DamageCause.VOID) {
                Location safe = plugin.lastSafe.getOrDefault(id, p.getWorld().getSpawnLocation());
                p.setFallDistance(0f);
                p.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
                p.teleport(safe);
            }
            e.setCancelled(true);
            p.getWorld().spawnParticle(Particle.ENCHANTED_HIT, p.getLocation().add(0, 1, 0), 8, 0.3, 0.5, 0.3, 0.1);
            return;
        }
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL
                && System.currentTimeMillis() < plugin.noFallUntil.getOrDefault(id, 0L)) {
            e.setCancelled(true);
        }
    }

    // ---------------------------------------------------------- housekeeping

    @EventHandler
    public void onItemSpawn(ItemSpawnEvent e) {
        Item drop = e.getEntity();
        if (plugin.item().isWeapon(drop.getItemStack())) {
            drop.setInvulnerable(true);
            drop.setUnlimitedLifetime(true);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        UUID id = e.getEntity().getUniqueId();
        plugin.health().clearAll(id);
        plugin.frozen.remove(id);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        plugin.carriers.remove(id);
        plugin.frozen.remove(id);
        plugin.immortal.remove(id);
        plugin.selected.remove(id);
        plugin.lastSafe.remove(id);
        plugin.noFallUntil.remove(id);
        plugin.health().clearAll(id);
        plugin.dash().forget(id);
    }
}
