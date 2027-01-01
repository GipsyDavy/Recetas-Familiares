---
name: Recetas Familia · Pizarra de Obrador
description: La pizarra del menú del día y el papel de estraza del obrador, para planificar, comprar y cocinar en familia.
colors:
  kraft: "#D6BF97"
  papel: "#F2E8D4"
  papel-claro: "#F8F1E3"
  estraza-suave: "#E3D2B1"
  tinta: "#1E2622"
  tinta-suave: "#4A4336"
  pizarra: "#1F2B27"
  pizarra-de-noche: "#161E1B"
  panel-de-noche: "#22302B"
  tiza: "#F1EEE6"
  tiza-gastada: "#B9C6BF"
  verde-pizarra: "#1F4A3C"
  menta: "#9BE5C8"
  menta-clara: "#A8E0C6"
  oro-de-tiza: "#F2C14E"
  roble: "#8C6A43"
  error: "#8C1D18"
  error-de-noche: "#FFB4AB"
typography:
  display:
    fontFamily: "Vollkorn, serif"
    fontSize: "36sp"
    fontWeight: 700
    lineHeight: "44sp"
  headline:
    fontFamily: "Vollkorn, serif"
    fontSize: "28sp"
    fontWeight: 700
    lineHeight: "36sp"
  title:
    fontFamily: "Vollkorn, serif"
    fontSize: "18sp"
    fontWeight: 600
    lineHeight: "24sp"
  body:
    fontFamily: "Libre Franklin, sans-serif"
    fontSize: "16sp"
    fontWeight: 400
    lineHeight: "24sp"
  label:
    fontFamily: "Libre Franklin, sans-serif"
    fontSize: "14sp"
    fontWeight: 600
    lineHeight: "20sp"
components:
  barra-de-pizarra:
    backgroundColor: "{colors.pizarra}"
    textColor: "{colors.tiza-gastada}"
    typography: "{typography.label}"
  barra-de-pizarra-activo:
    backgroundColor: "{colors.oro-de-tiza}"
    textColor: "{colors.tinta}"
    typography: "{typography.label}"
  boton-principal:
    backgroundColor: "{colors.verde-pizarra}"
    textColor: "{colors.tiza}"
    typography: "{typography.label}"
  ficha:
    backgroundColor: "{colors.papel}"
    textColor: "{colors.tinta}"
    typography: "{typography.body}"
---

# Sistema de diseño: Recetas Familia

Dirección A de las [propuestas de interfaz](docs/propuestas-interfaz-2026-12-17/direcciones.md), elegida por el usuario. Este
documento describe lo que hay en el código de Android y del escritorio. Lo que falta por construir está al final, con el
sprint que lo hará. iOS está aplazado.

## 1. Overview

**Estrella polar: «La pizarra del menú del día».**

Una casa de comidas escribe con tiza lo que toca hoy y envuelve el género en papel de estraza. La app usa esos dos
materiales: pizarra para lo que orienta (navegación, lo de hoy) y papel para lo que se lee (recetas, listas, notas). De
día el fondo es kraft; de noche, la propia pizarra.

El mundo pone la paleta, la letra, la densidad y un gesto. No dibuja los controles: la navegación, los campos y los botones
siguen siendo los de Material 3 en Android y los de JavaFX en el escritorio.

**Características:**
- El color ocupa regiones enteras. No es un fondo crema con un acento.
- La pizarra es oscura también en modo claro.
- Un solo color dice «esto está activo»: el oro de tiza.
- Rótulos con serifa robusta y texto de trabajo en palo seco.
- Nada de texturas ni animaciones que estorben con las manos ocupadas.

## 2. Colors

Tierra, pizarra y un toque de tiza. Todos los pares de texto y fondo cumplen 4,5:1; lo comprueban `AppThemeTest` en Android
y `StylesTest` en el escritorio, en los diecisiete temas.

### Primary
- **Verde pizarra** (`#1F4A3C`): botones principales, enlaces y foco, de día.
- **Menta** (`#9BE5C8`): su pareja de noche.

### Secondary
- **Oro de tiza** (`#F2C14E`): la pestaña o el apartado en el que se está y lo que está en marcha.

### Neutral
- **Kraft** (`#D6BF97`): fondo de día.
- **Papel** (`#F2E8D4`) y **papel claro** (`#F8F1E3`): fichas, diálogos y paneles, sobre el kraft.
- **Tinta** (`#1E2622`) y **tinta suave** (`#4A4336`): texto principal y secundario de día.
- **Pizarra** (`#1F2B27`): barras de navegación, de día y de noche en Android.
- **Pizarra de noche** (`#161E1B`) y **panel de noche** (`#22302B`): fondo y fichas del modo oscuro.
- **Tiza** (`#F1EEE6`) y **tiza gastada** (`#B9C6BF`): texto sobre pizarra.
- **Roble** (`#8C6A43`): borde de los campos en el escritorio.

### Error
- **Rojo de error** (`#8C1D18` de día, `#FFB4AB` de noche). Es más oscuro que el de los otros temas porque aquel, sobre
  kraft, se queda en 3,7:1.

### Reglas con nombre
- **La regla del oro.** El oro de tiza marca lo activo y nada más. No es un adorno ni un color de botón. Única excepción, la de la maqueta: el toque de los dibujos de tiza.
- **La regla del rojo.** El rojo es para errores y borrados.
- **La regla del tema.** Ninguna pantalla escribe un color: usa los papeles de `MaterialTheme.colorScheme` y
  `LocalBoardColors` en Android, y las variables `recetas-*` en el escritorio. Hay diecisiete temas y todos tienen que
  funcionar; en los otros dieciséis, la pizarra sale de su propio modo oscuro.

## 3. Typography

**Rótulos:** Vollkorn (seminegrita y negrita). **Texto:** Libre Franklin (normal, seminegrita y negrita). Las dos tienen
licencia SIL OFL y van dentro de la app; la licencia está junto a ellas.

Vollkorn es una serifa ancha y oscura, de letrero pintado; aguanta los títulos de receta a dos metros. Libre Franklin es la
letra de rótulo de comercio de siempre: neutra, legible y con todas las tildes y fracciones.

### Jerarquía (Android)
- **Display** (700, 36 a 57 sp): el temporizador y el paso del modo cocina.
- **Headline** (700, 24 a 32 sp): título de pantalla.
- **Title** (Vollkorn 700, 23 sp; 600, 18 sp; Libre Franklin 600, 14 sp el menor): recetas y secciones.
- **Body** (400, 12 a 16 sp): todo lo que se lee.
- **Label** (600, 12 y 14 sp; 400, 11 sp): botones, etiquetas y pestañas.

En el escritorio, Vollkorn está en los títulos de pantalla, de receta y de la barra lateral. La letra del texto la elige cada
persona en Perfil > Apariencia; por defecto, Libre Franklin.

### Reglas con nombre
- **La regla de las cifras.** Vollkorn trae cifras antiguas, de altura desigual. En Android se piden las alineadas (`lnum`).
  JavaFX no puede, así que allí las cantidades, los tiempos y los contadores van en Libre Franklin.
- **La regla del tamaño.** Se respeta la escala de letra del sistema. Ningún texto va en una caja de alto fijo.

## 4. Layout

Barra inferior de pestañas en Android, y barra lateral con lista y detalle en el escritorio. Desde los sprints 8.0a y 8.0b, las dos con
los mismos cinco apartados: Recetas, Planificar, Despensa, Familia y Perfil. La separación entre grupos es mayor que dentro de ellos, y hay más aire encima de un título que debajo. Zonas
táctiles de 48 dp como mínimo.

## 5. Elevation & Depth

La profundidad sale del material: papel sobre kraft de día y panel sobre pizarra de noche. El cambio de tono basta para
separar una ficha del fondo. Las sombras se reservan para lo que flota de verdad: diálogos, menús y el botón flotante.

**La regla del halo.** Nada de resplandores de color ni sombras sin desplazamiento.

## 6. Shapes

Las esquinas son las de Material 3 en Android y las que ya tenía `style.css` en el escritorio. La base no las cambia.

## 7. Components

### Navegación
- **Barra de pestañas (Android):** pizarra. Lo no elegido, en tiza gastada; lo elegido, en oro. El punto de novedades también
  es de oro. Los botones del sistema se aclaran para que se vean sobre ella.
- **Barra lateral (escritorio):** pizarra, con el apartado activo relleno de oro y texto en tinta. Cinco apartados y nada más: arriba la familia (se pulsa para cambiar de una a otra)
  y la búsqueda; abajo, cuándo se sincronizó por última vez.
- **Pestañas del escritorio:** Planificar y Familia llevan las suyas arriba, en un botón partido. La elegida va en pizarra, no en oro. Se recuerda la última de cada apartado.
- **Novedades:** en el escritorio, número para los mensajes y punto para lo demás, en el apartado y en su pestaña. En Android la barra lleva solo punto, y el número está en cada chat. Sobre el oro del apartado abierto, el punto va en tinta. El lector de pantalla lo dice con palabras.
- **Entrada:** si el servidor no es el de siempre, su dirección se ve y no se puede esconder.

### Botones
- **Principal:** verde pizarra con tiza; de noche, menta con tinta verde.
- **Secundario:** contorno o tono, según la plataforma.
- **Borrar:** rojo de error, y siempre se confirma.

### Fichas
- Papel sobre kraft, sin ficha dentro de ficha.
- En el escritorio, la ficha elegida de una lista lleva el borde en tinta. En las listas sin fichas, la fila elegida va en menta clara (`#A8E0C6`): con el color del kraft no se distinguía del fondo.

### Recetas sin foto
- Pizarra con el dibujo en tiza y un toque de oro, como en la maqueta; nunca un fondo de color. Las etiquetas de tiempo, dificultad y raciones, en kraft.

### Campos
- Fondo propio, borde de roble en el escritorio y foco en verde pizarra o menta.

### Recetario del escritorio
- Listado y receta lado a lado: 452 px para las fichas y el resto para la receta. En ventanas pequeñas la foto encoge y la receta pasa a
  una columna.
- Mientras no hay receta abierta, en su sitio está la pizarra «Hoy». El botón «Hoy» vuelve a ella.
- **Tiza:** `Pizarra.chalkWear()` pone encima de lo escrito vetas y grano del color de la pizarra. La letra conserva al menos un 47 %.
- **Vollkorn** lleva las cifras alineadas de serie: JavaFX no sabe pedirlas y el archivo se ha retocado (la licencia OFL lo permite).
- Una sola acción principal, «Cocinar»; favorita y editar a un clic, y el resto en «···».

### Semana y mes del escritorio
- La semana entera en una pizarra enmarcada: un día por fila y las cuatro comidas a la vista, porque en el ordenador caben. Hoy, recuadrado a
  pulso en oro (`Pizarra.handBox()`).
- Un hueco es una raya discontinua que se puede pulsar. Mientras carga no se pintan huecos: parecería que no hay nada planificado.
- Dos vistas de lo mismo (Semana y Mes) en un botón partido; la elegida pasa a pizarra.

### Compra y despensa del escritorio
- Las dos siguen el reparto del recetario: fichas a la izquierda y una hoja de papel a la derecha.
- **Compra:** la lista se usa en su hoja, sin ventana aparte. Lo comprado se tacha con la misma raya de tiza que los ingredientes
  (`Pizarra.CheckRow`), y su sitio no cambia al marcarlo.
- **Despensa:** sin producto abierto se ve la pizarra «Que no se pierda», con lo que caduca en siete días y lo que se acaba.
- El rojo queda para lo que caduca en tres días o menos y para «Queda poco». Siempre va con palabras, nunca solo el color.

### Notas del escritorio
- Se escribe directamente sobre la hoja: título y texto sin caja, con una raya debajo que toma el color de foco.
- Sin nota abierta se ve la pizarra «Para no olvidar», con las fijadas. Lo fijado lleva una chincheta en su ficha.
- Antes de quitar de la vista algo sin guardar se pregunta: guardar, descartar o seguir escribiendo.

### Chats y miembros del escritorio
- Lo de los demás va en papel y lo propio en pizarra, con un rótulo de kraft por día. El nombre y las iniciales salen una vez por turno, no en cada mensaje.
- Las acciones de un mensaje propio van en «···», al lado. Una foto reserva su sitio antes de llegar, para que nada se mueva.
- **Privados:** fichas a la izquierda. Sin conversación abierta se ve la pizarra «¿Con quién hablamos?».
- **Miembros:** fichas a la izquierda. A la derecha, la hoja de la persona elegida o la pizarra de la familia, con quién está en línea. La presencia se dice con palabras y con un punto relleno o hueco.
- Las iniciales van en un redondel de pizarra (`Pizarra.face`), aquí y en el perfil.

### Modo cocina del escritorio
- La ventana entera es una pizarra con marco: un paso cada vez, siempre a la misma escala y en el mismo sitio. Lo hecho va en rayas de tiza, el paso actual en oro.
- El temporizador es un aro de tiza que se va vaciando. Los ingredientes salen en una hoja a la derecha, sin tapar el paso.
- El desgaste de tiza va solo en lo escrito y en el aro, no en los botones.

### Piezas propias
En el escritorio están en `Pizarra.java` y `style.css`. En Android, en `PizarraPieces.kt` y `RecipeBookPieces.kt`.

- **Pizarra enmarcada:** marco de roble y borrones. «Hoy», la semana del menú y el modo cocina. El día de hoy se recuadra a pulso en oro de tiza.
- **Lo escrito en una pizarra parece tiza** (pedido por el usuario el 2026-12-23): vetas inclinadas y grano sobre la letra de siempre, que conserva al menos un 47 % en lo más
  gastado. En Android es `Modifier.chalkWriting()`. Los botones, las etiquetas y los rótulos de la barra de pestañas no lo llevan.
- **Ficha:** papel con el canto de otras dos hojas debajo (`paperCard` en Android). También en despensa, notas, compra y perfil.
- **Etiqueta de cartón con ojal:** las que filtran pasan a pizarra al elegirlas (de noche, a menta); las de datos no se tocan.
- **Tachado:** raya de tiza de izquierda a derecha en 240 ms, sin rebote, en ingredientes y compra; en el escritorio, también en los pasos.
- **Chats (Android):** los dos comparten `ChatSheet.kt`. Lo de los demás en papel, lo propio en pizarra, un rótulo por día y el nombre una vez por turno. Las iniciales van en un
  redondel de pizarra (`Face`), también en Miembros. Lo que aún está vacío se dice en una pizarra (`BoardNote`).
- **Textos:** cantidades como se dicen («1½ kg», «½») y fechas en palabras («Caduca mañana», «hoy»).

**Una pantalla del escritorio.** A la izquierda, una columna con el título, la búsqueda y las fichas. A la derecha, papel con lo elegido, o una pizarra enmarcada cuando no hay nada
abierto. Perfil y ajustes siguen el mismo reparto; las secciones van una debajo de otra sobre el mismo papel, con su rótulo en Vollkorn y sin tarjetas dentro. La pizarra se guarda para
lo que se diría en voz alta: el ranking, la versión, la bienvenida.

## 8. Do's and Don'ts

### Sí
- **Sí** usar el oro solo para lo activo, y acompañarlo siempre de otra señal: relleno, forma o texto.
- **Sí** probar cada pantalla de día, de noche, con la letra grande del sistema y con otro tema.
- **Sí** quitar el trazo animado cuando el sistema pide menos movimiento: lo tachado aparece ya tachado.

### No
- **No** escribir colores en las pantallas.
- **No** poner dibujos ni texturas marcadas detrás de un texto: la estraza lleva un grano casi invisible y la pizarra, borrones suaves.
- **No** cambiar de letra para imitar la escritura a mano. Lo que parece tiza es el trazo (vetas y grano), no la forma.
- **No** poner una franja de color en un lado de una ficha: se usa un tono o un icono.
- **No** añadir un rótulo pequeño encima de un título.
