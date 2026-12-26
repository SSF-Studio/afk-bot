# Historial de cambios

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
