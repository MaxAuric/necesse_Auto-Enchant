package autoenchant.containers;

import autoenchant.logic.AutoEnchantMath;
import necesse.engine.gameLoop.tickManager.TickManager;
import necesse.engine.input.InputEvent;
import necesse.engine.input.controller.ControllerEvent;
import necesse.engine.localization.Localization;
import necesse.engine.localization.message.StaticMessage;
import necesse.engine.network.client.Client;
import necesse.engine.registries.EnchantmentRegistry;
import necesse.engine.window.GameWindow;
import necesse.engine.window.WindowManager;
import necesse.entity.mobs.PlayerMob;
import necesse.gfx.GameBackground;
import necesse.gfx.fairType.FairType;
import necesse.gfx.forms.Form;
import necesse.gfx.forms.components.FormContentBox;
import necesse.gfx.forms.components.FormFairTypeLabel;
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
 * Because MageContainerForm extends FormSwitcher (which only draws/routes input to its
 * single active child), we manage sideForm directly alongside enchantForm and forward
 * draw, input, controller, hitbox, and dispose calls whenever enchantForm is active.
 */
public class AutoEnchantMageContainerForm extends MageContainerForm<AutoEnchantMageContainer> {

    private static final int SIDE_W = 278;
    private static final int SIDE_H = 342;

    private Form sideForm;
    private FormLabel qolLabel;
    private FormLabel partnerLabel;
    private FormLabel chanceLabel;
    private FormFairTypeLabel statusLabel;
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

    public static String cleanEnchantName(ItemEnchantment ench) {
        if (ench == null) {
            return "";
        }
        String raw = ench.getDisplayName();
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
        }
        return trimmed;
    }

    @Override
    protected void init() {
        super.init();

        // Managed alongside enchantForm (NOT added to FormSwitcher's mutually-exclusive list)
        this.sideForm = new Form("autoEnchantSide", SIDE_W, SIDE_H);

        this.sideForm.addComponent(new FormLabel(
                Localization.translate("autoenchant", "title"),
                new FontOptions(17).color(new Color(28, 22, 18)),
                FormLabel.ALIGN_MID,
                SIDE_W / 2,
                8,
                SIDE_W - 16
        ));

        this.qolLabel = this.sideForm.addComponent(new FormLabel(
                "",
                new FontOptions(12).color(new Color(40, 32, 24)),
                FormLabel.ALIGN_LEFT,
                12,
                30,
                SIDE_W - 24
        ));

        this.partnerLabel = this.sideForm.addComponent(new FormLabel(
                "",
                new FontOptions(11).color(new Color(172, 24, 96)),
                FormLabel.ALIGN_LEFT,
                12,
                45,
                SIDE_W - 24
        ));

        this.chanceLabel = this.sideForm.addComponent(new FormLabel(
                "",
                new FontOptions(13).color(new Color(18, 118, 42)),
                FormLabel.ALIGN_LEFT,
                12,
                60,
                SIDE_W - 24
        ));

        this.enchantListBox = this.sideForm.addComponent(
                new FormContentBox(12, 80, SIDE_W - 24, 170, GameBackground.form)
        );

        // Word-wrapping status label so text in any language never gets cut off
        this.statusLabel = this.sideForm.addComponent(new FormFairTypeLabel(
                new StaticMessage(""),
                new FontOptions(12).color(new Color(38, 30, 22)),
                FairType.TextAlign.CENTER,
                SIDE_W / 2,
                256
        ));
        this.statusLabel.setMaxWidth(SIDE_W - 24);

        this.startStopBtn = this.sideForm.addComponent(new FormTextButton(
                Localization.translate("autoenchant", "start"),
                12,
                298,
                SIDE_W - 24,
                FormInputSize.SIZE_32,
                ButtonColor.GREEN
        ));
        this.startStopBtn.onClicked(e -> {
            if (this.isAutoRunning) {
                this.container.stopAutoEnchant.runAndSend();
            } else if (this.selectedEnchantID > 0) {
                this.isAutoRunning = true;
                setStatusText("...");
                this.container.startAutoEnchant.runAndSend(Collections.singleton(this.selectedEnchantID));
                updateControlsState();
            }
        });

        rebuildEnchantmentList(null);
        positionSideForm();
    }

    private void setStatusText(String text) {
        if (this.statusLabel != null) {
            this.statusLabel.setText(new StaticMessage(text != null ? text : ""));
        }
    }

    private boolean isEnchantPanelActive() {
        return this.sideForm != null && this.enchantForm != null && this.isCurrent(this.enchantForm);
    }

    private void positionSideForm() {
        if (this.sideForm != null && this.enchantForm != null) {
            int desiredX = this.enchantForm.getX() + this.enchantForm.getWidth() + 8;
            int desiredY = this.enchantForm.getY();
            GameWindow win = WindowManager.getWindow();
            if (win != null) {
                int maxX = Math.max(8, win.getHudWidth() - SIDE_W - 8);
                desiredX = Math.min(desiredX, maxX);
            }
            this.sideForm.setPosition(desiredX, desiredY);
        }
    }

    @Override
    public void onWindowResized(GameWindow window) {
        super.onWindowResized(window);
        if (this.sideForm != null) {
            this.sideForm.onWindowResized(window);
        }
        positionSideForm();
    }

    @Override
    public void handleInputEvent(InputEvent event, TickManager tickManager, PlayerMob perspective) {
        if (isEnchantPanelActive()) {
            positionSideForm();
            this.sideForm.handleInputEvent(event, tickManager, perspective);
        }
        super.handleInputEvent(event, tickManager, perspective);
    }

    @Override
    public void handleControllerEvent(ControllerEvent event, TickManager tickManager, PlayerMob perspective) {
        if (isEnchantPanelActive()) {
            this.sideForm.handleControllerEvent(event, tickManager, perspective);
        }
        super.handleControllerEvent(event, tickManager, perspective);
    }

    @Override
    public boolean isMouseOver(InputEvent event) {
        if (isEnchantPanelActive() && this.sideForm.isMouseOver(event)) {
            return true;
        }
        return super.isMouseOver(event);
    }

    @Override
    public List<Rectangle> getHitboxes() {
        List<Rectangle> boxes = new ArrayList<>(super.getHitboxes());
        if (isEnchantPanelActive()) {
            boxes.addAll(this.sideForm.getHitboxes());
        }
        return boxes;
    }

    @Override
    public void draw(TickManager tickManager, PlayerMob perspective, Rectangle renderBox) {
        super.draw(tickManager, perspective, renderBox);
        if (isEnchantPanelActive()) {
            positionSideForm();
            syncSlotAndPanel();
            this.sideForm.draw(tickManager, perspective, renderBox);
        }
    }

    @Override
    public void dispose() {
        if (this.sideForm != null) {
            this.sideForm.dispose();
        }
        super.dispose();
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
            setStatusText("");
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
        list.sort(Comparator.comparing(e -> cleanEnchantName(e).toLowerCase(Locale.ROOT)));

        int y = 4;
        for (ItemEnchantment ench : list) {
            final int id = ench.getID();
            boolean isSelected = (id == this.selectedEnchantID);
            FormTextButton btn = this.enchantListBox.addComponent(new FormTextButton(
                    cleanEnchantName(ench),
                    2,
                    y,
                    innerW - 4,
                    FormInputSize.SIZE_20,
                    isSelected ? ButtonColor.GREEN : ButtonColor.BASE
            ));
            btn.onClicked(e -> {
                if (!this.isAutoRunning) {
                    this.selectedEnchantID = id;
                    // Clear stale status from previous selection/roll
                    setStatusText("");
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
                setStatusText(Localization.translate("autoenchant", "alreadyhas"));
            }
        }
    }

    private void handleAutoResult(AutoEnchantResultEvent event) {
        String enchName = "";
        if (event.rolledEnchantID > 0) {
            ItemEnchantment e = EnchantmentRegistry.getEnchantment(event.rolledEnchantID);
            if (e != null) {
                enchName = cleanEnchantName(e);
            }
        }
        String freeTag = event.wasFreeRoll ? (" [" + Localization.translate("autoenchant", "freeroll") + "]") : "";

        switch (event.status) {
            case AutoEnchantResultEvent.STATUS_ROLL_CONTINUE:
                setStatusText("#" + event.totalRolls + ": " + enchName + freeTag);
                break;
            case AutoEnchantResultEvent.STATUS_SUCCESS:
                this.isAutoRunning = false;
                setStatusText("#" + event.totalRolls + " OK: " + enchName + freeTag);
                break;
            case AutoEnchantResultEvent.STATUS_STOPPED_MANUAL:
                this.isAutoRunning = false;
                setStatusText(Localization.translate("autoenchant", "rolls", "count", event.totalRolls));
                break;
            case AutoEnchantResultEvent.STATUS_STOPPED_NO_COINS:
                this.isAutoRunning = false;
                setStatusText(Localization.translate("autoenchant", "nocoins"));
                break;
            case AutoEnchantResultEvent.STATUS_ALREADY_HAS_TARGET:
                this.isAutoRunning = false;
                setStatusText(Localization.translate("autoenchant", "alreadyhas"));
                break;
            default:
                this.isAutoRunning = false;
                setStatusText("");
                break;
        }
        updateControlsState();
    }
}
