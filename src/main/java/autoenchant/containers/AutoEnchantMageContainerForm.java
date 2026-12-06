package autoenchant.containers;

import autoenchant.logic.AutoEnchantMath;
import autoenchant.logic.MageDialogueManager;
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
import necesse.gfx.forms.components.FormCheckBox;
import necesse.gfx.forms.components.FormContentBox;
import necesse.gfx.forms.components.FormFairTypeLabel;
import necesse.gfx.forms.components.FormInputSize;
import necesse.gfx.forms.components.FormLabel;
import necesse.gfx.forms.components.FormTextButton;
import necesse.gfx.forms.presets.containerComponent.mob.MageContainerForm;
import necesse.gfx.gameFont.FontManager;
import necesse.gfx.gameFont.FontOptions;
import necesse.gfx.gameTooltips.GameTooltipManager;
import necesse.gfx.gameTooltips.GameTooltips;
import necesse.gfx.gameTooltips.TooltipLocation;
import necesse.gfx.ui.ButtonColor;
import necesse.engine.modifiers.ModifierTooltip;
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
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Extended MageContainerForm attaching the 3-tab Auto-Enchant side panel to the right
 * of the Mage's Enchant window:
 * - Tab 0 (Target): Single-click target selection with stat tooltips on hover.
 * - Tab 1 (Multiple): Checkboxes to settle for any of 2+ acceptable enchantments.
 * - Tab 2 (History): Chronological roll log, total rolls/coins spent, clear button,
 *   and Mage reaction area (expanded with full reactive dialogues in Phase 4).
 */
public class AutoEnchantMageContainerForm extends MageContainerForm<AutoEnchantMageContainer> {

    private static final int SIDE_W = 304;
    private static final int SIDE_H = 398;

    private static final int TAB_SINGLE = 0;
    private static final int TAB_MULTI = 1;
    private static final int TAB_HISTORY = 2;
    private static final int MAX_HISTORY_ENTRIES = 60;

    private static class HistoryEntry {
        final String text;
        final Color color;

        HistoryEntry(String text, Color color) {
            this.text = text;
            this.color = color;
        }
    }

    private Form sideForm;
    private FormTextButton tabSingleBtn;
    private FormTextButton tabMultiBtn;
    private FormTextButton tabHistoryBtn;

    private FormLabel qolLabel;
    private FormFairTypeLabel partnerLabel;
    private FormLabel chanceLabel;
    private FormContentBox mainContentBox;
    private FormFairTypeLabel statusLabel;
    private FormTextButton startStopBtn;

    private int activeTab = TAB_SINGLE;
    private Item lastSlotItemType = null;
    private int lastSlotEnchantID = -1;

    private int selectedSingleID = -1;
    private final Set<Integer> selectedMultiIDs = new HashSet<>();
    private boolean isAutoRunning = false;

    private int sessionRolls = 0;
    private int sessionCoinsSpent = 0;
    private String lastMageReaction = "";
    private final LinkedList<HistoryEntry> historyLog = new LinkedList<>();
    private final MageDialogueManager dialogueManager = new MageDialogueManager();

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

    public static boolean isGoodEnchantment(ItemEnchantment ench) {
        if (ench == null || ench.getID() == 0) {
            return false;
        }
        for (ModifierTooltip tip : ench.getModifierTooltips()) {
            if (tip != null && tip.sign > 0) {
                return true;
            }
        }
        return false;
    }

    private static int calcButtonWidth(String text, FormInputSize size, int minW, int maxW) {
        int textW = FontManager.bit.getWidthCeil(text != null ? text : "", size.getFontOptions());
        return Math.max(minW, Math.min(maxW, textW + 16));
    }

    @Override
    protected void init() {
        super.init();

        this.sideForm = new Form("autoEnchantSide", SIDE_W, SIDE_H);

        // Header title
        this.sideForm.addComponent(new FormLabel(
                Localization.translate("autoenchant", "title"),
                new FontOptions(17).color(new Color(28, 22, 18)),
                FormLabel.ALIGN_MID,
                SIDE_W / 2,
                8,
                SIDE_W - 16
        ));

        // 3 Tab Buttons
        int tabGap = 4;
        int tabW = (SIDE_W - 24 - tabGap * 2) / 3;
        this.tabSingleBtn = this.sideForm.addComponent(new FormTextButton(
                Localization.translate("autoenchant", "tabsingle"),
                12,
                30,
                tabW,
                FormInputSize.SIZE_20,
                ButtonColor.GREEN
        ));
        this.tabSingleBtn.onClicked(e -> switchTab(TAB_SINGLE));

        this.tabMultiBtn = this.sideForm.addComponent(new FormTextButton(
                Localization.translate("autoenchant", "tabmulti"),
                12 + tabW + tabGap,
                30,
                tabW,
                FormInputSize.SIZE_20,
                ButtonColor.BASE
        ));
        this.tabMultiBtn.onClicked(e -> switchTab(TAB_MULTI));

        this.tabHistoryBtn = this.sideForm.addComponent(new FormTextButton(
                Localization.translate("autoenchant", "tabhistory"),
                12 + (tabW + tabGap) * 2,
                30,
                tabW,
                FormInputSize.SIZE_20,
                ButtonColor.BASE
        ));
        this.tabHistoryBtn.onClicked(e -> switchTab(TAB_HISTORY));

        // Live Quality of Life, Partner (word-wrapping for all 4 languages), and Probability header
        this.qolLabel = this.sideForm.addComponent(new FormLabel(
                "",
                new FontOptions(12).color(new Color(40, 32, 24)),
                FormLabel.ALIGN_LEFT,
                12,
                56,
                SIDE_W - 24
        ));

        this.partnerLabel = this.sideForm.addComponent(new FormFairTypeLabel(
                new StaticMessage(""),
                new FontOptions(11).color(new Color(172, 24, 96)),
                FairType.TextAlign.LEFT,
                12,
                71
        ));
        this.partnerLabel.setMaxWidth(SIDE_W - 24);

        this.chanceLabel = this.sideForm.addComponent(new FormLabel(
                "",
                new FontOptions(13).color(new Color(18, 118, 42)),
                FormLabel.ALIGN_LEFT,
                12,
                96,
                SIDE_W - 24
        ));

        // Main scrollable content area shared by the 3 tabs
        this.mainContentBox = this.sideForm.addComponent(
                new FormContentBox(12, 116, SIDE_W - 24, 190, GameBackground.form)
        );

        // Word-wrapping status label
        this.statusLabel = this.sideForm.addComponent(new FormFairTypeLabel(
                new StaticMessage(""),
                new FontOptions(12).color(new Color(38, 30, 22)),
                FairType.TextAlign.CENTER,
                SIDE_W / 2,
                312
        ));
        this.statusLabel.setMaxWidth(SIDE_W - 24);

        // Start / Stop Auto-Enchant button
        this.startStopBtn = this.sideForm.addComponent(new FormTextButton(
                Localization.translate("autoenchant", "start"),
                12,
                354,
                SIDE_W - 24,
                FormInputSize.SIZE_32,
                ButtonColor.GREEN
        ));
        this.startStopBtn.onClicked(e -> {
            if (this.isAutoRunning) {
                this.container.stopAutoEnchant.runAndSend();
            } else {
                Set<Integer> targets = getActiveTargets();
                if (!targets.isEmpty()) {
                    this.isAutoRunning = true;
                    setStatusText("...");
                    this.container.startAutoEnchant.runAndSend(targets);
                    updateControlsState();
                }
            }
        });

        rebuildActiveTabContent(null);
        positionSideForm();
    }

    private void switchTab(int newTab) {
        if (this.activeTab == newTab) {
            return;
        }
        this.activeTab = newTab;
        this.tabSingleBtn.color = (newTab == TAB_SINGLE) ? ButtonColor.GREEN : ButtonColor.BASE;
        this.tabMultiBtn.color = (newTab == TAB_MULTI) ? ButtonColor.GREEN : ButtonColor.BASE;
        this.tabHistoryBtn.color = (newTab == TAB_HISTORY) ? ButtonColor.GREEN : ButtonColor.BASE;
        if (!this.isAutoRunning) {
            setStatusText("");
        }
        InventoryItem item = this.container.getSlot(this.container.ENCHANT_SLOT).getItem();
        rebuildActiveTabContent(item);
    }

    private Set<Integer> getActiveTargets() {
        if (this.activeTab == TAB_MULTI) {
            return new HashSet<>(this.selectedMultiIDs);
        }
        if (this.activeTab == TAB_SINGLE && this.selectedSingleID > 0) {
            return Collections.singleton(this.selectedSingleID);
        }
        // If user is watching the History tab, allow starting with whichever target set is populated
        if (!this.selectedMultiIDs.isEmpty()) {
            return new HashSet<>(this.selectedMultiIDs);
        }
        if (this.selectedSingleID > 0) {
            return Collections.singleton(this.selectedSingleID);
        }
        return Collections.emptySet();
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
            this.selectedSingleID = -1;
            this.selectedMultiIDs.clear();
            this.isAutoRunning = false;
            setStatusText("");
            rebuildActiveTabContent(item);
        } else if (currentEnchID != this.lastSlotEnchantID) {
            this.lastSlotEnchantID = currentEnchID;
            updateChanceAndHeaders(item);
            updateControlsState();
        } else {
            updateChanceAndHeaders(item);
        }
    }

    private List<ItemEnchantment> getSortedValidEnchantments(InventoryItem item) {
        List<ItemEnchantment> list = new ArrayList<>();
        if (item == null || !(item.item instanceof Enchantable)) {
            return list;
        }
        Enchantable<?> enchantable = (Enchantable<?>) item.item;
        Set<Integer> validIDs = enchantable.getValidEnchantmentIDs(item);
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
        return list;
    }

    private void rebuildActiveTabContent(InventoryItem item) {
        this.mainContentBox.clearComponents();
        int innerW = this.mainContentBox.getWidth() - this.mainContentBox.getScrollBarWidth() - 10;

        if (this.activeTab == TAB_HISTORY) {
            buildHistoryTab(innerW);
        } else if (item == null || !(item.item instanceof Enchantable)) {
            this.mainContentBox.addComponent(new FormLabel(
                    Localization.translate("autoenchant", "selecthint"),
                    new FontOptions(12).color(new Color(45, 36, 28)),
                    FormLabel.ALIGN_MID,
                    innerW / 2,
                    72,
                    innerW - 8
            ));
            this.mainContentBox.setContentBox(new Rectangle(0, 0, innerW, 166));
        } else if (this.activeTab == TAB_SINGLE) {
            buildSingleTargetTab(item, innerW);
        } else {
            buildMultiTargetTab(item, innerW);
        }

        updateChanceAndHeaders(item);
        updateControlsState();
    }

    private void buildSingleTargetTab(InventoryItem item, int innerW) {
        List<ItemEnchantment> list = getSortedValidEnchantments(item);
        int y = 4;
        for (final ItemEnchantment ench : list) {
            final int id = ench.getID();
            boolean isSelected = (id == this.selectedSingleID);
            FormTextButton btn = this.mainContentBox.addComponent(new FormTextButton(
                    cleanEnchantName(ench),
                    2,
                    y,
                    innerW - 4,
                    FormInputSize.SIZE_20,
                    isSelected ? ButtonColor.GREEN : ButtonColor.BASE
            ) {
                @Override
                protected void addTooltips(PlayerMob perspective) {
                    GameTooltips tips = ench.getTooltips();
                    if (tips != null) {
                        GameTooltipManager.addTooltip(tips, TooltipLocation.FORM_FOCUS);
                    }
                }
            });
            btn.onClicked(e -> {
                if (!this.isAutoRunning) {
                    this.selectedSingleID = id;
                    setStatusText("");
                    rebuildActiveTabContent(item);
                }
            });
            y += 24;
        }
        this.mainContentBox.setContentBox(new Rectangle(0, 0, innerW, Math.max(y + 4, 166)));
    }

    private void buildMultiTargetTab(InventoryItem item, int innerW) {
        List<ItemEnchantment> list = getSortedValidEnchantments(item);

        // Top utility row: [All Good] + [Clear] with dynamic widths measured from localized text
        String goodText = Localization.translate("autoenchant", "allgood");
        String clearText = Localization.translate("autoenchant", "clearhistory");
        int clearW = calcButtonWidth(clearText, FormInputSize.SIZE_16, 52, innerW / 2 - 4);
        int goodW = Math.max(60, innerW - clearW - 8);

        FormTextButton allGoodBtn = this.mainContentBox.addComponent(new FormTextButton(
                goodText,
                2,
                4,
                goodW,
                FormInputSize.SIZE_16,
                ButtonColor.BASE
        ));
        allGoodBtn.onClicked(e -> {
            if (this.isAutoRunning) {
                return;
            }
            this.selectedMultiIDs.clear();
            for (ItemEnchantment ench : list) {
                if (isGoodEnchantment(ench)) {
                    this.selectedMultiIDs.add(ench.getID());
                }
            }
            setStatusText("");
            rebuildActiveTabContent(item);
        });

        FormTextButton clearChecksBtn = this.mainContentBox.addComponent(new FormTextButton(
                clearText,
                6 + goodW,
                4,
                clearW,
                FormInputSize.SIZE_16,
                ButtonColor.BASE
        ));
        clearChecksBtn.onClicked(e -> {
            if (this.isAutoRunning) {
                return;
            }
            this.selectedMultiIDs.clear();
            setStatusText("");
            rebuildActiveTabContent(item);
        });

        int y = 28;
        for (final ItemEnchantment ench : list) {
            final int id = ench.getID();
            boolean checked = this.selectedMultiIDs.contains(id);
            FormCheckBox cb = this.mainContentBox.addComponent(new FormCheckBox(
                    cleanEnchantName(ench),
                    6,
                    y,
                    innerW - 12,
                    checked
            ) {
                @Override
                public GameTooltips getTooltip() {
                    return ench.getTooltips();
                }
            });
            cb.onClicked(e -> {
                if (this.isAutoRunning) {
                    cb.checked = this.selectedMultiIDs.contains(id);
                    return;
                }
                if (cb.checked) {
                    this.selectedMultiIDs.add(id);
                } else {
                    this.selectedMultiIDs.remove(id);
                }
                setStatusText("");
                updateChanceAndHeaders(item);
                updateControlsState();
            });
            y += 22;
        }
        this.mainContentBox.setContentBox(new Rectangle(0, 0, innerW, Math.max(y + 6, 166)));
    }

    private void buildHistoryTab(int innerW) {
        int y = 4;
        String clearText = Localization.translate("autoenchant", "clearhistory");
        int clearW = calcButtonWidth(clearText, FormInputSize.SIZE_16, 52, innerW / 2);

        String summary = Localization.translate("autoenchant", "rolls", "count", this.sessionRolls)
                + "  |  "
                + Localization.translate("autoenchant", "spent", "coins", this.sessionCoinsSpent);
        this.mainContentBox.addComponent(new FormLabel(
                summary,
                new FontOptions(12).color(new Color(32, 24, 18)),
                FormLabel.ALIGN_LEFT,
                4,
                y + 2,
                Math.max(60, innerW - clearW - 10)
        ));

        FormTextButton clearBtn = this.mainContentBox.addComponent(new FormTextButton(
                clearText,
                innerW - clearW - 2,
                y,
                clearW,
                FormInputSize.SIZE_16,
                ButtonColor.BASE
        ));
        clearBtn.onClicked(e -> {
            this.historyLog.clear();
            this.sessionRolls = 0;
            this.sessionCoinsSpent = 0;
            this.lastMageReaction = "";
            rebuildActiveTabContent(this.container.getSlot(this.container.ENCHANT_SLOT).getItem());
        });
        y += 26;

        // Mage reaction quote area (populated with full Spanish dialogue engine in Phase 4)
        if (this.lastMageReaction != null && !this.lastMageReaction.isEmpty()) {
            FormFairTypeLabel reactionLbl = this.mainContentBox.addComponent(new FormFairTypeLabel(
                    new StaticMessage(this.lastMageReaction),
                    new FontOptions(12).color(new Color(98, 34, 132)),
                    FairType.TextAlign.LEFT,
                    4,
                    y
            ));
            reactionLbl.setMaxWidth(innerW - 8);
            y += Math.max(22, reactionLbl.getBoundingBox().height + 6);
        }

        if (this.historyLog.isEmpty()) {
            this.mainContentBox.addComponent(new FormLabel(
                    Localization.translate("autoenchant", "nohistory"),
                    new FontOptions(12).color(new Color(70, 60, 50)),
                    FormLabel.ALIGN_MID,
                    innerW / 2,
                    Math.max(y + 30, 74),
                    innerW - 8
            ));
        } else {
            for (HistoryEntry entry : this.historyLog) {
                FormFairTypeLabel row = this.mainContentBox.addComponent(new FormFairTypeLabel(
                        new StaticMessage(entry.text),
                        new FontOptions(12).color(entry.color),
                        FairType.TextAlign.LEFT,
                        4,
                        y
                ));
                row.setMaxWidth(innerW - 8);
                y += Math.max(16, row.getBoundingBox().height + 3);
            }
        }
        this.mainContentBox.setContentBox(new Rectangle(0, 0, innerW, Math.max(y + 6, 166)));
    }

    private void updateChanceAndHeaders(InventoryItem item) {
        boolean partner = this.container.isPartnerMage();
        int effQoL = this.container.getEffectiveQoL();
        this.qolLabel.setText(Localization.translate("autoenchant", "qol", "qol", effQoL));
        this.partnerLabel.setText(new StaticMessage(partner ? Localization.translate("autoenchant", "partnerbonus") : ""));

        Set<Integer> targets = getActiveTargets();
        if (item == null || targets.isEmpty()) {
            String hintKey = (this.activeTab == TAB_MULTI) ? "selectmulti" : "selecthint";
            this.chanceLabel.setText(Localization.translate("autoenchant", hintKey));
            return;
        }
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
        Set<Integer> targets = getActiveTargets();
        boolean alreadyHas = validItem && !targets.isEmpty()
                && targets.contains(((Enchantable<?>) item.item).getEnchantmentID(item));

        if (this.isAutoRunning) {
            this.startStopBtn.setText(Localization.translate("autoenchant", "stop"));
            this.startStopBtn.color = ButtonColor.RED;
            this.startStopBtn.setActive(true);
        } else {
            this.startStopBtn.setText(Localization.translate("autoenchant", "start"));
            this.startStopBtn.color = ButtonColor.GREEN;
            this.startStopBtn.setActive(validItem && !targets.isEmpty() && !alreadyHas);
            if (alreadyHas) {
                setStatusText(Localization.translate("autoenchant", "alreadyhas"));
            }
        }
    }

    private void pushHistory(String text, Color color) {
        this.historyLog.addFirst(new HistoryEntry(text, color));
        while (this.historyLog.size() > MAX_HISTORY_ENTRIES) {
            this.historyLog.removeLast();
        }
        if (this.activeTab == TAB_HISTORY) {
            rebuildActiveTabContent(this.container.getSlot(this.container.ENCHANT_SLOT).getItem());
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
        String costPart = event.wasFreeRoll
                ? (" [" + Localization.translate("autoenchant", "freeroll") + "]")
                : (event.costPaid > 0 ? (" (-" + event.costPaid + ")") : "");

        InventoryItem slotItem = this.container.getSlot(this.container.ENCHANT_SLOT).getItem();
        String reaction = this.dialogueManager.getReactionForEvent(event, slotItem, this.container.isPartnerMage());
        if (reaction != null && !reaction.isEmpty()) {
            this.lastMageReaction = "\"" + reaction + "\"";
        }

        switch (event.status) {
            case AutoEnchantResultEvent.STATUS_ROLL_CONTINUE:
                this.sessionRolls++;
                this.sessionCoinsSpent += event.costPaid;
                if (reaction != null && !reaction.isEmpty()) {
                    setStatusText("\"" + reaction + "\"");
                    pushHistory("  -> \"" + reaction + "\"", new Color(98, 34, 132));
                } else {
                    setStatusText("#" + event.totalRolls + ": " + enchName + costPart);
                }
                pushHistory(
                        "#" + this.sessionRolls + "  " + enchName + costPart,
                        event.wasFreeRoll ? new Color(172, 24, 96) : new Color(40, 32, 24)
                );
                break;
            case AutoEnchantResultEvent.STATUS_SUCCESS:
                this.isAutoRunning = false;
                this.sessionRolls++;
                this.sessionCoinsSpent += event.costPaid;
                setStatusText(reaction != null && !reaction.isEmpty()
                        ? ("\"" + reaction + "\"")
                        : ("#" + event.totalRolls + " OK: " + enchName + costPart));
                if (reaction != null && !reaction.isEmpty()) {
                    pushHistory("  -> \"" + reaction + "\"", new Color(98, 34, 132));
                }
                pushHistory(
                        "#" + this.sessionRolls + "  " + enchName + costPart + "  [OK]",
                        new Color(18, 118, 42)
                );
                break;
            case AutoEnchantResultEvent.STATUS_STOPPED_MANUAL:
                this.isAutoRunning = false;
                setStatusText(reaction != null && !reaction.isEmpty()
                        ? ("\"" + reaction + "\"")
                        : Localization.translate("autoenchant", "rolls", "count", event.totalRolls));
                if (reaction != null && !reaction.isEmpty()) {
                    pushHistory("  -> \"" + reaction + "\"", new Color(98, 34, 132));
                }
                pushHistory(
                        "— " + Localization.translate("autoenchant", "stop") + " (" + event.totalRolls + ")",
                        new Color(110, 82, 34)
                );
                break;
            case AutoEnchantResultEvent.STATUS_STOPPED_NO_COINS:
                this.isAutoRunning = false;
                setStatusText(reaction != null && !reaction.isEmpty()
                        ? ("\"" + reaction + "\"")
                        : Localization.translate("autoenchant", "nocoins"));
                if (reaction != null && !reaction.isEmpty()) {
                    pushHistory("  -> \"" + reaction + "\"", new Color(98, 34, 132));
                }
                pushHistory(
                        "— " + Localization.translate("autoenchant", "nocoins"),
                        new Color(178, 28, 32)
                );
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
