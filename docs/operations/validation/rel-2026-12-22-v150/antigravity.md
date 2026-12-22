Commit: abf2c770324fb80fc6efa969406f469a72918d1a
Evidencia-SHA256: 727080a07f2b8755e83a32a650e977d8cba08b2e40e74b89ea4dce4ff984dfe5
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

- **Tarea:** `rel-2026-12-22-v150` (ronda 2 de 3, solo lectura).
- **Modelo y esfuerzo:** `[Modelo recomendado: gemini-4-neon xhigh]`; efectivos declarados por el entorno `Gemini 4 Neon` con esfuerzo `xhigh` (cumple el mínimo de nivel H).
- **Ámbito:** `docs/versiones/v1.5.0.md` y su coherencia con `docs/publicar-una-version.md`; verificación de H1 a H7 (con contraste de H3 frente al código de la 1.4.1) y revisión de todas las frases nuevas para asegurar exactitud, claridad sin jerga y ausencia de alarmismo innecesario.
- **Cambio respecto a la ronda 1 (`0ebd640..abf2c77`):** solo textos en `docs/publicar-una-version.md` (`0ae43a9`, `Task: M`) y `docs/versiones/v1.5.0.md` (`abf2c77`, `Task: rel-2026-12-22-v150`), sin cambios de código de producto ni de build.

---

## Estado de los hallazgos de la ronda 1 (H1 a H7)

| ID | Severidad (R1) | Estado | Prueba en el código y los documentos |
|---|---|---|---|
| **H1** | Alta | **CERRADO** | `docs/versiones/v1.5.0.md:11` acota ahora «Deshacer» al móvil y aclara que en el ordenador se borra al momento. Coincide con Android (`RecetasApp.kt:837-848`, `Repositories.kt:1395-1409`, Snackbar con «Deshacer» y `restoreItem`) y con escritorio (`ShoppingListView.java:322-336`, `ShoppingListRepository.java:181-185`, borrado inmediato sin confirmación ni restauración). |
| **H2** | Alta | **CERRADO** | `docs/versiones/v1.5.0.md:34` mantiene `RecetasFamiliares-v1.5.0.apk` y `docs/publicar-una-version.md` queda alineado: añade `Copy-Item` con ese nombre (`L53-57`), lo usa en `gh release create` junto a `--notes-file docs/versiones/v<version>.md` (`L66-70`) y en el ejemplo de `APP_UPDATE_ANDROID_URL` (`L96-97`). Además corrige el comando a `gradle :app:clean :app:assembleRelease`, advierte de `app-release-unsigned.apk` y enlaza `android-release.md` para verificar la firma (`L45-51`, coherente con `android-release.md:93-110`). |
| **H3** | Alta | **CERRADO** | Contrastado con `fuentes-1.4.1`: en la 1.4.1, `RecetasApp.kt:101-108` (al abrir) y `RecetasApp.kt:721, 735-737` (deslizar hacia abajo y botón Actualizar) llaman a `RecetasViewModel.refresh()` (`fuentes-1.4.1/RecetasViewModel.kt:591-606`), que solo ejecuta `recipeRepository.refresh()`, `stockRepository.refresh()` y `syncRepository.pullOnce()`, sin llamar nunca a `pushThenPull()`. La subida de pendientes en la 1.4.1 ocurre únicamente en el `SyncWorker` periódico de 30 minutos con red (`fuentes-1.4.1/RecetasViewModel.kt:619-627`, `fuentes-1.4.1/SyncWorker.kt:14-19`, `fuentes-1.4.1/Repositories.kt:594-698`). Al actualizar sin subir antes, `MIGRATION_3_4` (`AppContainer.kt:110-125`) pasa las filas de `shopping_list_items` en `syncVersion = 0` (que `fuentes-1.4.1/Repositories.kt:717-732` conserva como `0` tras marcar sin red) a `LEGACY_SYNC_VERSION`, dejándolas como sincronizadas y haciendo que el siguiente pull las pise; el resto de secciones pasa a `UNRESOLVED_SYNC_VERSION` y las resuelve `resolveLegacyCopies` (`Repositories.kt:162-177, 879-889`). El nuevo aviso de `docs/versiones/v1.5.0.md:28` cubre las cinco secciones, refleja exactamente la realidad de la 1.4.1 (mejor que la propuesta de la ronda 1, que habría sido insuficiente) y da una instrucción práctica y comprensible («alrededor de una hora, mejor cargando»). |
| **H4** | Media | **CERRADO** | `docs/versiones/v1.5.0.md:15` indica ahora que en el ordenador hace falta conexión «para ver las listas y para cambiarlas; si se corta, avisa». Coincide con `ShoppingListRepository.java:24-27` (las vistas no leen la caché en memoria) y `ShoppingListView.java:118-133, 189-205, 531-547` (`loadAll`, `loadItems` y mensajes claros en español si no hay red). |
| **H5** | Media | **CERRADO** | `docs/versiones/v1.5.0.md:20` añade «El otro se pierde y la aplicación no avisa.» Coincide con el comportamiento tras un 409 en `Repositories.kt:142-167, 777-791, 1012-1021` y `SyncService.java:1084-1088` (y con `CONTINUAR.md:13`, sprint 2.3). |
| **H6** | Media | **CERRADO** | `docs/versiones/v1.5.0.md:13` aclara «El resto de la familia solo puede ver las listas y lo que ya está comprado, sin cambiar ni marcar nada.» Coincide con `ShoppingListService.java:52-63, 159-174, 208-226, 244-252`, `SyncService.java:272, 460-468`, `RecetasApp.kt:755, 870-874` y `ShoppingListView.java:40, 535`. |
| **H7** | Baja | **CERRADO** | Se eliminó la nota interna de `docs/versiones/v1.5.0.md:3`, se movió el arreglo de la ayuda a su propia sección `## También corregido` (`L22-24`, coherente con `HelpContent.kt:22` frente a `fuentes-1.4.1/HelpContent.kt:21, 90`) y cada párrafo queda en una sola línea para que GitHub Releases no introduzca saltos visuales inesperados. |

---

## Revisión de las frases nuevas y coherencia general

Todas las frases nuevas y reescritas de `docs/versiones/v1.5.0.md` (`L3, L11, L13, L15, L20, L22-24, L28`) y de `docs/publicar-una-version.md` (`L45-57, L68-70, L96-97`) han sido contrastadas:

- **Exactitud:** no se ha detectado ninguna afirmación falsa ni promesa no respaldada por el código. El aviso de `L28` distingue bien la acción preventiva (esperar ~1 h si hubo cambios sin conexión en cualquiera de las cinco secciones) del riesgo directo más probable si se actualiza antes (perder lo marcado en la compra).
- **Claridad para la familia:** lenguaje llano, sin tecnicismos (`WorkManager`, `syncVersion`, `409`, `pull`), con consecuencias concretas y accionables (evita el error habitual de creer que abrir la 1.4.1 o deslizar hacia abajo sube los cambios).
- **Tono:** honesto sobre lo que no existe o no avisa (sin «Deshacer» en Windows, pérdida silenciosa en conflicto simultáneo, espera previa solo si hubo cambios sin conexión) sin alarmar a quien usa la app con red normal.
- **Coherencia con `docs/publicar-una-version.md`:** nombres de artefactos (`RecetasFamiliares-v1.5.0.apk` y `RecetasFamiliares-Instalador-v1.5.0.exe`), comando de release (`--notes-file docs/versiones/v<version>.md`), advertencia de APK sin firmar y referencia a `android-release.md` coinciden sin contradicciones.

---

## Hallazgos nuevos introducidos por este cambio

**Ninguno.** No hay hallazgos bloqueantes, Altos, Medios ni Bajos nuevos en `docs/versiones/v1.5.0.md` ni en el ajuste de `docs/publicar-una-version.md`.

### Qué impide aprobar e integrar `rel-2026-12-22-v150`

**Nada.** Los siete hallazgos de la ronda 1 están cerrados y el texto de las notas y de la guía es coherente con el código.

### Reservas antes de publicar la 1.5.0 a la familia (no impiden aprobar esta tarea)

Las siguientes comprobaciones ya declaradas como pendientes condicionan las afirmaciones operativas de `docs/versiones/v1.5.0.md:32-35` y deben completarse antes de anunciar la release a la familia:

1. **Android con firma oficial y móvil real:** `v1.5.0.md:32, 34` garantiza instalación encima conservando datos y sesión; hasta ahora solo se probó en emulador la actualización 1.4.2→1.5.0 con firma de depuración. Falta validar el APK firmado con el keystore oficial (incluyendo `apksigner`, `aapt2` y `mapping.txt` según `android-release.md`) en un dispositivo real.
2. **Windows sobre 1.4.1 y estabilidad del arranque del `.exe`:** `v1.5.0.md:32, 35` promete actualización encima conservando datos y sesión. Queda pendiente instalar la 1.5.0 sobre la 1.4.1 en Windows y confirmar que el `.exe` empaquetado abre su ventana de forma consistente (en las pruebas previas abrió en el segundo intento tras un primer intento sin ventana de causa no confirmada).
3. **Aviso de versión nueva:** comprobar la respuesta de `/api/v1/app-version` y la descarga desde el aviso en ambos clientes tras el paso 6 de `docs/publicar-una-version.md`.

### Qué puede ir a tareas posteriores (anterior a este cambio)

- **P1 a P4 (ronda 1):** textos de ayuda interna aún desalineados con la 1.5.0 (`HelpContent.kt:95` y `HelpContent.java:180` sobre «gana el último cambio guardado»; `HelpContent.java:56, 152` y controles visibles para no administradores en `ShoppingListView.java`; icono de paleta en `HelpContent.kt:99`; mención a la ayuda en `docs/roadmap.md:20`). Sprints 2.3 y 4.
- **R4 (Codex):** propiedad `1.5.0.0.0` del instalador.
- **Riesgos ya aceptados por el usuario en tareas anteriores:** H25, H26, H27 y R23 a R26 (sprints 2.2 y 6.2), e iOS fuera de esta entrega.

---

## Validación ejecutada y no ejecutada

- **Ejecutada (revisión en solo lectura sobre `.superpowers/revision-14/`):**
  - Inspección de `diff-ronda.patch` (`0ebd640..abf2c77`), `diff-tarea.patch`, `log.txt`, `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 avisos no verificados conocidos en `example.test`; salida 0), `evidencia.json` (`commit` `abf2c770324fb80fc6efa969406f469a72918d1a`, perfiles `desktop` y `android` con `exit_code: 0`) e `informe-anterior-antigravity.md`.
  - Lectura y contraste completo de `fuentes/v1.5.0.md`, `fuentes/publicar-una-version.md`, `fuentes/android-release.md`, `fuentes/AppContainer.kt`, `fuentes/Repositories.kt`, `fuentes/SyncWorker.kt`, `fuentes/RecetasApp.kt`, `fuentes/ShoppingEditors.kt`, `fuentes/ShoppingSuggestions.kt`, `fuentes/ShoppingListView.java`, `fuentes/ShoppingListRepository.java`, `fuentes/ShoppingListService.java`, `fuentes/SyncService.java`, `fuentes/HelpContent.kt`, `fuentes/HelpContent.java`, `fuentes/CONTINUAR.md`, `fuentes/HANDOFF.md` y `fuentes/roadmap.md`.
  - Contraste específico de H3 contra el código de la 1.4.1 en `fuentes-1.4.1/`: `RecetasViewModel.kt`, `SyncWorker.kt`, `Repositories.kt`, `RecetasApp.kt`, `ShoppingListView.java`, `HelpContent.kt` y `HelpContent.java`.
- **No ejecutada:**
  - No se ejecutaron comandos, compilaciones ni pruebas en esta sesión (revisión en solo lectura).
  - No se incluyeron en el paquete `Daos.kt` ni `RecetasViewModel.kt` de la 1.5.0: el detalle de `legacyCopyDao().settleUnknownToServer` se verifica por contrato y comentarios en `AppContainer.kt` y `Repositories.kt`.
  - Quedan pendientes del implementador y del usuario antes de publicar: APK con firma oficial, prueba en móvil real, actualización de Windows 1.4.1→1.5.0, confirmación del arranque estable del `.exe` empaquetado y comprobación del aviso de versión nueva.
