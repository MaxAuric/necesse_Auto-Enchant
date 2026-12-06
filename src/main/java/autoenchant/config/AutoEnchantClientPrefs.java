package autoenchant.config;

import necesse.engine.GlobalData;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;

/**
 * Per-player client UI preferences for Auto Enchant, persisted locally in Necesse's cfg folder:
 * - showDialogues: toggles the left-side Mage portrait & reactive dialogue window.
 * - showHistory: toggles the History tab on the right-side Auto Enchant panel.
 */
public class AutoEnchantClientPrefs {

    public static boolean showDialogues = true;
    public static boolean showHistory = true;

    private static File getPrefsFile() {
        return new File(GlobalData.cfgPath() + "autoenchant_prefs.cfg");
    }

    public static void load() {
        File file = getPrefsFile();
        if (!file.exists()) {
            return;
        }
        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream(file)) {
            props.load(fis);
            showDialogues = Boolean.parseBoolean(props.getProperty("showDialogues", "true"));
            showHistory = Boolean.parseBoolean(props.getProperty("showHistory", "true"));
        } catch (Exception ignored) {
            showDialogues = true;
            showHistory = true;
        }
    }

    public static void save() {
        File file = getPrefsFile();
        Properties props = new Properties();
        props.setProperty("showDialogues", String.valueOf(showDialogues));
        props.setProperty("showHistory", String.valueOf(showHistory));
        try {
            if (file.getParentFile() != null) {
                file.getParentFile().mkdirs();
            }
            try (FileOutputStream fos = new FileOutputStream(file)) {
                props.store(fos, "Auto Enchant client UI preferences");
            }
        } catch (Exception ignored) {
        }
    }
}
