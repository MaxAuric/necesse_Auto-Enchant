# Auto Enchant (Necesse 1.4.0)

**Auto Enchant** is a server-authoritative mod for **Necesse 1.4.0** (by **MaxAuric**) that adds an **auto-reroll enchanting panel** to the Mage alongside a **Quality of Life (QoL) luck system**, **Partner Mage bonuses**, a **live reactive Mage dialogue window** with native facial expressions, and a **session history log**.

Full native localization in **4 languages**: `Español`, `English`, `Русский`, and `简体中文`.

> **Credits & Inspiration:**
> The core auto-reroll concept is heavily inspired by **Sad Anion's Auto Reforge** mod for Terraria (tModLoader). Adapted and expanded for Necesse with an NPC happiness / Quality of Life luck system.

---

## Features

- **3-Tab Side Panel next to the Mage's Enchant window:**
  - **Target (`Objetivo`):** Scrollable list of all valid enchantments for the equipped item (with stat tooltips) and one-click **Auto Enchant / Stop** (1 roll per second).
  - **Multiple (`Múltiple`):** Check 2 or more acceptable enchantments at once, with quick **All Good** (`Todos buenos`, selects every enchantment with at least one positive modifier) and **Clear** (`Limpiar`) buttons.
  - **History (`Historial`):** Session roll log showing each attempt, coins spent, free rolls, and totals.
- **Quality of Life (QoL) Luck Scaling:**
  - `Effective QoL <= 4` (including village/homeless Mages): pure vanilla probability (`p_base = k / N_available`).
  - `Effective QoL 5..11`: smooth progressive luck curve from vanilla up to ~80%:
    `p = p_base + ((effectiveQoL - 4) / 8)^1.45 * (0.80 - p_base)`
  - `Effective QoL >= 12`: **100% Guaranteed** target enchantment on the next roll.
- **2-Stage Romance Bonus:**
  - **Dating Mage** (flower given / romance missions in progress): `+1` virtual QoL, `-5%` coin cost, `5%` chance for a **FREE** roll.
  - **Official Partner Mage** (relationship formalized after completing romance missions): `+2` virtual QoL (reaches 100% Guaranteed at QoL 10), `-10%` coin cost, `10%` chance for a **FREE** roll.
- **Reactive Mage Portrait & Dialogues:**
  - RPG-style dialogue panel to the left of the Enchant window featuring the Mage's live helmet-less portrait with native Necesse facial expressions (`HAPPY`, `BLUSH`, `SURPRISED`, `SAD`, `ANGRY`, `BORED`).
  - Works on **both Auto-Enchant and manual vanilla Enchant clicks**!
  - 76 localized dialogue variants across 9 triggers (lucky/standard/hard success, bad luck streak, manual stop, out of coins, partner free roll, guaranteed QoL 12, and 6 item-class reactions).
- **Per-Player Minimalist UI Command (`/autoenchant`):**
  - `/autoenchant` — Show current UI preferences.
  - `/autoenchant minimal` — Toggle Minimal Mode (hides both Mage dialogues and History tab).
  - `/autoenchant dialogue` — Toggle the left Mage dialogue window.
  - `/autoenchant history` — Toggle the History tab (automatically expands Target & Multiple tabs).
  - Saved locally per player in `autoenchant_prefs.cfg` (no admin/cheats required).
- **Multiplayer Safe:**
  - All rolls, coin deductions, QoL luck, and partner checks run authoritatively on the server per player container.

---

## Building from Source

Requires JDK 17+ and Necesse `1.4.0` installed.

```powershell
.\gradlew.bat buildModJar --no-daemon
```

The compiled JAR is generated at `build/jar/AutoEnchant-1.4.0-1.0.jar`.

---

## Documentation
- [IDEA_AUTO_ENCHANT.md](IDEA_AUTO_ENCHANT.md) — Full design spec and probability math.
- [DIALOGOS_AUTO_ENCHANT.md](DIALOGOS_AUTO_ENCHANT.md) — Dialogue trigger catalog.
- [PLAN_FASES.md](PLAN_FASES.md) — Phased implementation checklist.
