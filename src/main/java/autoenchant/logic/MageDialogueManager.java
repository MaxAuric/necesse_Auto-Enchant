package autoenchant.logic;

import autoenchant.containers.AutoEnchantMageContainerForm;
import autoenchant.containers.AutoEnchantResultEvent;
import necesse.engine.localization.Localization;
import necesse.engine.registries.EnchantmentRegistry;
import necesse.engine.util.GameRandom;
import necesse.inventory.InventoryItem;
import necesse.inventory.enchants.Enchantable;
import necesse.inventory.enchants.ItemEnchantment;

import java.util.Set;

/**
 * Selects reactive Mage dialogues based on roll outcome, luck streak, Partner Mage status,
 * guaranteed QoL >= 15, free rolls, manual stops, out-of-coins, and 6-class item reactivity
 * when a negative enchantment is rolled.
 */
public class MageDialogueManager {

    public enum ItemClass {
        MELEE,
        RANGED,
        MAGIC,
        SUMMON,
        TOOL,
        TRINKET,
        OTHER
    }

    private String lastKey = "";

    public static ItemClass detectItemClass(InventoryItem item) {
        if (item == null || !(item.item instanceof Enchantable)) {
            return ItemClass.OTHER;
        }
        Set<Integer> valid = ((Enchantable<?>) item.item).getValidEnchantmentIDs(item);
        if (valid == null || valid.isEmpty()) {
            return ItemClass.OTHER;
        }
        int melee = countOverlap(valid, EnchantmentRegistry.meleeItemEnchantments);
        int ranged = countOverlap(valid, EnchantmentRegistry.rangedItemEnchantments);
        int magic = countOverlap(valid, EnchantmentRegistry.magicItemEnchantments);
        int summon = countOverlap(valid, EnchantmentRegistry.summonItemEnchantments);
        int tool = countOverlap(valid, EnchantmentRegistry.toolDamageEnchantments);
        int trinket = countOverlap(valid, EnchantmentRegistry.equipmentEnchantments);

        int best = 0;
        ItemClass bestClass = ItemClass.OTHER;
        if (melee > best) { best = melee; bestClass = ItemClass.MELEE; }
        if (ranged > best) { best = ranged; bestClass = ItemClass.RANGED; }
        if (magic > best) { best = magic; bestClass = ItemClass.MAGIC; }
        if (summon > best) { best = summon; bestClass = ItemClass.SUMMON; }
        if (tool > best) { best = tool; bestClass = ItemClass.TOOL; }
        if (trinket > best) { best = trinket; bestClass = ItemClass.TRINKET; }
        return bestClass;
    }

    private static int countOverlap(Set<Integer> a, Set<Integer> b) {
        if (a == null || b == null) {
            return 0;
        }
        int count = 0;
        for (Integer id : a) {
            if (b.contains(id)) {
                count++;
            }
        }
        return count;
    }

    private String pickVariant(String prefix, int count) {
        if (count <= 0) {
            return "";
        }
        int idx = GameRandom.globalRandom.nextInt(count) + 1;
        String key = prefix + "_" + idx;
        if (count > 1 && key.equals(this.lastKey)) {
            idx = (idx % count) + 1;
            key = prefix + "_" + idx;
        }
        this.lastKey = key;
        return Localization.translate("autoenchantdlg", key);
    }

    /**
     * Returns a localized Mage dialogue line for the given AutoEnchantResultEvent,
     * or empty string if no special reaction triggers on this tick.
     */
    public String getReactionForEvent(AutoEnchantResultEvent event, InventoryItem item, boolean isPartner) {
        if (event == null) {
            return "";
        }
        String suffix = isPartner ? "part" : "norm";

        switch (event.status) {
            case AutoEnchantResultEvent.STATUS_SUCCESS:
                if (event.wasGuaranteed) {
                    return pickVariant("guar_" + suffix, 4);
                }
                if (event.totalRolls <= 3) {
                    return pickVariant("lucky_" + suffix, 5);
                }
                if (event.totalRolls <= 12) {
                    return pickVariant("std_" + suffix, 5);
                }
                return pickVariant("hard_" + suffix, 5);

            case AutoEnchantResultEvent.STATUS_STOPPED_MANUAL:
                return pickVariant("manual_" + suffix, 4);

            case AutoEnchantResultEvent.STATUS_STOPPED_NO_COINS:
                return pickVariant("nocoins_" + suffix, 4);

            case AutoEnchantResultEvent.STATUS_ROLL_CONTINUE:
                // 1. Exclusive Partner 10% free-roll dialogue
                if (event.wasFreeRoll && isPartner) {
                    return pickVariant("freeroll_part", 6);
                }
                // 2. Bad luck streak milestone (10, 15, 20, 25...)
                if (event.totalRolls >= 10 && event.totalRolls % 5 == 0) {
                    return pickVariant("badluck_" + suffix, 5);
                }
                // 3. Class-specific reaction when rolling a purely negative enchantment
                if (event.rolledEnchantID > 0) {
                    ItemEnchantment rolled = EnchantmentRegistry.getEnchantment(event.rolledEnchantID);
                    if (rolled != null && !AutoEnchantMageContainerForm.isGoodEnchantment(rolled)) {
                        ItemClass cls = detectItemClass(item);
                        switch (cls) {
                            case MELEE:
                                return pickVariant("class_melee", 3);
                            case RANGED:
                                return pickVariant("class_ranged", 3);
                            case MAGIC:
                                return pickVariant("class_magic", 3);
                            case SUMMON:
                                return pickVariant("class_summon", 3);
                            case TOOL:
                                return pickVariant("class_tool", 3);
                            case TRINKET:
                                return pickVariant("class_trinket", 3);
                            default:
                                return "";
                        }
                    }
                }
                return "";

            default:
                return "";
        }
    }
}
