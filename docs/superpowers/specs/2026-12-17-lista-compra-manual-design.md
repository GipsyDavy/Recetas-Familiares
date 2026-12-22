# Lista de la compra manual, con sugerencias

> **[Agente: Claude Code | Modelo: Opus 5.5 | Nivel: M]** Diseño aprobado por el usuario antes de codificar
> (`AGENTS.md` §8). Fecha: 2026-12-17.

## Para qué

Hoy no se puede crear una lista de la compra en ninguna app: Android y escritorio solo enseñan las listas que ya
existen y dejan marcar productos como comprados. El usuario quiere usarla como una lista normal del día o de la
semana:

- entrar en la pantalla de la lista y escribir los productos que quiera, cada uno con sus observaciones;
- que los productos queden guardados, para que otro día pueda escribirlos o elegirlos de los que ya usó.

## Objetivos

1. Crear, renombrar y borrar listas.
2. Añadir, editar y quitar productos sueltos: nombre, cantidad y unidad opcionales, y una nota libre («desnatada»,
   «la de oferta»).
3. Al escribir un producto, sugerir nombres conocidos de la familia, sacados de tres fuentes:
   - los productos de sus listas anteriores, con la última cantidad, unidad y nota que se usaron;
   - los ingredientes de sus recetas;
   - los productos de su despensa (stock).
4. Una vista «Habituales» para elegir de golpe los productos más comprados.
5. Seguir marcando como comprado, igual que hoy.

## Fuera de alcance

- Generar la lista desde el menú (`generate-from-menu`). Es otra tarea, que más adelante añadirá productos a esta
  misma lista.
- Un catálogo propio de «Mis productos» con su tabla. Si las sugerencias no bastan, se valorará después.
- «Ocultar esta sugerencia». Solo si un producto mal escrito llega a molestar.
- iOS, que no tiene pantalla de lista. Llegará con su propia migración.
- El rediseño visual A. La pantalla se hace con el estilo actual y se adapta cuando llegue A.

## Sería un fracaso si…

- Apuntar un producto exige más pasos que una nota del móvil: nombre y listo; el resto es opcional.
- Las sugerencias tapan lo que se escribe o eligen por el usuario sin que lo pida.
- Aparecen productos o nombres de otra familia.

## Enfoques considerados

1. **Sugerencias sacadas de datos que ya existen (elegido por el usuario).** Listas anteriores, recetas y despensa
   ya llegan a las apps. No toca la base de datos ni la sincronización. Pega: un nombre mal escrito sigue saliendo
   mientras exista en alguna lista vieja.
2. **Catálogo propio «Mis productos».** Tabla nueva, entrada en la sincronización y cambios en las tres apps, con
   revisión de seguridad. Unas tres veces más trabajo. Descartado por ahora (YAGNI).

## Lo que ya existe (verificado en el código)

- **Servidor:** CRUD completo en `/api/v1/families/{familyId}/shopping-lists` y `/{id}/items`
  (`ShoppingListController`). Producto: `name` 1–180, `quantity` ≥ 0 opcional, `unit` ≤ 40, `note` ≤ 255,
  `checked`, `position` ≥ 1. Lista: `name` 1–180, `plannedFrom`/`plannedTo` y `note` ≤ 255 opcionales. Ownership por
  familia ya aplicado por el servicio. **No hace falta tocar el servidor.**
- **Android:** `ShoppingListRepository` solo tiene `checkItem`. Room ya guarda listas, productos, ingredientes de
  receta (`recipe_ingredients`) y despensa (`stock_items`) por familia. Patrón de escritura de otras secciones
  (`StockRepository`): llamada a la API y, si falla por red, copia local que `SyncWorker` sube después.
  - Limitación: el push de sincronización solo sube productos con un cambio de «comprado» pendiente
    (`findPendingCheck`, `Repositories.kt:567`); no sube listas ni productos nuevos o borrados. El servidor sí
    acepta altas por push (`SyncService.upsertShoppingList` / `upsertShoppingListItem`, `SyncService.java:286-292`).
  - `RecetasApi.kt` solo tiene `updateShoppingListItem`: faltan las llamadas Retrofit para crear, renombrar y borrar
    listas, y para crear y borrar productos. Se añaden.
- **Escritorio:** `ShoppingListView` lista, abre el detalle, marca y exporta a archivo. `RecipeRepository` y
  `StockRepository` tienen cachés de ingredientes y despensa. `ShoppingListRepository` no guarda caché: carga las
  listas (máx. 50) y los productos de cada una bajo demanda, e ignora lo que llega por sincronización
  (`updateFromSync` vacío).

## Diseño

### Sugerencias (las dos apps, misma regla)

- Se calculan en el cliente con los datos locales de la familia activa. Sin red, sin servidor.
- Fuentes y prioridad: listas anteriores > despensa > ingredientes de receta.
- Clave: nombre normalizado (minúsculas, sin espacios sobrantes ni tildes) para que «Leche» y «leche » sean uno.
  Se muestra la forma escrita más reciente.
- Orden: veces que aparece en listas anteriores (marcado o no: apuntarlo ya indica que se compra), después lo más
  reciente, después alfabético.
- Se ignoran listas y productos borrados (`deleted`). La lista abierta no cuenta como «anterior».
- Escritorio: guarda en memoria las listas y productos que ya le llegan por sincronización (rellenando
  `updateFromSync`, como hace `RecipeRepository` con los ingredientes), para sugerir sin pedir cada lista a la red.
- Al elegir una sugerencia que viene de listas anteriores se rellenan su última cantidad, unidad y nota, que se
  pueden cambiar. De la despensa o de recetas solo se rellena el nombre.
- Coincidencia por prefijo de palabra a partir de 1 carácter; como mucho 8 sugerencias a la vista.
- Los productos que ya están en la lista abierta no se sugieren.
- «Habituales»: los 20 primeros por veces comprados, con casillas para añadir varios a la vez.

### Android

- Pantalla de listas: botón para crear lista (nombre propuesto «Compra del <día>», editable). Menú de cada lista:
  renombrar y borrar, con confirmación y háptico al borrar.
- Detalle de lista: campo fijo arriba «Añadir producto» con las sugerencias debajo mientras se escribe. Intro o
  «Añadir» guarda solo con el nombre. Tocar un producto abre su edición (cantidad, unidad, nota). Deslizar o menú
  para quitar, con «Deshacer». «Habituales» como botón junto al campo.
- Las listas y productos nuevos van por la API, como el resto de secciones.

### Escritorio (JavaFX)

- Mismas acciones en `ShoppingListView`: «Nueva lista», renombrar y borrar; en el detalle, campo «Añadir producto»
  con sugerencias (`ComboBox` editable o lista emergente), edición en línea y quitar.
- Toda llamada de red en `Task`, nunca en el hilo de JavaFX.

### Errores

- Android sin conexión: se guarda igual y se sube al volver (ver «Sin conexión»).
- Escritorio sin conexión: se avisa en lenguaje claro («No hay conexión; el producto no se ha guardado. Prueba de
  nuevo.») y lo escrito no se pierde del campo.
- Validación local con los mismos límites que el servidor antes de enviar.

## Seguridad y privacidad

- Sin endpoints nuevos ni cambios de contrato. Los existentes ya validan familia y ownership.
- Las sugerencias usan solo datos de la familia activa (`familyId` de la sesión), nunca de cachés de otra familia.
- Las notas no van a logs.
- Al cerrar: escaneo Semgrep + TruffleHog en modo sprint. `/VibeSec` y `/security-review` no aplican si no cambia
  el servidor; si cambia, se invocan.

## Pruebas

- Unitarias de la regla de sugerencias (normalización, prioridad, orden, exclusión de los que ya están, límite),
  en Android y escritorio.
- Repositorio Android: crear, editar y quitar lista y producto contra la API simulada; con error de red, copia
  local pendiente.
- Sincronización Android: el push incluye listas y productos pendientes, listas antes que productos, y no reenvía
  lo ya subido.
- Suites completas: `gradle testDebugUnitTest`, `mvn -f desktop/pom.xml test`; `assembleDebug` y `compile`.
- Prueba manual en emulador y en la ventana de escritorio con una cuenta de prueba, borrada al terminar.

## Sin conexión (decidido por el usuario, 2026-12-17)

Android funciona sin cobertura para todo: crear, renombrar y borrar listas, y añadir, editar y quitar productos.

- Mismo patrón que `StockRepository`: se intenta la API; si falla por red, se guarda en Room con versión pendiente
  (`syncVersion = 0` para lo nuevo, `dirtyVersion(...)` para lo editado o borrado) y `SyncWorker` lo sube después.
- Hay que ampliar el push de `SyncRepository` para que suba listas y productos pendientes (nuevos, editados y
  borrados), no solo el cambio de «comprado». El servidor ya los acepta por `sync/push`.
- Una lista creada sin conexión puede recibir productos antes de subirse: el push manda primero las listas y
  después los productos.
- Lo que se borra sin haberse subido nunca (`syncVersion == 0`) se elimina en local sin llamar a la red, como en
  despensa.
- Escritorio sigue siendo con conexión, como el resto de la app de escritorio: avisa si falla y no pierde lo
  escrito.

## Decisiones de Claude Code (corregibles)

- Orden Android → escritorio, en dos PR.
- Prioridad de fuentes, límites de 8 y 20, coincidencia por prefijo.
- «Comprado» para ordenar = aparece en una lista anterior no borrada, marcado o no.
- Caché en memoria de listas en escritorio a partir de la sincronización.
- Nombre propuesto de lista nueva «Compra del <día>».
- Sin servidor nuevo.

## Cambios tras las revisiones de Codex (2026-12-18)

Sustituyen lo que diga arriba sobre el servidor y las escrituras de Android:

- **Android escribe primero en el teléfono.** Toda escritura va a Room con un UUID generado en el cliente y sube por
  `sync/push`; ya no usa las altas ni ediciones REST. Un corte tras guardar en el servidor no duplica nada.
- **El servidor sí cambia** (debe estar desplegado antes de distribuir el APK; fusionar en `main` lo despliega): las altas empiezan en la
  versión 1 y la migración V21 pasa a 1 las filas con versión 0; el ACK de una lista se construye tras sus productos;
  un cambio de productos ya no sube la versión de su lista, solo `updatedAt`; un push sin versión base sobre una
  fila borrada no la restaura y responde con el borrado.
- **Room pasa a la versión 4:** las listas y productos con versión 0 copiados del servidor pasan a
  `LEGACY_SYNC_VERSION`. Cuentan como sincronizados; lo que se cambie sobre ellos sube sin versión base (gana la
  última escritura, sin resucitar lo borrado) hasta que un pull traiga la versión real. No se olvidan los cursores.
- **Borrar algo sin confirmar** (versión 0) deja un borrado pendiente sin versión base: pudo llegar al servidor con
  la respuesta perdida. Si el servidor no lo tenía, no hay ACK y se borra del todo.
- **Conflictos:** una fila pendiente que el servidor no cambió desde su versión base se conserva siempre; solo un
  conflicto real retiene el cursor o, tras un 409, deja ganar al servidor. El borrado remoto de una lista liquida sus
  productos pendientes.
- **Escrituras a la vez en el servidor:** toda escritura de una lista o de sus productos (REST y sincronización)
  bloquea antes la fila de la lista hasta confirmar; la segunda espera y lee lo ya confirmado.
- **Escritorio:** «Nueva lista» crea la lista en la familia activa al pulsar; si se cambia de familia antes de enviar,
  no se envía.
- **«Deshacer»** devuelve el producto con su marca y su posición, con id nuevo.
- **Cursor con margen (2026-12-22):** `updatedAt` se asigna antes de confirmar, así que el pull devuelve un `serverTime` 30 s
  por detrás. Los clientes reciben otra vez lo último y lo aplican sin efecto. Si aun así la fila que dio un 409 no llega
  desde el cursor, Android la busca desde el principio. Tras un 409 se conserva lo pendiente que el servidor no cambió,
  también en recetas, despensa, favoritos y notas.
- **Descargas de varias páginas:** el cursor que se guarda es el `serverTime` de la primera, porque la descarga puede durar
  más que el margen. Si se corta en el tope de páginas, el avance guardado tampoco pasa de esa hora. Vale para
  Android y escritorio; iOS queda pendiente en una tarea aparte.
- **La versión 0 solo significa «creado aquí y sin subir» (2026-12-22):** el servidor crea en versión 1 también recetas,
  ingredientes, pasos, despensa, favoritos y notas (migración V22), y el reenvío sin versión base no restaura lo borrado en
  ninguno. En Android, `MIGRATION_3_4` pasa los 0 de esas tablas a `UNRESOLVED_SYNC_VERSION`: antes de subir nada, la primera
  sincronización descarga todo y decide. Copia sin tocar (`createdAt` igual a `updatedAt`): queda la del servidor. Editada sin
  red: se conserva sobre la versión del servidor, salvo que el cambio de allí sea posterior o un borrado. Desconocida para el
  servidor: alta sin subir, o se olvida si estaba borrada. Si la descarga falla, no se sube nada y se repite.
- **Sin permiso para subir (403):** en lo que otro cambió gana el servidor, para no retener el cursor para siempre.
- **Cambios simultáneos en todos los datos (2026-12-22):** lo que ya protegía a la compra vale también para recetas,
  ingredientes, pasos, despensa, favoritos y notas. Android relee la fila en la transacción en que la escribe y no confía en
  la copia de la pantalla; la respuesta de una subida no pisa lo cambiado entretanto. El servidor bloquea cada fila antes de
  comprobar su versión, y la sincronización bloquea por orden de id: recetas, despensa, favoritos y notas.
- **Una subida por familia cada vez:** cada subida bloquea primero la fila de su familia. Un reenvío espera a que termine el
  primer envío, aunque este aún esté creando la fila, y dos subidas con varias listas no se esperan entre sí. Las escrituras
  REST no esperan por la familia.
- **La versión de una receta cambia solo con sus propios datos.** Ingredientes, pasos y fotos tienen la suya; guardarlos
  actualiza la fecha de la receta, para que las descargas la traigan, pero no su versión. Así, guardar una receta con su
  contenido no deja en el teléfono una versión caducada. En Android, una respuesta más vieja que la versión base de la fila
  no la cambia, aunque la fila vuelva a estar pendiente.
- **Un favorito por familia y receta:** si llega un alta con otro identificador, el servidor recupera el que ya existe y
  devuelve el nuevo como borrado. Un favorito de una receta borrada, o que la familia no tiene, se descarta igual. Ninguno
  detiene la subida. Marcar por primera vez bloquea la receta, así que dos personas a la vez dejan un solo favorito. En
  Android, marcar sin red crea siempre un favorito nuevo y quitarlo alcanza a todas sus copias; borrar una receta que nunca
  subió olvida también su favorito.
- **Qué retiene el cursor:** solo un pendiente cuya versión en el servidor ya no es su versión base. Los ingredientes y pasos
  solo cuentan como pendientes si lo está su receta.
