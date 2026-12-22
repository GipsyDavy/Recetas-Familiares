Commit: 0ebd640e56b4d1f3883e48a07bb18a13851c7025
Evidencia-SHA256: 357ae7bbcbab88a96de1eeb796f89e06965b921bcd708fb348c0cbc69c6b66cf
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

- **Tarea:** `rel-2026-12-22-v150` (ronda 1 de 3, solo lectura)
- **Modelo y esfuerzo:** recomendados `gemini-4-neon xhigh`; efectivos declarados por el entorno `Gemini 4 Neon` con esfuerzo `xhigh` (cumple el mínimo de nivel H).
- **Ámbito:** exactitud y claridad para la familia de `docs/versiones/v1.5.0.md` frente al código actual y la 1.4.1, y coherencia con `HANDOFF.md`, `CONTINUAR.md` y `docs/publicar-una-version.md`.

---

## Contraste frase por frase de `docs/versiones/v1.5.0.md`

| Líneas | Afirmación en `docs/versiones/v1.5.0.md` | Juicio | Prueba en el código y documentos |
|---|---|---|---|
| L3 | «Para el móvil (Android) y el ordenador (Windows).» *(seguido de «Texto para la página de la versión.»)* | EXACTA *(con nota interna sobrante, ver H7)* | `android/app/build.gradle.kts` sube a `versionCode = 6`, `versionName = "1.5.0"`; `desktop/pom.xml`, `desktop/dependency-reduced-pom.xml` y `desktop/build-installer.ps1` suben a `1.5.0` (`diff-tarea.patch`). iOS queda fuera por decisión del usuario. |
| L7 | «Hasta ahora las listas solo se podían ver y marcar.» | EXACTA | En la 1.4.1 (`fuentes-1.4.1/RecetasApp.kt:717-823` y `fuentes-1.4.1/ShoppingListView.java:1-292`) solo existían listado, consulta, marcado y compartir/exportar; no había creación, edición ni borrado. |
| L7–10 | «Desde esta versión, quien administra la familia puede: Crear, renombrar y borrar listas, y añadir, cambiar o quitar productos. Con el nombre basta; la cantidad, la unidad y las observaciones son opcionales.» | EXACTA | `ShoppingListService.java:66-252` y `SyncService.java:272, 460-468` exigen `OWNER` o `ADMIN` (`requireEditor`). Android (`RecetasApp.kt:755-882`, `ShoppingEditors.kt:75-189`, `Repositories.kt:1326-1444`) y Windows (`ShoppingListView.java:75-88, 138-186, 252-403`, `ShoppingListRepository.java:118-247`) implementan todas esas acciones con solo el nombre obligatorio. |
| L11–12 | «Elegir en vez de escribir: al teclear salen productos de listas anteriores, de la despensa y de las recetas. «Habituales» reúne los que más compráis.» | EXACTA | Android (`ShoppingSuggestions.kt:34-97`, `ShoppingEditors.kt:75-126, 204-243`) y Windows (`ShoppingListView.java:212-231, 256-290, 405-446`, `ShoppingListRepository.java:81-91`) combinan historial de listas, despensa e ingredientes de recetas; «Habituales» muestra hasta 20 del historial ordenados por frecuencia y recencia (en Windows el calentamiento inicial carga hasta las 10 listas más recientes). |
| L13 | «Deshacer si se quita un producto sin querer.» | **FALSA** *(en Windows; exacta solo en Android)* | Android ofrece Snackbar con «Deshacer» y `restoreShoppingItem` (`RecetasApp.kt:837-848`, `Repositories.kt:1395-1409`). Windows borra de inmediato al pulsar `✕`, sin botón «Deshacer», sin confirmación y sin método `restoreItem` (`ShoppingListView.java:322-336`, `ShoppingListRepository.java:181-185`). **Ver H1.** |
| L15 | «El resto de la familia ve las listas y lo que ya está comprado.» | **IMPRECISA** *(ambigua sobre marcar)* | El servidor impide a `MEMBER` también marcar (`ShoppingListService.java:208-226`, `SyncService.java:272`) y Android 1.5.0 desactiva la casilla (`RecetasApp.kt:870`, frente a 1.4.1 que dejaba pulsarla en `fuentes-1.4.1/RecetasApp.kt:798`). Al no decir «solo ve» ni aclarar que marcar también es solo de quien administra, resulta ambiguo, sobre todo en Windows donde los botones y casillas siguen visibles y devuelven error de permisos (`ShoppingListView.java:40, 75-88, 309-349`). **Ver H6.** |
| L17 (1.ª frase) | «En el móvil funciona también sin cobertura.» | EXACTA | `ShoppingListRepository` (`Repositories.kt:1326-1444`) guarda todas las operaciones de compra en Room en local y `ShoppingSuggestions.kt` calcula las sugerencias en local. |
| L17 (2.ª frase) | «En el ordenador hace falta conexión para guardar; si se corta, avisa.» | **IMPRECISA** | En Windows hace falta conexión **también para cargar y abrir** las listas de la compra, no solo para guardar: `ShoppingListRepository.java:24-27` no sirve la vista desde caché y `ShoppingListView.java:118-133, 189-205, 531-547` llama directamente a la API (`loadAll`, `loadItems`) mostrando error de red si no hay conexión. **Ver H4.** |
| L21–22 | «Móvil: lo que guardes sin conexión (compra, recetas, despensa, favoritos y notas) se sube solo poco después de volver la red, aunque la aplicación esté cerrada. Antes podía tardar media hora.» | EXACTA *(con matices menores preexistentes)* | `SyncWorker.kt:33-63, 70-108` programa trabajo único con `NetworkType.CONNECTED` y espera inicial de 10 s (frente al periódico de 30 min de la 1.4.1), cubriendo las 5 entidades de `PendingBatch` (`Repositories.kt:896-905`). Matices anteriores a esta tarea: solo sube la familia activa (`Repositories.kt:860-873`) y editar una receta existente sin red solo guarda metadatos, no ingredientes/pasos (`Repositories.kt:532-543`, sprint 2.1). |
| L23 (1.ª frase) | «Móvil: un cambio que choca con el de otra persona ya no frena la subida de los demás.» | EXACTA | `Repositories.kt:1012-1046`: tras un 409 hace `recoverFromConflict` conservando lo pendiente no conflictivo y reintenta de inmediato el resto del lote (y tras un 400 reintenta si el pull eliminó lo inválido). |
| L23–24 (2.ª frase) | «Si dos personas cambian lo mismo a la vez, lo normal es que se quede el que llegó primero al servidor.» | **IMPRECISA** *(omite que no hay aviso)* | El comportamiento en 409 offline coincide (`SyncService.java:1084-1088`, `Repositories.kt:142-167, 777-791`) y «lo normal» cubre con rigor excepciones (REST con red, filas heredadas sin versión base, H26). Sin embargo, **calla que el cambio descartado se pierde sin ningún aviso** (`CONTINUAR.md:13`, `roadmap.md:17` sprint 2.3). **Ver H5.** |
| L25 | «Móvil: la ayuda indica dónde encontrarla: en Perfil, «Centro de ayuda».» | EXACTA *(mal ubicada y redacción mejorable)* | `fuentes/HelpContent.kt:22` corrige el texto de `fuentes-1.4.1/HelpContent.kt:21, 90` (que remitía al icono de barra superior ya retirado en `fuentes-1.4.1/RecetasApp.kt:471-474`). Está colocada bajo `## Menos cambios perdidos`, donde no corresponde. **Ver H7.** |
| L27–30 | «Antes de actualizar el móvil: Si has marcado productos de la compra sin conexión con la versión anterior, abre la aplicación con internet y espera a que se sincronice. Después, actualiza.» | **IMPRECISA** | (1) En la 1.4.1 (`fuentes-1.4.1/RecetasApp.kt:101-108`), `refresh()` solo corre al arrancar `RecetasApp` con sesión iniciada: si la app seguía abierta en segundo plano, volver a ella con red no fuerza la subida (hay que deslizar hacia abajo o pulsar Actualizar, `fuentes-1.4.1/RecetasApp.kt:735-737`). (2) Conviene aplicarlo a **cualquier cambio sin conexión** en la 1.4.1, no solo a productos marcados, por el tratamiento de filas antiguas en versión 0 (`Repositories.kt:116-124, 173-175, 882-890`). **Ver H3.** |
| L34 | «No desinstales la versión anterior: la nueva se instala encima y conserva tus datos y tu sesión.» | EXACTA *(condicionada a las pruebas previas a publicar)* | Coherente con `versionCode` 5→6 (`android/app/build.gradle.kts`) y `docs/publicar-una-version.md:107-119`. Probado en emulador para Android 1.4.2→1.5.0 con firma de depuración; pendiente con firma oficial, móvil real y Windows 1.4.1→1.5.0 (`HANDOFF.md:22-24`). |
| L36 | «Android: descarga `RecetasFamiliares-v1.5.0.apk` en el móvil y ábrelo.» | **FALSA** *(contradice el procedimiento de publicación)* | `docs/publicar-una-version.md:45, 57, 89` genera y sube `app-release.apk` sin renombrado, y `android/app/build.gradle.kts` (`diff-tarea.patch:107-118`) no cambia el nombre de salida. **Ver H2.** |
| L37–38 | «Windows: descarga `RecetasFamiliares-Instalador-v1.5.0.exe` y ejecútalo. SmartScreen avisará porque el instalador no está firmado: *Más información → Ejecutar de todos modos*.» | EXACTA *(condicionada a probar el `.exe` antes de publicar)* | Coincide con `desktop/build-installer.ps1` (`diff-tarea.patch:126`), `docs/publicar-una-version.md:35, 56, 113-115` y `HelpContent.java:196`. Queda pendiente confirmar que el `.exe` empaquetado abra ventana (`HANDOFF.md:22-23`). |

---

## Coherencia con `HANDOFF.md`, `CONTINUAR.md` y `docs/publicar-una-version.md`

- **`HANDOFF.md`:** coherente con `docs/versiones/v1.5.0.md` y transparente sobre lo no probado (el `.exe` sin abrir ventana, la firma oficial, el móvil real, la actualización Windows 1.4.1→1.5.0 y el aviso de versión nueva).
- **`CONTINUAR.md`:** coherente con `docs/versiones/v1.5.0.md`; recoge además explícitamente el descarte sin aviso en 409 (L13) y las incoherencias preexistentes del escritorio con miembros no administradores (L25–26, L69–70).
- **`docs/publicar-una-version.md`:** **contradice a `docs/versiones/v1.5.0.md:36`** en el nombre del APK (`app-release.apk` en L45, L57 y L89 frente a `RecetasFamiliares-v1.5.0.apk`, ver H2). Los cambios del commit M `9d3bfb7` (añadir `dependency-reduced-pom.xml` y retirar «Android no avisa todavía») sí son coherentes con el código (`RecetasApp.kt:401-428`).

---

## Hallazgos introducidos por este cambio (`rel-2026-12-22-v150`)

### Qué impide aprobar

#### H1 — Alta: Se promete «Deshacer» al quitar productos también en Windows, donde no existe
- **Ubicación:** `docs/versiones/v1.5.0.md:13` (frente a `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:322-336`, `desktop/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/ShoppingListRepository.java:181-185` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:837-848`).
- **Escenario concreto:** Quien usa Windows lee en la página de la versión que puede «Deshacer si se quita un producto sin querer», pulsa `✕` por error en un producto con cantidad y observaciones, y lo pierde al instante: Windows borra directo con `deleteItem`, solo muestra `«<nombre>» quitado` y no tiene botón «Deshacer» ni confirmación.
- **Propuesta mínima:** Precisar que es solo en el móvil:
  `- **Deshacer** (en el móvil) si se quita un producto sin querer.`

#### H2 — Alta: Contradicción en el nombre del APK entre las notas y `docs/publicar-una-version.md`
- **Ubicación:** `docs/versiones/v1.5.0.md:36` frente a `docs/publicar-una-version.md:45, 57, 89` (y `android/app/build.gradle.kts` en `diff-tarea.patch:107-118`).
- **Escenario concreto:** Si se publica siguiendo `docs/publicar-una-version.md`, el archivo adjunto en GitHub Releases se llamará `app-release.apk`, mientras que las notas de esa misma página pedirán a la familia descargar `RecetasFamiliares-v1.5.0.apk`. Una persona sin conocimientos técnicos no encontrará el archivo indicado.
- **Propuesta mínima:** Elegir un único nombre y alinear ambos archivos antes de aprobar:
  - Opción A (sin tocar fuera de `owned_paths`): cambiar `v1.5.0.md:36` a `app-release.apk`.
  - Opción B (más clara para la familia): mantener `RecetasFamiliares-v1.5.0.apk` en `v1.5.0.md:36` y documentar el renombrado en `docs/publicar-una-version.md` (pasos 3, 4 y ejemplo del paso 6) en un commit M aparte.

#### H3 — Alta: El aviso previo a actualizar Android es incompleto y puede no sincronizar en la 1.4.1
- **Ubicación:** `docs/versiones/v1.5.0.md:27-30` (frente a `fuentes-1.4.1/RecetasApp.kt:101-108, 735-737` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:116-124, 173-175, 882-890`).
- **Escenario concreto:** En la 1.4.1, alguien marca productos o edita una receta/despensa sin cobertura y deja la app abierta en segundo plano. Al volver a tener Wi-Fi sigue literalmente «abre la aplicación con internet y espera a que se sincronice»: como la app no arranca de cero, `LaunchedEffect(isLoggedIn)` no vuelve a ejecutar `refresh()`, la 1.4.1 no sube al reconectar y el usuario instala la 1.5.0 con datos sin subir (los marcados de compra en versión 0 pasan a `LEGACY_SYNC_VERSION` y dejan de subirse; el resto en versión 0 pasa a `UNRESOLVED_SYNC_VERSION`, donde puede ganar el servidor si su `updatedAt` es posterior o si `createdAt == updatedAt`).
- **Propuesta mínima:** Sustituir el párrafo de `v1.5.0.md:29-30` por:
  `Si has hecho algún cambio **sin conexión** con la versión anterior (en la compra, recetas, despensa, favoritos o notas), abre la aplicación con internet, desliza hacia abajo (o pulsa el icono de actualizar) y espera a que termine. Después, actualiza.`

---

### Mejoras recomendadas en la misma edición de `docs/versiones/v1.5.0.md` (no bloquean por sí solas, pero conviene corregirlas junto con H1–H3)

#### H4 — Media: En Windows hace falta conexión también para ver las listas de la compra, no solo para guardar
- **Ubicación:** `docs/versiones/v1.5.0.md:17` (frente a `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:118-133, 189-205, 483-496` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/ShoppingListRepository.java:24-27`).
- **Escenario concreto:** Quien abre la aplicación en un portátil sin conexión lee «hace falta conexión para guardar», espera poder consultar al menos su lista de la compra y recibe `"No hay conexión. Comprueba la red y prueba de nuevo."`.
- **Propuesta mínima:** Cambiar a:
  `En el **ordenador** hace falta conexión para ver y cambiar las listas; si se corta, avisa.`

#### H5 — Media: Conviene advertir que en un conflicto el cambio descartado se pierde sin avisar
- **Ubicación:** `docs/versiones/v1.5.0.md:23-24` (frente a `Repositories.kt:142-167, 777-791, 1012-1019` y `CONTINUAR.md:13`).
- **Escenario concreto:** Dos administradores editan el mismo producto sin conexión; el segundo recupera cobertura pensando que si hubiera choque aparecería un aviso, pero su cambio se descarta en silencio (el aviso en conflictos está planificado en el sprint 2.3).
- **Propuesta mínima:** Completar la frase:
  `Si dos personas cambian lo mismo a la vez, lo normal es que se quede el que llegó primero al servidor y el otro se descarte sin avisar.`

#### H6 — Media: Ambigüedad sobre si el resto de la familia puede marcar lo comprado
- **Ubicación:** `docs/versiones/v1.5.0.md:7, 15` (frente a `ShoppingListService.java:208-226, 244-252`, `SyncService.java:272, 460-468`, `RecetasApp.kt:755, 870`, `ShoppingListView.java:40, 75-88, 309-349` y `fuentes-1.4.1/RecetasApp.kt:798`).
- **Escenario concreto:** Un miembro (no administrador) lee que antes se podía «ver y marcar» y que ahora el resto «ve las listas y lo que ya está comprado». En Android ve las casillas bloqueadas y en Windows sigue viendo botones y casillas pero al pulsarlos le salta el mensaje de falta de permisos.
- **Propuesta mínima:** Hacerlo explícito en L15:
  `El resto de la familia solo puede ver las listas y lo que ya está comprado (sin editar ni marcar).`

#### H7 — Baja: Nota interna sobrante y apunte de ayuda desubicado bajo «Menos cambios perdidos»
- **Ubicación:** `docs/versiones/v1.5.0.md:3` y `docs/versiones/v1.5.0.md:19, 25`.
- **Escenario concreto:** Si se publica `v1.5.0.md` en GitHub Releases tal cual, la familia lee «Texto para la página de la versión.» y encuentra el aviso del Centro de ayuda dentro de «Menos cambios perdidos», redactado de forma algo circular («la ayuda indica dónde encontrarla»).
- **Propuesta mínima:** Eliminar `Texto para la página de la versión.` de L3, mover L25 a un apartado breve `## También corregido` (o renombrar L19 a `## Sincronización y otras mejoras`) y redactarlo directo:
  `- **Móvil:** textos de ayuda actualizados; puedes abrirla en **Perfil → Centro de ayuda**.`

---

## Hallazgos anteriores a este cambio (pueden ir a tareas posteriores; NO impiden aprobar `rel-2026-12-22-v150`)

1. **P1 — Media (anterior, desde 1.4.1):** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/core/HelpContent.kt:95` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/core/HelpContent.java:180` siguen diciendo `"Si dos personas cambian lo mismo a la vez, gana el último cambio guardado."`, contradiciendo el comportamiento actual en 409 offline y `docs/versiones/v1.5.0.md:23-24`. Llevarlo a una tarea posterior (p. ej. sprint 2.3 o sprint 4).
2. **P2 — Media (anterior, PR #42; ya anotado en `CONTINUAR.md:25-26, 69-70`):** `HelpContent.java:56` sigue diciendo `"cualquiera puede añadir y marcar"` y `HelpContent.java:152` dice `"hace falta conexión para guardar"`; además `ShoppingListView.java:75-88, 252-335` sigue mostrando botones de edición y casillas a miembros no administradores hasta que falla con 403. Llevarlo al sprint 4.
3. **P3 — Baja (anterior, desde 1.4.1):** `HelpContent.kt:99` todavía menciona `"Desde el icono de la paleta eliges tema de color..."`, pero el icono de la paleta ya se movió a Perfil (`RecetasApp.kt:471-474`). Llevarlo a una tarea L/M posterior.
4. **P4 — Baja (anterior):** `docs/roadmap.md:20` (sprint 5) afirma «y la ayuda ya lo anuncia», pero tanto `HelpContent.kt` como `HelpContent.java` ya retiraron la mención a generar la lista desde el menú.
5. **Limitaciones ya conocidas y fuera del alcance de `rel-2026-12-22-v150`:**
   - Editar una receta existente sin red en Android no guarda cambios en ingredientes/pasos (`Repositories.kt:532-543`, sprint 2.1).
   - La subida automática al volver la red en Android solo sube la familia activa (`Repositories.kt:860-873`, `CONTINUAR.md:57-58`).
   - **Recordatorio previo a publicar (ya declarado en `HANDOFF.md:22-24`):** no publicar la release hasta resolver por qué el `.exe` empaquetado de Windows no mostró ventana y completar las pruebas del paso 5 de `docs/publicar-una-version.md` (instalación sobre 1.4.1 en Windows, APK con firma oficial en móvil real y aviso de versión nueva).

---

## Validación ejecutada y no ejecutada

- **Ejecutada (revisión en solo lectura):**
  - Lectura y contraste completo de `docs/versiones/v1.5.0.md` con todos los archivos proporcionados en `.superpowers/revision-13/fuentes/` (`CONTINUAR.md`, `HANDOFF.md`, `HelpContent.java`, `HelpContent.kt`, `publicar-una-version.md`, `RecetasApp.kt`, `Repositories.kt`, `roadmap.md`, `ShoppingEditors.kt`, `ShoppingListRepository.java`, `ShoppingListService.java`, `ShoppingListView.java`, `ShoppingSuggestions.kt`, `SyncService.java`, `SyncWorker.kt`) y en `.superpowers/revision-13/fuentes-1.4.1/` (`HelpContent.java`, `HelpContent.kt`, `RecetasApp.kt`, `ShoppingListView.java`).
  - Inspección de `diff-tarea.patch`, `log.txt`, `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 avisos no verificados conocidos en `example.test`) y `evidencia.json` (`commit` `0ebd640e56b4d1f3883e48a07bb18a13851c7025`, perfiles `desktop` y `android` con `exit_code: 0`).
- **No ejecutada:**
  - No se ejecutaron comandos, pruebas ni compilaciones desde esta sesión (revisión de solo lectura).
  - No se inspeccionaron directamente archivos fuera de los entregados en el paquete de revisión (como `RecetasDatabase.kt`, `RecetasViewModel.kt` o el script completo `desktop/build-installer.ps1`): la verificación de migración Room y pruebas manuales se apoya en `Repositories.kt`, `CONTINUAR.md` y lo declarado en `HANDOFF.md`.
  - Pendientes del implementador declaradas antes de publicar (`HANDOFF.md:22-24`): arranque del `.exe` empaquetado, actualización de Windows 1.4.1→1.5.0, APK con firma oficial, móvil real (en emulador se probó 1.4.2→1.5.0 con clave de depuración) y aviso de versión nueva.
