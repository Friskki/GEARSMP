package dev.gearsmp;

import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

final class FinalExecution {
    private static final double SCALE = 9.0;          // giant sword size
    private static final double TIP = 0.64 * SCALE;   // centre -> tip distance of the sprite
    private static final double HOVER = 24.0;         // blocks above the target while charging
    private static final int CHARGE = 50;             // ticks of charge-up
    private static final int PLUNGE = 8;              // ticks of the fall
    private static final int IMPACT = CHARGE + PLUNGE - 1;
    private static final int LINGER = 40;             // ticks the blade stays embedded

    private final GearSMP plugin;
    private final Set<ItemDisplay> swords = new HashSet<>();

    FinalExecution(GearSMP plugin) { this.plugin = plugin; }

    void shutdown() {
        for (ItemDisplay d : swords) d.remove();
        swords.clear();
    }

    boolean cast(Player caster) {
        FileConfiguration cfg = plugin.getConfig();
        if (cfg.getBoolean("abilities.final-execution.blocked-during-last-hope", false)
                && plugin.immortal.contains(caster.getUniqueId())) {
            caster.sendActionBar(GearSMP.MM.deserialize("<red>Final Execution can't be used during Last Hope."));
            return false;
        }
        double range = cfg.getDouble("abilities.final-execution.range", 40);
        Location eye = caster.getEyeLocation();
        RayTraceResult hit = caster.getWorld().rayTrace(eye, eye.getDirection(), range,
                FluidCollisionMode.NEVER, true, 0.9,
                e -> e instanceof Player t && !t.equals(caster)
                        && t.getGameMode() != GameMode.SPECTATOR && !t.isDead());
        if (hit == null || !(hit.getHitEntity() instanceof Player target)) {
            caster.sendActionBar(GearSMP.MM.deserialize("<red>No target in sight."));
            return false;
        }
        if (plugin.frozen.contains(target.getUniqueId())) {
            caster.sendActionBar(GearSMP.MM.deserialize("<red>That target is already frozen."));
            return false;
        }
        new Execution(caster, target).start();
        return true;
    }

    private ItemDisplay spawnSword(Location loc) {
        return loc.getWorld().spawn(loc, ItemDisplay.class, d -> {
            d.setItemStack(plugin.item().create());
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setBillboard(Display.Billboard.VERTICAL);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(6f);
            d.setTeleportDuration(1);
            d.setGlowing(true);
            d.setGlowColorOverride(Color.fromRGB(0xff3355));
            d.setPersistent(false);
            // rotate the sprite so the blade points straight down
            d.setTransformation(new Transformation(new Vector3f(),
                    new Quaternionf().rotateZ((float) Math.toRadians(225)),
                    new Vector3f((float) SCALE), new Quaternionf()));
        });
    }

    private static Location center(Location anchor, double lift) {
        return anchor.clone().add(0, 1.0 + TIP + lift, 0);
    }

    private static double lift(int t) {
        if (t < CHARGE) return HOVER + Math.sin(t * 0.25) * 0.4;
        if (t < IMPACT) {
            double k = (t - CHARGE + 1) / (double) (IMPACT - CHARGE + 1);
            return HOVER * (1 - k * k);
        }
        return 0;
    }

    /** True damage: ignores armor, absorption and totems. Still credits the kill to the source. */
    private void trueDamage(Player victim, Player source, double amount) {
        if (plugin.immortal.contains(victim.getUniqueId())) return;
        double before = victim.getHealth();
        victim.setAbsorptionAmount(0);
        victim.setNoDamageTicks(0);
        victim.damage(0.01, source);
        double after = Math.max(0.0, before - amount);
        victim.setHealth(Math.min(after, victim.getHealth()));
    }

    private final class Execution extends BukkitRunnable {
        final Player caster, target;
        final UUID tid;
        final Location anchor;
        final World w;
        final int total;
        final double trueHearts;
        ItemDisplay sword;
        int t = 0;

        Execution(Player caster, Player target) {
            FileConfiguration cfg = plugin.getConfig();
            this.caster = caster;
            this.target = target;
            this.tid = target.getUniqueId();
            this.anchor = target.getLocation().clone();
            this.w = anchor.getWorld();
            this.total = cfg.getInt("abilities.final-execution.duration", 25) * 20;
            this.trueHearts = cfg.getDouble("abilities.final-execution.true-damage-hearts", 8.0);
        }

        void start() {
            double selfHearts = plugin.getConfig().getDouble("abilities.final-execution.self-hearts", 4.0);
            plugin.frozen.add(tid);
            plugin.health().setOverride(caster, "final_execution", selfHearts);
            sword = spawnSword(center(anchor, HOVER));
            swords.add(sword);

            target.showTitle(Title.title(
                    GearSMP.MM.deserialize("<#7fd7ff><b>FROZEN</b>"),
                    GearSMP.MM.deserialize("<gray>by <#ff3355>" + caster.getName()),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
            w.playSound(anchor, Sound.ENTITY_ELDER_GUARDIAN_CURSE, SoundCategory.PLAYERS, 1.5f, 0.6f);
            w.playSound(anchor, Sound.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 1.2f, 0.5f);
            runTaskTimer(plugin, 0L, 1L);
        }

        @Override
        public void run() {
            if (t >= total || !target.isOnline() || target.isDead() || !caster.isOnline()) {
                finish();
                return;
            }
            target.setFreezeTicks(Math.max(0, target.getMaxFreezeTicks() - 5));

            double lift = lift(t);
            Location c = center(anchor, lift);
            boolean swordUp = sword != null && sword.isValid();
            if (swordUp) sword.teleport(c);

            if (t % 3 == 0) ice();
            if (t < IMPACT + 20 && t % 2 == 0) sigil();
            if (t < IMPACT && t % 2 == 0) beam(lift);
            if (t >= CHARGE && t < IMPACT) trail(c);

            if (t < CHARGE && t % 10 == 0) {
                w.playSound(anchor, Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 1.2f,
                        0.5f + 1.5f * t / CHARGE);
            }
            if (t == CHARGE) w.playSound(anchor, Sound.ITEM_TRIDENT_THUNDER, SoundCategory.PLAYERS, 2f, 0.6f);
            if (t == IMPACT) impact();
            if (t == IMPACT + LINGER && swordUp) {
                Location l = c.clone();
                w.spawnParticle(Particle.END_ROD, l, 80, 1.5, 3, 1.5, 0.2);
                w.playSound(anchor, Sound.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 1.5f, 0.6f);
                sword.remove();
                swords.remove(sword);
            }
            t++;
        }

        void finish() {
            cancel();
            plugin.frozen.remove(tid);
            if (sword != null) {
                sword.remove();
                swords.remove(sword);
            }
            if (caster.isOnline()) plugin.health().clearOverride(caster, "final_execution");
            if (target.isOnline()) {
                target.setFreezeTicks(0);
                Location l = target.getLocation().add(0, 1, 0);
                w.spawnParticle(Particle.SNOWFLAKE, l, 40, 0.5, 0.8, 0.5, 0.1);
                w.playSound(l, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1f, 0.8f);
            }
        }

        // ---------- visuals

        void ice() {
            Location l = target.getLocation().add(0, 1, 0);
            w.spawnParticle(Particle.SNOWFLAKE, l, 6, 0.4, 0.7, 0.4, 0.01);
            Fx.dust(w, l.getX() + Math.cos(t) * 0.6, l.getY() + (t % 20) / 14.0 - 0.7, l.getZ() + Math.sin(t) * 0.6,
                    0x9fe8ff, 1.0f);
        }

        void sigil() {
            double rot = t * 0.12;
            Fx.ring(w, anchor, 3.2, 28, 0.1, rot * 0.3, 0xff3355, 0x7a1fd1, 1.1f);
            for (int s = 0; s < 4; s++) {
                double a = rot + s * Math.PI / 2;
                for (double r = 0.6; r < 3.2; r += 0.7) {
                    Fx.fade(w, anchor.getX() + Math.cos(a) * r, anchor.getY() + 0.1, anchor.getZ() + Math.sin(a) * r,
                            0xff3355, 0x7a1fd1, 0.9f);
                }
            }
        }

        void beam(double lift) {
            double tipY = anchor.getY() + 1.0 + lift;
            for (double y = anchor.getY() + 2.2; y < tipY; y += 1.2) {
                Fx.dust(w, anchor.getX(), y, anchor.getZ(), 0xff3355, 0.8f);
            }
        }

        void trail(Location c) {
            Location tip = c.clone().add(0, -TIP, 0);
            w.spawnParticle(Particle.END_ROD, tip, 8, 0.3, 0.3, 0.3, 0.05);
            w.spawnParticle(Particle.SOUL_FIRE_FLAME, c, 18, 0.8, 3.5, 0.8, 0.05);
            w.spawnParticle(Particle.CLOUD, c, 10, 1.5, 2, 1.5, 0.05);
        }

        void impact() {
            Location tip = anchor.clone().add(0, 1.0, 0);
            w.strikeLightningEffect(anchor);
            w.spawnParticle(Particle.EXPLOSION_EMITTER, tip, 2, 0.3, 0.3, 0.3, 0);
            w.spawnParticle(Particle.SONIC_BOOM, tip, 1);
            w.spawnParticle(Particle.SOUL_FIRE_FLAME, tip, 120, 1.2, 1.2, 1.2, 0.25);
            w.spawnParticle(Particle.CRIT, tip, 80, 0.8, 1, 0.8, 0.6);
            w.spawnParticle(Particle.LARGE_SMOKE, tip, 40, 0.8, 0.3, 0.8, 0.08);
            for (double r = 1; r <= 8; r += 1.4) Fx.ring(w, anchor, r, 34, 0.2, Particle.END_ROD);
            w.playSound(anchor, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.PLAYERS, 2f, 0.8f);
            w.playSound(anchor, Sound.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 2f, 1f);
            w.playSound(anchor, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, SoundCategory.PLAYERS, 2f, 0.7f);
            trueDamage(target, caster, trueHearts * 2.0);
        }
    }
}
