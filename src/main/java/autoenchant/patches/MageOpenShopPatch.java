package autoenchant.patches;

import autoenchant.AutoEnchantMod;
import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.engine.network.packet.PacketOpenContainer;
import necesse.engine.network.server.Server;
import necesse.engine.network.server.ServerClient;
import necesse.entity.mobs.friendly.human.humanShop.MageHumanMob;
import necesse.inventory.container.mob.MageContainer;
import net.bytebuddy.asm.Advice;

/**
 * Redirects MageHumanMob.getOpenShopPacket to open AutoEnchantMageContainer
 * while preserving 100% of native Mage shop, dialogue, and quest functionality.
 */
@ModMethodPatch(
        target = MageHumanMob.class,
        name = "getOpenShopPacket",
        arguments = {Server.class, ServerClient.class}
)
public class MageOpenShopPatch {

    @Advice.OnMethodExit
    static void onExit(
            @Advice.This MageHumanMob mage,
            @Advice.Argument(1) ServerClient client,
            @Advice.Return(readOnly = false) PacketOpenContainer packet
    ) {
        packet = createAutoEnchantPacket(mage, client);
    }

    public static PacketOpenContainer createAutoEnchantPacket(MageHumanMob mage, ServerClient client) {
        return MageContainer.getMageContainerContent(mage, client)
                .getPacket(AutoEnchantMod.AUTO_ENCHANT_MAGE_CONTAINER, mage);
    }
}
