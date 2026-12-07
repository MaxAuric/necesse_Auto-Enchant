package autoenchant.containers;

import autoenchant.logic.AutoEnchantMath;
import necesse.engine.network.NetworkClient;
import necesse.engine.network.Packet;
import necesse.engine.network.PacketReader;
import necesse.engine.network.PacketWriter;
import necesse.engine.network.server.ServerClient;
import necesse.engine.registries.ItemRegistry;
import necesse.engine.util.GameRandom;
import necesse.entity.mobs.friendly.human.humanShop.MageHumanMob;
import necesse.entity.mobs.friendly.human.humanShop.ShopContainerData;
import necesse.inventory.InventoryItem;
import necesse.inventory.container.customAction.ContainerCustomAction;
import necesse.inventory.container.customAction.EmptyCustomAction;
import necesse.inventory.container.mob.MageContainer;
import necesse.inventory.container.slots.ContainerSlot;
import necesse.inventory.enchants.Enchantable;
import necesse.inventory.item.Item;

import java.util.HashSet;
import java.util.Set;

/**
 * Extended MageContainer running the authoritative 1-second-per-roll Auto-Enchant loop
 * on the server with QoL luck scaling and Partner Mage Option C bonuses.
 */
public class AutoEnchantMageContainer extends MageContainer {

    public final StartAutoEnchantAction startAutoEnchant;
    public final EmptyCustomAction stopAutoEnchant;

    // Server-side authoritative auto-enchant session state
    private boolean autoEnchanting = false;
    private final Set<Integer> targetEnchantIDs = new HashSet<>();
    private Item lockedItemType = null;
    private long nextRollTimeMs = 0L;
    private int totalRolls = 0;
    private int totalCoinsSpent = 0;

    public AutoEnchantMageContainer(
            NetworkClient client,
            int uniqueSeed,
            MageHumanMob mageMob,
            PacketReader contentReader,
            ShopContainerData serverData
    ) {
        super(client, uniqueSeed, mageMob, contentReader, serverData);

        this.startAutoEnchant = this.registerAction(new StartAutoEnchantAction(client));
        this.stopAutoEnchant = this.registerAction(new EmptyCustomAction() {
            @Override
            protected void run() {
                if (client.isServer() && autoEnchanting) {
                    autoEnchanting = false;
                    sendResultEvent(AutoEnchantResultEvent.STATUS_STOPPED_MANUAL, -1, 0, false, false);
                }
            }
        });
    }

    public AutoEnchantMath.RomanceTier getRomanceTier() {
        boolean official = this.client != null
                && this.client.relationshipData != null
                && this.mageMob != null
                && this.client.relationshipData.isInRelationshipWithSettler(this.mageMob.getUniqueID());
        return AutoEnchantMath.getRomanceTier(this.romanceLevel, official);
    }

    public boolean isPartnerMage() {
        return getRomanceTier().hasRomance();
    }

    public int getEffectiveQoL() {
        return AutoEnchantMath.getEffectiveQoL(this.settlerQualityOfLife, getRomanceTier());
    }

    @Override
    public int getEnchantCost() {
        int vanillaCost = super.getEnchantCost();
        return AutoEnchantMath.getAdjustedCost(vanillaCost, getRomanceTier());
    }

    public class StartAutoEnchantAction extends ContainerCustomAction {
        private final NetworkClient client;

        public StartAutoEnchantAction(NetworkClient client) {
            this.client = client;
        }

        public void runAndSend(Set<Integer> enchantIDs) {
            Packet packet = new Packet();
            PacketWriter writer = new PacketWriter(packet);
            writer.putNextShortUnsigned(enchantIDs != null ? enchantIDs.size() : 0);
            if (enchantIDs != null) {
                for (Integer id : enchantIDs) {
                    writer.putNextInt(id != null ? id : 0);
                }
            }
            this.runAndSendAction(packet);
        }

        @Override
        public void executePacket(PacketReader reader) {
            int count = reader.getNextShortUnsigned();
            Set<Integer> parsed = new HashSet<>();
            for (int i = 0; i < count; i++) {
                int id = reader.getNextInt();
                if (id > 0) {
                    parsed.add(id);
                }
            }

            if (!this.client.isServer()) {
                return;
            }
            if (parsed.isEmpty() || !isItemEnchantable()) {
                autoEnchanting = false;
                return;
            }
            ContainerSlot slot = getSlot(ENCHANT_SLOT);
            InventoryItem item = slot.getItem();
            if (item == null || !(item.item instanceof Enchantable)) {
                autoEnchanting = false;
                return;
            }
            Enchantable<?> enchantable = (Enchantable<?>) item.item;
            if (parsed.contains(enchantable.getEnchantmentID(item))) {
                autoEnchanting = false;
                sendResultEvent(AutoEnchantResultEvent.STATUS_ALREADY_HAS_TARGET, enchantable.getEnchantmentID(item), 0, false, false);
                return;
            }

            targetEnchantIDs.clear();
            targetEnchantIDs.addAll(parsed);
            lockedItemType = item.item;
            totalRolls = 0;
            totalCoinsSpent = 0;
            autoEnchanting = true;
            // Execute the first roll right away, then 1 roll every 1000 ms
            nextRollTimeMs = System.currentTimeMillis();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.client.isServer() || !this.autoEnchanting) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now < this.nextRollTimeMs) {
            return;
        }
        performServerAutoRoll(now);
    }

    private void performServerAutoRoll(long now) {
        ContainerSlot slot = this.getSlot(this.ENCHANT_SLOT);
        InventoryItem item = slot.getItem();
        if (item == null || !(item.item instanceof Enchantable) || item.item != this.lockedItemType) {
            this.autoEnchanting = false;
            sendResultEvent(AutoEnchantResultEvent.STATUS_STOPPED_ITEM_CHANGED, -1, 0, false, false);
            return;
        }

        Enchantable<?> enchantable = (Enchantable<?>) item.item;
        if (this.targetEnchantIDs.contains(enchantable.getEnchantmentID(item))) {
            this.autoEnchanting = false;
            sendResultEvent(AutoEnchantResultEvent.STATUS_ALREADY_HAS_TARGET, enchantable.getEnchantmentID(item), 0, false, false);
            return;
        }

        int cost = this.getEnchantCost();
        Item coinItem = ItemRegistry.getItem("coin");
        int availableCoins = this.client.playerMob.getInv().main.getAmount(
                this.client.playerMob.getLevel(),
                this.client.playerMob,
                coinItem,
                "buy"
        );
        if (availableCoins < cost) {
            this.autoEnchanting = false;
            sendResultEvent(AutoEnchantResultEvent.STATUS_STOPPED_NO_COINS, -1, 0, false, false);
            return;
        }

        AutoEnchantMath.RomanceTier romanceTier = getRomanceTier();
        boolean freeRoll = romanceTier.freeRollChance > 0.0f
                && cost > 0
                && GameRandom.globalRandom.getChance(romanceTier.freeRollChance);
        int costPaid = freeRoll ? 0 : cost;

        if (costPaid > 0) {
            this.client.playerMob.getInv().main.removeItems(
                    this.client.playerMob.getLevel(),
                    this.client.playerMob,
                    coinItem,
                    costPaid,
                    "buy"
            );
            ServerClient sc = this.client.getServerClient();
            if (sc != null) {
                sc.newStats.money_spent.increment(costPaid);
            }
        }

        boolean guaranteed = getEffectiveQoL() >= AutoEnchantMath.GUARANTEED_QOL_THRESHOLD;
        int rolledID = AutoEnchantMath.rollEnchantment(
                GameRandom.globalRandom,
                item,
                this.targetEnchantIDs,
                this.settlerHappiness,
                this.settlerQualityOfLife,
                romanceTier
        );

        enchantable.setEnchantment(item, rolledID);
        slot.markDirty();

        ServerClient sc = this.client.getServerClient();
        if (sc != null && sc.achievementsLoaded()) {
            sc.achievements().ENCHANT_ITEM.markCompleted(sc);
        }

        this.totalRolls++;
        this.totalCoinsSpent += costPaid;

        // Play native enchant sound/response on client
        Packet responsePacket = new Packet();
        InventoryItem.addPacketContent(item, new PacketWriter(responsePacket));
        this.enchantButtonResponse.runAndSend(responsePacket);

        if (this.targetEnchantIDs.contains(rolledID)) {
            this.autoEnchanting = false;
            sendResultEvent(AutoEnchantResultEvent.STATUS_SUCCESS, rolledID, costPaid, freeRoll, guaranteed);
        } else {
            this.nextRollTimeMs = now + AutoEnchantMath.ROLL_INTERVAL_MS;
            sendResultEvent(AutoEnchantResultEvent.STATUS_ROLL_CONTINUE, rolledID, costPaid, freeRoll, guaranteed);
        }
    }

    private void sendResultEvent(int status, int rolledEnchantID, int costPaid, boolean wasFreeRoll, boolean wasGuaranteed) {
        if (this.client.isServer()) {
            ServerClient sc = this.client.getServerClient();
            if (sc != null) {
                new AutoEnchantResultEvent(
                        status,
                        rolledEnchantID,
                        costPaid,
                        wasFreeRoll,
                        wasGuaranteed,
                        this.totalRolls,
                        this.totalCoinsSpent
                ).applyAndSendToClient(sc);
            }
        }
    }

    @Override
    public void onClose() {
        this.autoEnchanting = false;
        super.onClose();
    }
}
