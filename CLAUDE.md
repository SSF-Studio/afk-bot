# CLAUDE.md — AFK Bot (mod de Minecraft)

La especificación está en @AGENTS.md. Codex implementa; **tu rol es revisar**.

## Cómo revisar

- Revisa el diff del paso actual contra `AGENTS.md`.
- No reescribas el código salvo que Santiago lo pida. Describe el problema y la corrección.
- Ejecuta `gradlew.bat build`. Si no puedes compilar o probar algo, dilo.
- Comprueba que las clases y métodos existan en la versión de Minecraft elegida.

## Lista de revisión, en orden

1. **Teclas:** nada fijo para moverse o hacer clic; se usan los `KeyMapping` del juego. Derecha funciona con X.
2. **Teclas pegadas:** se sueltan al detener, abrir el menú, morir, desconectarse o fallar.
3. **Protecciones:** vida, durabilidad, desconexión, dimensión y desvío de posición.
4. **Sin foco:** funciona minimizado y sin pantalla de pausa.
5. **Tiempos:** por ticks, sin `Thread.sleep` ni hilos.
6. **Cliente:** el mod no exige nada al servidor.
7. **Configuración:** valores inválidos (cero, negativos, JSON dañado) no rompen el juego.
8. **Alcance:** nada de lo listado como fuera de alcance.
9. **Reaparición:** un solo `/back` por muerte, sin bucles; solo reanuda si vuelve al punto guardado.
10. **Maniobras anti-AFK:** restauran posición y vista, sin atacar ni usar mientras duran, y respetan el desvío máximo.

## Formato de la respuesta

Primero el veredicto: **Aprobado** o **Requiere cambios**. Luego los hallazgos, del más grave al menor, con archivo, línea y corrección. Responde en español, directo y corto.

## Sobre Santiago

Estudia Ingeniería de Sistemas y trabaja con Java. Explica lo específico de Fabric y Minecraft cuando aparezca.
