package autoenchant;

import autoenchant.commands.AutoEnchantClientCommand;
import autoenchant.config.AutoEnchantClientPrefs;
import autoenchant.containers.AutoEnchantMageContainer;
import autoenchant.containers.AutoEnchantMageContainerForm;
import autoenchant.containers.AutoEnchantResultEvent;
import necesse.engine.commands.CommandsManager;
import necesse.engine.modLoader.annotations.ModEntry;
import necesse.engine.network.PacketReader;
import necesse.engine.registries.ContainerRegistry;
import necesse.entity.mobs.friendly.human.humanShop.MageHumanMob;
import necesse.entity.mobs.friendly.human.humanShop.ShopContainerData;
import necesse.inventory.container.events.ContainerEventRegistry;

@ModEntry
public class AutoEnchantMod {

    public static int AUTO_ENCHANT_MAGE_CONTAINER;

    public void init() {
        System.out.println("[Auto Enchant] Mod initialized for Necesse 1.4.0!");
        AutoEnchantClientPrefs.load();

        ContainerEventRegistry.registerUpdate(AutoEnchantResultEvent.class);

        AUTO_ENCHANT_MAGE_CONTAINER = ContainerRegistry.registerMobContainer(
                (client, uniqueSeed, mob, content) -> new AutoEnchantMageContainerForm(
                        client,
                        new AutoEnchantMageContainer(client.getClient(), uniqueSeed, (MageHumanMob) mob, new PacketReader(content), null)
                ),
                (client, uniqueSeed, mob, content, serverObject) -> new AutoEnchantMageContainer(
                        client,
                        uniqueSeed,
                        (MageHumanMob) mob,
                        new PacketReader(content),
                        (ShopContainerData) serverObject
                )
        );
    }

    public void initResources() {
        // Locale files under resources/locale/*.lang are loaded automatically
    }

    public void postInit() {
        CommandsManager.registerClientCommand(new AutoEnchantClientCommand());
    }
}
