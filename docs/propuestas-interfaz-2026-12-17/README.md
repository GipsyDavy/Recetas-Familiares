# Propuestas de interfaz — 2026-12-17

> **[Agente: Claude Code | Modelo: Opus 5.5 | Esfuerzo: max | Nivel: L]**

Cuatro direcciones visuales para Recetas Familiares, maquetadas y comparables, para que el usuario elija una antes
de tocar el código. `AGENTS.md` §8 exige un diseño aprobado antes de cualquier rediseño sustantivo: este paquete es
ese paso previo y no cambia nada del producto.

## Decisión del usuario (2026-12-17)

- **A · Pizarra de Obrador** es la base visual de la app. Es lo siguiente que se diseña e implanta en Android,
  escritorio e iOS.
- **B, C y D** quedan reservadas para futuras actualizaciones. Las maquetas, tableros y fichas de este paquete son
  su documentación.
- **Paletas nuevas, más adelante:** dos o tres direcciones con otra gama de color. Ejemplos: una marina (azul,
  celeste y turquesa) y otra de noche y atardecer (negros y rojos). Sus condiciones están en
  [`direcciones.md`](direcciones.md), apartado «Paletas para más adelante».

## Qué hay aquí

| Archivo | Qué es |
|---|---|
| [`index.html`](index.html) | Galería: los cuatro tableros, con vista móvil clara, móvil oscura y escritorio, y un modo para probar cada maqueta en vivo |
| [`direcciones.md`](direcciones.md) | Documento de consenso: tesis, paleta, tipografía, gesto firma, riesgos, acuerdo y revisión de Codex |
| `maquetas/a-pizarra.html` … `d-latas.html` | Las maquetas en HTML, con sus interacciones principales funcionando |
| `maquetas/base.css`, `base.js` | Marco común: teléfonos, ventana de escritorio, tema y vista por parámetro |
| `capturas/*.jpg` | Los 12 tableros a doble resolución (3808 × 2520 los de móvil, 3136 × 2360 los de escritorio) |
| `capturas/web/*.jpg` | Los mismos, a 1600 px de ancho para la galería |
| `img/*.jpg` | Fotos de platos de ejemplo, generadas por Google Antigravity |
| [`../../PRODUCT.md`](../../PRODUCT.md) | Contexto de producto que usa la herramienta de diseño `impeccable` |

## Cómo verlo

- Abrir `index.html` en el navegador. Cada dirección tiene tres vistas y el botón «Probar en vivo», que carga la
  maqueta en un marco.
- Abrir una maqueta directamente: `maquetas/b-azulejo.html?theme=dark&view=desktop`. `theme` admite `light` o
  `dark`; `view`, `phones` (por defecto), `desktop` o `all`.
- Las maquetas cargan Archivo, Alegreya, Vollkorn y el resto de fuentes desde Google Fonts. Sin conexión se ven con
  las fuentes del sistema; las capturas son la referencia visual.

## Las cuatro direcciones

| | Dirección | Gesto firma | Codex, última revisión (ronda 5) |
|---|---|---|---|
| A | **Pizarra de Obrador** (salió en el sorteo) | Tachar con tiza lo hecho | Viable |
| B | **Azulejo de Teruel** (favorita de Claude Code) | Una baldosa propia para cada receta sin foto | Viable |
| C | **Esmalte y Azafrán** (del plan de la auditoría) | La rueda de tiempo esmaltada | Viable |
| D | **Latas de Conserva** (la apuesta nueva) | Abrir la lata despegando su etiqueta | Viable con cambios. El que pidió ya está aplicado; lo comprobó Claude Code, no Codex |

Por coste y riesgo de implantar cada una en Android, iOS y escritorio, el orden de Codex es A → B → C → D. El
detalle de cada una (paleta con contrastes, tipografía, profundidad, pantallas y riesgo honesto) está en
[`direcciones.md`](direcciones.md).

## Propuestas frente a lo que existe hoy

Las maquetas enseñan funciones que hoy no están en las apps. Cada tablero las marca en su pie como propuesta:

- **Generar la lista de la compra desde el menú.** El servidor ya lo admite
  (`POST /api/v1/families/{familyId}/shopping-lists/generate-from-menu`, en `ShoppingListController.java:53`), pero
  ningún cliente lo llama. Aun así, las ayudas lo describen como disponible: `HelpContent.kt:50,56` y
  `RecetasApp.kt:704` en Android, `HelpContent.java:55,60,136,141` y `ShoppingListView.java:58` en Desktop. Es el
  punto 5 de la [auditoría](../auditoria-2026-12-17/README.md) y conviene resolverlo antes del rediseño: o se conecta
  el endpoint, o se corrigen esos textos.
- **Ingredientes dentro del modo cocina** (punto 6 de la auditoría).
- **Raciones que recalculan las cantidades.** Hoy las apps muestran las raciones solo como dato («6 porciones»); el
  escalador lo propuso la auditoría ([`antigravity.md`](../auditoria-2026-12-17/antigravity.md) §4, plan
  incremental).
- **Cada ingrediente cruzado con la despensa** («5 de 7 en casa», «falta», «lo tengo»). Ningún cliente lo hace
  hoy. Sí existe en Android el filtro «Con mi stock» (recetas con algún ingrediente en la despensa), que en las
  maquetas se llama «Con mi despensa».
- **«+ Lista» desde la receta o la despensa.** Hoy ningún cliente añade un ingrediente a la lista de la compra.

## Lo que vale para cualquier dirección

- Controles nativos: Material 3 en Android, pestañas y títulos grandes en iOS, barra lateral con lista y detalle en
  JavaFX. El mundo de cada dirección aporta letra, color, densidad y un gesto; no dibuja los botones.
- Texto con contraste de 4,5:1 o más (3:1 el grande), comprobado con un script sobre el DOM de cada maqueta; los
  indicadores gráficos, 3:1 o más. El rojo queda para errores y borrados.
- Todo lo que se mueve dura 240 ms; con el movimiento reducido del sistema, los cambios son directos.
- Accesibilidad que las maquetas ya resuelven y los clientes tienen que conservar:
  - botones con nombre propio que hacen lo que dicen (−/+ de raciones, «+ Lista», desplegables por día);
  - un único estado para cada ingrediente, del que salen la casilla, el texto «falta» y el recuento, con un nombre
    accesible que no cambia al marcar;
  - el foco pasa al título del detalle al abrir una receta;
  - la hoja de detalle se desplaza y el elemento enfocado nunca queda bajo el botón fijo «Cocinar»;
  - el temporizador expone el tiempo restante como texto y anuncia la duración, el inicio, la pausa, el fin y el
    reinicio; una pulsación que llega con el plazo ya vencido resuelve primero el fin;
  - nada depende solo del color: trazo continuo, discontinuo y tachado, o un contorno oscuro sobre el melado.
- Los 16 temas actuales siguen como acabados de la dirección elegida, sin migrar las preferencias guardadas. Cómo se
  reparte cada tema sobre los roles de color está sin verificar.
- Los marcos fijos de las maquetas son de presentación: en las apps el contenido se desplaza y se adapta al tamaño de
  letra y de ventana.

## Revisión y consenso

- **Claude Code** propuso las direcciones a partir de la auditoría, las maquetó y aplicó las correcciones.
- **Codex** (plugin de Claude Code, solo lectura) revisó la viabilidad en Android, iOS y Desktop en una ronda, y
  después las maquetas en cuatro más. Sus hallazgos y lo que se corrigió están en [`direcciones.md`](direcciones.md),
  apartados «Acuerdo con Codex» y «Revisión de las maquetas». Las dos últimas correcciones las comprobó solo Claude
  Code: «Cocinar» fuera del papel en D y el contraste de los indicadores de C y D.
- **Google Antigravity** generó las fotos de los platos. Su crítica de estas cuatro direcciones y sus imágenes de
  concepto están preparadas y sin lanzar: su cuota se agotó el 17 de diciembre y vuelve hacia el 19 a las 22:54.

## Comprobaciones hechas

- **Capturas:** Edge sin interfaz, a doble resolución, con las fuentes cargadas. Revisadas a ojo tras cada tanda de
  cambios: en la última, las que cambiaron.
- **Interacciones,** en el navegador interno de la app y con el reloj simulado donde hacía falta:
  - tachado y desplegables de A;
  - selección de baldosas con ratón y teclado en B;
  - los cuatro estados del temporizador de C, el tope de su rueda, la pausa con el plazo venciendo dentro del clic y
    la prórroga por encima de 60;
  - apertura de la lata y traspaso del rizo en D;
  - en las cuatro: raciones de 1 a 24 y vuelta a las cantidades originales, recuento de ingredientes, y desplazamiento
    de la hoja de detalle, con «Cocinar» quieto y la última fila visible por encima de él al enfocarla.
- **Contraste:** script sobre el DOM de cada maqueta, en claro y en oscuro: cada texto visible frente a su fondo
  efectivo, con capas y degradados en el caso peor (por tema, A 355 textos, B 345, C 279 y D 263). Sin fallos reales;
  los dos avisos de B en oscuro son textos sobre la esfera clara del reloj, comprobados a ojo.
- **Indicadores gráficos:** segmentos de pasos, arcos y barras, calculados aparte en claro y en oscuro.
  - Ahora todos llegan a 3:1 o más; el más bajo es el arco de C sobre su pista, con 3,31:1.
  - El cálculo encontró por debajo de 3:1, en C y D, el paso actual y los contornos de lo pendiente. Ya están
    corregidos.
  - El borde exterior de la rueda de C en oscuro (2,62:1) es decorativo: la rueda se reconoce por el mando y el
    arco.
- **Detector de `impeccable`:** de sus avisos de «relleno escaso», uno era real. En el sello «HOY · JUE 17» de D, la
  fecha casi tocaba el anillo punteado; ya está corregido.
  - El resto, y los de «tarjetas anidadas», son falsos positivos. Señalan contenedores de icono, pastillas y casillas
    de tamaño fijo, el marco de teléfono o ventana que envuelve cada pantalla y, en la galería, bandas con relleno
    vertical calculado con `clamp()`.
  - Los de relleno quedan anotados, con su motivo, en `.impeccable/config.json`.
  - El aviso de ilustración ensamblada con formas en B es la baldosa generada, que es el gesto firma.
- **Imágenes:** sin EXIF ni GPS (solo las tablas de cuantización y la densidad JFIF).

No se ha hecho: código de producto, builds, pruebas en dispositivo, lectores de pantalla reales ni texto al 150 %.

## Siguiente paso

Con A elegida, se escriben `DESIGN.md` y el plan por plataforma, y solo entonces se toca código. La base se monta
con valores de diseño reutilizables (color, tipografía, forma y movimiento), para que B, C, D o las paletas nuevas
puedan llegar después como temas sin rehacer las pantallas. La revisión pendiente de Google Antigravity se centra
ahora en A.
