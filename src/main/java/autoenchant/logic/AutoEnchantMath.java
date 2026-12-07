package autoenchant.logic;

import necesse.engine.registries.EnchantmentRegistry;
import necesse.engine.util.GameRandom;
import necesse.engine.util.TicketSystemList;
import necesse.inventory.InventoryItem;
import necesse.inventory.container.mob.MageContainer;
import necesse.inventory.enchants.Enchantable;
import necesse.inventory.enchants.ItemEnchantment;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Core probability & bonus math for Auto Enchant:
 * - No gacha pity: every roll is an independent probabilistic trial.
 * - Effective QoL = mageQoL + romanceTier.qolBonus.
 * - QoL <= 4: exact vanilla probability (pBase).
 * - QoL 5..11: smooth convex curve up to ~75% (pBase + ((effectiveQoL - 4) / 8)^1.45 * (0.80 - pBase)).
 * - QoL >= 12: 100% guaranteed target enchantment.
 * - 2-Stage Romance Bonus:
 *     - DATING (flower given / romance missions in progress): +1 QoL, -5% cost, 5% free roll.
 *     - OFFICIAL (relationship formalized after missions):    +2 QoL, -10% cost, 10% free roll.
 */
public class AutoEnchantMath {

    public enum RomanceTier {
        NONE(0, 1.00f, 0.00f),
        DATING(1, 0.95f, 0.05f),
        OFFICIAL(2, 0.90f, 0.10f);

        public final int qolBonus;
        public final float costMultiplier;
        public final float freeRollChance;

        RomanceTier(int qolBonus, float costMultiplier, float freeRollChance) {
            this.qolBonus = qolBonus;
            this.costMultiplier = costMultiplier;
            this.freeRollChance = freeRollChance;
        }

        public boolean hasRomance() {
            return this != NONE;
        }
    }

    public static final int BASE_QOL_THRESHOLD = 4;
    public static final int GUARANTEED_QOL_THRESHOLD = 12;
    public static final long ROLL_INTERVAL_MS = 1000L;

    public static RomanceTier getRomanceTier(int romanceLevel, boolean isOfficialRelationship) {
        if (isOfficialRelationship) {
            return RomanceTier.OFFICIAL;
        }
        if (romanceLevel >= 1) {
            return RomanceTier.DATING;
        }
        return RomanceTier.NONE;
    }

    public static int getEffectiveQoL(int mageQoL, RomanceTier tier) {
        int bonus = (tier != null) ? tier.qolBonus : 0;
        return Math.max(0, mageQoL) + bonus;
    }

    public static int getAdjustedCost(int vanillaCost, RomanceTier tier) {
        if (vanillaCost <= 0) {
            return 0;
        }
        if (tier != null && tier.hasRomance()) {
            return Math.max(1, Math.round(vanillaCost * tier.costMultiplier));
        }
        return vanillaCost;
    }

    /**
     * Computes the vanilla base probability (0..1) of rolling any enchantment in targetIDs
     * for the given item using Necesse's valid enchantment pool.
     */
    public static double computeBaseTargetProbability(InventoryItem item, Set<Integer> targetIDs) {
        if (item == null || !(item.item instanceof Enchantable) || targetIDs == null || targetIDs.isEmpty()) {
            return 0.0;
        }
        Enchantable<?> enchantable = (Enchantable<?>) item.item;
        Set<Integer> validIDs = enchantable.getValidEnchantmentIDs(item);
        if (validIDs == null || validIDs.isEmpty()) {
            return 0.0;
        }
        int currentID = enchantable.getEnchantmentID(item);
        int poolCount = 0;
        int targetCount = 0;
        for (Integer id : validIDs) {
            if (id == null || id == 0 || id == currentID) {
                continue;
            }
            ItemEnchantment ench = EnchantmentRegistry.getEnchantment(id);
            if (ench == null || ench.getID() == 0) {
                continue;
            }
            poolCount++;
            if (targetIDs.contains(id)) {
                targetCount++;
            }
        }
        if (poolCount <= 0 || targetCount <= 0) {
            return 0.0;
        }
        return Math.min(1.0, (double) targetCount / (double) poolCount);
    }

    /**
     * Applies the QoL luck curve to pBase.
     */
    public static double computeFinalTargetProbability(double pBase, int effectiveQoL) {
        if (pBase <= 0.0) {
            return 0.0;
        }
        if (effectiveQoL >= GUARANTEED_QOL_THRESHOLD) {
            return 1.0;
        }
        if (effectiveQoL <= BASE_QOL_THRESHOLD) {
            return pBase;
        }
        double span = (double) (GUARANTEED_QOL_THRESHOLD - BASE_QOL_THRESHOLD);
        double t = (effectiveQoL - BASE_QOL_THRESHOLD) / span;
        double bonus = Math.pow(t, 1.45) * Math.max(0.0, 0.80 - pBase);
        return Math.min(0.99, pBase + bonus);
    }

    /**
     * Performs a single independent enchantment roll using the QoL luck probability.
     * Never forces pity; returns a valid enchantment ID different from the current one if possible.
     */
    public static int rollEnchantment(
            GameRandom random,
            InventoryItem item,
            Set<Integer> targetIDs,
            int settlerHappiness,
            int mageQoL,
            RomanceTier romanceTier
    ) {
        if (item == null || !(item.item instanceof Enchantable)) {
            return 0;
        }
        Enchantable<?> enchantable = (Enchantable<?>) item.item;
        int currentID = enchantable.getEnchantmentID(item);
        int effectiveQoL = getEffectiveQoL(mageQoL, romanceTier);
        double pBase = computeBaseTargetProbability(item, targetIDs);
        double pFinal = computeFinalTargetProbability(pBase, effectiveQoL);

        // Build valid target list & fallback non-target list
        Set<Integer> validIDs = enchantable.getValidEnchantmentIDs(item);
        List<Integer> validTargets = new ArrayList<>();
        List<Integer> validNonTargets = new ArrayList<>();
        for (Integer id : validIDs) {
            if (id == null || id == 0 || id == currentID) {
                continue;
            }
            ItemEnchantment ench = EnchantmentRegistry.getEnchantment(id);
            if (ench == null || ench.getID() == 0) {
                continue;
            }
            if (targetIDs != null && targetIDs.contains(id)) {
                validTargets.add(id);
            } else {
                validNonTargets.add(id);
            }
        }

        // Check if this independent roll hits a target enchantment
        if (!validTargets.isEmpty() && (pFinal >= 1.0 || random.getChance((float) pFinal))) {
            return validTargets.get(random.nextInt(validTargets.size()));
        }

        // Otherwise roll from Necesse's native biased lottery (preferring non-target so odds stay exact)
        float weight = MageContainer.getEnchantmentLotteryWeight(settlerHappiness, mageQoL);
        TicketSystemList<ItemEnchantment> lottery = MageContainer.getBiasedEnchantmentLottery(item, weight);
        if (lottery != null && !validNonTargets.isEmpty()) {
            // Try up to 6 times to pick a non-target from vanilla lottery for authentic distribution
            for (int i = 0; i < 6; i++) {
                ItemEnchantment rolled = lottery.getRandomObject(random);
                if (rolled != null && rolled.getID() != 0 && rolled.getID() != currentID
                        && (targetIDs == null || !targetIDs.contains(rolled.getID()))) {
                    return rolled.getID();
                }
            }
            return validNonTargets.get(random.nextInt(validNonTargets.size()));
        }

        if (!validTargets.isEmpty()) {
            return validTargets.get(random.nextInt(validTargets.size()));
        }
        return enchantable.getRandomEnchantmentID(random, item);
    }
}
