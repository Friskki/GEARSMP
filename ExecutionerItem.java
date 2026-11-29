package dev.gearsmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

final class ExecutionerItem {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private static final List<String> LORE = List.of(
            "<dark_gray>▪ <gradient:#a855f7:#ff3355>MYTHIC GEAR</gradient>",
            " ",
            "<gray>While carried: <#ff3355>20 ❤</color> and <#ff3355>Strength II</color>.",
            "<gray>Seals every other gear ability within <#a855f7>25 blocks</color>.",
            " ",
            "<aqua>⇢ Double Jump <dark_gray>- <gray>Dash 10 blocks.",
            " ",
            "<#ff3355>✦ Final Execution <dark_gray>(10m)",
            "<gray>  Freeze a foe for 25s while a blade falls",
            "<gray>  from the heavens: <#ff3355>8 ❤</color> true damage.",
            "<gray>  You are set to <#ff3355>4 ❤</color> for 25s.",
            " ",
            "<#a855f7>✦ Eternal Domain <dark_gray>(5m)",
            "<gray>  A 5-block ring: foes inside are capped",
            "<gray>  to <#a855f7>7 ❤</color> and blinded.",
            " ",
            "<#ffd24a>✦ Last Hope <dark_gray>(3m)",
            "<gray>  Become <#ffd24a>immortal</color> for 30s.",
            " ",
            "<dark_gray>Right-click: use  •  Shift + Right-click: switch"
    );

    private final NamespacedKey tag;
    private final NamespacedKey model;

    ExecutionerItem(GearSMP plugin) {
        this.tag = new NamespacedKey(plugin, "eternal_executioner");
        this.model = new NamespacedKey("gearsmp", "eternal_executioner");
    }

    ItemStack create() {
        ItemStack stack = new ItemStack(Material.NETHERITE_SWORD);
        stack.editMeta(meta -> {
            meta.displayName(MM.deserialize(
                    "<!italic><gradient:#a855f7:#ff3355><bold>Eternal Executioner</bold></gradient>"));
            List<Component> lore = new ArrayList<>();
            for (String line : LORE) lore.add(MM.deserialize("<!italic>" + line));
            meta.lore(lore);
            meta.setUnbreakable(true);
            meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
            meta.setEnchantmentGlintOverride(true);
            meta.setItemModel(model);
            meta.getPersistentDataContainer().set(tag, PersistentDataType.BYTE, (byte) 1);
        });
        return stack;
    }

    boolean isWeapon(ItemStack s) {
        if (s == null || s.getType() != Material.NETHERITE_SWORD || !s.hasItemMeta()) return false;
        return s.getItemMeta().getPersistentDataContainer().has(tag, PersistentDataType.BYTE);
    }

    boolean isCarrying(Player p) {
        for (ItemStack s : p.getInventory().getContents()) {
            if (isWeapon(s)) return true;
        }
        return false;
    }
}
