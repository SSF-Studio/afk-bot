# AFK Bot

Mod Fabric **solo de cliente** para Minecraft **1.21.1 a 26.4.1** (un archivo por versión). Requiere Fabric Loader 0.19.5 o superior y Fabric API; Java 21 hasta 1.21.11 y Java 25 desde 26.1. El servidor no instala el mod.

## Windows

```bat
gradlew.bat build
gradlew.bat runClient
```

El archivo para instalar queda en `build/libs/afkbot-0.4.0.jar` (versión 26.3). Para otra versión: `gradlew.bat -p versions/<version> build`, que deja `afkbot-<version>-0.4.0.jar` en `versions/<version>/build/libs`. Las versiones 26.4 y 26.4.1 necesitan Gradle 9.9 o superior (el wrapper del proyecto es 9.6). Instálalo junto con Fabric API en la carpeta `mods` del cliente.

Dentro de un mundo, pulsa **M + N** en cualquier orden para abrir el menú. Puedes cambiar ambas teclas desde Controles, categoría AFK Bot. Al abrir el menú, el bot se pausa y libera las teclas. El botón **Iniciar** inicia el perfil seleccionado; **Detener** lo para. Si tienes Mod Menu instalado (opcional), el botón **Configurar** de AFK Bot abre el mismo menú.

El mod usa las asignaciones de movimiento, ataque, uso, agacharse y salto de Minecraft. Si la tecla derecha está asignada a **X**, el bot usará **X**; no hace falta cambiarla en el mod.

El selector de perfil es una lista desplegable: púlsalo para ver todos los perfiles y elige uno (con la lista abierta también sirven las flechas e Intro, y la rueda del ratón la desplaza si no caben todos). Con el botón **Editar** puedes renombrar, crear, duplicar y borrar perfiles. Cada perfil guarda sus propios ajustes de acciones, movimiento, saltos y apagado; las demás pestañas, «Desvío máximo» y «Mostrar recuadro» valen para todos. Las protecciones de vida, durabilidad, desconexión, dimensión y desvío están activadas por defecto. Si desactivas «Detener al desconectar», el bot se pausa y debes iniciarlo de nuevo manualmente después de reconectar, salvo que «Reingresar automáticamente» esté activado. La configuración se guarda en `config/afkbot.json`; un JSON dañado se reemplaza en memoria por valores seguros y se informa en el log.

Mientras funciona, el mod desactiva temporalmente la pausa al perder foco y la restaura al pausar o detener; con «Reaparecer y volver» activado, al pulsar Detener o al terminar la recuperación. Los clics se entregan al `KeyMapping` del juego, por lo que no requieren capturar el ratón. Las acciones se programan en ticks del cliente.

El recorrido en cuadrado del perfil Oro / quieto se aleja hasta 1,4 bloques del punto inicial. Con el efecto Velocidad o con pasos de más de 0,25 s puede superar el «Desvío máximo» de 1,5 y el bot se detiene: en esos casos, sube ese valor.

El recuadro de estado de la esquina superior izquierda se puede ocultar en la pestaña Extra con «Mostrar recuadro». Los avisos de detención siguen apareciendo.

«Comer automáticamente» está apagado por defecto. En la pestaña Objetos eliges la ranura de la barra rápida donde llevas la comida (de 1 a 9, por defecto la 7) y con cuántos muslos de hambre debe comer. El bot deja de moverse y atacar, cambia a esa ranura, come y vuelve al objeto que tenía. Si la ranura no tiene comida, lo indica en el recuadro y sigue con el perfil.

«Reparar con Mending» está apagado por defecto, en la pestaña Objetos. Busca objetos dañados con Mending en la barra rápida y en el resto del inventario, sin contar el que tienes en la mano ni, si «Comer automáticamente» está activado, la ranura de la comida, y los pasa uno por uno a la mano secundaria (los de la barra con la tecla de intercambio del juego, los del inventario con un intercambio de ranuras). Cuando uno queda reparado, vuelve a su ranura original y entra el siguiente. Lo que hubiera en la mano secundaria regresa al terminar. Solo repara mientras el personaje recoge experiencia.

«Reingresar automáticamente» está apagado por defecto, en la pestaña Reingreso. Si el servidor te saca después de pulsar Iniciar, aunque una protección ya haya detenido el bot, espera los segundos configurados y vuelve a entrar a la IP indicada, sea cual sea el motivo (expulsión, caída del servidor o de tu internet), hasta agotar los intentos. Diez segundos después de entrar activa el perfil seleccionado. Con «Activar solo en el mismo sitio» solo lo hace si reapareces junto al punto guardado. Detener, abrir el menú, el apagado automático o salir tú del servidor lo cancelan. El juego debe seguir abierto y el computador no puede suspenderse.

«Reaparecer y volver» está apagado por defecto. Si lo activas antes de Iniciar, el bot queda preparado para esperar la pantalla de muerte aunque se haya detenido por vida baja. Tras unos segundos solicita reaparecer, espera al mundo y envía `/back` una vez. Solo continúa si la teletransportación lo deja en la dimensión y dentro del desvío permitido; luego camina al punto inicial, recupera la vista y reanuda. Detener manualmente cancela la recuperación. Si abriste el menú y no volviste a pulsar Iniciar, puede reaparecer y volver, pero permanece detenido. Si falla un paso o mueres durante los dos minutos posteriores a una recuperación, permanece detenido.

«Maniobras anti-AFK» está apagado por defecto. En la pestaña Anti-AFK puedes activarlo y editar el intervalo aleatorio, inicialmente de 40 a 120 segundos. El bot interrumpe el perfil para combinar de 2 a 4 acciones breves y variables de vista, salto, pasos y quietud. «Mover la cámara», «Mover el personaje», «Saltar» y «Agacharse» se activan por separado; con la cámara activa siempre hay al menos un giro. «Agacharse» viene apagado, porque algunos plugins ponen a gatear al personaje. Durante la maniobra no ataca ni usa objetos. Si movió al personaje, vuelve con las teclas asignadas en Minecraft al punto inicial, con tolerancia de 0,15 bloques; si movió la cámara, recupera la vista guardada. Después reanuda el perfil. Si no vuelve en cinco segundos o supera el desvío permitido, se detiene. Con esta opción activa, también varía hasta un 20 % el intervalo entre clics.

La pestaña Alertas avisa cuando el bot se detiene por cualquier motivo que no sea pulsar Detener. «Sonido al detenerse» está activado por defecto y toca tres notas. «Webhook de Discord» está apagado por defecto: si pegas la URL de tu propio webhook (solo se aceptan direcciones de Discord, como `https://discord.com/api/webhooks/...`), el mod envía un mensaje con el motivo, el perfil, el tiempo activo y la vida. El botón **Probar** envía un mensaje de prueba. Con «Resumen de sesión» (activado por defecto) el mensaje de detención añade cuántas veces comió, reparó un objeto e hizo una maniobra anti-AFK. Hay un mínimo de 15 segundos entre mensajes del mismo tipo (detención, aviso o chat), no se reintenta y el mensaje de detención no incluye la IP del servidor ni tu nombre. La URL se guarda en texto plano en `config/afkbot.json`: no compartas ese archivo. También avisa si el reingreso agota todos los intentos.

«Aviso por mención» está apagado por defecto, en la pestaña Alertas. Mientras el bot está activo, si alguien escribe tu nombre en el chat o te envía un `/msg`, muestra un aviso, suena si el sonido está activado y, si el webhook está activado, envía el texto de ese mensaje a tu canal de Discord. Los avisos de chat tienen un intervalo mínimo de 15 segundos. El bot no se detiene ni escribe en el chat. Como muchos servidores usan su propio formato para los mensajes privados, «Palabras a vigilar» admite textos separados por comas (por defecto `-> me`).

«Aviso de inventario» está apagado por defecto, en la pestaña Objetos. Avisa una vez cuando quedan tantos huecos libres como indiques (3 por defecto, contando las 36 casillas del inventario) y lo vuelve a hacer si liberas espacio y se llena de nuevo. «Parar si se llena» detiene el bot al llegar a ese número.

«Parar si hay jugadores cerca» está apagado por defecto, en la pestaña Alertas. Si otro jugador de la lista de jugadores del servidor se acerca a menos de la distancia indicada (16 bloques por defecto) durante un cuarto de segundo, el bot se detiene y suelta las teclas, o se desconecta del servidor si activas «Desconectarse en su lugar»; en ese caso cancela el reingreso y la recuperación. «Jugadores ignorados» admite nombres separados por comas, para amigos o cuentas propias. Los espectadores y los personajes que no aparecen en la lista de jugadores se ignoran.

En Editar perfiles, **Copiar perfil al portapapeles** deja el perfil seleccionado como una línea de texto que empieza por `AFKBOT1:` y **Importar perfil del portapapeles** crea un perfil nuevo a partir de ese texto. Solo se importan los ajustes del perfil (acciones, movimiento, saltos y apagado); los valores fuera de rango se sustituyen por los de fábrica y el texto no puede cambiar el webhook ni ninguna otra opción general.

Todos los textos del mod siguen el idioma del juego: español (varias regiones), inglés, portugués, francés, alemán, italiano, ruso, chino simplificado, japonés, coreano, polaco y turco. Cualquier otro idioma usa inglés.
