package dev.gearsmp;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;

public final class GearSMP extends JavaPlugin implements TabExecutor {

    static final MiniMessage MM = MiniMessage.miniMessage();
    private static GearSMP instance;

    // Shared state (main thread only)
    final Set<UUID> carriers = new HashSet<>();
    final Set<UUID> frozen = new HashSet<>();
    final Set<UUID> immortal = new HashSet<>();
    final Map<UUID, Ability> selected = new HashMap<>();
    final Map<UUID, Location> lastSafe = new HashMap<>();
    final Map<UUID, Long> noFallUntil = new HashMap<>();

    private NamespacedKey flightKey;
    private NamespacedKey buffKey;
    private int tickCount;

    private ExecutionerItem item;
    private Cooldowns cooldowns;
    private HealthManager health;
    private Dash dash;
    private FinalExecution finalExecution;
    private EternalDomain domain;
    private LastHope lastHope;

    ExecutionerItem item() { return item; }
    Cooldowns cooldowns() { return cooldowns; }
    HealthManager health() { return health; }
    Dash dash() { return dash; }
    FinalExecution finalExecution() { return finalExecution; }
    EternalDomain domain() { return domain; }
    LastHope lastHope() { return lastHope; }

    /**
     * API for your OTHER gear plugins: call this before running any gear ability.
     * Returns true when the player is inside an Eternal Executioner wielder's seal.
     */
    public static boolean isSealed(Player target) {
        return instance != null && instance.sealed(target);
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        flightKey = new NamespacedKey(this, "double_jump");
        buffKey = new NamespacedKey(this, "buffs");

        item = new ExecutionerItem(this);
        cooldowns = new Cooldowns(this);
        health = new HealthManager(this);
        dash = new Dash(this);
        finalExecution = new FinalExecution(this);
        domain = new EternalDomain(this);
        lastHope = new LastHope(this);

        getServer().getPluginManager().registerEvents(new WeaponListener(this), this);
        PluginCommand cmd = getCommand("gearsmp");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 20L, 5L);
    }

    @Override
    public void onDisable() {
        finalExecution.shutdown();
        domain.shutdown();
        lastHope.shutdown();
        for (Player p : Bukkit.getOnlinePlayers()) {
            release(p);
            health.shutdown(p);
        }
        instance = null;
    }

    // ------------------------------------------------------------ command

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!s.hasPermission("gearsmp.admin")) {
            s.sendMessage(MM.deserialize("<red>You don't have permission to do that."));
            return true;
        }
        if (a.length == 0 || !a[0].equalsIgnoreCase("finale")) {
            s.sendMessage(MM.deserialize("<gray>Usage: <white>/gearsmp finale [player]"));
            return true;
        }
        Player target;
        if (a.length >= 2) {
            target = Bukkit.getPlayerExact(a[1]);
            if (target == null) {
                s.sendMessage(MM.deserialize("<red>Player not found."));
                return true;
            }
        } else if (s instanceof Player p) {
            target = p;
        } else {
            s.sendMessage(MM.deserialize("<red>Specify a player: /gearsmp finale <player>"));
            return true;
        }

        for (ItemStack left : target.getInventory().addItem(item.create()).values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), left);
        }
        Location l = target.getLocation().add(0, 1, 0);
        target.getWorld().playSound(l, Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 1f, 1.4f);
        target.getWorld().playSound(l, Sound.ENTITY_WITHER_SPAWN, SoundCategory.PLAYERS, 0.4f, 1.6f);
        target.getWorld().spawnParticle(Particle.END_ROD, l, 60, 0.5, 0.9, 0.5, 0.15);
        target.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, l, 40, 0.5, 0.9, 0.5, 0.1);
        target.sendMessage(MM.deserialize(
                "<gradient:#a855f7:#ff3355><bold>The Eternal Executioner</bold></gradient> <gray>has found its wielder."));
        if (!target.equals(s)) {
            s.sendMessage(MM.deserialize("<gray>Gave <white>" + target.getName() + "</white> the Eternal Executioner."));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        if (!s.hasPermission("gearsmp.admin")) return List.of();
        if (a.length == 1) return "finale".startsWith(a[0].toLowerCase()) ? List.of("finale") : List.of();
        if (a.length == 2 && a[0].equalsIgnoreCase("finale")) {
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase().startsWith(a[1].toLowerCase())) names.add(p.getName());
            }
            return names;
        }
        return List.of();
    }

    // ------------------------------------------------------------ passive loop

    private void tick() {
        tickCount += 5;
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            boolean has = item.isCarrying(p);
            PersistentDataContainer pdc = p.getPersistentDataContainer();

            if (has) {
                if (carriers.add(id)) gain(p);
                applyStrength(p);
                if (!pdc.has(buffKey, PersistentDataType.BYTE)) pdc.set(buffKey, PersistentDataType.BYTE, (byte) 1);
                grantDoubleJump(p, pdc);
                aura(p);
                if (item.isWeapon(p.getInventory().getItemInMainHand())) hud(p);
            } else {
                carriers.remove(id);
                if (pdc.has(buffKey, PersistentDataType.BYTE)) {
                    PotionEffect cur = p.getPotionEffect(PotionEffectType.STRENGTH);
                    if (cur != null && cur.getDuration() == PotionEffect.INFINITE_DURATION) {
                        p.removePotionEffect(PotionEffectType.STRENGTH);
                    }
                    pdc.remove(buffKey);
                }
                revokeDoubleJump(p, pdc);
            }

            health.refresh(p, has);
            if (immortal.contains(id) && p.isOnGround()) lastSafe.put(id, p.getLocation());
        }
        if (tickCount % 20 == 0) sealVisuals();
    }

    private void gain(Player p) {
        Location l = p.getLocation().add(0, 1, 0);
        p.getWorld().playSound(l, Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 1f, 0.6f);
        p.getWorld().spawnParticle(Particle.REVERSE_PORTAL, l, 50, 0.4, 0.8, 0.4, 0.3);
    }

    private void applyStrength(Player p) {
        int amp = Math.max(0, getConfig().getInt("strength-level", 2) - 1);
        PotionEffect cur = p.getPotionEffect(PotionEffectType.STRENGTH);
        if (cur == null || cur.getAmplifier() < amp
                || (cur.getDuration() != PotionEffect.INFINITE_DURATION && cur.getDuration() < 400)) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, PotionEffect.INFINITE_DURATION,
                    amp, true, false, true));
        }
    }

    // --- double jump bookkeeping (marker stored on the player so a crash can't leave flight on)

    boolean hasDoubleJump(Player p) {
        return p.getPersistentDataContainer().has(flightKey, PersistentDataType.BYTE);
    }

    private boolean survivalLike(Player p) {
        return p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE;
    }

    private void grantDoubleJump(Player p, PersistentDataContainer pdc) {
        if (!survivalLike(p)) return;
        if (!dash.ready(p)) return;
        if (!p.getAllowFlight()) {
            p.setAllowFlight(true);
            pdc.set(flightKey, PersistentDataType.BYTE, (byte) 1);
        }
    }

    private void revokeDoubleJump(Player p, PersistentDataContainer pdc) {
        if (!pdc.has(flightKey, PersistentDataType.BYTE)) return;
        if (survivalLike(p)) {
            p.setAllowFlight(false);
            p.setFlying(false);
        }
        pdc.remove(flightKey);
    }

    private void release(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (pdc.has(buffKey, PersistentDataType.BYTE)) {
            PotionEffect cur = p.getPotionEffect(PotionEffectType.STRENGTH);
            if (cur != null && cur.getDuration() == PotionEffect.INFINITE_DURATION) {
                p.removePotionEffect(PotionEffectType.STRENGTH);
            }
            pdc.remove(buffKey);
        }
        revokeDoubleJump(p, pdc);
    }

    // --- aura / seal

    private boolean sealed(Player target) {
        double r = getConfig().getDouble("aura-radius", 25);
        double r2 = r * r;
        for (UUID id : carriers) {
            if (id.equals(target.getUniqueId())) continue;
            Player w = Bukkit.getPlayer(id);
            if (w == null || w.getWorld() != target.getWorld()) continue;
            if (w.getLocation().distanceSquared(target.getLocation()) <= r2) return true;
        }
        return false;
    }

    private void sealVisuals() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (carriers.contains(p.getUniqueId()) || !sealed(p)) continue;
            p.sendActionBar(MM.deserialize("<dark_purple>✖ <#a855f7>Gear abilities sealed by the Eternal Executioner"));
            Location l = p.getLocation().add(0, 1, 0);
            p.getWorld().spawnParticle(Particle.SCULK_SOUL, l, 3, 0.4, 0.6, 0.4, 0.01);
        }
    }

    private void aura(Player p) {
        Location l = p.getLocation();
        World w = l.getWorld();
        double base = tickCount * 0.25;
        for (int i = 0; i < 4; i++) {
            double a = base + i * Math.PI / 2;
            double y = ((tickCount * 0.05) + i * 0.5) % 2.0;
            Fx.fade(w, l.getX() + Math.cos(a) * 0.8, l.getY() + y, l.getZ() + Math.sin(a) * 0.8,
                    0xa855f7, 0xff3355, 1.1f);
        }
        w.spawnParticle(Particle.SOUL_FIRE_FLAME, l.getX(), l.getY() + 0.1, l.getZ(), 1, 0.4, 0.05, 0.4, 0.01);
    }

    // --- HUD

    private long activeMs(Ability a, Player p) {
        return switch (a) {
            case FINAL_EXECUTION -> 0;
            case ETERNAL_DOMAIN -> domain.remainingMs(p);
            case LAST_HOPE -> lastHope.remainingMs(p);
        };
    }

    private void hud(Player p) {
        Ability sel = selected.getOrDefault(p.getUniqueId(), Ability.FINAL_EXECUTION);
        StringBuilder sb = new StringBuilder();
        for (Ability a : Ability.values()) {
            long active = activeMs(a, p);
            long rem = cooldowns.remaining(p, a);
            String state = active > 0 ? "<gold>ACTIVE " + Cooldowns.format(active) + "</gold>"
                    : rem > 0 ? "<red>" + Cooldowns.format(rem) + "</red>"
                    : "<green>READY</green>";
            if (a == sel) sb.append("<b><color:").append(a.hex).append(">▶ ").append(a.display).append("</color></b> ");
            else sb.append("<gray>").append(a.display).append("</gray> ");
            sb.append(state).append(" <dark_gray>│</dark_gray> ");
        }
        long dr = dash.remainingMs(p);
        sb.append("<aqua>Dash</aqua> ").append(dr > 0 ? "<red>" + Cooldowns.format(dr) + "</red>" : "<green>READY</green>");
        p.sendActionBar(MM.deserialize(sb.toString()));
    }
}
