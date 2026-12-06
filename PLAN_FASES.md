# Plan de Implementación — Auto Enchant (Necesse 1.4.0)

Checklist vivo de desarrollo por fases. Al completar cada fase se compila (`buildModJar`), se sube a GitHub y se prueba in-game con `runDevClient`.

---

## Fase 1 — Proyecto base Gradle (`1.4.0`) + 4 idiomas base + Estructura del mod
- [x] Crear estructura Gradle (`gradlew`, `gradlew.bat`, `settings.gradle`, `build.gradle`) en `Auto-Enchant/` apuntando a Necesse `1.4.0`.
- [x] Configurar metadatos del mod (`maxauric.autoenchant`, `Auto Enchant`, autor `MaxAuric`, `clientside = false`) y preparar `src/main/resources/preview.png`.
- [x] Crear clase principal `@ModEntry` (`AutoEnchantMod`) y los 4 archivos de localización base (`en.lang`, `es.lang`, `ru.lang`, `zh-CN.lang`).
- [x] **Prueba in-game:** Confirmar que el mod carga sin errores en Necesse `1.4.0` y aparece correctamente en la lista de Mods.

---

## Fase 2 — Motor de Auto-Enchant en Servidor + Probabilidad por QoL + Pareja Mago
- [x] Implementar cálculo exacto de probabilidad (`AutoEnchantMath`):
  - [x] `effectiveQoL = mageQoL + (isPartner ? 2 : 0)`.
  - [x] `effectiveQoL <= 5` → `p_base` vanilla real (sin "pity").
  - [x] `6 <= effectiveQoL <= 14` → curva progresiva `p_base + ((effectiveQoL - 5) / 10)^1.45 * (0.80 - p_base)`.
  - [x] `effectiveQoL >= 15` → **100% garantizado**.
- [x] Implementar bonus de **Pareja Mago (Opción C)** consultando `PlayerRomanceManager`: `-10%` costo en monedas, `+2` QoL virtual y `10%` de intento gratis por tirada.
- [x] Implementar bucle autoritativo en servidor dentro de `MageContainer` (1 intento cada **1.0 s**), con parada inmediata al acertar objetivo, quedarse sin monedas, retirar/cambiar el ítem, cerrar el menú o pulsar **Detener**.
- [x] Registrar acciones y eventos de red para sincronizar estado, intentos, monedas gastadas y QoL/pareja entre servidor y cliente.
- [x] **Prueba in-game:** Validar con `/setqualityoflife` y `/setromancelevel` que la probabilidad, el 100% garantizado en QoL 15 (o 13 con pareja), el descuento `-10%` y los intentos gratis funcionan sin sobregastos.

---

## Fase 3 — Interfaz lateral de 3 pestañas acoplada al Mago (`MageContainerForm`)
- [x] Acoplar el panel lateral a la derecha de la ventana de Encantar de `MageContainerForm` cuando haya un ítem encantable en el slot.
- [x] Implementar las **3 pestañas**:
  - [x] **`Objetivo`:** Lista scrolleable con todos los encantamientos válidos (tooltip con stats de cada uno), selección simple + botón **Auto-Encantar / Detener**.
  - [x] **`Múltiple`:** Lista scrolleable con checkboxes para marcar 2+ encantamientos aceptables.
  - [x] **`Historial`:** Lista scrolleable con los intentos de la sesión, contador de intentos/monedas gastadas y zona de reacciones del Mago.
- [x] Mostrar en vivo el **QoL efectivo**, icono/indicador si el Mago es tu **Pareja**, y el **`%` exacto por intento** (o **"100% Garantizado"**).
- [x] **Prueba in-game:** Probar las 3 pestañas, cambio de ítems (espada, arco, varita, pico, accesorio), parada automática al acertar, parada manual y falta de monedas.

---

## Fase 4 — Sistema de Diálogos y Reactividad por Clase (Español)
- [x] Implementar `MageDialogueManager` con todas las variantes en Español de `DIALOGOS_AUTO_ENCHANT.md`:
  - [x] Éxito con mucha suerte (1–3), estándar (4–12) y difícil (13+) — Normal / Pareja.
  - [x] Racha de mala suerte (10+ / 20+), parada manual y sin monedas — Normal / Pareja.
  - [x] Intento gratis exclusivo de Pareja (`10%`) y Garantizado (`QoL ≥ 15`).
  - [x] Reactividad por clase cuando sale un encantamiento negativo/malo (Melee, Ranged, Magic, Summon, Herramientas y Accesorios).
- [x] Integrar los diálogos limpiamente en la pestaña **Historial** (y opcionalmente en el encabezado/bocadillo del panel sin spammear el chat).
- [x] **Prueba in-game:** Verificar disparadores con distintas clases de ítems, Mago normal vs. Mago pareja, parada manual, sin oro y QoL 15.
- [x] Comando de cliente `/autoenchant [minimal|dialogue|history]` con preferencias locales persistentes por jugador.

---

## Fase 5 — Traducción a 4 idiomas, Pruebas LAN y Lanzamiento `v1.0`
- [x] Traducir todo el catálogo de `DIALOGOS_AUTO_ENCHANT.md` y textos de UI a **Inglés (`en.lang`)**, **Ruso (`ru.lang`)** y **Chino Simplificado (`zh-CN.lang`)** con auditoría 100% de claves (117/117 claves verificadas).
- [ ] Probar en **Multijugador LAN (`Auth 1` + `Auth 2`)**: dos jugadores usando el mismo Mago, uno siendo pareja y el otro no, sin interferencias de estado ni sobregastos.
- [x] Optimizar `preview.png` (`512x512`, `< 1 MB`), actualizar versión a `1.0` y pulir `README.md`.
- [x] Compilar `AutoEnchant-1.4.0-1.0.jar`, crear tag `v1.0` en GitHub y preparar descripción BBCode (Español + Inglés + GitHub) para **Steam Workshop**.
