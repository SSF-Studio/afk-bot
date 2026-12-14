# AGENTS.md — AFK Bot (mod de Minecraft)

Tu rol: **implementar** el mod. Claude revisa (ver `CLAUDE.md`). Este archivo es la especificación.

## Antes de escribir código

1. Versión objetivo: **Minecraft 26.3** (la del servidor). No la cambies sin preguntar.
2. Stack: Java, **Fabric**, mod **solo de cliente** (el servidor no instala nada).
   - Java 25, Loom 1.17, Gradle 9.6.0, Fabric Loader 0.19.5 o una estable más reciente.
   - Fabric API: la versión con sufijo `+26.3`.
3. Verifica los nombres de clases y métodos contra las fuentes de esa versión. No los escribas de memoria.

## Objetivo

Automatizar acciones dentro de la sesión del propio jugador para que las granjas sigan activas y no lo expulsen por inactividad (límite del servidor: 10 minutos). Plataforma: Windows.

## Controles

- **M + N a la vez** abre el menú. Debe funcionar en cualquier orden y abrirlo una sola vez por pulsación.
- Abrir el menú pausa el bot y suelta todas las teclas.
- El menú tiene: selector de perfil, opciones con interruptor, campos numéricos, botones Iniciar y Detener.
- Un indicador pequeño en pantalla muestra perfil activo y tiempo transcurrido.

## REGLA CRÍTICA: teclas

Santiago **no usa la D** (está dañada). Se mueve a la derecha con la **X**.

- Nunca fijes códigos de tecla para moverse, atacar o usar.
- Usa los `KeyMapping` del juego (adelante, atrás, izquierda, derecha, atacar, usar, agacharse, saltar). Así se respeta cualquier asignación.
- Las únicas teclas propias del mod son M y N, y deben poder cambiarse.

## Perfiles

Cada opción se activa o desactiva por separado y sus valores se editan en el menú.

| Perfil | Acción principal | Movimiento por defecto |
|---|---|---|
| Mobs | Clic izquierdo cada 2,0 s | Izquierda y derecha alternadas, 0,5 s por lado |
| Pesca | Clic derecho repetido (intervalo editable) o mantenido | Ninguno |
| Oro / quieto | Ninguna | Cuadrado pequeño cada 60 s |
| Personalizado | Configurable | Configurable |

Opciones comunes: intervalo, duración de cada paso, agacharse mientras se mueve, saltar cada N segundos, temporizador de apagado.

El movimiento debe terminar en el punto de partida (tramos opuestos de igual duración). Si la posición se desvía más de 1,5 bloques (editable), detener el bot.

## Seguridad (activadas por defecto)

Detener el bot y soltar todas las teclas si:

- la vida baja de un umbral editable o el jugador muere;
- el arma o la caña está por romperse;
- se desconecta del servidor o cambia de dimensión;
- la posición se desvía del límite.

Mostrar el motivo de la detención en pantalla y en el log.

## Reaparición tras morir

El servidor tiene un plugin de médicos: a veces, al morir, el jugador queda 1 minuto esperando que lo revivan y después sale la pantalla de muerte.

- Interruptor en el menú, pestaña Seguridad: "Reaparecer y volver". Apagado por defecto.
- Se activa solo si el bot se inició y el jugador no lo detuvo a mano. Sigue armado aunque el bot ya se haya detenido por vida baja, muerte u otra pantalla.
- Cuando aparezca la pantalla de muerte, esperar unos segundos, reaparecer, esperar a que cargue el mundo y enviar el comando `/back` una sola vez.
- No rendirse antes de tiempo ni interactuar con el plugin durante la espera del médico.
- Las protecciones de desvío y dimensión se suspenden entre la muerte y la llegada de `/back`.
- Al llegar, si está en la dimensión y a menos del desvío máximo del punto guardado, recuperar la vista guardada y reanudar el mismo perfil. Si no, quedarse detenido.
- Sin reintentos: si reaparecer o `/back` fallan, quedarse detenido. Si vuelve a morir antes de 2 minutos de haber reanudado, quedarse detenido.
- Mostrar cada paso en pantalla y en el log.

## Maniobras anti-AFK

El servidor detecta actividad repetitiva y expulsa. Santiago informa que el dueño del servidor autorizó evadir ese sistema (2026-12-14).

- Interruptor "Maniobras anti-AFK", apagado por defecto, con intervalo mínimo y máximo editables (40 y 120 s).
- Al pulsar Iniciar, guardar posición (X, Y, Z) y vista (yaw y pitch) leyéndolas del jugador. No hace falta abrir F3.
- Tras un tiempo aleatorio dentro del intervalo, pausar la acción del perfil y hacer una maniobra de 2 a 4 acciones al azar: girar la cámara (hasta 360°) y mirar arriba o abajo, saltar, agacharse, dar pasos cortos y quedarse quieto un momento.
- Los giros se reparten en varios ticks con velocidad variable, nunca de golpe. Las duraciones y el orden cambian cada vez. No repetir la misma maniobra dos veces seguidas.
- Durante la maniobra no atacar ni usar.
- Al terminar, volver a la posición guardada con las teclas del juego (tolerancia 0,15 bloques) y recuperar exactamente la vista guardada antes de reanudar.
- Las maniobras no pueden superar el desvío máximo. Si no logra volver en 5 s, detener el bot.
- Variar también un ±20 % el intervalo entre clics mientras las maniobras estén activadas.
- Las protecciones de vida, durabilidad, desconexión y desvío siguen activas. Abrir el menú o detener corta la maniobra y suelta las teclas.

## Funcionamiento sin atención

- Debe seguir funcionando con la ventana sin foco o minimizada. Revisa la pausa al perder foco y el manejo de clics sin el ratón capturado.
- Los tiempos se miden en ticks (20 por segundo), sin `Thread.sleep` ni hilos aparte.
- No simular teclado o ratón del sistema operativo (nada de `java.awt.Robot`).

## Configuración

JSON en `config/afkbot.json`. Se guarda al cambiar algo en el menú. Si el archivo está dañado, usar los valores por defecto sin cerrar el juego.

## Fuera de alcance

Sin reconexión automática, sin mensajes de chat (la única excepción es el `/back` de la reaparición), sin apuntar a entidades, sin funciones que den ventaja en combate.

## Orden de trabajo

Un commit por paso y revisión de Claude entre cada uno.

1. Proyecto base que compile y cargue.
2. Atajo M + N y menú vacío.
3. Motor del bot (ticks, soltar teclas al detener) y perfil Mobs.
4. Perfiles Pesca, Oro y Personalizado.
5. Configuración en JSON.
6. Protecciones de seguridad y funcionamiento sin foco.
7. Reaparición tras morir y `/back`.
8. Maniobras anti-AFK.

## Comandos (Windows)

- Compilar: `gradlew.bat build`
- Probar: `gradlew.bat runClient`

## Criterios de aceptación

- `build` termina sin errores.
- Con derecha asignada a X, el personaje se mueve a la derecha sin usar D.
- Al detener, ninguna tecla queda pegada.
- Funciona 30 minutos seguidos en un servidor de prueba, con la ventana minimizada.

Al terminar cada paso, informa qué cambiaste, qué probaste y qué no pudiste probar.
