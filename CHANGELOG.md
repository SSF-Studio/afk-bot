# Historial de cambios

## 0.4.1

### Correcciones

- Los pasos largos ya no detienen el bot. Con «Duración del paso» en 2 segundos, por ejemplo, el propio recorrido superaba el «Desvío máximo» y el bot se paraba con «Posición fuera del límite».
- Si el recorrido no cabe en el «Desvío máximo», el desvío se mide desde ese recorrido y no desde el punto inicial. Si cabe, todo sigue igual. Un empujón o un teletransporte que saque al personaje de ahí todavía detiene el bot.
- El recorrido puede hacerse junto a una pared sin que el bot se detenga.
- El perfil Oro / quieto admite el efecto Velocidad y pasos de más de 0,25 segundos sin subir el «Desvío máximo».
- Las maniobras anti-AFK, «Reaparecer y volver» y el reingreso en el mismo sitio aceptan cualquier punto del recorrido. El regreso al punto inicial tiene más tiempo cuando está lejos, y el bot recupera antes la vista guardada para volver en línea recta.
- El efecto Velocidad puede empezar o acabarse a mitad del recorrido sin que el bot se detenga.

## 0.4.0

### Novedades

- Aviso configurable cuando el inventario alcanza el número indicado de huecos libres, con opción de detener el bot.
- Avisos opcionales de menciones y mensajes privados mientras el bot está activo, con palabras configurables para formatos de chat de servidores.
- Resumen opcional de comidas, reparaciones y maniobras en el aviso de detención enviado al webhook.
- Acceso a la configuración desde Mod Menu, si está instalado.

### Correcciones

- El webhook de Discord ya envía los avisos de detención y de reingreso agotado sin tener que pulsar antes Probar en cada sesión.
- El mínimo de 15 segundos entre mensajes del webhook se cuenta por separado para cada tipo de aviso.
- El perfil Oro espera a terminar su recorrido antes de iniciar una maniobra, comer, reparar o saltar, para reducir paradas por desvío.
