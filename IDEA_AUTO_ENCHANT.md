# Documento de Diseño: Auto Enchant (Necesse 1.4.0)

- **Nombre del mod:** Auto Enchant
- **Autor:** MaxAuric
- **Versión objetivo del juego:** Necesse `1.4.0`
- **Estado:** Fase de diseño (previo a programación)

> **Credits & Inspiration:**
> The core auto-reroll concept is heavily inspired by **Sad Anion's Auto Reforge** mod for Terraria (tModLoader). Adapted and expanded for Necesse with an NPC happiness luck system.

---

## 1. Concepto

**Auto Enchant** mejora la experiencia de encantamiento con el **Mago (`MageHumanMob`)** en **Necesse 1.4.0**, combinando:
1. **Auto-encantamiento cómodo y seguro (inspirado en *Auto Reforge*):** En lugar de hacer decenas de clicks manuales arriesgándote a dar un click de más y perder el encantamiento que buscabas, eliges tu encantamiento objetivo en un panel lateral scrolleable a la derecha de la ventana del Mago y pulsas **Auto-Encantar**. El mod realiza los rerolls automáticamente y se detiene al instante cuando sale el encantamiento buscado.
2. **Sistema de Suerte por Felicidad del Mago (novedad propia para Necesse):**
   - Aprovecha el sistema nativo de felicidad del colono (`settlerHappiness`), que en Necesse sigue sumando puntos incluso más allá del umbral base de `"Extremely Happy"`.
   - A mayor felicidad del Mago, mayor probabilidad de que salga el encantamiento seleccionado.
   - Al alcanzar la felicidad máxima optimizada (umbral tope, p. ej. nivel/puntos máximos equivalentes al tope optimizado de `15` / felicidad máxima real del colono — *a confirmar valor exacto en código durante el cierre de diseño*), el encantamiento seleccionado queda **garantizado (100%)** en el reroll (pagando igualmente el costo normal de monedas).
3. **Probabilidad real (sin sistema gacha / sin "pity"):**
   - Cada reroll es una tirada probabilística independiente (p. ej., una probabilidad de `1/20` no garantiza que salga al intento 20; puede salir al 1.º o tardar 45 intentos si tienes muy mala suerte, salvo que el Mago alcance el tope máximo garantizado).
4. **Soporte Multi-idioma desde `v1.0`:**
   - Español (`es.lang`), Inglés (`en.lang`), Ruso (`ru.lang`) y Chino Simplificado (`zh-CN.lang`).

---

## 2. Funcionamiento

### Flujo de uso (Interfaz del Mago)
1. El jugador habla con el **Mago** y abre la pestaña nativa de **Encantar** (`MageContainerForm`).
2. Al colocar un ítem encantable (`Enchantable`) en la ranura de encantamiento:
   - A la **derecha** de la ventana de encantamiento aparece un **panel lateral con scroll** (estilo *Auto Reforge*) listando dinámicamente todos los encantamientos válidos para ese ítem (`Enchantable.getValidEnchantmentIDs(item)`), con su nombre localizado y tooltip de estadísticas.
   - El panel muestra también el **nivel de felicidad actual del Mago** y el **multiplicador / probabilidad actual** de obtener el encantamiento elegido (o el indicador **"Garantizado 100%"** si alcanza el tope máximo).
3. El jugador selecciona el encantamiento deseado en la lista lateral.
4. Al pulsar **Auto-Encantar**:
   - Si el ítem **ya tiene** el encantamiento seleccionado, el botón se bloquea o no realiza rerolls (evita gastar monedas por accidente).
   - El sistema ejecuta rerolls sucesivos (cobrando normalmente las monedas por cada intento a través del servidor) hasta que ocurra cualquiera de estas condiciones de parada:
     1. **Éxito:** el ítem obtiene el encantamiento objetivo (se detiene inmediatamente y reproduce sonido de éxito).
     2. **Sin monedas suficientes:** se detiene limpiamente con aviso.
     3. **Parada manual:** el jugador pulsa **Detener**, saca el ítem de la ranura o cierra la ventana del Mago.

### Mecánica de Probabilidad y Felicidad del Mago *(puntos por afinar en diseño)*
- **Tiradas independientes:** Cada intento usa la lotería ponderada del Mago (`MageContainer.getBiasedEnchantmentLottery` / pesos ajustados por felicidad), aumentando el peso del encantamiento objetivo conforme sube la felicidad del Mago.
- **Umbral garantizado:** Cuando el Mago alcanza el tope máximo de felicidad optimizada (superando la felicidad base estándar), la probabilidad del encantamiento objetivo pasa a ser **100% garantizada** (siempre pagando el costo en monedas del encantamiento).
- **Costo:** Se mantiene el costo nativo de Necesse (`MageContainer.getEnchantCost()`, que ya contempla el descuento nativo por felicidad).

---

## 3. Posibles Errores y Casos Borde

- **Click de más / condición de carrera en multijugador (LAN/Servidor):**
  - *Problema:* Si el cliente enviara varios paquetes de encantamiento seguidos sin esperar respuesta del servidor, podría hacer 1 reroll extra y sobreescribir el encantamiento deseado.
  - *Prevención:* El bucle de auto-encantamiento debe ejecutarse **de forma autoritativa en el servidor** (o estrictamente paso a paso esperando la confirmación de cada tirada), deteniéndose de inmediato en el mismo tick en que el ítem obtiene el encantamiento objetivo.
- **Ítem no encantable o ranura vacía:**
  - Si se saca el ítem o se cambia por otro diferente (por ejemplo de arma cuerpo a cuerpo a accesorio), la lista lateral se actualiza/limpia inmediatamente, se cancela cualquier auto-encantamiento activo y se limpia la selección previa.
- **Ítem que ya posee el encantamiento seleccionado:**
  - Impedir iniciar Auto-Encantar si el encantamiento actual ya coincide con el objetivo para evitar desperdiciar monedas.
- **Mago sin asentamiento (Mago salvaje / visitante) vs. Mago colono:**
  - Si el Mago aún no pertenece a un asentamiento (felicidad base/neutra), el sistema funciona normalmente con la probabilidad base sin crashear.
- **Encantamientos añadidos por otros mods:**
  - Al consultar dinámicamente `Enchantable.getValidEnchantmentIDs(item)` y `EnchantmentRegistry.getEnchantment(id)`, el mod será automáticamente compatible con armas, herramientas, accesorios y encantamientos de otros mods.
- **Velocidad de reroll y rendimiento / spam de sonido:**
  - Usar un intervalo cómodo y controlado entre rerolls (p. ej. ~120–180 ms) para dar feedback visual/sonoro claro al jugador y permitirle pulsar **Detener** si ve que está gastando demasiadas monedas.

---

## 4. Cosas del juego a reutilizar y elementos nuevos

### A reutilizar de Necesse `1.4.0`
- **Contenedor e interfaz del Mago:** `MageContainer`, `MageContainerForm`, `MageHumanMob`, `ShopContainer`.
- **Sistema de encantamientos:** `Enchantable`, `ItemEnchantment`, `EnchantmentRegistry`, `MageContainer.getBiasedEnchantmentLottery(...)` y `MageContainer.getEnchantCost()`.
- **Sistema de felicidad del colono:** `HumanMob.settlerHappiness`, `SettlerThoughtsList`, `FormSettlerHappinessBar`.
- **Localización nativa:** `en.lang`, `es.lang`, `ru.lang`, `zh-CN.lang`.

### Elementos nuevos a crear
- **Panel lateral de selección de encantamientos:** `Form` acoplado a la derecha de `MageContainerForm` con lista scrolleable de encantamientos válidos, tooltip de stats, indicador de felicidad/suerte y botones **Auto-Encantar / Detener**.
- **Acción de servidor para Auto-Enchant y ajuste de probabilidad:** `ContainerCustomAction` + lógica de servidor para aplicar el bonus de suerte por felicidad (y el 100% garantizado al tope máximo) y ejecutar los rerolls de forma segura sin sobregastos.
- **Textos localizados en 4 idiomas** (`en`, `es`, `ru`, `zh-CN`).
