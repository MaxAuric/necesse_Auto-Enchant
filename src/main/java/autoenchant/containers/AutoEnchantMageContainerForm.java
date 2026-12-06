package autoenchant.containers;

import autoenchant.logic.AutoEnchantMath;
import necesse.engine.gameLoop.tickManager.TickManager;
import necesse.engine.localization.Localization;
import necesse.engine.network.client.Client;
import necesse.engine.registries.EnchantmentRegistry;
import necesse.engine.window.GameWindow;
import necesse.entity.mobs.PlayerMob;
import necesse.gfx.GameBackground;
import necesse.gfx.forms.Form;
import necesse.gfx.forms.components.FormContentBox;
import necesse.gfx.forms.components.FormInputSize;
import necesse.gfx.forms.components.FormLabel;
import necesse.gfx.forms.components.FormTextButton;
import necesse.gfx.forms.presets.containerComponent.mob.MageContainerForm;
import necesse.gfx.gameFont.FontOptions;
import necesse.gfx.ui.ButtonColor;
import necesse.inventory.InventoryItem;
import necesse.inventory.enchants.Enchantable;
import necesse.inventory.enchants.ItemEnchantment;
import necesse.inventory.item.Item;

import java.awt.Color;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Extended MageContainerForm attaching the Auto-Enchant side panel to the right of
 * the Mage's Enchant form.
 * Phase 2 provides single-target selection, live QoL/Partner/chance readout, and the
 * Auto-Enchant / Stop controls to verify all server mechanics in-game.
 * Phase 3 will expand this panel into the full 3-tab UI (Target, Multiple, History).
 */
public class AutoEnchantMageContainerForm extends MageContainerForm<AutoEnchantMageContainer> {

    private static final int SIDE_W = 248;
    private static final int SIDE_H = 310;

    private Form sideForm;
    private FormLabel qolLabel;
    private FormLabel partnerLabel;
    private FormLabel chanceLabel;
    private FormLabel statusLabel;
    private FormContentBox enchantListBox;
    private FormTextButton startStopBtn;

    private Item lastSlotItemType = null;
    private int lastSlotEnchantID = -1;
    private int selectedEnchantID = -1;
    private boolean isAutoRunning = false;

    public AutoEnchantMageContainerForm(Client client, AutoEnchantMageContainer container) {
        super(client, container);

        container.onEvent(AutoEnchantResultEvent.class, this::handleAutoResult);
    }

    @Override
    protected void init() {
        super.init();

        this.sideForm = this.addComponent(new Form("autoEnchantSide", SIDE_W, SIDE_H));
        this.sideForm.setHidden(true);

        this.sideForm.addComponent(new FormLabel(
                Localization.translate("autoenchant", "title"),
                new FontOptions(17),
                FormLabel.ALIGN_MID,
                SIDE_W / 2,
                8,
                SIDE_W - 16
        ));

        this.qolLabel = this.sideForm.addComponent(new FormLabel(
                "",
                new FontOptions(12),
                FormLabel.ALIGN_LEFT,
                10,
                30,
                SIDE_W - 20
        ));

        this.partnerLabel = this.sideForm.addComponent(new FormLabel(
                "",
                new FontOptions(11).color(new Color(255, 160, 200)),
                FormLabel.ALIGN_LEFT,
                10,
                44,
                SIDE_W - 20
        ));

        this.chanceLabel = this.sideForm.addComponent(new FormLabel(
                "",
                new FontOptions(13).color(new Color(140, 235, 160)),
                FormLabel.ALIGN_LEFT,
                10,
                60,
                SIDE_W - 20
        ));

        this.enchantListBox = this.sideForm.addComponent(
                new FormContentBox(10, 78, SIDE_W - 20, 162, GameBackground.form)
        );

        this.statusLabel = this.sideForm.addComponent(new FormLabel(
                "",
                new FontOptions(12).color(new Color(220, 220, 220)),
                FormLabel.ALIGN_MID,
                SIDE_W / 2,
                246,
                SIDE_W - 16
        ));

        this.startStopBtn = this.sideForm.addComponent(new FormTextButton(
                Localization.translate("autoenchant", "start"),
                10,
                268,
                SIDE_W - 20,
                FormInputSize.SIZE_32,
                ButtonColor.GREEN
        ));
        this.startStopBtn.onClicked(e -> {
            if (this.isAutoRunning) {
                this.container.stopAutoEnchant.runAndSend();
            } else if (this.selectedEnchantID > 0) {
                this.isAutoRunning = true;
                this.statusLabel.setText("...");
                this.container.startAutoEnchant.runAndSend(Collections.singleton(this.selectedEnchantID));
                updateControlsState();
            }
        });

        positionSideForm();
    }

    private void positionSideForm() {
        if (this.sideForm != null && this.enchantForm != null) {
            this.sideForm.setPosition(
                    this.enchantForm.getX() + this.enchantForm.getWidth() + 8,
                    this.enchantForm.getY()
            );
        }
    }

    @Override
    public void onWindowResized(GameWindow window) {
        super.onWindowResized(window);
        positionSideForm();
    }

    @Override
    public void draw(TickManager tickManager, PlayerMob perspective, Rectangle renderBox) {
        boolean enchantVisible = this.enchantForm != null && !this.enchantForm.isHidden() && this.isCurrent(this.enchantForm);
        if (this.sideForm != null) {
            this.sideForm.setHidden(!enchantVisible);
            if (enchantVisible) {
                positionSideForm();
                syncSlotAndPanel();
            }
        }
        super.draw(tickManager, perspective, renderBox);
    }

    private void syncSlotAndPanel() {
        InventoryItem item = this.container.getSlot(this.container.ENCHANT_SLOT).getItem();
        Item currentType = (item != null && item.item instanceof Enchantable) ? item.item : null;
        int currentEnchID = (item != null && item.item instanceof Enchantable)
                ? ((Enchantable<?>) item.item).getEnchantmentID(item)
                : -1;

        if (currentType != this.lastSlotItemType) {
            this.lastSlotItemType = currentType;
            this.lastSlotEnchantID = currentEnchID;
            this.selectedEnchantID = -1;
            this.isAutoRunning = false;
            this.statusLabel.setText("");
            rebuildEnchantmentList(item);
        } else if (currentEnchID != this.lastSlotEnchantID) {
            this.lastSlotEnchantID = currentEnchID;
            updateChanceAndHeaders(item);
            updateControlsState();
        } else {
            updateChanceAndHeaders(item);
        }
    }

    private void rebuildEnchantmentList(InventoryItem item) {
        this.enchantListBox.clearComponents();
        int innerW = this.enchantListBox.getWidth() - this.enchantListBox.getScrollBarWidth() - 10;

        if (item == null || !(item.item instanceof Enchantable)) {
            this.enchantListBox.addComponent(new FormLabel(
                    Localization.translate("autoenchant", "selecthint"),
                    new FontOptions(12),
                    FormLabel.ALIGN_MID,
                    innerW / 2,
                    64,
                    innerW - 8
            ));
            this.enchantListBox.setContentBox(new Rectangle(0, 0, innerW, 140));
            updateChanceAndHeaders(null);
            updateControlsState();
            return;
        }

        Enchantable<?> enchantable = (Enchantable<?>) item.item;
        Set<Integer> validIDs = enchantable.getValidEnchantmentIDs(item);
        List<ItemEnchantment> list = new ArrayList<>();
        for (Integer id : validIDs) {
            if (id == null || id == 0) {
                continue;
            }
            ItemEnchantment ench = EnchantmentRegistry.getEnchantment(id);
            if (ench != null && ench.getID() != 0) {
                list.add(ench);
            }
        }
        list.sort(Comparator.comparing(e -> e.getDisplayName().toLowerCase(Locale.ROOT)));

        int y = 4;
        for (ItemEnchantment ench : list) {
            final int id = ench.getID();
            boolean isSelected = (id == this.selectedEnchantID);
            FormTextButton btn = this.enchantListBox.addComponent(new FormTextButton(
                    ench.getDisplayName(),
                    2,
                    y,
                    innerW - 4,
                    FormInputSize.SIZE_20,
                    isSelected ? ButtonColor.GREEN : ButtonColor.BASE
            ));
            btn.onClicked(e -> {
                if (!this.isAutoRunning) {
                    this.selectedEnchantID = id;
                    rebuildEnchantmentList(item);
                }
            });
            y += 24;
        }
        this.enchantListBox.setContentBox(new Rectangle(0, 0, innerW, Math.max(y + 4, 140)));
        updateChanceAndHeaders(item);
        updateControlsState();
    }

    private void updateChanceAndHeaders(InventoryItem item) {
        boolean partner = this.container.isPartnerMage();
        int effQoL = this.container.getEffectiveQoL();
        this.qolLabel.setText(Localization.translate("autoenchant", "qol", "qol", effQoL));
        this.partnerLabel.setText(partner ? Localization.translate("autoenchant", "partnerbonus") : "");

        if (item == null || this.selectedEnchantID <= 0) {
            this.chanceLabel.setText(Localization.translate("autoenchant", "selecthint"));
            return;
        }
        Set<Integer> targets = new HashSet<>();
        targets.add(this.selectedEnchantID);
        double pBase = AutoEnchantMath.computeBaseTargetProbability(item, targets);
        double pFinal = AutoEnchantMath.computeFinalTargetProbability(pBase, effQoL);
        if (pFinal >= 1.0) {
            this.chanceLabel.setText(Localization.translate("autoenchant", "guaranteed"));
        } else {
            String pct = String.format(Locale.US, "%.1f", pFinal * 100.0);
            this.chanceLabel.setText(Localization.translate("autoenchant", "chance", "pct", pct));
        }
    }

    private void updateControlsState() {
        InventoryItem item = this.container.getSlot(this.container.ENCHANT_SLOT).getItem();
        boolean validItem = item != null && item.item instanceof Enchantable;
        boolean alreadyHas = validItem && this.selectedEnchantID > 0
                && ((Enchantable<?>) item.item).getEnchantmentID(item) == this.selectedEnchantID;

        if (this.isAutoRunning) {
            this.startStopBtn.setText(Localization.translate("autoenchant", "stop"));
            this.startStopBtn.color = ButtonColor.RED;
            this.startStopBtn.setActive(true);
        } else {
            this.startStopBtn.setText(Localization.translate("autoenchant", "start"));
            this.startStopBtn.color = ButtonColor.GREEN;
            this.startStopBtn.setActive(validItem && this.selectedEnchantID > 0 && !alreadyHas);
            if (alreadyHas) {
                this.statusLabel.setText(Localization.translate("autoenchant", "alreadyhas"));
            }
        }
    }

    private void handleAutoResult(AutoEnchantResultEvent event) {
        String enchName = "";
        if (event.rolledEnchantID > 0) {
            ItemEnchantment e = EnchantmentRegistry.getEnchantment(event.rolledEnchantID);
            if (e != null) {
                enchName = e.getDisplayName();
            }
        }
        String freeTag = event.wasFreeRoll ? (" [" + Localization.translate("autoenchant", "freeroll") + "]") : "";

        switch (event.status) {
            case AutoEnchantResultEvent.STATUS_ROLL_CONTINUE:
                this.statusLabel.setText("#" + event.totalRolls + ": " + enchName + freeTag);
                break;
            case AutoEnchantResultEvent.STATUS_SUCCESS:
                this.isAutoRunning = false;
                this.statusLabel.setText("#" + event.totalRolls + " OK: " + enchName + freeTag);
                break;
            case AutoEnchantResultEvent.STATUS_STOPPED_MANUAL:
                this.isAutoRunning = false;
                this.statusLabel.setText(Localization.translate("autoenchant", "rolls", "count", event.totalRolls));
                break;
            case AutoEnchantResultEvent.STATUS_STOPPED_NO_COINS:
                this.isAutoRunning = false;
                this.statusLabel.setText(Localization.translate("autoenchant", "nocoins"));
                break;
            case AutoEnchantResultEvent.STATUS_ALREADY_HAS_TARGET:
                this.isAutoRunning = false;
                this.statusLabel.setText(Localization.translate("autoenchant", "alreadyhas"));
                break;
            default:
                this.isAutoRunning = false;
                this.statusLabel.setText("");
                break;
        }
        updateControlsState();
    }
}
