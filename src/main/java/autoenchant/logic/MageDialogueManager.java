package autoenchant.logic;

import autoenchant.containers.AutoEnchantMageContainerForm;
import autoenchant.containers.AutoEnchantResultEvent;
import necesse.engine.localization.Localization;
import necesse.engine.registries.EnchantmentRegistry;
import necesse.engine.util.GameRandom;
import necesse.gfx.forms.components.FormExpressionWheel.Expression;
import necesse.inventory.InventoryItem;
import necesse.inventory.enchants.Enchantable;
import necesse.inventory.enchants.ItemEnchantment;

import java.util.Set;

/**
 * Selects reactive Mage dialogues + native Necesse facial expressions (HAPPY, BLUSH,
 * SURPRISED, SAD, ANGRY, BORED) based on roll outcome, luck streak, Partner Mage status,
 * guaranteed QoL >= 15, free rolls, manual stops, out-of-coins, and 6-class item reactivity
 * (including when the player intentionally targets a negative/cursed enchantment).
 */
public class MageDialogueManager {

    public static class Reaction {
        public final String text;
        public final Expression expression;

        public Reaction(String text, Expression expression) {
            this.text = text;
            this.expression = expression;
        }
    }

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

    private Reaction pickClassBadEnchantReaction(InventoryItem item, Expression expr) {
        ItemClass cls = detectItemClass(item);
        switch (cls) {
            case MELEE:
                return new Reaction(pickVariant("class_melee", 3), expr);
            case RANGED:
                return new Reaction(pickVariant("class_ranged", 3), expr);
            case MAGIC:
                return new Reaction(pickVariant("class_magic", 3), expr);
            case SUMMON:
                return new Reaction(pickVariant("class_summon", 3), expr);
            case TOOL:
                return new Reaction(pickVariant("class_tool", 3), expr);
            case TRINKET:
                return new Reaction(pickVariant("class_trinket", 3), expr);
            default:
                return null;
        }
    }

    /**
     * Returns a localized Mage dialogue + matching native facial expression,
     * or null if no special reaction triggers on this event.
     */
    public Reaction getReactionForEvent(AutoEnchantResultEvent event, InventoryItem item, boolean isPartner) {
        if (event == null) {
            return null;
        }
        String suffix = isPartner ? "part" : "norm";

        switch (event.status) {
            case AutoEnchantResultEvent.STATUS_SUCCESS:
                // If the player intentionally targeted and rolled a negative/cursed enchantment!
                if (event.rolledEnchantID > 0) {
                    ItemEnchantment rolled = EnchantmentRegistry.getEnchantment(event.rolledEnchantID);
                    if (rolled != null && !AutoEnchantMageContainerForm.isGoodEnchantment(rolled)) {
                        Reaction curseReaction = pickClassBadEnchantReaction(item, Expression.SURPRISED);
                        if (curseReaction != null) {
                            return curseReaction;
                        }
                    }
                }
                if (event.wasGuaranteed) {
                    return new Reaction(
                            pickVariant("guar_" + suffix, 4),
                            isPartner ? Expression.BLUSH : Expression.HAPPY
                    );
                }
                if (event.totalRolls <= 3) {
                    return new Reaction(
                            pickVariant("lucky_" + suffix, 5),
                            isPartner ? Expression.BLUSH : Expression.SURPRISED
                    );
                }
                if (event.totalRolls <= 12) {
                    return new Reaction(
                            pickVariant("std_" + suffix, 5),
                            isPartner ? Expression.BLUSH : Expression.HAPPY
                    );
                }
                return new Reaction(
                        pickVariant("hard_" + suffix, 5),
                        isPartner ? Expression.BLUSH : Expression.SURPRISED
                );

            case AutoEnchantResultEvent.STATUS_STOPPED_MANUAL:
                return new Reaction(
                        pickVariant("manual_" + suffix, 4),
                        isPartner ? Expression.HAPPY : Expression.BORED
                );

            case AutoEnchantResultEvent.STATUS_STOPPED_NO_COINS:
                return new Reaction(
                        pickVariant("nocoins_" + suffix, 4),
                        isPartner ? Expression.SAD : Expression.BORED
                );

            case AutoEnchantResultEvent.STATUS_ROLL_CONTINUE:
                // 1. Exclusive Partner 10% free-roll dialogue (BLUSH!)
                if (event.wasFreeRoll && isPartner) {
                    return new Reaction(pickVariant("freeroll_part", 6), Expression.BLUSH);
                }
                // 2. Bad luck streak milestone (10, 15, 20, 25...)
                if (event.totalRolls >= 10 && event.totalRolls % 5 == 0) {
                    return new Reaction(
                            pickVariant("badluck_" + suffix, 5),
                            isPartner ? Expression.SAD : Expression.ANGRY
                    );
                }
                // 3. Class-specific reaction when rolling a purely negative enchantment
                if (event.rolledEnchantID > 0) {
                    ItemEnchantment rolled = EnchantmentRegistry.getEnchantment(event.rolledEnchantID);
                    if (rolled != null && !AutoEnchantMageContainerForm.isGoodEnchantment(rolled)) {
                        return pickClassBadEnchantReaction(item, Expression.BORED);
                    }
                }
                return null;

            default:
                return null;
        }
    }

    /**
     * Returns a localized Mage dialogue + matching native facial expression when the player
     * uses the native manual "Enchant!" button.
     */
    public Reaction getReactionForManualEnchant(InventoryItem item, int rolledEnchantID, int manualRolls, boolean isPartner) {
        if (item == null || rolledEnchantID <= 0) {
            return null;
        }
        String suffix = isPartner ? "part" : "norm";
        ItemEnchantment rolled = EnchantmentRegistry.getEnchantment(rolledEnchantID);
        boolean good = rolled != null && AutoEnchantMageContainerForm.isGoodEnchantment(rolled);

        if (!good) {
            if (manualRolls >= 10 && manualRolls % 5 == 0) {
                return new Reaction(
                        pickVariant("badluck_" + suffix, 5),
                        isPartner ? Expression.SAD : Expression.ANGRY
                );
            }
            Reaction badClass = pickClassBadEnchantReaction(item, Expression.BORED);
            if (badClass != null) {
                return badClass;
            }
            return new Reaction(
                    pickVariant("badluck_" + suffix, 5),
                    isPartner ? Expression.SAD : Expression.BORED
            );
        }

        if (manualRolls <= 3) {
            return new Reaction(
                    pickVariant("lucky_" + suffix, 5),
                    isPartner ? Expression.BLUSH : Expression.SURPRISED
            );
        }
        if (manualRolls <= 12) {
            return new Reaction(
                    pickVariant("std_" + suffix, 5),
                    isPartner ? Expression.BLUSH : Expression.HAPPY
            );
        }
        return new Reaction(
                pickVariant("hard_" + suffix, 5),
                isPartner ? Expression.BLUSH : Expression.SURPRISED
        );
    }
}
