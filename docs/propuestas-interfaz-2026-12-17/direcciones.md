# Direcciones de interfaz para maquetar — documento de consenso

Documento del 2026-12-17. Claude Code propone; Codex revisó la viabilidad en Android, iOS y Desktop (apartado
«Acuerdo con Codex») y después las maquetas (apartado «Revisión de las maquetas»); Google Antigravity revisó las
direcciones originales en la auditoría y su revisión de estas queda pendiente porque se quedó sin cuota hasta el
19 de diciembre. Parte de las cinco direcciones de
[`../auditoria-2026-12-17/antigravity.md`](../auditoria-2026-12-17/antigravity.md) §3.

## Decisión del usuario (2026-12-17)

A, «Pizarra de Obrador», es la base de la app. B, C y D quedan reservadas para futuras actualizaciones. Las
direcciones con otra paleta se harán más adelante: ver «Paletas para más adelante», al final.

## Qué cambia respecto a la auditoría y por qué

1. **Fuera el crema por defecto.** Las cinco direcciones de la auditoría usan en modo claro un fondo crema o lino con
   serifa de titular. Es justo el aspecto al que convergen las interfaces generadas por IA para temas cálidos y
   familiares (crema, serifa, acento terracota), y el usuario pidió evitarlo. Cada dirección pasa a tener un color
   propio que ocupa regiones enteras (cabecera, barra, fondo) dentro de la paleta de `CLAUDE.md`.
2. **Fuentes fuera de los valores por defecto.** Fraunces, Newsreader, DM Sans y DM Mono son de las fuentes más
   repetidas en interfaces generadas. Se sustituyen salvo donde hay una razón propia (Vollkorn y Atkinson se quedan).
3. **El mundo no dibuja los controles.** En pantallas de trabajo, el mundo aporta tipografía, paleta, densidad y un
   gesto firma; la navegación y los controles siguen siendo los nativos (Material 3 en Android, HIG en iOS, controles
   JavaFX en Desktop). Por eso «Cazuela de Hierro» deja de convertir cada botón en una tecla de electrodoméstico: el
   relieve se queda en el temporizador y en lo pulsado.
4. **Cobalto.** El azul cobalto de «Azulejo y Alacena» no está en la paleta de `CLAUDE.md`. La dirección se rehace
   con la cerámica de Teruel y Paterna (verde cobre, melado y manganeso sobre blanco estaño), que sí cabe en ella.
5. **Una dirección nueva, la más atrevida:** «Latas de Conserva», que no estaba en la auditoría.

Orden y selección: la herramienta de diseño `impeccable` sorteó, entre siete candidatas ordenadas por afinidad, qué
dirección encabeza la propuesta (sale «Pizarra de Obrador»). «Azulejo» es la favorita de Claude Code. «Esmalte y
Azafrán» viene del plan aprobado en la auditoría (maquetar 1, 3 y 5). «Latas» es la apuesta original. «Fichero de
Sobremesa» y «Mantel de Domingo» no se maquetan: la primera es la lectura literal del nombre de la app y la segunda
cae en el patrón editorial crema y cursiva.

## Común a las cuatro (no es del mundo, es del producto)

- **Navegación móvil de 5 destinos** (propuesta de la auditoría): Recetas · Planificar (menú + lista de la compra) ·
  Despensa · Familia (chat + notas) · Perfil. Barra superior con contexto, un único botón flotante por pantalla.
- **Android:** Material 3 temado (roles de color, escala tipográfica, forma y movimiento). Gesto Atrás del sistema,
  48 dp de área táctil. **iOS:** barra de pestañas, títulos grandes, letra del sistema en el cuerpo, 44 pt.
  **Desktop JavaFX:** barra lateral con los mismos destinos, lista y detalle lado a lado.
- **Contenido de ejemplo inventado** (platos, «la abuela», «mamá»), sin datos de la familia. Las fotos de las
  maquetas las genera Google Antigravity y están marcadas como generadas.
- **Funciones que se muestran:** las que existen hoy y, marcadas como propuesta, las que pide la auditoría:
  generar la lista desde el menú, ingredientes dentro del modo cocina, el escalador de raciones (− / + recalcula
  las cantidades) y el cruce de cada ingrediente con la despensa («N de M en casa», «falta», «lo tengo»); además,
  «+ Lista» desde la receta o la despensa. Hoy las apps muestran las raciones solo como dato («6 porciones») y no
  cruzan la receta con la despensa; el filtro «Con mi stock» de Android sí existe (recetas con algún ingrediente
  en la despensa) y en las maquetas se llama «Con mi despensa». Generar la lista desde el menú ya existe en el
  servidor (`POST /api/v1/families/{familyId}/shopping-lists/generate-from-menu`), pero ninguna app lo llama,
  aunque las ayudas de Android y Desktop lo describen como disponible (punto 5 de la auditoría).
- Contraste comprobado con un script sobre el DOM de cada maqueta (WCAG 2.x, claro y oscuro): cada texto visible
  frente a su fondo efectivo, 4,5:1 el texto normal y 3:1 el grande y los iconos; sin fallos reales (detalle en
  «Revisión de las maquetas»). El rojo solo en errores y borrados.
- Profundidad: sombras tintadas del color del mundo, capas y relieve solo en lo destacado o pulsado; nada de
  desenfoque en listas. Movimiento: 240 ms en todas las direcciones; movimiento reducido = cortes directos.
- **Los 16 temas actuales se mantienen** como acabados de la dirección elegida (otra paleta sobre la misma
  estructura), sin migrar las preferencias guardadas.

---

## A. «Pizarra de Obrador» — dirección principal (sorteada)

**Tesis.** La pizarra del menú del día de una casa de comidas y el papel de estraza del obrador: planificar, comprar
y cocinar con la inmediatez de lo que se escribe con tiza y se tacha al terminar.

- **Paleta claro (*Mostrador*):** fondo kraft `#D6BF97`; fichas de papel `#F2E8D4`; cabecera y barra en pizarra
  `#1F2B27` con tiza `#F1EEE6`; primario verde pizarra `#1F4A3C`; tiza menta `#A8E0C6`; **oro de tiza `#F2C14E`
  reservado a lo activo**; marco de roble `#8C6A43`; error `#B3261E`. Texto `#1E2622` sobre kraft 8,7:1.
- **Paleta oscuro (*Pizarra de noche*, su hábitat):** fondo `#161E1B`, paneles `#22302B`, tiza `#F1EEE6` (14,7:1),
  etiquetas kraft `#CDAE7E` con texto `#2A2118`, primario menta `#9BE5C8`, oro `#F2C14E`.
- **Tipografía:** Vollkorn (titulares y números de pizarra: serif robusta de rótulo de obrador; su nombre significa
  «pan integral») + Libre Franklin (interfaz: la grotesca de rótulo de comercio de siempre, con cifras tabulares).
- **Gesto firma — tachar con tiza:** marcar un ingrediente, un artículo de la compra o un paso dibuja a mano un trazo
  de tiza que lo tacha (240 ms, sin rebote: el trazo se dibuja y se queda) y suelta dos motas de polvo de tiza. En
  código basta un trazo predefinido animado con primitivas nativas; el ruido de tiza calculado por ingrediente que
  usa la maqueta sería caro.
- **Profundidad:** la «Pizarra de hoy» cuelga con marco de roble y proyecta sombra sobre el kraft; las etiquetas
  con ojal se levantan 2 dp y basculan desde el ojal al tocarlas; las fichas muestran el canto de dos hojas.
- **Mejoras tomadas de las candidatas descartadas del sorteo** (cada una aporta una disciplina, no su estética):
  1. *Estados por trazo* (de un espectrograma): trazo continuo = hecho, discontinuo = pendiente, tachado = gastado;
     nunca solo color.
  2. *Densidad de pizarra de menú* (de la web japonesa densa): la semana entera en una vista, con la comida y la
     cena siempre visibles; el desayuno y la merienda se despliegan por día. Con el texto a 1,5× pasa a agenda por
     días.
  3. *Una sola gramática de movimiento* (de un mapa de zoo): todo lo que se mueve dura 240 ms; el tachado se dibuja
     sin rebote y lo demás rebota una vez como mucho.
  4. *Un paso, una pizarra* (del vídeo vertical): modo cocina a pantalla completa, el siguiente paso a un gesto y las
     acciones apiladas al alcance del pulgar.
  5. *Registro fijo* (de un herbario por estaciones): cada pizarra de paso conserva escala y posición; solo cambia
     el contenido.
  6. *Color reservado* (de un mapa de orientación): el oro de tiza marca solo lo activo: paso actual, comida de hoy,
     temporizador en marcha.
- **Pantallas:** Recetario (pizarra de hoy con la comida y la cena, «gastar pronto» desde la despensa, búsqueda,
  filtros como etiquetas, fichas de receta); Detalle (foto, raciones con − / +, ingredientes con marca de
  despensa y tachado de tiza, pasos con su temporizador); Modo cocina (pizarra a pantalla completa); **Planificar**
  (la semana en una pizarra densa; cada día lleva un botón que despliega el desayuno y la merienda, con hoy abierto;
  los huecos sin planificar se anuncian como tales; y «Generar lista de la compra», que el servidor ya admite y las
  apps aún no). «+ Lista» es un botón aparte de la casilla del ingrediente, con su propio estado.
- **Riesgo honesto:** la tiza puede volverse decorado de restaurante temático; la textura queda en la pizarra fija,
  nunca en lo que se desplaza. Al sol, el modo cocina oscuro deslumbra menos pero puede verse peor: hace falta la
  opción clara.

## B. «Azulejo de Teruel» — favorita de Claude Code (rehecha desde «Azulejo y Alacena»)

**Tesis.** La pared alicatada de la cocina: cada receta es una pieza vidriada y el recetario entero, un alicatado
que la familia va completando.

- **Paleta claro (*Loza*):** fondo vidriado verde agua `#E4EBE3` (la llaga es el hueco entre piezas, sin rejilla dibujada); piezas blanco estaño `#FBFAF5`;
  cabecera y primario verde cobre `#2B6449` (blanco encima 6,9:1); melado `#E7B35A` solo como fondo o adorno,
  nunca como texto sobre blanco (1,8:1), y en su lugar texto `#8E5A12` (5,5:1); manganeso `#4A3247` para filetes y
  títulos; error `#B3261E`.
- **Paleta oscuro (*Vidriado nocturno*):** fondo `#0F1D17`, piezas `#182A21`, texto `#EEF1EA`, primario `#8FD3AE`,
  melado `#F0B85A`.
- **Tipografía:** Alegreya (titulares: trazo caligráfico de pincel sobre loza, de una fundición de habla hispana) +
  Alegreya Sans (interfaz), cifras tabulares.
- **Gesto firma — el azulejo de cada receta:** toda receta sin foto familiar recibe una baldosa hidráulica propia
  generada a partir de su identificador, nunca del nombre (renombrarla no cambia su baldosa), con simetría de
  cuatro en verde, melado y manganeso; siempre la misma para esa receta. Al abrirla, la baldosa da un cuarto de
  vuelta hasta su posición de siempre y se repite hasta llenar la cabecera; en escritorio ocurre dentro de la
  cabecera del detalle al elegir la receta con el ratón o el teclado.
- **La baldosa es reproducible en cualquier plataforma:** la semilla es FNV-1a de 32 bits sobre el UUID en UTF-8
  normalizado (NFC); el generador es mulberry32 y el orden de los tres pigmentos sale de un barajado de
  Fisher–Yates con ese generador (ordenar con un comparador aleatorio daría resultados distintos según el motor).
  Vectores de referencia para comprobar que Android, iOS y Desktop dibujan la misma baldosa:

  | UUID de ejemplo | FNV-1a | Tres primeros valores | Orden de pigmentos |
  |---|---|---|---|
  | `7c1e2a94-5b3d-4f0e-9a61-2d8c7f30b1e5` (Rosquillas) | `0xaf0b087f` | 0.965669 · 0.480302 · 0.998032 | `#C98A2E` · `#2B6449` · `#4A3247` |
  | `b4d09f17-6e2a-4c8b-b3f5-91a0d47e6c28` (Migas) | `0x9e456663` | 0.882710 · 0.911579 · 0.521093 | `#2B6449` · `#C98A2E` · `#4A3247` |

- **Tres estados distintos:** con foto, sin foto confirmada (baldosa) y cargando (hueco neutro del color de la
  pieza, nunca la baldosa), para que una foto lenta no parezca una receta sin foto.
- **El melado nunca indica algo por sí solo:** donde marca lo actual (el paso en curso, la comida de hoy) lleva un
  contorno de 1,5 dp en `#8E5A12` (5,5:1 sobre blanco estaño), porque el melado contra el blanco se queda en 1,8:1;
  el segmento del paso en curso es además el doble de largo y más alto, porque en oscuro el contorno y el relleno
  comparten color.
- **Profundidad:** brillo de vidriado en la arista superior, labio inferior de 3 dp que da grosor de baldosa; al
  pulsar, la pieza se asienta en la llaga 2 dp.
- **Pantallas:** Recetario (la comida de hoy en una bandeja, el alicatado de recetas con foto o baldosa); Detalle
  (foto en marco de loza, medallones de tiempo, raciones y dificultad, ingredientes y pasos numerados en azulejo);
  Modo cocina (losa clara a máximo contraste, reloj de pared cerámico); **Despensa** (caducidades con cenefa).
- **Riesgo honesto:** es la lectura más esperable de «cocina española» y la que más se parece a la recomendación
  previa; la repetición de baldosas puede cansar si salen en todo y no solo donde falta foto.

## C. «Esmalte y Azafrán» — del plan de la auditoría (rehecha desde «Cazuela de Hierro y Azafrán»)

**Tesis.** El menaje esmaltado de toda la vida (cazos verdes con el borde oscuro, la placa esmaltada de la calle) y
una hebra de azafrán: sólido, amable y pensado para leer con las manos ocupadas.

- **Paleta claro (*Esmalte salvia*):** fondo salvia `#D5E0D7`; superficies esmalte `#FAFBF8` con **borde oscuro de
  2 dp `#21503F`** (el filete del cazo); primario verde fundición `#21503F`; azafrán `#E8A72A` (texto `#875600` sobre
  esmalte); arco del temporizador `#A97400` en claro (3,9:1 frente al esmalte, el azafrán puro se queda en 2,0:1);
  error `#B3261E`.
- **Paleta oscuro (*Hierro fundido*):** fondo `#131614`, superficies `#1E2421`, texto `#F0F2EF`, primario
  `#78D6C3`, azafrán `#F7C35F`; esmalte moteado solo en la cabecera.
- **Tipografía:** Archivo en anchos expandidos (titulares de placa esmaltada) + Atkinson Hyperlegible Next (cuerpo
  y modo cocina: distingue 1 / l / I y las fracciones a metro y medio).
- **Gesto firma — la rueda de tiempo:** el temporizador de cada paso es una rueda esmaltada que se gira con el dedo
  para fijar minutos, con un tope háptico por minuto y un arco de azafrán que se consume. La duración (de 1 a 60
  minutos) se fija antes de empezar con la rueda, con − / + o con las flechas; al arrastrar más allá de arriba se
  queda en el tope, sin saltar de 60 a 1. Girar nunca arranca: «Iniciar», «Pausar», «Seguir» y «Reiniciar» son
  botones con texto.
- **Qué hace cada control del temporizador:** «Reiniciar» vuelve a la duración fijada sin arrancar; − solo existe
  antes de empezar; + suma un minuto en cualquier momento, y tras terminar arranca un minuto más. Antes de empezar,
  − y + anuncian la duración y el tope en 1 y 60. Al llegar a cero queda «Finalizado», visible y anunciado, hasta
  que la persona actúa; si el plazo vence entre dos avisos del reloj, la siguiente pulsación resuelve primero el
  fin, así «Pausar» nunca deja «En pausa · 0:00». La cuenta se calcula contra un plazo con
  reloj monotónico, no sumando avisos del reloj, para que no se adelante ni se atrase; el tiempo restante se
  expone como texto accesible (aproximado al minuto mientras corre, para no anunciar cada segundo).
- **Profundidad:** brillo de esmalte, filete oscuro que da canto de chapa, relieve solo en lo pulsado y en la rueda.
- **Pantallas:** Recetario; Detalle (raciones con − / +, interruptor de «lo tengo» en cada ingrediente y «Falta» en
  lo que no hay; pasarlo a la lista de la compra es propuesta); **Modo cocina** (paso en grande y la rueda); Lista
  de la compra.
- **Riesgo honesto:** sin disciplina vuelve a ser un panel de mandos disfrazado; el relieve queda en la rueda y en
  lo pulsado. El salvia puede leerse hospitalario si falta el azafrán.

## D. «Latas de Conserva» — la apuesta nueva

**Tesis.** Conservar la cocina de la familia como se conservaban las cosas buenas: cada receta es una lata
litografiada y el recetario, la estantería de un ultramarinos.

- **Paleta claro (*Ultramarinos de día*):** fondo mostaza pálida `#F3E2B0`; las etiquetas alternan aceituna
  `#4E6128`, pimentón `#A84818` (con crema `#FFF4E0` encima, 5,3:1), mostaza `#E0A526` (con tinta encima) y verde
  botella `#1F4A3C`, con panel crema `#F6EBCF`, tinta `#2B2118` y filete de oro `#D9B25A` (solo decorativo);
  error `#A4161A`, que nunca comparte pantalla con el pimentón en un mismo control.
- **Paleta oscuro (*Ultramarinos de noche*):** fondo `#16130E`, etiquetas en tonos más hondos (`#3B4A1E`,
  `#8E3E16`, y mostaza de noche `#D99B1E` siempre con tinta `#2B2118` encima, 6,5:1, nunca con crema), crema
  `#F3E7CC`.
- **Tipografía:** Bodoni Moda (solo titulares grandes: la didona de las etiquetas de conservas) + Sofia Sans y Sofia
  Sans Condensed (interfaz y el «panel legal» de la etiqueta).
- **Gesto firma — abrir la lata:** toda la lata es un botón que abre la receta (la anilla es solo dibujo); al
  tocarla, la esquina de la etiqueta se despega y ese mismo enrollado sigue en la cabecera del detalle, donde el
  título se desplaza a la vista y recibe el foco: el enrollado deja la lata en el mismo instante en que aparece en
  la cabecera, así nunca hay dos. En código basta una silueta sencilla con degradado.
  Los datos reales van en el panel de la etiqueta: elaborada por, raciones (como el peso neto) y tiempo. El
  «desde» con el año solo aparecerá con una fecha de creación fiable: hoy iOS sin conexión guarda la creación
  igual que la última edición.
- **Un solo estado por ingrediente:** marcado = en casa; sin marcar = falta, con borde discontinuo y la palabra
  «falta». El recuento «N de M en casa» se calcula de las casillas, así el texto y la casilla nunca se
  contradicen; «falta» es solo visual y no cambia el nombre accesible al marcar.
- **Profundidad:** las latas tienen el brillo cilíndrico del metal y la balda proyecta sombra bajo cada fila.
- **Pantallas:** Recetario (estantería de latas en dos columnas, la comida de hoy en un precinto); Detalle (la
  etiqueta como banda superior, panel legal, ingredientes y pasos limpios); Modo cocina (sin ornamento, la tapa
  abierta); Lista de la compra.
- **Riesgo honesto:** la más expuesta al kitsch y a leerse como un objeto antes que como una app; la didona no sirve
  por debajo de 20 sp y el ornamento tiene que quedarse en el marco de la etiqueta.

---

## Acuerdo con Codex (viabilidad, solo lectura sobre `main` `92c2867`)

| Dirección | Android | iOS | Desktop | Veredicto | Fuentes |
|---|---|---|---|---|---|
| A · Pizarra | M/S | M/S | M/M | Viable | ~747 KB |
| B · Azulejo | M/S | M/S | M/S (tras el cambio de escritorio) | Viable con cambios | ~673 KB |
| C · Esmalte | L/S | L/S | M/S | Viable con cambios | ~755 KB |
| D · Latas | M/M (tras los cambios) | M/M | M/M | Viable con cambios | ~835 KB |

Coste/riesgo: S pequeño, M medio, L grande. Orden por coste y riesgo: A → B → C → D. Los cambios que pidió están en
los apartados de arriba y, donde se ven en pantalla, en las maquetas; la agenda a 1,5× y el estado «cargando» de B
quedan descritos, no dibujados. Avisos de código que condicionan cualquier dirección: la casilla
de la lista de la compra de iOS solo se muestra y no se puede marcar (`ShoppingListScreen.kt`); las sombras tintadas
en Android necesitan API 28 o superior (la mínima es 26; por debajo salen con el color por defecto); el modo cocina de Desktop lleva
colores fijos en el código (`CookingView`), que habrá que pasar a tokens. Sin verificar por Codex: el aspecto en
dispositivos reales, los tamaños finales de letra, las cifras tabulares y los lectores de pantalla.

## Revisión de las maquetas

### Codex, ronda 2 (solo lectura sobre las maquetas)

Codex mantuvo el orden A → B → C → D y pidió cambios visibles en las cuatro. Claude Code los aplicó así:

| Dirección | Veredicto de Codex | Lo que pidió | Corrección aplicada |
|---|---|---|---|
| A · Pizarra | Viable, primera opción | Desplegable por día en Planificar; «+ Lista» sin acción; −/+ sin nombre | Botón por día con estado abierto o cerrado; huecos «Sin planificar»; «+ Lista» como botón propio con estado; −/+ con nombre |
| B · Azulejo | Viable con cambios | Elegir baldosas con teclado y animarlas dentro de la cabecera de escritorio; orden de pigmentos que no dependa del motor; melado del paso actual a 1,83:1 | Selección con clic, Enter o Espacio, foco al detalle y cuarto de vuelta en la cabecera recortada; Fisher–Yates y vectores de referencia; contorno `#8E5A12` |
| C · Esmalte | Viable con cambios (hallazgo Alto) | El temporizador perdía el fin al llegar a cero, se desviaba al contar avisos del reloj y «Reiniciar» era solo un icono; la rueda saltaba de 60 a 1 | Plazo con reloj monotónico; estado «Finalizado» persistente y anunciado; «Reiniciar» con texto; tope en la rueda; tiempo restante accesible |
| D · Latas | Viable con cambios | La lata se anunciaba como «Abrir…» pero solo se despegaba; «falta» seguía escrito con la casilla marcada | La lata abre el detalle y le pasa el foco; un solo enrollado; estado y recuento de ingredientes derivados de la casilla |

Comprobado por Claude Code en el navegador interno, con el reloj simulado para no esperar minutos: los estados del
temporizador (inicio, pausa, seguir, +1 min, fin que persiste, reinicio), el tope de la rueda arrastrando con el
ratón, la selección de baldosas, la apertura de la lata y la coherencia de «falta». Codex aceptó el contraste del
arco de C (3,9:1 frente al esmalte, 3,3:1 frente a la pista) y los 240 ms de todas las direcciones.

### Codex, ronda 3 (solo lectura sobre las maquetas corregidas)

Codex mantuvo el orden A → B → C → D (A viable; B, C y D viables con cambios), comprobó por su cuenta los dos
vectores de la baldosa de B y dio por resueltos los nombres de − / +, el desplegable y «+ Lista» de A, la selección
por teclado y el giro en la cabecera de B, el barajado de Fisher–Yates, el texto de «Falta» de C y el estado único
de D. Validó con un DOM simulado en Node, sin navegador. Lo que quedaba, y cómo se corrigió:

| Hallazgo de Codex | Gravedad | Corrección aplicada |
|---|---|---|
| C: una pulsación entre el fin del plazo y el siguiente aviso del reloj dejaba «En pausa · 0:00» sin anunciar el fin, y «+1 min» daba 0:45 | Media | Antes de atender «Pausar» o «+1 min» se resuelve el fin; «+1 min» arranca un minuto entero y lo anuncia («Había terminado. Un minuto más…») |
| A: «Descuenta lo que ya hay en la despensa» prometía algo que el servidor no hace (`ShoppingListService.java:99` suma los ingredientes del menú sin mirar la despensa) | Media | «Junta los ingredientes de lo planificado.» |
| A: el anillo de foco heredado quedaba a 1,47:1 sobre la pizarra | Media | Dentro de la pizarra el foco es de tiza `#F1EEE6` (12,6:1) |
| B: en oscuro, el paso actual solo se distinguía por el color (1,03:1 frente a los hechos) | Media | El segmento actual es el doble de largo y más alto, en los dos temas |
| Las cuatro: − / + de raciones recibían el foco y no hacían nada | Media | Cambian las raciones de 1 a 24, recalculan las cantidades desde las originales (g y ml a 5 o a 10, l y kg con un decimal, el resto a la media unidad) y anuncian el número |
| C: − / + antes de empezar no se anunciaban | Baja | Anuncian la duración, y el tope en 1 y 60 minutos |
| B: el recuento de Rosquillas no cambiaba al marcar | Baja | El recuento sale de las casillas, en móvil y en escritorio |
| C y D: «Falta» dentro del interruptor o de la casilla cambiaba su nombre accesible al marcar | Baja | «Falta» es solo visual; el nombre es fijo («…, lo tengo», «…, en casa») y el estado lo da `aria-checked` |
| D: el enrollado de la lata duraba hasta 900 ms y coincidía con el de la cabecera; el detalle podía quedar fuera de la vista | Baja | El enrollado deja la lata en el mismo instante en que aparece en la cabecera; el título se desplaza a la vista y recibe el foco; el pie del Recetario dice que la maqueta abre Croquetas |

Claude Code encontró además recuentos que no cuadraban con las filas (A decía «6 de 9 en casa» con 5 filas en
móvil y 7 en escritorio; B, «6 de 9» con 6 filas en Croquetas y solo 4 de las 7 de Rosquillas en móvil) y que el
escalador de raciones y el cruce con la despensa no existen hoy en ninguna app. Ahora cada receta tiene las mismas
filas en móvil y en escritorio («5 de 7 en casa»), en móvil la lista se funde bajo «Cocinar» para indicar que
sigue, y los pies de los detalles marcan las dos funciones como propuesta.

Comprobado por Claude Code en el navegador interno, con el reloj simulado: «Pausar» y «+1 min» con el plazo ya
vencido, los topes de 1 y 60 minutos, − / + de raciones en las seis recetas y la vuelta a las cantidades
originales, los recuentos al marcar y desmarcar y el traspaso del enrollado de D a los 260 ms. El contraste se
repasó con un script sobre el DOM de cada maqueta, en claro y en oscuro: cada texto visible frente a su fondo
efectivo, con capas y degradados en el caso peor (por tema, A 355 textos, B 345, C 279 y D 263). Sin fallos
reales: solo marcan las marcas de las casillas vacías, invisibles a propósito, y dos textos de B en oscuro que el
script mide contra la pieza oscura cuando están sobre la esfera clara del reloj (comprobado a ojo). En A, 22 textos
sobre la textura kraft se midieron contra su color de base.

### Codex, ronda 4 (solo lectura sobre las correcciones de la ronda 3)

Codex dio por resueltos seis de los ocho puntos de la ronda 3: el texto de «Generar lista» en A, el foco sobre la
pizarra, el paso actual de B, las raciones de las cuatro, el recuento de B y el nombre estable de C y D. Dejó dos
parciales: el temporizador de C y el rizo de D. Ordenó las direcciones B → C → A → D, las cuatro «con reservas»
(viables con cambios). Validó con un DOM simulado en Node, sin navegador. Lo que encontró y cómo se corrigió:

| Hallazgo de Codex | Gravedad | Corrección aplicada |
|---|---|---|
| A, B y D móvil: el fundido inferior tapaba las últimas filas, que seguían siendo interactivas, y la hoja no se desplazaba | Media | La hoja se desplaza. El fundido va pegado abajo con `sticky` y, al final de la lista, hace de hueco: la última fila queda a 104 px del borde, por encima del fundido y de «Cocinar», también al recibir el foco (`scroll-padding`) |
| C: el plazo podía vencer dentro del propio clic en «Pausar» (dos lecturas del reloj) y dejar «En pausa · 0:00» | Media | Una sola lectura del reloj decide la transición y la aplica |
| B: con pocas raciones, el redondeo cambiaba la proporción (15 g de levadura pasaban a 5 g; la ralladura, a ½ en vez de ⅛) | Media | Redondeo nuevo en las cuatro. Gramos y mililitros: a 10 desde 100, a 5 desde 20 y a la unidad por debajo. Por debajo de 1 l o 1 kg se pasa a ml o g, y desde 1000 ml o 1000 g, a l o kg. Piezas y medidas caseras: a cuartos, con ⅛ como mínimo |
| A: la mantequilla no tenía cantidad, porque «+ Lista» ocupaba su celda | Media | «80 g» en móvil y en escritorio, y «+ Lista» como botón aparte. En escritorio la etiqueta es «Lista», para que quepa |
| D: el rizo de la cabecera ya se veía mientras se despegaba el de la lata | Baja | La cabecera espera sin rizo y lo recibe a los 260 ms, cuando la lata lo suelta |
| B, C y D: el texto de los iconos («check», «play_arrow») entraba en el nombre accesible | Baja | Sin cambio: es un falso positivo de ejecutar solo los scripts en línea. `base.js`, cargado en la cabecera, marca `aria-hidden` en todos los iconos al cargar la página, y ningún script crea iconos después |
| B: el contorno de los pasos pendientes quedaba en 1,82:1 en claro y 2,31:1 en oscuro | Baja | Mezcla del verde al 70 %: 3,38:1 y 5,04:1 |
| C: con «+1 min» por encima de 60, el valor accesible de la rueda se quedaba en 60 mientras el texto decía 61 | Baja | En marcha, el rango va de 0 a lo que quede (mínimo 60) y el valor es lo que queda |

Al hacer desplazable la hoja, Claude Code encontró un fallo propio en el primer render. En B, la cenefa `sticky` se
pegaba al borde interior del relleno y pisaba el título. La hoja de B ya no lleva relleno superior: el hueco hasta el
título es el margen de la cenefa.

Comprobado por Claude Code en el navegador interno:

- el desplazamiento y el foco de la última fila en A, B y D;
- la pausa cuando la primera lectura llega a 0,05 ms del fin («En pausa · 0:01») y cuando el plazo ya ha vencido
  («Finalizado»);
- 60 + 1 en la rueda: rango de 0 a 61 y valor 61;
- las raciones de 1 a 24 en las seis recetas. B a 1 ración da 65 g, ½, 19 g, 6 ml, 13 ml, ⅛ y 2 g;
- el traspaso del rizo de D: a 120 ms solo está en la lata y a 380 ms solo en la cabecera, con el foco en el título.

### Codex, ronda 5 (solo lectura sobre las correcciones de la ronda 4)

Codex verificó solo las correcciones de la ronda 4 y abrió un hallazgo nuevo. Su veredicto: **C, A y B, viables;
D, viable con cambios**.

- **Resueltos:** la lectura única del reloj en C, el redondeo de las cuatro, la mantequilla de A, el contorno de
  los pasos de B, el rango accesible de la rueda de C, y el texto de los iconos. Este último era un falso positivo:
  `base.js` oculta los iconos al lector de pantalla después de los scripts en línea.
- **Parcial, el traspaso del rizo de D:** el comportamiento es el pedido. Solo matizó las cifras: a 380 ms la
  cabecera mide unos 82 px (93 en escritorio) y llega a 84 px (96) a los 500 ms, cuando acaba la animación.
- **Parcial, el desplazamiento de A, B y D (hallazgo nuevo, gravedad Media):** en D, «Cocinar» estaba dentro del
  papel. Al hacerlo desplazable, el botón se movía con la lista y podía tapar filas. En A y B ya estaba fuera de la
  hoja. Corregido: «Cocinar» pasa a ser hermano del papel, como en A y B. Comprobado: entre 0 y 111 px de
  desplazamiento no se mueve, y la última fila queda 16 px por encima de él al final de la lista y al enfocarla.

Al comprobar los indicadores gráficos para el README, Claude Code encontró un fallo que ninguna ronda había
señalado: en C y D algunos quedaban por debajo de 3:1. Estaban por debajo el paso actual en azafrán (1,55:1) y en
mostaza (1,85:1) en claro, y los contornos de los pasos pendientes (entre 1,92:1 y 2,65:1). Se corrigió con el mismo
patrón que en B:

- el paso actual lleva un contorno oscuro de su color en claro: azafrán 4,60:1; mostaza 4,58:1, con una variable
  nueva, `--mustard-ink`;
- lo pendiente y el contorno de las pistas usan el verde o la tinta mezclados con el fondo: C, 3,47:1 y 4,02:1 en
  claro; D, 3,47:1.

Ahora todos los segmentos, arcos y barras de las cuatro llegan a 3:1 o más en claro y en oscuro. El más bajo es el
arco de C sobre su pista, con 3,31:1. El borde exterior de la rueda de C en oscuro (2,62:1) es decorativo: la rueda
se identifica por el mando (9,18:1) y el arco (9,72:1).

Codex no ha revisado estas dos últimas correcciones. Las comprobó Claude Code en el navegador interno: posición de
«Cocinar» al desplazar y al enfocar, y colores calculados en claro y en oscuro, que coinciden con el cálculo.

Lo que sigue sin verificar, por Codex ni por Claude Code: cómo se reparten los 16 temas sobre los roles de cada
dirección, los lectores de pantalla reales, el texto al 150 % y los clientes nativos. Los marcos fijos de las
maquetas son solo de presentación: en las apps el contenido tiene que desplazarse y adaptarse al tamaño.

## Paletas para más adelante

El usuario pidió dejar para más adelante dos o tres direcciones con otra gama de color: las cuatro de este paquete
comparten la paleta de `CLAUDE.md` (tierra, verdes, amarillos y naranjas) y se parecen en color. Sus ejemplos:

- **Marina:** azul, celeste y turquesa. Los azules fríos suelen restar apetito a la comida, así que llevaría acentos
  cálidos (arena, coral) y dejaría que mandaran las fotos.
- **Noche y atardecer:** negros y rojos, pensada sobre todo para el modo oscuro. Los rojos serían granates o brasa
  bien distintos del rojo de error, y los errores irían marcados también con icono y texto.

Condiciones:

- Antes hay que ampliar la regla de paleta de `CLAUDE.md`, que no incluye los azules y deja el rojo solo para
  errores y borrados. Es una tarea de nivel H, con revisión de Codex y de Google Antigravity.
- Podrían llegar como temas sobre la base de A. El proceso sería el de estas cuatro: maquetas, tableros, contraste
  medido y revisión de los dos agentes.

## Pendiente de Google Antigravity

Su crítica y sus imágenes de concepto quedaron preparadas para estas cuatro direcciones, sin lanzar: su cuota se
agotó el 2026-12-17 y vuelve hacia el 19 de diciembre a las 22:54. Con A elegida, su revisión se centra en A. Las
fotos de platos de las maquetas sí son suyas.

## Salida convencional (no se maqueta)

Material 3 bien hecho, sin mundo propio: fondo neutro, tarjetas con foto, chips y barra inferior de 5 destinos. Queda
como referencia de lo que se obtiene sin dirección; no es una recomendación.

## Candidatas de catálogo descartadas en el sorteo

Todas pierden frente a «Pizarra» en reconocimiento para una familia y en claridad de producto. Cada una deja la
disciplina indicada en el apartado A: espectrograma de líneas de emisión, web japonesa de alta densidad, mapa de
zoo, vídeo vertical a pantalla completa, herbario por estaciones y mapa de orientación.
