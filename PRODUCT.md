# Product

<!-- impeccable:product-schema 1 -->

> Redactado el 2026-12-17 sin la entrevista de `impeccable init`: el usuario ordenó continuar sin pausas. Cada dato
> procede de `CLAUDE.md`, `Interfaz.md`, `AGENTS.md`, la auditoría de `docs/auditoria-2026-12-17/` o el código; lo
> que es inferencia va marcado *(inferido)*. Las reglas de trabajo y seguridad siguen en `CLAUDE.md`.

## Platform

adaptive

## Users

- Una familia española de varias generaciones, de niños a abuelos, que comparte un único espacio de recetas.
  *(inferido de la auditoría: «una sola familia, datos de baja sensibilidad»)*
- Escenas reales: cocinar con el móvil apoyado y las manos mojadas o manchadas, leyendo a metro y medio bajo la luz
  de la campana; planificar la semana en la sobremesa o en el sofá; marcar la compra en el supermercado; escribir o
  pasar recetas a limpio en el ordenador de casa (Windows). *(inferido)*

## Product Purpose

Guardar y compartir la cocina de la familia: recetas con fotos y valoraciones, despensa con avisos de caducidad, menú
semanal, lista de la compra, notas familiares y chat. Éxito: que nadie pierda una receta y que cocinar con la app sea
más fácil que con el papel. Principio rector (`AGENTS.md` §10): ayudar a que una familia guarde y comparta su cocina
de forma sencilla, sin perder datos y sin que nadie de fuera los vea.

## Positioning

No es un buscador de recetas ajenas ni una red social: es el recetario privado de una familia, con memoria (quién
escribió cada receta, notas y fotos propias) y funcionamiento sin conexión.

## Operating Context

- Clientes: Android (Kotlin + Compose, Material 3), Desktop Windows (JavaFX) e iOS (Compose Multiplatform, sin
  publicar). Backend Spring Boot con PostgreSQL. Sincronización offline-first.
- Idioma: español de España. Unidades métricas. Fechas y horas en formato español.
- Modo cocina con pantalla siempre encendida y botones de volumen para pasar de paso en Android.

## Capabilities and Constraints

- Receta: título, descripción, raciones, minutos de preparación y de cocción, dificultad (fácil, media, difícil),
  autor, fotos con pie, valoraciones de 1 a 5 estrellas con comentario, favoritos. Ingrediente: nombre, cantidad,
  unidad y nota. Paso: instrucción y temporizador opcional en minutos. **No hay categorías ni etiquetas.**
- Despensa (stock): cantidad, unidad, umbral de poco stock, caducidad y nota. Menú semanal por día y comida. Listas
  de la compra con artículos marcables. Notas familiares, que pueden ir ligadas a una receta y fijarse. Chat
  familiar y conversaciones privadas.
- Filtros actuales del recetario: búsqueda, dificultad y «Con mi stock».
- Los 17 identificadores de tema guardados (`PIZARRA`, `BOSQUE`…`CORAL_ABISAL`) son contrato persistido: no se renombran.
- Pendiente según la auditoría: crear o generar la lista de la compra, ingredientes dentro del modo cocina, registro
  desde el móvil, gesto Atrás en Android y navegación móvil de 5 destinos como máximo.

## Brand Commitments

- Nombre: Recetas Familiares. El logotipo actual (`recetas.png`) se considera provisional; el isotipo está abierto.
- Personalidad (`Interfaz.md` §2): cálida, no infantil; premium, no ostentosa; emocional, no recargada; familiar, no
  corporativa; moderna, no genérica. No debe parecer un ERP, una hoja de cálculo ni una utilidad técnica.
- Paleta (`CLAUDE.md`): tonos tierra, verdes suaves, amarillos cálidos, naranjas apetecibles, neutros crema o grafito
  según modo. El rojo solo para errores y acciones destructivas.
- Encargo del usuario para el rediseño (2026-12-17): agradable, visual, intuitiva y amigable, con animaciones,
  profundidad 3D y sombras; muy profesional pero no tan seria; novedosa y original, sin el aspecto genérico de las
  apps generadas por IA.
- Fuentes con licencia libre (SIL OFL) empaquetadas en las tres plataformas, sin red.

## Evidence on Hand

- Las recetas, fotos, notas y chats reales son de la familia: no se usan en maquetas ni se envían a servicios
  externos. Las maquetas llevan contenido de ejemplo inventado y marcado como tal.
- Auditoría de producto y UX con cinco direcciones de diseño: `docs/auditoria-2026-12-17/antigravity.md` §3.

## Product Principles

1. Cocinar primero: el modo cocina se lee a distancia, con manos ocupadas, sin perder el paso ni el temporizador.
2. Nada se pierde: borrar pide confirmación o permite deshacer; guardar no cierra antes de terminar.
3. Privado por diseño: ningún dato familiar sale de la familia sin consentimiento explícito.
4. Igual de fácil para un niño que para un abuelo.

## Accessibility & Inclusion

- Contraste WCAG AA como mínimo (4,5:1 texto, 3:1 bordes funcionales); áreas táctiles de 48 dp (44 pt en iOS).
- Tamaño de letra del sistema respetado; personas mayores con letra grande. *(inferido)*
- Movimiento reducido, hápticos y sonidos desactivables en las tres plataformas.
