# 4. Construcción del flujo 1 · Recepción del reporte

Flujo: **BIC-01 Recepción de reporte**
Referencia: [`flows/BIC-01-recepcion-reporte.json`](../flows/BIC-01-recepcion-reporte.json)

Iniciá sesión en [make.powerautomate.com](https://make.powerautomate.com) **con la cuenta
de servicio**, no con tu usuario. Verificá arriba a la derecha que el entorno sea el correcto.

**Crear** → **Flujo de nube automatizado** → nombre `BIC-01 Recepción de reporte` →
disparador **"Cuando se publica un mensaje nuevo en un canal"** (Microsoft Teams).

> Los nombres de las acciones importan: las expresiones de este proyecto referencian
> acciones por nombre (`outputs('Configuracion')`). Si renombrás una acción, tenés que
> actualizar todas las expresiones que la usan. Respetá los nombres tal cual figuran acá,
> incluidos los guiones bajos.

---

## Paso 1 · Disparador

**Cuando se publica un mensaje nuevo en un canal**

| Campo | Valor |
|---|---|
| Grupo | El equipo de reportes |
| Canal | El canal de reportes |

### 1a. Condiciones de desencadenador (crítico)

`···` sobre el disparador → **Configuración** → **Condiciones de desencadenador** →
agregar estas **cuatro**, una por línea:

```
@empty(coalesce(triggerOutputs()?['body/replyToId'], ''))
```
```
@not(equals(toLower(coalesce(triggerOutputs()?['body/from/user/id'], '')), 'OBJECT_ID_DE_LA_CUENTA_DE_SERVICIO_EN_MINUSCULAS'))
```
```
@not(contains(coalesce(triggerOutputs()?['body/body/content'], ''), '<!-- BIC -->'))
```
```
@not(empty(coalesce(triggerOutputs()?['body/from/user/id'], '')))
```

Qué hace cada una:

1. Solo mensajes raíz. Las respuestas dentro de un hilo las maneja el flujo 2.
2. Ignora los mensajes de la propia cuenta de servicio.
3. Ignora cualquier mensaje que lleve el marcador del bot. **Esta es la que evita el
   bucle infinito.** El object ID va en minúsculas y sin llaves.
4. Ignora mensajes de sistema y de otros bots (no tienen autor de tipo usuario).

⚠️ Sin la condición 3, el bot se responde a sí mismo hasta que Power Automate
deshabilita el flujo por exceso de ejecuciones.

### 1b. Control de simultaneidad

Misma pantalla de **Configuración** → **Control de simultaneidad** → **Activado** →
**Grado de paralelismo: 25**.

⚠️ Esto **no se puede revertir** una vez guardado. Se puede cambiar el número, no
volver a "sin configurar". Es un límite conocido de la plataforma.

---

## Paso 2 · `Configuracion`

Acción **Redactar** (Compose), renombrada a `Configuracion`.

En **Entradas**, pegá el contenido de
[`config/configuracion.ejemplo.json`](../config/configuracion.ejemplo.json)
con **tus** valores reales.

Todo el resto del flujo lee de acá. Cambiar la instancia de ServiceNow, la categoría o el
canal es tocar un solo lugar, sin abrir ninguna otra acción.

> Si el diseñador te reformatea el JSON o te lo convierte en texto, revisá que no haya
> quedado entre comillas. Tiene que ser un objeto JSON, no una cadena.

---

## Paso 3 · `Alcance_Proceso`

Acción **Ámbito** (Scope), renombrada a `Alcance_Proceso`.

**Todos los pasos 4 al 14 van adentro de este ámbito.** Es lo que permite capturar
cualquier falla de la cadena en un solo lugar (paso 15).

---

## Paso 4 · `Perfil_del_usuario`

**Office 365 Users → Obtener perfil de usuario (V2)**

| Campo | Valor |
|---|---|
| Usuario (UPN) | `@triggerOutputs()?['body/from/user/id']` |

Devuelve `mail`, `department`, `jobTitle`, que se usan para el `caller_id` y para
enriquecer la descripción del incidente.

---

## Paso 5 · `Acuse_de_recibo`

**Microsoft Teams → Responder con un mensaje en un canal**

| Campo | Valor |
|---|---|
| Publicar como | `Bot de flujo` |
| Publicar en | `Canal` |
| Equipo | `@outputs('Configuracion')['teams']['teamId']` |
| Canal | `@outputs('Configuracion')['teams']['channelId']` |
| Id. de mensaje | `@triggerOutputs()?['body/id']` |
| Mensaje | ver abajo |

Para el mensaje: en la barra de formato del editor, botón `</>` (**Ver código fuente**)
y pegar el bloque 1 de [`cards/mensajes-en-hilo.md`](../cards/mensajes-en-hilo.md).

> Si en el desplegable de Equipo/Canal preferís elegir los valores de la lista en vez de
> usar las expresiones, funciona igual. Usar la expresión tiene la ventaja de que todo
> queda centralizado en `Configuracion`.

---

## Paso 6 · `Formulario_reporte`

**Microsoft Teams → Publicar una tarjeta adaptable y esperar una respuesta**

| Campo | Valor |
|---|---|
| Publicar como | `Bot de flujo` |
| Publicar en | `Canal` |
| Equipo | `@outputs('Configuracion')['teams']['teamId']` |
| Canal | `@outputs('Configuracion')['teams']['channelId']` |
| Mensaje | contenido de [`cards/01-formulario-reporte.json`](../cards/01-formulario-reporte.json) |
| Mensaje de actualización | `✅ Reporte recibido. Estoy creando el incidente en ServiceNow...` |
| ¿Actualizar la tarjeta? | Sí |

La tarjeta ya trae la expresión `@{triggerOutputs()?['body/from/user/displayName']}`
para saludar por nombre. Se pega tal cual, el diseñador la resuelve sola.

### 6a. Tiempo de espera

`···` sobre la acción → **Configuración** → **Duración** → `PT8H`.

Sin esto, si nadie completa la tarjeta la ejecución queda abierta 30 días.

### 6b. Nota sobre dónde aparece la tarjeta

Esta acción publica la tarjeta **en la raíz del canal**, no dentro del hilo: el conector
de Teams no ofrece una variante "responder con tarjeta y esperar". Por eso el paso 5
publica primero el acuse de recibo en el hilo, para que el usuario entienda qué está
pasando, y la tarjeta lo saluda por su nombre para que sepa que es la suya.

Si te resulta molesto que las tarjetas se acumulen en el canal, activá
**¿Actualizar la tarjeta? = Sí**: al enviarse, la tarjeta se reemplaza por el mensaje de
actualización y el canal queda limpio.

---

## Paso 7 · `Datos_del_formulario`

**Redactar**, entradas:

```
@outputs('Formulario_reporte')?['body/data']
```

Devuelve el objeto con `titulo`, `detalle`, `servicio`, `urgencia`, `impacto`,
`confirmaCaptura`. Tener un único Compose evita repetir la ruta larga en cada campo.

---

## Paso 8 · `Validar_que_responde_el_autor`

**Condición**, renombrada a `Validar_que_responde_el_autor`.

| Izquierda | Operador | Derecha |
|---|---|---|
| `@toLower(coalesce(outputs('Formulario_reporte')?['body/responder/id'], ''))` | es igual a | `@toLower(coalesce(triggerOutputs()?['body/from/user/id'], ''))` |

- **Rama "Si es verdadero": vacía.** No es un error: el flujo continúa después del control.
- **Rama "Si es falso":**
  1. **Teams → Responder con un mensaje en un canal** (nombre `Aviso_autor_incorrecto`),
     con el bloque 6 de `cards/mensajes-en-hilo.md`, `Id. de mensaje` =
     `@triggerOutputs()?['body/id']`.
  2. **Control → Finalizar** (nombre `Terminar_por_autor_incorrecto`), estado `Cancelado`.

En un canal abierto cualquiera puede presionar el botón de una tarjeta ajena. Sin este
control, el incidente se crearía a nombre de quien abrió el hilo pero con los datos que
cargó otra persona.

---

## Paso 9 · `Buscar_usuario_en_ServiceNow`

**ServiceNow → Obtener registros**

| Campo | Valor |
|---|---|
| Tipo de registro | `sys_user` |
| Consulta | `@concat('email=', toLower(coalesce(outputs('Perfil_del_usuario')?['body/mail'], '')), '^active=true')` |
| Campos | `sys_id,name,email` |
| Límite | `1` |
| Excluir vínculo de referencia | Sí |

---

## Paso 10 · `Caller_sys_id`

**Redactar**:

```
@if(greater(length(coalesce(body('Buscar_usuario_en_ServiceNow')?['result'], json('[]'))), 0), first(body('Buscar_usuario_en_ServiceNow')?['result'])?['sys_id'], outputs('Configuracion')['servicenow']['callerFallbackSysId'])
```

Si el mail de Teams no coincide con ningún `sys_user` activo, se usa el usuario genérico
configurado y el incidente se crea igual. Nunca falla por esto.

> Si en tu organización el mail de Entra no coincide con el de ServiceNow, cambiá la
> consulta del paso 9 por `user_name=` con el `sAMAccountName`, o por
> `email=...^ORuser_name=...`.

---

## Paso 11 · `Mensaje_original_en_texto` y `Descripcion_del_incidente`

Dos acciones **Redactar** seguidas.

`Mensaje_original_en_texto` — limpia el HTML que trae el mensaje de Teams:

```
@trim(replace(replace(replace(replace(replace(coalesce(triggerOutputs()?['body/body/content'], ''), '<br>', ' '), '</div>', ' '), '<div>', ''), '&nbsp;', ' '), '&amp;', '&'))
```

`Descripcion_del_incidente` — el texto que va al campo `description`. Pegar tal cual,
respetando los saltos de línea:

```
@{outputs('Datos_del_formulario')?['detalle']}

------------------------------------------------------------
ORIGEN: Microsoft Teams - canal de reporte de incidentes
Usuario: @{triggerOutputs()?['body/from/user/displayName']} (@{coalesce(outputs('Perfil_del_usuario')?['body/mail'], 'sin mail')})
Área: @{coalesce(outputs('Perfil_del_usuario')?['body/department'], '-')}
Puesto: @{coalesce(outputs('Perfil_del_usuario')?['body/jobTitle'], '-')}
Servicio afectado: @{coalesce(outputs('Datos_del_formulario')?['servicio'], '-')}
Fecha del reporte: @{triggerOutputs()?['body/createdDateTime']}
Mensaje original: @{outputs('Mensaje_original_en_texto')}
Hilo de Teams: @{triggerOutputs()?['body/webUrl']}
```

El enlace al hilo es lo que más agradece la mesa de ayuda: con un clic vuelven a la
conversación original.

---

## Paso 12 · `Filtrar_adjuntos_de_imagen`

**Operaciones de datos → Filtrar matriz**

| Campo | Valor |
|---|---|
| Desde | `@take(coalesce(triggerOutputs()?['body/attachments'], json('[]')), outputs('Configuracion')['comportamiento']['maxAdjuntos'])` |
| Filtrar | modo avanzado: `@contains(outputs('Configuracion')['comportamiento']['extensionesPermitidas'], toLower(last(split(coalesce(item()?['name'], 'sin.extension'), '.'))))` |

Contempla el caso en que el usuario ya adjuntó la captura en su mensaje inicial: entonces
no hace falta la segunda vuelta.

---

## Paso 13 · `Crear_incidente`

**ServiceNow → Crear registro**

| Campo | Valor |
|---|---|
| Tipo de registro | `incident` (o `@outputs('Configuracion')['servicenow']['tabla']`) |

Después de elegir el tipo de registro, el diseñador muestra los campos de la tabla.
Usá **Mostrar todo** / **Agregar parámetro nuevo** para que aparezcan estos:

| Campo de ServiceNow | Valor |
|---|---|
| `short_description` | `@substring(outputs('Datos_del_formulario')?['titulo'], 0, min(length(outputs('Datos_del_formulario')?['titulo']), 100))` |
| `description` | `@outputs('Descripcion_del_incidente')` |
| `category` | `@outputs('Configuracion')['servicenow']['categoria']` |
| `subcategory` | `@outputs('Configuracion')['servicenow']['subcategoria']` |
| `caller_id` | `@outputs('Caller_sys_id')` |
| `contact_type` | `@outputs('Configuracion')['servicenow']['contactType']` |
| `urgency` | `@outputs('Datos_del_formulario')?['urgencia']` |
| `impact` | `@outputs('Datos_del_formulario')?['impacto']` |
| `assignment_group` | `@outputs('Configuracion')['servicenow']['assignmentGroupSysId']` |
| `correlation_id` | `@triggerOutputs()?['body/id']` |
| `correlation_display` | `@outputs('Configuracion')['servicenow']['correlationDisplay']` |

**`correlation_id` es el campo clave del diseño.** Guarda el ID del mensaje raíz de
Teams y es con lo que el flujo 2 encuentra este incidente. Si lo omitís, la captura
nunca se va a poder adjuntar.

No mandes `priority`: la calcula ServiceNow con la matriz de urgencia × impacto
(ver `docs/03`, sección 3.4).

---

## Paso 14 · `Numero_incidente` y `SysId_incidente`

Dos **Redactar**:

```
@coalesce(body('Crear_incidente')?['result']?['number'], body('Crear_incidente')?['number'], 'sin número')
```
```
@coalesce(body('Crear_incidente')?['result']?['sys_id'], body('Crear_incidente')?['sys_id'])
```

El `coalesce` cubre las dos formas en que el conector puede devolver el registro
(envuelto en `result` o no), que varía entre versiones del conector.

---

## Paso 15 · `Hay_captura_adjunta`

**Condición**:

| Izquierda | Operador | Derecha |
|---|---|---|
| `@length(body('Filtrar_adjuntos_de_imagen'))` | es mayor que | `0` |

### Rama "Si es verdadero"

**15a. `Adjuntar_cada_captura`** — Control → **Aplicar a cada uno**, sobre
`@body('Filtrar_adjuntos_de_imagen')`.
En `···` → **Configuración** → **Control de simultaneidad** = **1**
(subir de a un archivo evita errores de bloqueo en `sys_attachment`).

Adentro, dos acciones:

**`Descargar_archivo_de_SharePoint`** — SharePoint → *Obtener contenido del archivo mediante la ruta de acceso*:

| Campo | Valor |
|---|---|
| Dirección del sitio | `@outputs('Configuracion')['teams']['sitioSharePoint']` |
| Ruta de acceso del archivo | `@decodeUriComponent(replace(uriPath(item()?['contentUrl']), uriPath(outputs('Configuracion')['teams']['sitioSharePoint']), ''))` |

Esa expresión convierte la URL absoluta del adjunto
(`https://empresa.sharepoint.com/sites/Soporte/Shared%20Documents/Incidentes/captura.png`)
en la ruta relativa al sitio que espera SharePoint
(`/Shared Documents/Incidentes/captura.png`).

**`Adjuntar_a_ServiceNow`** — acción `CrearAdjunto` del conector personalizado
(ver [`connectors/servicenow-attachments/README.md`](../connectors/servicenow-attachments/README.md)):

| Campo | Valor |
|---|---|
| Tabla | `@outputs('Configuracion')['servicenow']['tabla']` |
| sys_id del registro | `@outputs('SysId_incidente')` |
| Nombre del archivo | `@item()?['name']` |
| Tipo de contenido | `application/octet-stream` |
| Contenido del archivo | `@body('Descargar_archivo_de_SharePoint')` |

**15b. `Confirmacion_con_captura`** — Teams → *Responder con un mensaje en un canal*,
`Id. de mensaje` = `@triggerOutputs()?['body/id']`, con el bloque 2 de
`cards/mensajes-en-hilo.md`.

### Rama "Si es falso"

**`Confirmacion_y_pedido_de_captura`** — misma acción, con el bloque 3 de
`cards/mensajes-en-hilo.md`, que confirma el número de incidente y pide la captura.

Acá termina el `Alcance_Proceso`.

---

## Paso 16 · Manejo de errores (fuera del ámbito)

Estas cuatro acciones van **después** de `Alcance_Proceso`, al mismo nivel.

**16a. `Errores_detectados`** — Filtrar matriz:

| Campo | Valor |
|---|---|
| Desde | `@result('Alcance_Proceso')` |
| Filtrar | `@equals(item()?['status'], 'Failed')` |

`···` → **Configurar ejecución después** → destildar *tiene éxito*, tildar
**ha fallado** y **se ha agotado el tiempo de espera**.

**16b. `Aviso_de_error_al_usuario`** — Teams, responder en el hilo con el bloque 7 de
`cards/mensajes-en-hilo.md`. Al usuario **no** se le muestra el detalle técnico: puede
contener nombres de tablas, usuarios o URLs internas.

**16c. `Notificar_a_soporte`** — Teams → *Publicar mensaje en un chat o canal*, al canal
privado de soporte (`canalSoporteId`), con el detalle completo del error. Configurar
ejecución después: **tiene éxito**, **ha fallado** y **se ha omitido**.

**16d. `Terminar_con_error`** — Control → **Finalizar**, estado `Con errores`, para que la
ejecución quede marcada como fallida en el historial y aparezca en los análisis del flujo.

---

## Paso 17 · Guardar y probar

**Guardar**. Después de guardar, hacé `···` → **Ver código** y verificá dos cosas:

- Las cuatro condiciones de desencadenador están presentes.
- La acción `Formulario_reporte` tiene `"limit": { "timeout": "PT8H" }`.

Después seguí con [`docs/07-pruebas.md`](07-pruebas.md).

> **No habilites el canal para todos todavía.** Probá primero con dos o tres personas del
> equipo. Un bucle infinito en un canal con 200 personas es difícil de explicar.
