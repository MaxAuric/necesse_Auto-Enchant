package autoenchant.commands;

import autoenchant.config.AutoEnchantClientPrefs;
import necesse.engine.commands.CmdParameter;
import necesse.engine.commands.CommandLog;
import necesse.engine.commands.ModularChatCommand;
import necesse.engine.commands.PermissionLevel;
import necesse.engine.commands.parameterHandlers.PresetStringParameterHandler;
import necesse.engine.localization.Localization;
import necesse.engine.localization.message.LocalMessage;
import necesse.engine.network.client.Client;
import necesse.engine.network.server.Server;
import necesse.engine.network.server.ServerClient;

/**
 * Client-side user command: /autoenchant [minimal|dialogue|history]
 * Lets each player customize their own Auto Enchant UI locally (no admin/cheats required):
 * - minimal: toggles BOTH Mage dialogues/portrait and History tab off/on in one command.
 * - dialogue: toggles only the left-side Mage portrait & reactive dialogue window.
 * - history: toggles only the History tab.
 */
public class AutoEnchantClientCommand extends ModularChatCommand {

    public AutoEnchantClientCommand() {
        super(
                "autoenchant",
                "Customize Auto Enchant UI (minimal, dialogue, history)",
                PermissionLevel.USER,
                false,
                new CmdParameter("option", new PresetStringParameterHandler("minimal", "dialogue", "history"), true)
        );
    }

    @Override
    public void runModular(Client client, Server server, ServerClient serverClient, Object[] args, String[] errors, CommandLog logs) {
        String opt = (args != null && args.length > 0 && args[0] instanceof String) ? ((String) args[0]).toLowerCase() : null;

        if ("minimal".equals(opt)) {
            if (AutoEnchantClientPrefs.showDialogues || AutoEnchantClientPrefs.showHistory) {
                AutoEnchantClientPrefs.showDialogues = false;
                AutoEnchantClientPrefs.showHistory = false;
                AutoEnchantClientPrefs.save();
                logs.add(new LocalMessage("autoenchant", "cmdminimalon"));
            } else {
                AutoEnchantClientPrefs.showDialogues = true;
                AutoEnchantClientPrefs.showHistory = true;
                AutoEnchantClientPrefs.save();
                logs.add(new LocalMessage("autoenchant", "cmdminimaloff"));
            }
            return;
        }

        if ("dialogue".equals(opt)) {
            AutoEnchantClientPrefs.showDialogues = !AutoEnchantClientPrefs.showDialogues;
            AutoEnchantClientPrefs.save();
            logs.add(new LocalMessage("autoenchant", AutoEnchantClientPrefs.showDialogues ? "cmddialogueon" : "cmddialogueoff"));
            return;
        }

        if ("history".equals(opt)) {
            AutoEnchantClientPrefs.showHistory = !AutoEnchantClientPrefs.showHistory;
            AutoEnchantClientPrefs.save();
            logs.add(new LocalMessage("autoenchant", AutoEnchantClientPrefs.showHistory ? "cmdhistoryon" : "cmdhistoryoff"));
            return;
        }

        String dlgState = Localization.translate("autoenchant", AutoEnchantClientPrefs.showDialogues ? "stateon" : "stateoff");
        String histState = Localization.translate("autoenchant", AutoEnchantClientPrefs.showHistory ? "stateon" : "stateoff");
        logs.add(new LocalMessage("autoenchant", "cmdstatus", "dialogue", dlgState, "history", histState));
    }
}
