# Auditoría completa del proyecto — 2026-12-17

Auditoría de solo lectura sobre el código de producto de `main` en `58ea7f8` (idéntico en `115f951`).

- Técnica: Codex, [`codex.md`](codex.md).
- Producto, interfaz y UX: Google Antigravity, [`antigravity.md`](antigravity.md).
- Coordinación, comprobación puntual y síntesis: Claude Code.

Ninguno de los tres compiló, ejecutó pruebas ni midió rendimiento para esta auditoría: es estática. Los hallazgos
marcados como **comprobado** los verificó Claude Code a mano contra el código; el resto procede del informe citado y
queda pendiente de comprobar antes de corregirlo.

## 1. Lo que la familia nota hoy (corregir antes del rediseño)

| # | Hallazgo | Plataforma | Fuente | Estado |
|---|----------|------------|--------|--------|
| 1 | El gesto «Atrás» cierra la app desde detalle, formulario, modo cocina o chat, y girar el móvil pierde paso y temporizador: no hay ningún `BackHandler` ni `rememberSaveable` en la subnavegación | Android | Antigravity | **comprobado** (0 `BackHandler`) |
| 2 | Crear una receta que falla a medias crea otra con UUID nuevo (duplicado); editar sin red descarta ingredientes y pasos | Android | Codex | **comprobado** (`Repositories.kt:311-375`) |
| 3 | El formulario se cierra antes de que acabe el guardado (`onSaved()` síncrono); el error se escribe en un composable ya desmontado | Android | Antigravity | **comprobado** (`RecipeFormScreen.kt:312`); el repositorio guarda en local ante casi cualquier error, así que la pérdida real es menor de lo que dice el informe |
| 4 | Borrar desde el detalle (receta, stock, nota, foto) no pide confirmación | Android, iOS | Antigravity | pendiente |
| 5 | La lista de la compra no se puede crear ni generar desde el menú en ninguna plataforma; cada una remite a otra | todas | Antigravity | pendiente (confirmar el endpoint del backend) |
| 6 | Modo cocina sin acceso a ingredientes; en Desktop usa colores claros fijos también en modo oscuro | todas / Desktop | Antigravity | pendiente |
| 7 | La búsqueda global no abre el resultado pulsado | Android, Desktop | Antigravity | pendiente |
| 8 | Contraste por debajo de AA (`recetas-text-muted` 2,37:1) y clases CSS inexistentes que dejan tablas claras en tema oscuro | Desktop | Antigravity | pendiente |
| 9 | Ortografía («Ano» por «Año», tildes ausentes) y dificultades en inglés (`EASY`, `MEDIUM`, `HARD`) | Desktop, Android | Antigravity | «Ano» **comprobado** (`MainWindow.java:1373`) |

## 2. Riesgos técnicos y de seguridad (Codex)

Proporcionalidad: una sola familia, datos de baja sensibilidad. Ninguno es Crítico.

- **Alta — chat:** expulsar a un miembro no corta sus WebSocket ya abiertos; sigue recibiendo mensajes hasta reconectar.
  **Comprobado** por ausencia: el backend solo escucha `SessionDisconnectEvent` para la presencia. Riesgo real bajo en
  una familia, pero es una fuga de datos entre miembros.
- **Alta — sync:** `syncVersion` se compara y escribe sin bloqueo optimista; dos escrituras concurrentes pueden pisarse.
  Pendiente de prueba con dos transacciones reales.
- **Alta — Android sync:** ante un `409` se pierde la edición en conflicto, y los ACK se aplican sin comprobar si la
  fila se volvió a editar durante el envío.
- **Media:** cursor de pull por `updatedAt` frente a commits tardíos; cierre de sesión que no revoca el refresh token en
  Desktop e iOS; favoritos de iOS con rutas que no existen en el backend; iOS lista solo las primeras 30 recetas; fotos
  escritas antes del commit y servidas leyendo el binario entero en memoria; guardado no atómico de recetas en Desktop;
  chats de Desktop que reconstruyen todo el historial; wrappers de Gradle con ruta absoluta de Windows y sin build de iOS
  en CI.
- **Baja:** N+1 al generar la lista desde el menú; filtrado en el hilo JavaFX; tokens en claro fuera de Windows en
  Desktop; excepciones completas en logs; push de sync sin límite de lote; supresiones OWASP vencidas;
  `Resumen.md` desactualizado (MySQL, 10 temas, chat «futuro»).

## 3. Interfaz: diagnóstico compartido

Codex y Antigravity coinciden:

- La base es sólida: 16 temas con persistencia, movimiento reducido en las tres plataformas, Nunito/Lato empaquetadas en
  Android, listas perezosas y virtualizadas.
- La identidad es débil: los temas cambian colores planos sobre los mismos rectángulos de Material 3 (Android) y JavaFX
  utilitario (Desktop). 16 temas × 2 modos × 3 plataformas multiplican la validación sin dar carácter.
- Hay contradicciones internas: `Interfaz.md` declara Rubí Nocturno como tema principal, pero los clientes arrancan en
  Bosque. Además, el rojo de Rubí casi coincide con el de error.
- El primer punto de intervención con menos acoplamiento es la tarjeta de receta y sus estados de carga, vacío y error.
  Los archivos gigantes (`RecetasViewModel.kt` 1.622 líneas, `ProfileScreen.kt` 1.369, `MainWindow.java` 1.761)
  conviene partirlos solo cuando se toquen.
- Rendimiento: la profundidad debe resolverse con bordes, capas y transformaciones pequeñas, sin blur en listas, y
  limitarse al elemento activo o pulsado. Antes de añadir profundidad al chat de Desktop, virtualizarlo.

## 4. Direcciones de diseño

Antigravity propuso cinco direcciones ajenas al patrón genérico de IA (detalle completo en
[`antigravity.md`](antigravity.md) §3):

1. **Azulejo y Alacena:** cerámica mediterránea biselada, cobalto y olivo; Fraunces + Work Sans.
2. **Fichero de Sobremesa:** tarjetero de fichas con pestañas troqueladas; Bricolage Grotesque + Source Sans 3 + DM Mono.
3. **Cazuela de Hierro y Azafrán:** menaje esmaltado y mandos físicos, teclas en relieve y diales; Rubik + Atkinson
   Hyperlegible.
4. **Mantel de Domingo:** revista gastronómica familiar con capas de papel; Newsreader + Figtree.
5. **Pizarra de Obrador y Kraft:** pizarra mineral y etiquetas kraft con ojal; Vollkorn + DM Sans.

Recomienda la 1 como base, con la física de botones y temporizador de la 3, y maquetar la 1, la 3 y la 5. Codex no
propone dirección estética; fija los límites técnicos del §3.

**Siguiente paso:** maquetas visuales comparables (inicio, detalle y modo cocina, en claro y oscuro) que el usuario
elija antes de codificar. `AGENTS.md` §8 lo exige para un rediseño sustantivo.

## 5. Plan propuesto

1. **Correcciones de los §1 y §2.** Cada una en su tarea y su nivel: las de sync, chat y auth son H, con revisión. Cada
   corrección empieza con su prueba en rojo.
2. **Elección de dirección visual** sobre maquetas, con consenso de Codex (viabilidad) y Antigravity (UX).
3. **Cimientos:** tokens semánticos de superficie, borde, radio, elevación y duración; fuentes OFL empaquetadas en las
   tres plataformas; contraste AA verificado al generar los temas; los 16 identificadores de tema se conservan.
4. **Tarjeta de receta, detalle y modo cocina** con la dirección elegida; después, navegación de 5 destinos como máximo
   en móvil.
5. **Paridad iOS** (fotos, selector de fecha, favoritos y paginación) y unificación de los chats.

## 6. Trazabilidad

- Agente líder: Claude Code (Opus 5.5).
- Codex: auditoría técnica, solo lectura, plugin de Claude Code.
- Google Antigravity: auditoría de producto y UX, CLI sin interfaz en modo `plan` con `--sandbox`. El primer intento
  terminó sin informe porque intentó una orden de terminal no permitida; el segundo leyó los archivos sin terminal.
- Comprobación de Claude Code: hallazgos 1, 2, 3 y 9 del §1 y la Alta de chat del §2, por lectura directa del código.
- No ejecutado: builds, pruebas, medición de rendimiento ni revisión en dispositivo, por ser una auditoría de solo lectura.
