# Mensajes HTML del bot (respuestas dentro del hilo)

Estos son los textos que el bot publica con la acción **Responder con un mensaje en un canal**
(`Reply with a message in a channel`). El cuerpo del mensaje se pega en modo **HTML / código fuente**
(en el editor de la acción, botón `</>`).

> **Importante:** todos los mensajes empiezan con el marcador `<!-- BIC -->`.
> Es un comentario HTML invisible para el usuario que el flujo usa como condición de disparo
> para **no reaccionar a sus propios mensajes** (evita el bucle infinito).
> Si lo sacás, el bot se responde a sí mismo indefinidamente.

---

## 1. Acuse de recibo

Se publica apenas llega el mensaje del usuario, antes de mostrar el formulario.

```html
<!-- BIC -->
<p>👋 Hola <b>@{triggerOutputs()?['body/from/user/displayName']}</b>, recibí tu reporte.</p>
<p>Te envié un formulario al canal para completar los datos del incidente. Cuando lo envíes, creo el ticket en ServiceNow y te aviso por acá.</p>
```

---

## 2. Confirmación con captura ya adjunta

```html
<!-- BIC -->
<p>✅ <b>Incidente @{outputs('Numero_incidente')} creado en ServiceNow.</b></p>
<ul>
  <li><b>Título:</b> @{outputs('Datos_del_formulario')?['titulo']}</li>
  <li><b>Servicio:</b> @{coalesce(outputs('Datos_del_formulario')?['servicio'], 'no indicado')}</li>
  <li><b>Captura:</b> adjuntada (@{length(body('Filtrar_adjuntos_de_imagen'))} archivo/s) 📎</li>
</ul>
<p><a href="@{concat(outputs('Configuracion')['servicenow']['instancia'], '/nav_to.do?uri=incident.do?sys_id=', outputs('SysId_incidente'))}">Ver el incidente en ServiceNow</a></p>
<p>Si tenés algo más para agregar, respondé en este mismo hilo.</p>
```

---

## 3. Confirmación pidiendo la captura (no vino adjunta)

```html
<!-- BIC -->
<p>✅ <b>Incidente @{outputs('Numero_incidente')} creado en ServiceNow.</b></p>
<p>📷 <b>Falta la captura de pantalla.</b> Respondé <u>en este mismo hilo</u> adjuntando la imagen con el clip 📎 (<b>Adjuntar › Cargar desde este dispositivo</b>).</p>
<p>⚠️ No la pegues con Ctrl+V: pegada queda incrustada en el mensaje y no la puedo recuperar. Tiene que ir como <b>archivo adjunto</b>.</p>
<p>La captura tiene que mostrar la <b>pantalla completa</b>, con el error visible.</p>
<p><a href="@{concat(outputs('Configuracion')['servicenow']['instancia'], '/nav_to.do?uri=incident.do?sys_id=', outputs('SysId_incidente'))}">Ver el incidente en ServiceNow</a></p>
```

---

## 4. Captura recibida (flujo 2)

```html
<!-- BIC -->
<p>📎 Listo, adjunté <b>@{length(body('Filtrar_adjuntos_de_imagen'))}</b> archivo/s al incidente <b>@{outputs('Numero_incidente')}</b>.</p>
```

---

## 5. Adjunto ignorado por formato o tamaño (flujo 2)

```html
<!-- BIC -->
<p>⚠️ Recibí tu archivo pero no lo pude adjuntar al incidente <b>@{outputs('Numero_incidente')}</b>.</p>
<p>Solo acepto imágenes (@{join(outputs('Configuracion')['comportamiento']['extensionesPermitidas'], ', ')}) de hasta @{outputs('Configuracion')['comportamiento']['tamanoMaxMb']} MB, subidas como archivo adjunto (clip 📎), no pegadas en el texto.</p>
```

---

## 6. Respondió otra persona el formulario

```html
<!-- BIC -->
<p>🙋 <b>@{outputs('Formulario_reporte')?['body/responder/displayName']}</b>, este formulario le corresponde a <b>@{triggerOutputs()?['body/from/user/displayName']}</b>, que fue quien abrió el reporte.</p>
<p>Si querés reportar otro incidente, publicá un mensaje nuevo en el canal y te mando tu propio formulario.</p>
```

---

## 7. Error al crear el incidente

```html
<!-- BIC -->
<p>❌ No pude crear el incidente en ServiceNow.</p>
<p>Ya avisé al equipo de soporte. Mientras tanto, si es urgente, comunicate por el canal habitual de la mesa de ayuda.</p>
<p><i>Referencia técnica: @{workflow()?['run']?['name']}</i></p>
```

> El detalle del error **no se le muestra al usuario final** (puede contener datos internos).
> Va al canal privado de soporte, en la acción `Notificar_a_soporte` del alcance de error:
>
> ```html
> <!-- BIC -->
> <p>❌ <b>Falla en el bot de incidentes</b></p>
> <p><b>Usuario:</b> @{triggerOutputs()?['body/from/user/displayName']}<br>
> <b>Ejecución:</b> @{workflow()?['run']?['name']}<br>
> <b>Acción:</b> @{first(body('Errores_detectados'))?['name']}<br>
> <b>Error:</b> @{first(body('Errores_detectados'))?['error']?['message']}</p>
> <p><a href="@{triggerOutputs()?['body/webUrl']}">Ir al mensaje original</a></p>
> ```
