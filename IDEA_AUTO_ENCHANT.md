# Documento de Diseño: Auto Enchant (Necesse 1.4.0)

- **Nombre del mod:** Auto Enchant
- **Autor:** MaxAuric
- **Versión objetivo del juego:** Necesse `1.4.0`
- **Estado:** Diseño cerrado (listo para implementación por fases)

> **Credits & Inspiration:**
> The core auto-reroll concept is heavily inspired by **Sad Anion's Auto Reforge** mod for Terraria (tModLoader). Adapted and expanded for Necesse with an NPC happiness luck system.

---

## 1. Concepto

**Auto Enchant** renueva la experiencia de encantamiento con el **Mago (`MageHumanMob`)** en **Necesse 1.4.0**, combinando comodidad estilo *Auto Reforge* con un sistema profundo de suerte por **Calidad de Vida (`settlerQualityOfLife`)**, bonus especial por tener al **Mago como Pareja (`PlayerRomanceManager`)** y un catálogo rico de **reacciones y diálogos dinámicos** del Mago.

### Pilares cerrados del diseño
1. **Panel lateral de 3 pestañas acoplado al Mago (`MageContainerForm`):**
   - **Pestaña 1 — `Objetivo` (Principal):** Lista scrolleable de todos los encantamientos válidos para el ítem colocado (`Enchantable.getValidEnchantmentIDs`); click en 1 objetivo y pulsar **Auto-Encantar / Detener**.
   - **Pestaña 2 — `Múltiple` (Conformarse):** Checkboxes para marcar 2 o más encantamientos aceptables (se detiene automáticamente en cuanto salga cualquiera de ellos).
   - **Pestaña 3 — `Historial`:** Registro en vivo de los intentos de la sesión (encantamiento obtenido en cada tirada, intentos totales, monedas gastadas) + **diálogos reactivos del Mago** (incluyendo suerte, mala suerte, parada manual, sin dinero, intentos gratis y reactividad por clase de ítem).
2. **Ritmo cómodo de 1 segundo por intento:**
   - Exactamente **1.0 s** entre rerolls para observar cada resultado, escuchar el sonido y poder pulsar **Detener** en cualquier momento sin pasarse del encantamiento deseado.
3. **Probabilidad real (sin sistema gacha / sin "pity") + Escalado por Calidad de Vida (`QoL`):**
   - Cada reroll es una tirada probabilística independiente (p. ej. `5%` no garantiza éxito al intento 20).
   - A partir de `QoL efectivo 6` hasta `14` aumenta progresivamente la probabilidad del encantamiento elegido; al alcanzar **`QoL efectivo ≥ 15`**, el encantamiento queda **100% garantizado** (pagando el costo normal).
4. **Bonus de Pareja Mago (Opción C — `PlayerRomanceManager`):**
   - **`-10%` de descuento extra** en monedas por intento.
   - **`+2` niveles virtuales de QoL** para el cálculo de suerte (permite alcanzar el 100% garantizado desde `QoL 13`).
   - **`10%` de probabilidad de intento gratis** en cada reroll (sin cobrar monedas, con diálogos románticos exclusivos).
   - **Variantes románticas de diálogos** en el Historial para cada disparador.
5. **Soporte Multi-idioma nativo (4 idiomas):**
   - Español (`es.lang`), Inglés (`en.lang`), Ruso (`ru.lang`) y Chino Simplificado (`zh-CN.lang`), respaldados por el catálogo maestro en [DIALOGOS_AUTO_ENCHANT.md](DIALOGOS_AUTO_ENCHANT.md).

---

## 2. Funcionamiento y Tabla Exacta de Probabilidades

### Fórmula exacta (adaptada dinámicamente a la cantidad `N` de encantamientos del objeto)
*(Nota: **QoL** = **Quality of Life / Calidad de vida** del colono en Necesse `1.4.0`).*

Cada tipo de objeto tiene una cantidad distinta `N` de encantamientos válidos (por ejemplo, un **Pico** tiene `N = 5` encantamientos posibles, mientras una **Espada** tiene alrededor de `N = 20`). Al encantar, Necesse excluye el encantamiento que ya tiene puesto el objeto, por lo que quedan `N_disponibles` candidatos (`N - 1` si ya está encantado, o `N` si no tiene encantamiento).

1. **Probabilidad base real (`p_base`):**
   - Si seleccionaste `k` encantamientos objetivo (`k = 1` en **Objetivo**, o `k >= 1` en **Múltiple**):
     $$p_{\text{base}} = \frac{k}{N_{\text{disponibles}}}$$
   - *Ejemplos:*
     - En un **Pico** (`N = 5`, ya encantado → `4` disponibles), elegir 1 encantamiento da $p_{\text{base}} = 1/4 = 25.0\%$.
     - En una **Espada** (`N = 21`, ya encantada → `20` disponibles), elegir 1 encantamiento da $p_{\text{base}} = 1/20 = 5.0\%$.
2. **Escalado por Calidad de vida (`effectiveQoL = mageQoL + (isPartner ? 2 : 0)`):**
   - Si `effectiveQoL <= 5`: $p = p_{\text{base}}$ *(probabilidad nativa exacta, sin bonus extra)*.
   - Si `6 <= effectiveQoL <= 14`:
     $$p = p_{\text{base}} + \left(\frac{\text{effectiveQoL} - 5}{10}\right)^{1.45} \cdot \max(0,\; 0.80 - p_{\text{base}})$$
     *(Así, en el ejemplo del Pico con $p_{\text{base}} = 25\%$ y Calidad de vida `6`, sube a `25.0% + 2.0% = 27.0%`, y escala suavemente hacia arriba sin importar si el objeto tiene 5 o 25 encantamientos).*
   - Si `effectiveQoL >= 15`: **$p = 100\%$ (Garantizado)**.

| `QoL efectivo` | Mago Normal | Mago Pareja (`+2` QoL) | Probabilidad por intento *(base `5%`)* | Probabilidad por intento *(base `10%`)* |
|---|---|---|---|---|
| **0 – 5** | QoL 0–5 | QoL 0–3 | **5.0%** | **10.0%** |
| **6** | QoL 6 | QoL 4 | **7.7%** | **12.5%** |
| **7** | QoL 7 | QoL 5 | **12.3%** | **16.8%** |
| **8** | QoL 8 | QoL 6 | **18.1%** | **22.2%** |
| **9** | QoL 9 | QoL 7 | **24.8%** | **28.5%** |
| **10** | QoL 10 | QoL 8 | **32.5%** | **35.7%** |
| **11** | QoL 11 | QoL 9 | **40.9%** | **43.6%** |
| **12** | QoL 12 | QoL 10 | **50.0%** | **52.1%** |
| **13** | QoL 13 | QoL 11 | **59.8%** | **61.3%** |
| **14** | QoL 14 | QoL 12 | **70.2%** | **71.1%** |
| **≥ 15** | **QoL 15+** | **QoL 13+** | **100% (Garantizado)** | **100% (Garantizado)** |

### Flujo de ejecución en servidor
1. El jugador coloca un ítem encantable en el slot del Mago y elige 1 objetivo (pestaña **Objetivo**) o varios (pestaña **Múltiple**).
2. Al pulsar **Auto-Encantar**, el cliente envía al servidor la lista de IDs objetivo; el servidor valida que el ítem sea encantable y que no tenga ya uno de los encantamientos objetivo.
3. Cada **1.0 segundo**, el servidor ejecuta 1 tirada autoritativa:
   - Verifica monedas (aplicando `-10%` si es Pareja, y tirando el `10%` de intento gratis si es Pareja).
   - Aplica la fórmula de probabilidad según `effectiveQoL` (o 100% si `effectiveQoL >= 15`).
   - Envía al cliente el resultado del intento para actualizar el **Historial** y disparar el diálogo correspondiente del Mago.
   - Se detiene automáticamente al obtener un objetivo, quedarse sin monedas, sacar el ítem, cerrar la ventana o pulsar **Detener**.

---

## 3. Posibles Errores y Casos Borde

- **Condición de carrera / reroll extra en multijugador:** Todo el bucle corre de forma autoritativa en el servidor (1 tirada por segundo en `tick()`), deteniéndose en el mismo instante en que acierta el encantamiento objetivo.
- **Cambio o retiro del ítem durante el proceso:** Si el jugador saca el ítem o pone otro en `ENCHANT_SLOT`, el servidor cancela inmediatamente el auto-encantamiento y el panel actualiza la lista de encantamientos válidos.
- **Ítem que ya tiene el encantamiento elegido:** Bloquear el inicio de Auto-Encantar si el encantamiento actual ya está en los objetivos seleccionados.
- **Mago de poblado (aldea NPC) vs. Mago colono (en asentamiento del jugador):**
  - **Mago de poblado:** Funciona con sus probabilidades nativas base (`QoL = 0`, sin bonus de pareja ni escalado de QoL), pero **con todo nuestro agregado de Auto-Encantar** (panel lateral, selección, historial y diálogos).
  - **Mago colono en tu asentamiento:** Además del Auto-Encantado, aplica el **escalado de suerte por Calidad de Vida (`QoL 6..14` → `15` garantizado)** y los **bonus de Pareja Mago** si tienes romance con él.
- **Compatibilidad con otros mods:** Al leer `Enchantable.getValidEnchantmentIDs(item)` y `EnchantmentRegistry`, cualquier arma/herramienta/accesorio o encantamiento de otro mod aparece y funciona automáticamente.
- **Detección de clase de ítem para diálogos reactivos:** Se clasifica consultando los 6 pools nativos de `EnchantmentRegistry` (`meleeItemEnchantments`, `rangedItemEnchantments`, `magicItemEnchantments`, `summonItemEnchantments`, `toolDamageEnchantments`, `equipmentEnchantments`), con fallback genérico para ítems especiales.

---

## 4. Cosas del juego a reutilizar y elementos nuevos

### A reutilizar de Necesse `1.4.0`
- **Mago y contenedor:** `MageContainer`, `MageContainerForm`, `MageHumanMob`, `ShopContainer`.
- **Encantamientos:** `Enchantable`, `ItemEnchantment`, `EnchantmentRegistry`, `MageContainer.getBiasedEnchantmentLottery(...)`, `MageContainer.getEnchantCost()`.
- **Felicidad, QoL y Romance:** `HumanMob.settlerHappiness`, `HumanMob.settlerQualityOfLife`, `HumanMob.getRomanceManager(...)`, `PlayerRomanceManager`.
- **Localización nativa:** `en.lang`, `es.lang`, `ru.lang`, `zh-CN.lang`.

### Elementos nuevos a crear
- **Motor servidor de Auto-Enchant + Probabilidad QoL + Pareja:** Extensión/parche de `MageContainer` con acciones de red (`startAutoEnchant`, `stopAutoEnchant`) y evento de sincronización del Historial y diálogos.
- **Panel lateral de 3 pestañas (`AutoEnchantSideForm`):** Acoplado a la derecha de `MageContainerForm` con pestañas **Objetivo**, **Múltiple** e **Historial**, mostrando QoL efectivo, `%` exacto en vivo y diálogos del Mago.
- **Catálogo de diálogos (`DIALOGOS_AUTO_ENCHANT.md`) y textos en 4 idiomas.**
