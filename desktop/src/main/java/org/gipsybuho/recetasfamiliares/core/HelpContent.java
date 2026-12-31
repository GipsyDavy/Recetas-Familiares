package org.gipsybuho.recetasfamiliares.core;

import java.util.List;
import java.util.Map;

/**
 * Todo el texto de la ayuda, en un solo sitio y sin JavaFX, para poder probarlo.
 *
 * Dos capas: {@link #topic(String)} da la ayuda de la pantalla en la que estas,
 * que es la que resuelve en el momento, y {@link #sections()} el centro de
 * ayuda, que es el respaldo cuando la contextual no basta.
 *
 * Se escribe de tu, con frases cortas y sin jerga: lo lee la familia, no un
 * equipo tecnico. No se documenta lo obvio.
 */
public final class HelpContent {

    /** Un tema contextual: se abre con el boton Ayuda o con F1. */
    public record Topic(String title, List<String> tips) {}

    /** Una seccion del centro de ayuda. */
    public record Section(String title, List<String> blocks) {}

    private HelpContent() {}

    private static final Topic GENERAL = new Topic("Ayuda", List.of(
            "El menú lateral tiene cinco apartados: Recetas, Planificar, Despensa, Familia y Perfil.",
            "Busca en todo a la vez con Ctrl+F.",
            "Pulsa F1 en cualquier pantalla para ver los consejos de esa vista.",
            "En Perfil > Ayuda están todos los temas."));

    private static final Map<String, Topic> TOPICS = Map.ofEntries(
        Map.entry("recipes", new Topic("Recetas", List.of(
            "Crea una receta con el botón «+»: título, raciones, tiempos, ingredientes y pasos.",
            "Los ingredientes y los pasos se añaden de uno en uno; puedes reordenarlos arrastrando.",
            "A cada paso puedes ponerle un temporizador en minutos, y el modo cocina lo usará.",
            "«Cocinar» abre el modo cocina a pantalla completa, pensado para seguirla con las manos ocupadas.",
            "Cambia las raciones y las cantidades se recalculan. Junto a cada ingrediente ves si hay en casa, y «+ Lista» apunta lo que falta.",
            "Marca un ingrediente cuando lo tengas preparado: se tacha hasta que cierres la receta.",
            "El corazón guarda tus favoritas. En «···» están las fotos, copiar a otra familia, el PDF y eliminar.",
            "«Hoy» vuelve a la pizarra con el menú del día y lo que hay que gastar pronto.",
            "Busca en todo a la vez con Ctrl+F: recetas, notas y despensa."))),

        Map.entry("stock", new Topic("Despensa", List.of(
            "Apunta lo que tienes en casa con su cantidad, su unidad y su fecha de caducidad.",
            "Pulsa un producto para ver su ficha. El lápiz lo cambia y «···» lo quita.",
            "La pizarra «Que no se pierda» reúne lo que caduca pronto y lo que se acaba. «Avisos» vuelve a ella.",
            "Pon en «Avisar cuando quede» el mínimo que quieres tener: al llegar a él sale «Queda poco».",
            "Lo que tienes en la despensa aparece como sugerencia al escribir la lista de la compra."))),

        Map.entry("menu", new Topic("Menú semanal", List.of(
            "Pulsa un hueco (la raya discontinua) y elige la receta: puedes buscarla por su nombre.",
            "Pulsa un plato para abrir su receta, añadir otro a la misma comida o quitarlo del menú.",
            "«Mes» enseña el mes entero; pulsa un día para ir a su semana.",
            "«Generar lista de la compra» junta los ingredientes de las recetas de esa semana. Lo ve quien administra la familia.",
            "Lo que planifiques lo ve toda la familia en cuanto se sincroniza."))),

        Map.entry("shopping", new Topic("Lista de la compra", List.of(
            "Crea una lista con «+» y escribe lo que necesites. Con el lápiz añades cantidad, unidad y observaciones.",
            "En «···» puedes cambiar el nombre de la lista, guardarla en un archivo o borrarla.",
            "Al escribir te sugiere productos de listas anteriores, de la despensa y de las recetas. «Habituales» reúne los de siempre.",
            "Marca lo que ya has cogido; los demás lo ven al momento y no lo compran dos veces.",
            "En el ordenador necesita conexión: si se corta, te avisa y lo escrito se queda en el campo.",
            "La lista es de la familia, no tuya: cualquiera puede añadir y marcar."))),

        Map.entry("notes", new Topic("Notas familiares", List.of(
            "Para lo que no cabe en una receta: trucos, recuerdos, la letra de la abuela.",
            "Elige una nota y escribe directamente en la hoja. Se guarda con Guardar o Ctrl+S, y si te vas sin hacerlo te pregunta.",
            "Fija las que quieras tener a mano: se quedan escritas en la pizarra de la pantalla.",
            "Las notas se sincronizan entre todos los dispositivos de la familia.",
            "Búscalas con Ctrl+F junto con el resto de contenidos.",
            "No son privadas: las ve toda tu familia. Para algo entre dos personas, usa un chat privado."))),

        Map.entry("chat", new Topic("Chat familiar", List.of(
            "Conversación de toda la familia, para lo del día a día: qué falta, quién cocina.",
            "Los mensajes llegan al momento; si pierdes la conexión, se ponen al día al volver.",
            "El número junto a «Familia» suma los mensajes sin leer de este chat y de los privados.",
            "Para hablar con una sola persona, usa los chats privados."))),

        Map.entry("conversations", new Topic("Chats privados", List.of(
            "Conversaciones de dos, separadas del chat de la familia.",
            "Nadie más de la familia ve lo que escribís aquí.",
            "El número en la lista dice cuántos mensajes nuevos hay en cada conversación.",
            "Puedes empezar una conversación desde la ficha de cualquier miembro."))),

        Map.entry("members", new Topic("Miembros", List.of(
            "Aquí ves quién está en tu familia y qué puede hacer cada uno.",
            "Hay tres papeles: propietario, administrador y miembro. El propietario no se puede cambiar.",
            "Para invitar a alguien, el propietario o un administrador crea su cuenta con su correo y una contraseña, y se la entrega en persona.",
            "Un administrador puede cambiar papeles y sacar a alguien de la familia. Un miembro, no.",
            "Todo lo de la familia (recetas, despensa, menús, notas) solo lo ven sus miembros."))),

        Map.entry("settings", new Topic("Perfil", List.of(
            "Aquí están tu cuenta, los ajustes, la ayuda y «Cerrar sesión».",
            "Apariencia: tema de color, modo claro u oscuro, tipografía, movimiento reducido y sonidos.",
            "Los sonidos tienen tres niveles: silencio, solo los importantes, o todos.",
            "En «Acerca de» ves tu versión y puedes buscar actualizaciones.",
            "Ctrl + coma lo abre desde cualquier pantalla."))),

        Map.entry("profile", new Topic("Tu cuenta", List.of(
            "Cambia tu foto y tu nombre: los ve toda la familia.",
            "Desde aquí verificas tu correo, que es lo que te permite recuperar la contraseña si la olvidas.",
            "Si estás en más de una familia, pulsa su nombre, arriba en el menú, para cambiar.",
            "«Eliminar cuenta» borra tus datos y no tiene vuelta atrás. Salir de una familia no borra nada tuyo.")))
    );

    private static final List<Section> SECTIONS = List.of(
        new Section("Primeros pasos", List.of(
            "Recetas Familiares guarda las recetas de tu familia en un sitio común, y las mantiene iguales en el ordenador y en el móvil.",
            "Todo gira alrededor de una familia: es el grupo con el que compartes recetas, despensa, menús y notas. Puedes pertenecer a más de una.",
            "Para entrar necesitas un correo y una contraseña. Si no tienes cuenta, te la crea el propietario de la familia y te da los datos.",
            "La primera vez verás una guía de bienvenida. Puedes volver a verla cuando quieras desde Perfil > Acerca de.",
            "La tecla F1 te explica siempre la pantalla en la que estés. En Perfil > Ayuda están todos los temas.")),

        new Section("Recetas", List.of(
            "Una receta tiene título, descripción, raciones, tiempo de preparación, tiempo de cocción y dificultad. Solo el título es obligatorio.",
            "Los ingredientes se añaden con cantidad y unidad. Los pasos, en orden; puedes reordenarlos arrastrándolos.",
            "A un paso puedes ponerle minutos de temporizador: el modo cocina lo usará automáticamente cuando llegues a él.",
            "Puedes añadir fotos a una receta. Se comprimen antes de subirlas para no gastar datos.",
            "El corazón marca favoritas. La etiqueta «Favoritas» enseña solo esas.",
            "Al cambiar las raciones se recalculan las cantidades; la receta guardada no cambia.",
            "«5 de 7 en casa» compara los ingredientes con la despensa. «+ Lista» apunta en la compra lo que falta o queda poco.",
            "En «Más acciones» (···) puedes añadir fotos, copiar o exportar el texto, sacar un PDF para imprimir y eliminar la receta.",
            "Si perteneces a varias familias, puedes copiar una receta de una a otra sin volver a escribirla.")),

        new Section("Modo cocina", List.of(
            "Se abre con «Cocinar» desde una receta. Ocupa toda la pantalla, y en el móvil la mantiene encendida mientras cocinas.",
            "Muestra un paso cada vez, con letra grande para leerlo de lejos.",
            "En el ordenador: flecha derecha para avanzar, flecha izquierda para volver, barra espaciadora para el temporizador, flechas arriba y abajo si un paso no cabe entero, y Esc para salir.",
            "En «Ingredientes» los tienes sin salir del paso, con las raciones elegidas. Lo que taches ahí queda tachado en la receta.",
            "En el móvil: desliza a izquierda o derecha para cambiar de paso.",
            "Si el paso tiene temporizador, aparece listo para arrancar. Al terminar suena y vibra, si lo tienes activado.",
            "Los sonidos de cocina están dentro del nivel «solo los importantes»: se cocina sin mirar la pantalla y conviene oírlos.")),

        new Section("Despensa", List.of(
            "La despensa es la lista de lo que hay en casa, con cantidad, unidad y caducidad.",
            "Lo que caduca en los próximos tres días sale en la pizarra «Hoy» y en «Que no se pierda», y te avisa con una notificación al sincronizar.",
            "El mínimo marca cuándo consideras que algo se está acabando. Al llegar a él, el producto sale con «Queda poco».",
            "La despensa es de la familia: si alguien gasta el último litro de leche y lo apunta, lo ves tú también.")),

        new Section("Menú semanal", List.of(
            "Planifica qué se come cada día asignando recetas a las comidas de la semana.",
            "Una comida puede llevar varios platos. Para cambiar uno, quítalo y añade el nuevo; la receta no se borra.",
            "El menú es compartido: lo que planifiques lo ve toda la familia.",
            "Con «Generar lista de la compra», quien administra la familia junta los ingredientes de las recetas de esa semana en una lista. Se suman los que se repiten con la misma unidad.")),

        new Section("Lista de la compra", List.of(
            "Crea una lista con «Nueva lista» y escribe lo que necesites. Cantidad, unidad y observaciones son opcionales.",
            "Al escribir, la app te sugiere productos de tus listas anteriores, de la despensa y de las recetas. «Habituales» reúne los que más compras.",
            "Marcar un producto como comprado lo tacha para todos, así dos personas no compran lo mismo.",
            "En el ordenador hace falta conexión para guardar; en el móvil funciona también sin cobertura y se sube al volver.",
            "La lista no se borra sola: se limpia cuando tú quieras.")),

        new Section("Notas y chat", List.of(
            "Las notas familiares son para lo que no es una receta: trucos, recuerdos, cantidades de la abuela. Las fijadas se ven en la pizarra.",
            "El chat familiar es la conversación de todo el grupo, en tiempo real.",
            "Los chats privados son conversaciones de dos personas. El resto de la familia no las ve.",
            "Los mensajes llegan al instante mientras haya conexión. Si se corta, se ponen al día al volver.",
            "Las notas las ve toda la familia. Si algo es entre dos personas, va en un chat privado.")),

        new Section("Tu familia", List.of(
            "Una familia es el grupo con el que compartes todo. Los datos de una familia no los ve nadie de fuera.",
            "Hay tres papeles. El propietario creó la familia y no se le puede quitar el puesto. El administrador puede invitar, cambiar papeles y sacar a alguien. El miembro usa la aplicación con normalidad.",
            "Para dar de alta a alguien, un administrador crea su cuenta con su correo, su nombre y una contraseña, y se la entrega en persona.",
            "Puedes pertenecer a varias familias y cambiar de una a otra: en el ordenador, pulsando el nombre de la familia en el menú; en el móvil, desde Perfil.",
            "Salir de una familia no borra tu cuenta ni tus datos personales, pero pierdes el acceso a lo de esa familia.")),

        new Section("Cuenta y privacidad", List.of(
            "Si olvidas la contraseña, pulsa «¿Has olvidado tu contraseña?» y te llega un correo con un código.",
            "El código es largo: cópialo entero del correo y pégalo en la aplicación, en «Ya tengo el código». Caduca a los pocos minutos.",
            "Verificar tu correo es lo que hace posible esa recuperación. Merece la pena hacerlo el primer día.",
            "«Cerrar sesión» te saca de este equipo y borra los datos guardados aquí; tus recetas siguen en el servidor.",
            "«Eliminar cuenta» borra tu usuario y no tiene vuelta atrás. Te la pide confirmando la contraseña.",
            "Tus datos familiares solo viajan entre tus dispositivos y el servidor de tu familia.")),

        new Section("Sincronización y sin conexión", List.of(
            "La aplicación guarda una copia local para que puedas consultar recetas y despensa sin conexión.",
            "Al recuperar la conexión, los cambios suben y bajan solos. En el ordenador, la última línea del menú dice cuándo fue la última vez; púlsala para hacerlo ya.",
            "Si dos personas cambian lo mismo a la vez, gana el último cambio guardado.",
            "Borrar algo no lo elimina del todo de inmediato: se marca como borrado para que desaparezca también en los demás dispositivos.")),

        new Section("Apariencia, sonido y accesibilidad", List.of(
            "Hay diecisiete temas de color y modo claro, oscuro o el del sistema.",
            "Puedes cambiar la tipografía y su tamaño si te cuesta leer la pantalla desde lejos.",
            "«Reducir movimiento» quita las animaciones. Útil si marean o si el equipo va justo.",
            "El sonido tiene tres niveles: silencio, solo los importantes (guardado, error, borrado, avisos, temporizador y pasos de cocina) o todos, que añade la navegación.",
            "En el móvil, los hápticos dan respuesta táctil en las acciones importantes y se pueden desactivar.")),

        new Section("Actualizaciones", List.of(
            "Cuando hay una versión nueva, la aplicación te avisa al arrancar con el enlace de descarga. No descarga ni instala nada por su cuenta.",
            "También puedes comprobarlo cuando quieras: en el ordenador, Perfil > Acerca de > «Buscar actualizaciones»; en el móvil, Perfil > «Buscar actualizaciones».",
            "No hay que desinstalar nada: la versión nueva se instala encima y conserva tus datos y tu sesión.",
            "En Windows, el aviso azul de SmartScreen es normal: el instalador no está firmado. Pulsa «Más información» y luego «Ejecutar de todos modos».",
            "En Android, la primera vez el sistema te pedirá permiso para instalar desde esa fuente.")),

        new Section("Problemas frecuentes", List.of(
            "«No se pudo conectar con el servidor»: revisa tu conexión. La aplicación sigue funcionando con lo que tenga guardado; al volver la red, se sincroniza sola.",
            "Te ha sacado a la pantalla de entrar: tu sesión ha caducado. Vuelve a entrar con tu correo y contraseña.",
            "No llega el correo de recuperación: mira la carpeta de correo no deseado y comprueba que escribiste bien tu dirección.",
            "El código de recuperación no funciona: caduca a los pocos minutos y es de un solo uso. Pide otro y cópialo entero.",
            "No ves un cambio que hizo otra persona: sincroniza. En el ordenador, pulsa la última línea del menú.",
            "La aplicación dice que estás al día pero sabes que hay versión nueva: el aviso lo da el servidor; espera un momento y vuelve a comprobarlo.",
            "Sale un aviso de Windows al instalar: es SmartScreen porque el instalador no está firmado. Ver la sección de Actualizaciones."))
    );

    /** Ayuda de una pantalla concreta, o null si no la tiene. */
    public static Topic topic(String viewKey) {
        return TOPICS.get(viewKey);
    }

    /** Como {@link #topic(String)} pero nunca devuelve null. */
    public static Topic topicOrGeneral(String viewKey) {
        return TOPICS.getOrDefault(viewKey, GENERAL);
    }

    /** Las secciones del centro de ayuda, en orden de lectura. */
    public static List<Section> sections() {
        return SECTIONS;
    }
}
