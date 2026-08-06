# 7. Plan de pruebas

Ejecutá estos casos **antes** de abrir el canal a toda la organización.
Marcá cada uno a medida que lo validás.

## Antes de empezar

- [ ] Los dos flujos están **activados**.
- [ ] Existe un canal de pruebas (o el canal real todavía no está anunciado).
- [ ] Tenés a mano el historial de ejecuciones de los dos flujos, en dos pestañas.
- [ ] Tenés una vista de ServiceNow filtrada por `correlation_display = Teams-BotIncidentes`.
- [ ] Sos al menos **dos personas**: varios casos necesitan un segundo usuario.

---

## Bloque A · Camino feliz

### A1. Reporte completo, captura en la segunda vuelta

1. Con un usuario común (no la cuenta de servicio), escribí en el canal:
   `No puedo entrar a SAP desde ayer a la tarde`.
2. **Esperado:** en menos de un minuto, respuesta del bot en el hilo (acuse de recibo) y
   una tarjeta en el canal saludando por nombre.
3. Completá la tarjeta y enviala.
4. **Esperado:** la tarjeta se reemplaza por "✅ Reporte recibido…" y aparece una
   respuesta en el hilo con el número `INC00…` y el pedido de la captura.
5. En ServiceNow: el incidente existe, con `short_description`, `description` con el
   bloque de contexto, `caller_id` correcto, categoría, urgencia e impacto, y
   `correlation_id` con el ID del mensaje.
6. Respondé en el hilo adjuntando una captura **con el clip 📎**.
7. **Esperado:** respuesta del bot "📎 Listo, adjunté 1 archivo…".
8. En ServiceNow: el adjunto está en el incidente y hay una nota de trabajo con el nombre
   de quien lo subió.

- [ ] A1 pasa

### A2. Reporte con la captura ya adjunta en el mensaje inicial

1. Escribí un mensaje nuevo **adjuntando la captura desde el principio**.
2. Completá la tarjeta.
3. **Esperado:** la confirmación dice "Captura: adjuntada (1 archivo/s)" y **no** pide la
   captura. El incidente ya tiene el adjunto. El flujo 2 no se ejecuta.

- [ ] A2 pasa

### A3. Varias capturas

1. Reportá y respondé en el hilo con **tres** imágenes en el mismo mensaje.
2. **Esperado:** las tres quedan adjuntas, la confirmación dice "3 archivo/s".
3. Repetí con **cinco** imágenes: solo deben adjuntarse las tres primeras
   (`maxAdjuntos`).

- [ ] A3 pasa

---

## Bloque B · Anti-bucle (el más importante)

### B1. El bot no se responde a sí mismo

1. Después del caso A1, mirá el historial del flujo 1.
2. **Esperado:** una sola ejecución por cada mensaje **de usuario**. Ninguna ejecución
   disparada por los mensajes del propio bot.
3. Mirá el flujo 2: sin ejecuciones fuera de la del adjunto real.

- [ ] B1 pasa

> Si ves ejecuciones encadenadas creciendo solas: **desactivá los dos flujos ya mismo** y
> revisá la condición del marcador `<!-- BIC -->`. Ver `docs/08`, síntoma 1.

### B2. El marcador está presente

1. En Teams, `···` sobre un mensaje del bot → no vas a ver el HTML.
2. Verificalo desde el historial: la entrada de la acción `Acuse_de_recibo` tiene que
   empezar con `<!-- BIC -->`.

- [ ] B2 pasa

---

## Bloque C · Casos borde

### C1. Otro usuario completa la tarjeta ajena

1. El usuario 1 reporta. El usuario 2 completa la tarjeta.
2. **Esperado:** el bot avisa en el hilo que ese formulario le corresponde al usuario 1.
   **No** se crea ningún incidente. La ejecución queda como `Cancelada`, no como fallida.

- [ ] C1 pasa

### C2. Nadie completa la tarjeta

1. Reportá y no toques la tarjeta.
2. **Esperado:** a las 8 horas la ejecución termina por tiempo de espera.
3. Verificá que ese *timeout* dispare el aviso a soporte y **no** el mensaje de error al
   usuario en el hilo (o que, si aparece, el texto tenga sentido para él).

> Para no esperar 8 horas: bajá temporalmente `Duración` a `PT2M`, probá, y volvela a `PT8H`.

- [ ] C2 pasa

### C3. Adjunto que no es imagen

1. Reportá y respondé en el hilo con un `.docx` o un `.zip`.
2. **Esperado:** el bot avisa que solo acepta imágenes. No se rompe nada.

- [ ] C3 pasa

### C4. Imagen pegada con Ctrl+V

1. Reportá y respondé en el hilo **pegando** una captura con Ctrl+V.
2. **Esperado:** el flujo 2 **no se dispara** (el mensaje no tiene adjuntos) y el usuario
   no recibe respuesta.
3. Esto es el comportamiento esperado del diseño, pero es **mala experiencia**. Si en las
   pruebas te pasa seguido, implementá el flujo 3 opcional de `docs/05`.

- [ ] C4 entendido y decidido si se implementa el flujo 3

### C5. Adjunto en un hilo que no es un reporte

1. Escribí un mensaje, dejá que el bot te responda, **no** completes la tarjeta, y
   adjuntá un archivo en el hilo.
2. **Esperado:** el flujo 2 corre, no encuentra incidente (todavía no existe) y se cancela
   en silencio.
3. **Importante:** este caso es real. Si el usuario adjunta la captura **antes** de
   completar la tarjeta, la captura se pierde. El texto de la tarjeta lo aclara
   ("después de enviar este formulario"). Verificá que se entienda.

- [ ] C5 pasa

### C6. Usuario que no existe en ServiceNow

1. Reportá desde una cuenta cuyo mail no esté en `sys_user`.
2. **Esperado:** el incidente se crea igual, con el `caller_id` genérico configurado.

- [ ] C6 pasa

### C7. Título de más de 100 caracteres

1. Aunque la tarjeta limita a 100, verificá que el recorte funcione.
2. **Esperado:** el incidente se crea con el título recortado, sin error.

- [ ] C7 pasa

### C8. Caracteres especiales

1. Reportá con un título como: `Error <500> en "Facturación" & cobranzas — 100% caído`.
2. **Esperado:** llega correcto a ServiceNow y se muestra bien en el mensaje del bot,
   sin romper el HTML.

- [ ] C8 pasa

---

## Bloque D · Concurrencia

### D1. Dos reportes simultáneos

1. Dos personas escriben en el canal casi al mismo tiempo.
2. La primera **no** completa su tarjeta; la segunda sí.
3. **Esperado:** la segunda persona recibe su incidente sin esperar a la primera.
4. Si la segunda queda esperando: falta activar el control de simultaneidad en el
   disparador (`docs/04`, paso 1b).

- [ ] D1 pasa

### D2. Tarjetas cruzadas

1. Con dos reportes abiertos a la vez, cada persona completa **su** tarjeta.
2. **Esperado:** cada incidente tiene el título y el detalle correctos, en el hilo correcto.

- [ ] D2 pasa

---

## Bloque E · Errores

### E1. ServiceNow no disponible

1. Simulalo cambiando temporalmente `instancia` a una URL inválida, o
   desactivando el usuario de integración.
2. **Esperado:** el usuario recibe el mensaje de error genérico en el hilo; el canal de
   soporte recibe el detalle técnico; la ejecución queda marcada como fallida.
3. **No debe** aparecer el detalle técnico en el hilo público.

- [ ] E1 pasa

### E2. Falla solo el adjunto

1. Simulalo cambiando la contraseña de la conexión del conector personalizado.
2. **Esperado:** el incidente se crea igual y el error se reporta. Perder la captura no
   debe impedir que exista el ticket.

- [ ] E2 pasa

---

## Bloque F · Verificación en ServiceNow

Con los incidentes de prueba a la vista:

- [ ] `short_description` es el título de la tarjeta, legible.
- [ ] `description` incluye el detalle **y** el bloque de contexto (usuario, mail, área,
      enlace al hilo).
- [ ] El enlace "Hilo de Teams" abre la conversación correcta.
- [ ] `caller_id` es la persona correcta.
- [ ] `category` tiene el valor interno esperado, no la etiqueta.
- [ ] `priority` la calculó ServiceNow según la matriz.
- [ ] `correlation_id` tiene el ID del mensaje de Teams.
- [ ] `correlation_display` = `Teams-BotIncidentes`.
- [ ] El adjunto se abre y se ve la pantalla completa.
- [ ] La nota de trabajo del adjunto está.

---

## Después de las pruebas

- [ ] Borrá o cerrá los incidentes de prueba en ServiceNow.
- [ ] Volvé `Duración` de la tarjeta a `PT8H` si la bajaste para el caso C2.
- [ ] Restaurá cualquier valor que hayas cambiado para simular errores.
- [ ] Actualizá la descripción del canal y el mensaje anclado (`docs/02`, sección 2.4).
- [ ] Avisá al equipo de soporte que empiezan a llegar tickets por este canal, y con qué
      filtro los encuentran.
- [ ] Definí quién monitorea el historial de fallas de los flujos la primera semana.
