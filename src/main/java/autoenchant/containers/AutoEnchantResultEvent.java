package autoenchant.containers;

import necesse.engine.network.PacketReader;
import necesse.engine.network.PacketWriter;
import necesse.inventory.container.events.ContainerEvent;

/**
 * Syncs each server-side Auto-Enchant roll result or stop reason back to the client UI.
 */
public class AutoEnchantResultEvent extends ContainerEvent {

    public static final int STATUS_ROLL_CONTINUE = 0;
    public static final int STATUS_SUCCESS = 1;
    public static final int STATUS_STOPPED_MANUAL = 2;
    public static final int STATUS_STOPPED_NO_COINS = 3;
    public static final int STATUS_STOPPED_ITEM_CHANGED = 4;
    public static final int STATUS_ALREADY_HAS_TARGET = 5;

    public final int status;
    public final int rolledEnchantID;
    public final int costPaid;
    public final boolean wasFreeRoll;
    public final boolean wasGuaranteed;
    public final int totalRolls;
    public final int totalCoinsSpent;

    public AutoEnchantResultEvent(
            int status,
            int rolledEnchantID,
            int costPaid,
            boolean wasFreeRoll,
            boolean wasGuaranteed,
            int totalRolls,
            int totalCoinsSpent
    ) {
        this.status = status;
        this.rolledEnchantID = rolledEnchantID;
        this.costPaid = costPaid;
        this.wasFreeRoll = wasFreeRoll;
        this.wasGuaranteed = wasGuaranteed;
        this.totalRolls = totalRolls;
        this.totalCoinsSpent = totalCoinsSpent;
    }

    public AutoEnchantResultEvent(PacketReader reader) {
        super(reader);
        this.status = reader.getNextByteUnsigned();
        this.rolledEnchantID = reader.getNextInt();
        this.costPaid = reader.getNextInt();
        this.wasFreeRoll = reader.getNextBoolean();
        this.wasGuaranteed = reader.getNextBoolean();
        this.totalRolls = reader.getNextInt();
        this.totalCoinsSpent = reader.getNextInt();
    }

    @Override
    public void write(PacketWriter writer) {
        writer.putNextByteUnsigned(this.status);
        writer.putNextInt(this.rolledEnchantID);
        writer.putNextInt(this.costPaid);
        writer.putNextBoolean(this.wasFreeRoll);
        writer.putNextBoolean(this.wasGuaranteed);
        writer.putNextInt(this.totalRolls);
        writer.putNextInt(this.totalCoinsSpent);
    }
}
