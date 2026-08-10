# Mensajes HTML del bot

Estos textos se pegan en el campo **Mensaje** de la acción
*Responder con un mensaje en un canal*, usando el botón `</>` de la barra de formato
(**Ver código fuente**). Si los pegás en la vista normal, se van a ver las etiquetas HTML.

> **El marcador `<!-- BOT -->` del principio es obligatorio.**
> Es un comentario HTML que el usuario no ve, y es lo que hace que el bot no se responda
> a sí mismo. Si lo sacás, cada mensaje del bot dispara el flujo otra vez y se genera un
> bucle infinito.

---

## 1. Pedido de captura — flujo A1

Se publica cuando alguien escribe en el canal **sin** adjuntar nada.

```html
<!-- BOT -->
<p>👋 Hola <b>@{triggerOutputs()?['body/from/user/displayName']}</b>, recibí tu reporte.</p>
<p>Para seguir necesito la <b>captura de pantalla completa</b> del error. Respondé <u>en este mismo hilo</u> adjuntándola con el clip 📎 (<b>Adjuntar › Cargar desde este dispositivo</b>).</p>
<p>⚠️ No la pegues con Ctrl+V: pegada queda incrustada en el mensaje y no la puedo recuperar. Tiene que ir como <b>archivo adjunto</b>.</p>
<p>Apenas la adjuntes te mando el formulario con el título y la descripción.</p>
```

---

## 2. Confirmación final — flujo A2

Se publica en el hilo después de haber publicado el aviso en el canal.

```html
<!-- BOT -->
<p>✅ Listo <b>@{triggerOutputs()?['body/from/user/displayName']}</b>, publiqué el incidente <b>@{outputs('Referencia')}</b> en el canal.</p>
<p>Si tenés algo más para agregar, respondé en este mismo hilo.</p>
```

---

## 3. El archivo adjunto no es una imagen — flujo A2

```html
<!-- BOT -->
<p>⚠️ Recibí tu archivo pero no es una imagen, así que no lo puedo tomar como captura.</p>
<p>Adjuntá una imagen (png, jpg, jpeg, gif, bmp o webp) con el clip 📎 y sigo desde ahí.</p>
```

---

## 4. Respondió otra persona el formulario — flujo A2 (opcional)

```html
<!-- BOT -->
<p>🙋 <b>@{outputs('Formulario')?['body/responder/displayName']}</b>, ese formulario le corresponde a <b>@{triggerOutputs()?['body/from/user/displayName']}</b>, que fue quien subió la captura.</p>
<p>Si querés reportar otro incidente, publicá un mensaje nuevo en el canal.</p>
```
