package autoenchant.containers;

import autoenchant.config.AutoEnchantClientPrefs;
import autoenchant.logic.AutoEnchantMath;
import autoenchant.logic.MageDialogueManager;
import necesse.engine.gameLoop.tickManager.TickManager;
import necesse.engine.input.InputEvent;
import necesse.engine.input.controller.ControllerEvent;
import necesse.engine.localization.Localization;
import necesse.engine.localization.message.StaticMessage;
import necesse.engine.modifiers.ModifierTooltip;
import necesse.engine.network.client.Client;
import necesse.engine.registries.EnchantmentRegistry;
import necesse.engine.window.GameWindow;
import necesse.engine.window.WindowManager;
import necesse.entity.mobs.PlayerMob;
import necesse.entity.mobs.friendly.human.humanShop.MageHumanMob;
import necesse.gfx.GameBackground;
import necesse.gfx.drawOptions.human.HumanDrawOptions;
import necesse.gfx.fairType.FairType;
import necesse.gfx.forms.Form;
import necesse.gfx.forms.components.FormCheckBox;
import necesse.gfx.forms.components.FormComponent;
import necesse.gfx.forms.components.FormContentBox;
import necesse.gfx.forms.components.FormExpressionWheel.Expression;
import necesse.gfx.forms.components.FormFairTypeLabel;
import necesse.gfx.forms.components.FormInputSize;
import necesse.gfx.forms.components.FormLabel;
import necesse.gfx.forms.components.FormTextButton;
import necesse.gfx.forms.position.FormFixedPosition;
import necesse.gfx.forms.position.FormPosition;
import necesse.gfx.forms.position.FormPositionContainer;
import necesse.gfx.forms.presets.containerComponent.mob.MageContainerForm;
import necesse.gfx.gameFont.FontManager;
import necesse.gfx.gameFont.FontOptions;
import necesse.gfx.gameTooltips.GameTooltipManager;
import necesse.gfx.gameTooltips.GameTooltips;
import necesse.gfx.gameTooltips.TooltipLocation;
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
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Extended MageContainerForm attaching:
 * - Right side: 3-tab Auto-Enchant panel (Target, Multiple with All Good/Clear, clean History log).
 * - Left side: Reactive Mage Dialogue RPG window displaying the Mage's live helmet-less portrait
 *   with Necesse's native facial expressions (HAPPY, BLUSH, SURPRISED, SAD, ANGRY, BORED) and quote.
 */
public class AutoEnchantMageContainerForm extends MageContainerForm<AutoEnchantMageContainer> {

    private static final int SIDE_W = 304;
    private static final int SIDE_H = 398;

    private static final int DIALOGUE_W = 228;
    private static final int DIALOGUE_H = 216;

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

    /**
     * Renders the Mage's live portrait (without helmet) using HumanDrawOptions + active Expression.
     */
    private class MagePortraitComponent extends FormComponent implements FormPositionContainer {
        private FormPosition position;
        private final int width;
        private final int height;

        public MagePortraitComponent(int x, int y, int width, int height) {
            this.position = new FormFixedPosition(x, y);
            this.width = width;
            this.height = height;
        }

        @Override
        public void handleInputEvent(InputEvent event, TickManager tickManager, PlayerMob perspective) {
        }

        @Override
        public void handleControllerEvent(ControllerEvent event, TickManager tickManager, PlayerMob perspective) {
        }

        @Override
        public void addNextControllerFocus(
                List<necesse.gfx.forms.controller.ControllerFocus> list,
                int currentXOffset,
                int currentYOffset,
                necesse.gfx.forms.controller.ControllerNavigationHandler customNavigationHandler,
                Rectangle area,
                boolean draw
        ) {
        }

        @Override
        public void draw(TickManager tickManager, PlayerMob perspective, Rectangle renderBox) {
            int x = this.getX();
            int y = this.getY();
            GameBackground.form.getDrawOptions(x, y, this.width, this.height).draw();

            MageHumanMob mage = container.mageMob;
            if (mage == null || mage.look == null) {
                return;
            }
            // Draw helmet-less Mage facing front (dir 2) with native facial expression
            HumanDrawOptions options = new HumanDrawOptions(null, mage.look, false)
                    .chestplate(new InventoryItem("magerobe"))
                    .dir(2)
                    .sprite(0, 2)
                    .size(96, 96);

            if (activeExpression != null && activeExpression.drawOptionsModifier != null) {
                long elapsed = System.currentTimeMillis() - expressionStartTimeMs;
                int dur = Math.max(400, activeExpression.animationTimeMillis);
                float progress = Math.min(1.0f, (elapsed % dur) / (float) dur);
                activeExpression.drawOptionsModifier.accept(progress, options);
            }

            int drawX = x + (this.width - 96) / 2;
            int drawY = y + (this.height - 96) / 2 - 4;
            options.draw(drawX, drawY);
        }

        @Override
        public List<Rectangle> getHitboxes() {
            return Collections.singletonList(new Rectangle(this.getX(), this.getY(), this.width, this.height));
        }

        @Override
        public FormPosition getPosition() {
            return this.position;
        }

        @Override
        public void setPosition(FormPosition position) {
            this.position = position;
        }
    }

    // Right-side Auto Enchant panel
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

    // Left-side Reactive Mage Dialogue RPG window
    private Form dialogueForm;
    private FormLabel dialogueNameLabel;
    private FormFairTypeLabel dialogueQuoteLabel;
    private Expression activeExpression = Expression.HAPPY;
    private long expressionStartTimeMs = 0L;
    private boolean dialogueVisible = false;

    private int activeTab = TAB_SINGLE;
    private Item lastSlotItemType = null;
    private int lastSlotEnchantID = -1;

    private int selectedSingleID = -1;
    private final Set<Integer> selectedMultiIDs = new HashSet<>();
    private boolean isAutoRunning = false;

    private int sessionRolls = 0;
    private int sessionCoinsSpent = 0;
    private int manualItemRolls = 0;
    private long lastAutoEventTimeMs = 0L;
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

        initRightSideForm();
        initLeftDialogueForm();

        rebuildActiveTabContent(null);
        positionSideForms();
    }

    private void initRightSideForm() {
        this.sideForm = new Form("autoEnchantSide", SIDE_W, SIDE_H);

        this.sideForm.addComponent(new FormLabel(
                Localization.translate("autoenchant", "title"),
                new FontOptions(17).color(new Color(28, 22, 18)),
                FormLabel.ALIGN_MID,
                SIDE_W / 2,
                8,
                SIDE_W - 16
        ));

        int tabGap = 4;
        boolean showHistoryTab = AutoEnchantClientPrefs.showHistory;
        int tabCount = showHistoryTab ? 3 : 2;
        int tabW = (SIDE_W - 24 - tabGap * (tabCount - 1)) / tabCount;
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

        if (showHistoryTab) {
            this.tabHistoryBtn = this.sideForm.addComponent(new FormTextButton(
                    Localization.translate("autoenchant", "tabhistory"),
                    12 + (tabW + tabGap) * 2,
                    30,
                    tabW,
                    FormInputSize.SIZE_20,
                    ButtonColor.BASE
            ));
            this.tabHistoryBtn.onClicked(e -> switchTab(TAB_HISTORY));
        } else {
            this.tabHistoryBtn = null;
        }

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

        this.mainContentBox = this.sideForm.addComponent(
                new FormContentBox(12, 116, SIDE_W - 24, 190, GameBackground.form)
        );

        this.statusLabel = this.sideForm.addComponent(new FormFairTypeLabel(
                new StaticMessage(""),
                new FontOptions(12).color(new Color(38, 30, 22)),
                FairType.TextAlign.CENTER,
                SIDE_W / 2,
                312
        ));
        this.statusLabel.setMaxWidth(SIDE_W - 24);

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
    }

    private void initLeftDialogueForm() {
        this.dialogueForm = new Form("autoEnchantMageDialogue", DIALOGUE_W, DIALOGUE_H);

        // Top: Live helmet-less Mage portrait with native facial expressions
        int portraitSize = 92;
        this.dialogueForm.addComponent(new MagePortraitComponent(
                (DIALOGUE_W - portraitSize) / 2,
                10,
                portraitSize,
                portraitSize
        ));

        // Middle: Mage's name (rose-colored if Partner Mage)
        String mageName = (this.container.mageMob != null)
                ? this.container.mageMob.getDisplayName()
                : Localization.translate("mob", "magehuman");
        Color nameColor = this.container.isPartnerMage() ? new Color(172, 24, 96) : new Color(28, 22, 18);
        this.dialogueNameLabel = this.dialogueForm.addComponent(new FormLabel(
                mageName,
                new FontOptions(14).color(nameColor),
                FormLabel.ALIGN_MID,
                DIALOGUE_W / 2,
                108,
                DIALOGUE_W - 20
        ));

        // Bottom: Word-wrapping Mage reactive dialogue quote
        this.dialogueQuoteLabel = this.dialogueForm.addComponent(new FormFairTypeLabel(
                new StaticMessage(""),
                new FontOptions(13).color(new Color(36, 26, 48)),
                FairType.TextAlign.CENTER,
                DIALOGUE_W / 2,
                128
        ));
        this.dialogueQuoteLabel.setMaxWidth(DIALOGUE_W - 22);
    }

    private void showMageDialogue(MageDialogueManager.Reaction reaction) {
        if (!AutoEnchantClientPrefs.showDialogues || reaction == null || reaction.text == null || reaction.text.isEmpty()) {
            return;
        }
        this.activeExpression = reaction.expression != null ? reaction.expression : Expression.HAPPY;
        this.expressionStartTimeMs = System.currentTimeMillis();
        this.dialogueQuoteLabel.setText(new StaticMessage("\"" + reaction.text + "\""));

        // Dynamically adjust dialogueForm height so long quotes in any language never clip
        int quoteH = Math.max(54, this.dialogueQuoteLabel.getBoundingBox().height + 16);
        int newH = Math.max(DIALOGUE_H, 132 + quoteH);
        this.dialogueForm.setHeight(newH);
        this.dialogueVisible = true;
    }

    private void switchTab(int newTab) {
        if (newTab == TAB_HISTORY && !AutoEnchantClientPrefs.showHistory) {
            return;
        }
        if (this.activeTab == newTab) {
            return;
        }
        this.activeTab = newTab;
        this.tabSingleBtn.color = (newTab == TAB_SINGLE) ? ButtonColor.GREEN : ButtonColor.BASE;
        this.tabMultiBtn.color = (newTab == TAB_MULTI) ? ButtonColor.GREEN : ButtonColor.BASE;
        if (this.tabHistoryBtn != null) {
            this.tabHistoryBtn.color = (newTab == TAB_HISTORY) ? ButtonColor.GREEN : ButtonColor.BASE;
        }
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

    private void positionSideForms() {
        if (this.enchantForm == null) {
            return;
        }
        GameWindow win = WindowManager.getWindow();
        if (this.sideForm != null) {
            int desiredX = this.enchantForm.getX() + this.enchantForm.getWidth() + 8;
            int desiredY = this.enchantForm.getY();
            if (win != null) {
                int maxX = Math.max(8, win.getHudWidth() - SIDE_W - 8);
                desiredX = Math.min(desiredX, maxX);
            }
            this.sideForm.setPosition(desiredX, desiredY);
        }
        if (this.dialogueForm != null) {
            int leftX = Math.max(8, this.enchantForm.getX() - DIALOGUE_W - 8);
            int leftY = this.enchantForm.getY();
            this.dialogueForm.setPosition(leftX, leftY);
        }
    }

    @Override
    public void onWindowResized(GameWindow window) {
        super.onWindowResized(window);
        if (this.sideForm != null) {
            this.sideForm.onWindowResized(window);
        }
        if (this.dialogueForm != null) {
            this.dialogueForm.onWindowResized(window);
        }
        positionSideForms();
    }

    private boolean isDialoguePanelVisible() {
        return AutoEnchantClientPrefs.showDialogues && this.dialogueVisible && this.dialogueForm != null;
    }

    @Override
    public void handleInputEvent(InputEvent event, TickManager tickManager, PlayerMob perspective) {
        if (isEnchantPanelActive()) {
            positionSideForms();
            this.sideForm.handleInputEvent(event, tickManager, perspective);
            if (isDialoguePanelVisible()) {
                this.dialogueForm.handleInputEvent(event, tickManager, perspective);
            }
        }
        super.handleInputEvent(event, tickManager, perspective);
    }

    @Override
    public void handleControllerEvent(ControllerEvent event, TickManager tickManager, PlayerMob perspective) {
        if (isEnchantPanelActive()) {
            this.sideForm.handleControllerEvent(event, tickManager, perspective);
            if (isDialoguePanelVisible()) {
                this.dialogueForm.handleControllerEvent(event, tickManager, perspective);
            }
        }
        super.handleControllerEvent(event, tickManager, perspective);
    }

    @Override
    public boolean isMouseOver(InputEvent event) {
        if (isEnchantPanelActive()) {
            if (this.sideForm.isMouseOver(event)) {
                return true;
            }
            if (isDialoguePanelVisible() && this.dialogueForm.isMouseOver(event)) {
                return true;
            }
        }
        return super.isMouseOver(event);
    }

    @Override
    public List<Rectangle> getHitboxes() {
        List<Rectangle> boxes = new ArrayList<>(super.getHitboxes());
        if (isEnchantPanelActive()) {
            boxes.addAll(this.sideForm.getHitboxes());
            if (isDialoguePanelVisible()) {
                boxes.addAll(this.dialogueForm.getHitboxes());
            }
        }
        return boxes;
    }

    @Override
    public void draw(TickManager tickManager, PlayerMob perspective, Rectangle renderBox) {
        super.draw(tickManager, perspective, renderBox);
        if (isEnchantPanelActive()) {
            positionSideForms();
            syncSlotAndPanel();
            this.sideForm.draw(tickManager, perspective, renderBox);
            if (isDialoguePanelVisible()) {
                this.dialogueForm.draw(tickManager, perspective, renderBox);
            }
        }
    }

    @Override
    public void dispose() {
        if (this.sideForm != null) {
            this.sideForm.dispose();
        }
        if (this.dialogueForm != null) {
            this.dialogueForm.dispose();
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
            this.manualItemRolls = 0;
            setStatusText("");
            rebuildActiveTabContent(item);
        } else if (currentEnchID != this.lastSlotEnchantID) {
            this.lastSlotEnchantID = currentEnchID;
            // Detect native manual "Enchant!" click (not triggered by Auto-Enchant)
            if (currentEnchID > 0 && !this.isAutoRunning
                    && (System.currentTimeMillis() - this.lastAutoEventTimeMs) > 600L) {
                this.manualItemRolls++;
                MageDialogueManager.Reaction reaction = this.dialogueManager.getReactionForManualEnchant(
                        item, currentEnchID, this.manualItemRolls, this.container.isPartnerMage());
                if (reaction != null) {
                    showMageDialogue(reaction);
                }
            }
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
            this.dialogueVisible = false;
            rebuildActiveTabContent(this.container.getSlot(this.container.ENCHANT_SLOT).getItem());
        });
        y += 26;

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
        AutoEnchantMath.RomanceTier tier = this.container.getRomanceTier();
        int effQoL = this.container.getEffectiveQoL();
        this.qolLabel.setText(Localization.translate("autoenchant", "qol", "qol", effQoL));
        String romanceBadge = "";
        if (tier == AutoEnchantMath.RomanceTier.OFFICIAL) {
            romanceBadge = Localization.translate("autoenchant", "partnerbonus");
        } else if (tier == AutoEnchantMath.RomanceTier.DATING) {
            romanceBadge = Localization.translate("autoenchant", "datingbonus");
        }
        this.partnerLabel.setText(new StaticMessage(romanceBadge));

        Set<Integer> targets = getActiveTargets();
        if (item == null || targets.isEmpty()) {
            String hintKey = (this.activeTab == TAB_MULTI) ? "selectmulti" : "selecthint";
            this.chanceLabel.setText(Localization.translate("autoenchant", hintKey));
            return;
        }
        // Hide chance label cleanly when the item already has one of the target enchantments
        if (item.item instanceof Enchantable && targets.contains(((Enchantable<?>) item.item).getEnchantmentID(item))) {
            this.chanceLabel.setText("");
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
        this.lastAutoEventTimeMs = System.currentTimeMillis();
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
        MageDialogueManager.Reaction reaction = this.dialogueManager.getReactionForEvent(
                event, slotItem, this.container.isPartnerMage());
        if (reaction != null) {
            showMageDialogue(reaction);
        }

        switch (event.status) {
            case AutoEnchantResultEvent.STATUS_ROLL_CONTINUE:
                this.sessionRolls++;
                this.sessionCoinsSpent += event.costPaid;
                setStatusText("#" + event.totalRolls + ": " + enchName + costPart);
                pushHistory(
                        "#" + this.sessionRolls + "  " + enchName + costPart,
                        event.wasFreeRoll ? new Color(172, 24, 96) : new Color(40, 32, 24)
                );
                break;
            case AutoEnchantResultEvent.STATUS_SUCCESS:
                this.isAutoRunning = false;
                this.sessionRolls++;
                this.sessionCoinsSpent += event.costPaid;
                setStatusText("#" + event.totalRolls + " OK: " + enchName + costPart);
                pushHistory(
                        "#" + this.sessionRolls + "  " + enchName + costPart + "  [OK]",
                        new Color(18, 118, 42)
                );
                break;
            case AutoEnchantResultEvent.STATUS_STOPPED_MANUAL:
                this.isAutoRunning = false;
                setStatusText(Localization.translate("autoenchant", "rolls", "count", event.totalRolls));
                pushHistory(
                        "# " + Localization.translate("autoenchant", "stop") + " (" + event.totalRolls + ")",
                        new Color(110, 82, 34)
                );
                break;
            case AutoEnchantResultEvent.STATUS_STOPPED_NO_COINS:
                this.isAutoRunning = false;
                setStatusText(Localization.translate("autoenchant", "nocoins"));
                pushHistory(
                        "# " + Localization.translate("autoenchant", "nocoins"),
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
