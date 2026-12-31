package org.gipsybuho.recetasfamiliares.core

/**
 * Todo el texto de la ayuda de Android, en un solo sitio y sin Compose, para
 * poder probarlo. Se abre desde Perfil, en «Centro de ayuda».
 *
 * Espejo del de Desktop en contenido, no en literalidad: aqui no hay menu
 * lateral, ni F1, ni Ctrl+F, y los gestos sustituyen a los atajos de teclado.
 *
 * Se escribe de tu, con frases cortas y sin jerga: lo lee la familia.
 */
object HelpContent {

    /** Una seccion del centro de ayuda. */
    data class Section(val emoji: String, val title: String, val blocks: List<String>)

    private val SECTIONS = listOf(
        Section("🚀", "Primeros pasos", listOf(
            "Recetas Familiares guarda las recetas de tu familia en un sitio común, y las mantiene iguales en el móvil y en el ordenador.",
            "Todo gira alrededor de una familia: es el grupo con el que compartes recetas, despensa, menús y notas. Puedes pertenecer a más de una.",
            "Para entrar necesitas un correo y una contraseña. Si no tienes cuenta, te la crea el propietario de la familia y te da los datos.",
            "Abajo están los cinco apartados. Recetas: la pizarra de hoy y el recetario. Planificar: el menú de la semana y la compra. Despensa: lo que hay en casa. Familia: los chats y las notas. Perfil: tus datos, los miembros y los ajustes.",
            "La ayuda está siempre en Perfil, en «Centro de ayuda»."
        )),

        Section("📖", "Recetas", listOf(
            "Una receta tiene título, descripción, raciones, tiempos y dificultad. Solo el título es obligatorio.",
            "Los ingredientes se añaden con cantidad y unidad; los pasos, en orden.",
            "A un paso puedes ponerle minutos de temporizador: el modo cocina lo usará cuando llegues a él.",
            "Puedes añadir fotos. Se comprimen antes de subirlas para no gastar datos.",
            "El corazón marca favoritas. Sirve para tenerlas a mano, no las cambia de sitio.",
            "Las etiquetas de cartón filtran: puedes combinar varias, como «Fácil» y «Con lo que hay en casa».",
            "En una receta, cambia las raciones y las cantidades se recalculan. Toca un ingrediente para tacharlo; si administras la familia, lo que falta en la despensa se añade a la compra con «+ Lista»."
        )),

        Section("👨‍🍳", "Modo cocina", listOf(
            "Se abre con «Cocinar» desde una receta. Ocupa toda la pantalla y la mantiene encendida mientras cocinas.",
            "Muestra un paso cada vez, con letra grande para leerlo de lejos.",
            "Desliza a izquierda o derecha para cambiar de paso.",
            "Si el paso tiene temporizador, aparece listo para arrancar. Al terminar vibra y suena, si lo tienes activado.",
            "Los sonidos de cocina están dentro del nivel «solo los importantes»: se cocina sin mirar la pantalla y conviene oírlos."
        )),

        Section("🧂", "Despensa", listOf(
            "La despensa es la lista de lo que hay en casa, con cantidad, unidad y caducidad.",
            "Lo que está a punto de caducar se señala para que lo gastes a tiempo.",
            "En «Más opciones», «Avisar cuando queden» marca a partir de qué cantidad algo se está acabando.",
            "La despensa es de la familia: si alguien gasta lo último y lo apunta, lo ves tú también."
        )),

        Section("📅", "Menú semanal", listOf(
            "Está en Planificar. Toca un hueco de la pizarra y elige la receta.",
            "La flecha de cada día despliega el desayuno y la merienda. Si está más clara, hay algo dentro.",
            "Toca un plato para ver su receta, añadir otro a la misma comida o quitarlo.",
            "El menú es compartido: lo que planifiques lo ve toda la familia.",
            "Con «Generar lista de la compra», quien administra la familia junta los ingredientes de las recetas de esa semana en una lista. Se suman los que se repiten con la misma unidad."
        )),

        Section("🛒", "Lista de la compra", listOf(
            "Está en Planificar, en «Compra». Crea una lista con «+ Lista» y escribe lo que necesites. Cantidad, unidad y observaciones son opcionales.",
            "Al escribir, la app te sugiere productos de tus listas anteriores, de la despensa y de las recetas. «Habituales» reúne los que más compras.",
            "Marcar un artículo como comprado lo tacha para todos, así dos personas no compran lo mismo.",
            "Funciona sin cobertura: lo que apuntes en la tienda se sube en cuanto vuelva la conexión.",
            "La lista no se borra sola: se limpia cuando tú quieras."
        )),

        Section("📝", "Notas y chat", listOf(
            "Todo está en Familia.",
            "Las notas familiares son para lo que no es una receta: trucos, recuerdos, cantidades de la abuela.",
            "El chat familiar es la conversación de todo el grupo, en tiempo real.",
            "Los chats privados son de dos personas. El resto de la familia no los ve.",
            "Si se corta la cobertura, los mensajes se ponen al día al volver.",
            "Las notas las ve toda la familia. Si algo es entre dos personas, va en un chat privado."
        )),

        Section("👨‍👩‍👧", "Tu familia", listOf(
            "Una familia es el grupo con el que compartes todo. Sus datos no los ve nadie de fuera.",
            "Hay tres papeles. El propietario creó la familia y no se le puede quitar el puesto. El administrador puede invitar, cambiar papeles y sacar a alguien. El miembro usa la aplicación con normalidad.",
            "Para dar de alta a alguien, un administrador crea su cuenta con su correo, su nombre y una contraseña, y se la entrega en persona.",
            "Puedes pertenecer a varias familias y cambiar de una a otra desde Perfil.",
            "Salir de una familia no borra tu cuenta, pero pierdes el acceso a lo de esa familia."
        )),

        Section("🔐", "Cuenta y privacidad", listOf(
            "Si olvidas la contraseña, pulsa «¿Has olvidado tu contraseña?» y te llega un correo con un código.",
            "El código es largo: cópialo entero del correo y pégalo en «Ya tengo el código». Caduca a los pocos minutos.",
            "Verificar tu correo es lo que hace posible esa recuperación. Merece la pena hacerlo el primer día.",
            "«Cerrar sesión» te saca de este móvil y borra los datos guardados aquí; tus recetas siguen en el servidor.",
            "«Eliminar cuenta» borra tu usuario y no tiene vuelta atrás. Te la pide confirmando la contraseña."
        )),

        Section("🔄", "Sincronización y sin conexión", listOf(
            "La aplicación guarda una copia en el móvil para que puedas consultar recetas y despensa sin cobertura.",
            "Al recuperar la conexión, los cambios suben y bajan solos. También puedes forzarlo deslizando hacia abajo.",
            "Si dos personas cambian lo mismo a la vez, gana el último cambio guardado.",
            "Borrar algo no lo elimina del todo de inmediato: se marca como borrado para que desaparezca también en los demás dispositivos."
        )),

        Section("🎨", "Apariencia, sonido y accesibilidad", listOf(
            "En Perfil, «Tema, sonido y hápticos»: ahí eliges tema de color y modo claro, oscuro o el del sistema.",
            "Los hápticos dan respuesta táctil en las acciones importantes y se pueden desactivar.",
            "El sonido tiene tres niveles: silencio, solo los importantes (guardado, error, borrado, avisos, temporizador y pasos de cocina) o todos, que añade la navegación.",
            "La aplicación respeta el tamaño de letra del sistema."
        )),

        Section("⬆", "Actualizaciones", listOf(
            "Cuando hay una versión nueva, la aplicación te avisa al arrancar con el enlace de descarga. No descarga ni instala nada por su cuenta.",
            "También puedes comprobarlo cuando quieras desde Perfil, en «Buscar actualizaciones».",
            "No hay que desinstalar nada: la versión nueva se instala encima y conserva tus datos y tu sesión.",
            "La primera vez, Android te pedirá permiso para instalar desde esa fuente. Es normal: la aplicación no está en Google Play."
        )),

        Section("🩹", "Problemas frecuentes", listOf(
            "«No se pudo conectar con el servidor»: revisa tu conexión. La aplicación sigue funcionando con lo que tenga guardado y se sincroniza al volver la red.",
            "Te ha sacado a la pantalla de entrar: tu sesión ha caducado. Vuelve a entrar con tu correo y contraseña.",
            "No llega el correo de recuperación: mira la carpeta de correo no deseado y comprueba que escribiste bien tu dirección.",
            "El código de recuperación no funciona: caduca a los pocos minutos y es de un solo uso. Pide otro y cópialo entero.",
            "No ves un cambio que hizo otra persona: desliza hacia abajo para sincronizar.",
            "No se instala la versión nueva: comprueba que no estás intentando instalar una más antigua que la que tienes."
        ))
    )

    /** Las secciones del centro de ayuda, en orden de lectura. */
    fun sections(): List<Section> = SECTIONS
}
