# AFK Bot

Mod Fabric **solo de cliente** para Minecraft **26.3**. Requiere Java 25, Fabric Loader 0.20.1 y Fabric API `0.169.0+26.3`. El servidor no instala el mod.

## Windows

```bat
gradlew.bat build
gradlew.bat runClient
```

El archivo para instalar queda en `build/libs/afkbot-0.1.2.jar`. Instálalo junto con Fabric API en la carpeta `mods` del cliente.

Dentro de un mundo, pulsa **M + N** en cualquier orden para abrir el menú. Puedes cambiar ambas teclas desde Controles, categoría AFK Bot. Al abrir el menú, el bot se pausa y libera las teclas. El botón **Iniciar** inicia el perfil seleccionado; **Detener** lo para.

El mod usa las asignaciones de movimiento, ataque, uso, agacharse y salto de Minecraft. Si la tecla derecha está asignada a **X**, el bot usará **X**; no hace falta cambiarla en el mod.

Cada perfil guarda sus propios ajustes de acciones, movimiento, saltos y apagado. Las protecciones de vida, durabilidad, desconexión, dimensión y desvío están activadas por defecto. Si desactivas «Detener al desconectar», el bot se pausa y debes iniciarlo de nuevo manualmente después de reconectar. La configuración se guarda en `config/afkbot.json`; un JSON dañado se reemplaza en memoria por valores seguros y se informa en el log.

Mientras funciona, el mod desactiva temporalmente la pausa al perder foco y la restaura al pausar o detener. Los clics se entregan al `KeyMapping` del juego, por lo que no requieren capturar el ratón. Las acciones se programan en ticks del cliente.

El recuadro de estado de la esquina superior izquierda se puede ocultar en la pestaña Extra con «Mostrar recuadro». Los avisos de detención siguen apareciendo.

«Comer automáticamente» está apagado por defecto. En la pestaña Comida eliges la ranura de la barra rápida donde llevas la comida (de 1 a 9, por defecto la 7) y con cuántos muslos de hambre debe comer. El bot deja de moverse y atacar, cambia a esa ranura, come y vuelve al objeto que tenía. Si la ranura no tiene comida, lo indica en el recuadro y sigue con el perfil.

«Reaparecer y volver» está apagado por defecto. Si lo activas antes de Iniciar, el bot queda preparado para esperar la pantalla de muerte aunque se haya detenido por vida baja. Tras unos segundos solicita reaparecer, espera al mundo y envía `/back` una vez. Solo continúa si la teletransportación lo deja en la dimensión y dentro del desvío permitido; luego camina al punto inicial, recupera la vista y reanuda. Detener manualmente cancela la recuperación. Si abriste el menú y no volviste a pulsar Iniciar, puede reaparecer y volver, pero permanece detenido. Si falla un paso o mueres durante los dos minutos posteriores a una recuperación, permanece detenido.

«Maniobras anti-AFK» está apagado por defecto. En la pestaña Extra puedes activarlo y editar el intervalo aleatorio, inicialmente de 40 a 120 segundos. El bot interrumpe el perfil para combinar de 2 a 4 acciones breves y variables de vista, salto, agacharse, pasos y quietud; siempre incluye al menos un giro de cámara. Durante la maniobra no ataca ni usa objetos. Vuelve con las teclas asignadas en Minecraft al punto inicial, con tolerancia de 0,15 bloques, recupera la vista guardada y reanuda el perfil. Si no vuelve en cinco segundos o supera el desvío permitido, se detiene. Con esta opción activa, también varía hasta un 20 % el intervalo entre clics.
