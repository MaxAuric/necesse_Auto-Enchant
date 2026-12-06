package autoenchant;

import necesse.engine.modLoader.annotations.ModEntry;

@ModEntry
public class AutoEnchantMod {

    public void init() {
        System.out.println("[Auto Enchant] Mod initialized for Necesse 1.4.0!");
    }

    public void initResources() {
        // Locale files under resources/locale/*.lang are loaded automatically
    }

    public void postInit() {
        // Phase 2+ hooks and registries
    }
}
