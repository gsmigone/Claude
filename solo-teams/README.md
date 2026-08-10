# Bot de incidentes para Teams (sin ServiceNow)

Versión simplificada: el bot recibe el reporte en el canal, pide **título**,
**descripción general** y **captura de pantalla completa**, y publica el aviso de
**nuevo incidente** en ese mismo canal. Nada más.

Usa **solo el conector estándar de Microsoft Teams**: no hace falta licencia premium, ni
ServiceNow, ni Dataverse, ni Copilot Studio.

---

## Cómo se ve para el usuario

```
Usuario   ─ "No puedo entrar a SAP desde ayer"
   │
Bot       ─ 👋 Recibí tu reporte. Adjuntá la captura de pantalla completa
   │        como respuesta en este hilo, con el clip 📎.
   │
Usuario   ─ [adjunta captura.png en el hilo]
   │
Bot       ─ [ 🛠️ Tarjeta: Título* / Descripción general* ]
   │        ↳ el usuario la completa y presiona "Publicar el incidente en el canal"
   │
Bot       ─ 🚨 TENEMOS UN NUEVO INCIDENTE — INC-20260314-1022
   │        SAP no permite iniciar sesión
   │        Reportado por: Juan Pérez · 14/03/2026 10:22 · 1 archivo adjunto
   │        Descripción: ...
   │        [ 📷 Ver la captura ]  [ 💬 Ir a la conversación ]
   │
Bot       ─ (en el hilo) ✅ Listo, publiqué el incidente INC-20260314-1022 en el canal.
```

Si el usuario ya adjunta la captura en su primer mensaje, el bot le manda el formulario
directo y se saltea el pedido.

---

## Dos caminos

### 🅰️ Armarlos a mano (garantizado)

👉 **[`GUIA-PASO-A-PASO.md`](GUIA-PASO-A-PASO.md)**

Guía click por click pensada para alguien que nunca usó Power Automate: qué es un
desencadenador, cómo se escribe una expresión, dónde está cada botón. Unos 45 minutos.

Es el camino recomendado si es tu primera vez, y además terminás entendiendo el flujo, que
después vale para modificarlo.

### 🅱️ Importar el paquete (más rápido, si funciona)

```bash
python3 scripts/build_paquete_teams.py \
    --equipo "TU-GUID-DE-EQUIPO" \
    --canal  "19:xxxxxxxx@thread.tacv2"
```

Genera `dist/BotIncidentesTeams.zip`, que se importa desde
**make.powerautomate.com → Mis flujos → Importar → Paquete de importación (heredado)**.

El script incrusta las tarjetas adaptables adentro de los flujos, así que quedan casi
listos: solo hay que elegir la conexión de Teams durante la importación y **volver a
cargar las condiciones de desencadenador** (ver más abajo).

**Sé honesto conmigo mismo acá: no pude probar esta importación contra un tenant real.**
El formato sigue la estructura documentada de los paquetes heredados, pero puede fallar.
Si falla, no pierdas tiempo: andá a la guía manual.

Podés generarlo sin los IDs (`python3 scripts/build_paquete_teams.py` a secas) y elegir
equipo y canal en el diseñador después de importar.

#### Después de importar, sí o sí

1. **Las condiciones de desencadenador no siempre sobreviven a la importación.**
   Abrí cada flujo, `···` sobre el desencadenador → **Configuración** →
   **Condiciones de desencadenador**, y verificá que estén las del `GUIA-PASO-A-PASO.md`
   (4 en el A1, 3 en el A2). **Sin la del marcador `<!-- BOT -->` tenés bucle infinito.**
2. **Control de simultaneidad**: activarlo en 25 en los dos flujos.
3. **Tiempo de espera del formulario**: acción `Formulario` → **Configuración** →
   **Duración** = `PT8H`.
4. **Zona horaria**: la acción `Fecha_local` usa `Argentina Standard Time`. Cambiala si
   corresponde.
5. Recién ahí, **activar** los dos flujos y probar con
   [la parte 4 de la guía](GUIA-PASO-A-PASO.md#parte-4--probar).

---

## Contenido de la carpeta

| Ruta | Qué es |
|---|---|
| `GUIA-PASO-A-PASO.md` | La guía de construcción manual. El documento principal. |
| `flows/A1-pedir-captura.json` | Definición del flujo 1 (2 pasos). |
| `flows/A2-reporte-y-aviso.json` | Definición del flujo 2 (11 pasos). |
| `cards/01-formulario-reporte.json` | Tarjeta del formulario. Se pega tal cual en la acción. |
| `cards/02-aviso-nuevo-incidente.json` | Tarjeta del aviso 🚨 en el canal. |
| `cards/mensajes-en-hilo.md` | Los textos HTML que el bot publica en el hilo. |

---

## Cómo funciona por dentro

Dos flujos, ninguno guarda estado en ningún lado:

| | Se dispara con | Qué hace |
|---|---|---|
| **A1** | Mensaje raíz **sin** adjuntos | Pide la captura en el hilo. |
| **A2** | Cualquier mensaje **con** adjuntos (raíz o respuesta) | Formulario → aviso en el canal → confirmación en el hilo. |

Las condiciones de los dos son mutuamente excluyentes, así que nunca se pisan.

**Por qué se pide la captura primero y el formulario después:** las tarjetas adaptables no
pueden recibir archivos —Teams no tiene un control de subida—, así que el archivo tiene
que llegar como mensaje. Y como el flujo A2 necesita tener la captura *y* los datos del
formulario en la misma ejecución para armar el aviso, el orden natural es captura → datos.
Al revés haría falta guardar el título y la descripción en algún lado mientras se espera la
imagen, y no hay dónde.

### Dos cosas que hay que saber

**1. Pegar una imagen con Ctrl+V no sirve.** Solo funciona el clip 📎. Una imagen pegada
queda incrustada en el HTML del mensaje y el conector de Teams no la expone; recuperarla
requeriría permisos de Microsoft Graph sobre todos los canales de la organización. Los
mensajes del bot insisten con esto tres veces.

**2. Riesgo de bucle infinito.** El flujo se dispara con mensajes del canal y publica
mensajes en ese canal. Todos los mensajes del bot llevan el comentario invisible
`<!-- BOT -->` y las condiciones de desencadenador descartan cualquier mensaje que lo
tenga. Es la protección más importante de todo el proyecto.

---

## Mejoras opcionales

### Detectar la imagen pegada y avisar

Es la mejora con mejor relación esfuerzo/beneficio. Un tercer flujo de **una sola acción**:

- **Desencadenador:** mensaje nuevo en el canal.
- **Condiciones de desencadenador:**
  ```
  @equals(length(coalesce(triggerOutputs()?['body/attachments'], json('[]'))), 0)
  @contains(coalesce(triggerOutputs()?['body/body/content'], ''), '<img ')
  @not(contains(coalesce(triggerOutputs()?['body/body/content'], ''), '<!-- BOT -->'))
  ```
- **Acción:** *Responder con un mensaje en un canal*, con **Id. de mensaje** =
  `@coalesce(triggerOutputs()?['body/replyToId'], triggerOutputs()?['body/id'])`:

  ```html
  <!-- BOT -->
  <p>⚠️ Veo que pegaste una imagen en el mensaje. Así no la puedo recuperar.</p>
  <p>Volvé a subirla con el clip 📎 (<b>Adjuntar › Cargar desde este dispositivo</b>), como archivo adjunto.</p>
  ```

Agregala después de la primera semana, cuando sepas si el problema aparece en tu
organización.

### Agregar campos al formulario

Por ejemplo, urgencia. En `cards/01-formulario-reporte.json`, antes del bloque `actions`:

```json
{
  "type": "Input.ChoiceSet",
  "id": "urgencia",
  "style": "compact",
  "value": "3",
  "isRequired": true,
  "errorMessage": "Elegí una opción.",
  "choices": [
    { "title": "Alta - no puedo trabajar", "value": "1" },
    { "title": "Media - puedo trabajar con dificultad", "value": "2" },
    { "title": "Baja - es una molestia menor", "value": "3" }
  ]
}
```

Y en `cards/02-aviso-nuevo-incidente.json`, dentro de `facts`:

```json
{ "title": "Urgencia", "value": "@{outputs('Datos')?['urgencia']}" }
```

Mismo patrón para cualquier otro campo: un `Input.*` con un `id` en la primera tarjeta,
y `@{outputs('Datos')?['<id>']}` en la segunda.

### Avisar al equipo de soporte con una @mención

Antes de `Aviso_en_el_canal`, agregá la acción de Teams
*Obtener un token de @mención para una etiqueta* (o *para un usuario*), y usá su salida en
un mensaje de texto aparte. Las @menciones dentro de una tarjeta adaptable requieren un
bloque `msteams.entities` extra, así que es más simple mencionarlos en un mensaje normal
publicado justo después del aviso.

### Guardar un historial

Hoy los incidentes viven solo en el canal. Si querés una planilla, agregá al final del
flujo A2 una acción de **Excel Online** (*Agregar una fila a una tabla*) o de
**Listas de SharePoint** (*Crear elemento*) con el título, la descripción, quién reportó,
la fecha y el enlace a la captura. Son dos minutos y te da algo para medir.

---

## Cuando quieras conectar ServiceNow

La carpeta raíz de este repositorio tiene la versión completa: crea el incidente, sube la
captura como adjunto y devuelve el número real de ticket. La estructura de los flujos es
la misma, así que la migración es incremental y lo que armes acá no se tira.
