# 6. Expresiones, listas para copiar

Todas las expresiones del proyecto en un solo lugar. Se pegan en el cuadro
**Expresión** del selector de contenido dinámico, **sin** el `@` inicial
(el diseñador lo agrega solo). En la vista de código sí llevan `@`.

---

## 6.1 Salidas del disparador de Teams

| Dato | Expresión |
|---|---|
| ID del mensaje | `triggerOutputs()?['body/id']` |
| ID del mensaje raíz (si es respuesta) | `triggerOutputs()?['body/replyToId']` |
| Texto del mensaje (HTML) | `triggerOutputs()?['body/body/content']` |
| Nombre del autor | `triggerOutputs()?['body/from/user/displayName']` |
| Object ID del autor | `triggerOutputs()?['body/from/user/id']` |
| Fecha de creación | `triggerOutputs()?['body/createdDateTime']` |
| Enlace al mensaje | `triggerOutputs()?['body/webUrl']` |
| Adjuntos (matriz) | `triggerOutputs()?['body/attachments']` |
| Nombre del primer adjunto | `first(triggerOutputs()?['body/attachments'])?['name']` |
| URL del primer adjunto | `first(triggerOutputs()?['body/attachments'])?['contentUrl']` |

> Los nombres de las propiedades pueden variar levemente entre versiones del conector.
> La forma segura de confirmarlos: ejecutá el flujo una vez, abrí el historial, expandí
> el disparador y mirá la **Salida sin procesar**. Ahí está el JSON exacto que llega.

---

## 6.2 Condiciones de desencadenador

### Flujo 1 (mensajes raíz)

```
@empty(coalesce(triggerOutputs()?['body/replyToId'], ''))
@not(equals(toLower(coalesce(triggerOutputs()?['body/from/user/id'], '')), 'object-id-cuenta-servicio'))
@not(contains(coalesce(triggerOutputs()?['body/body/content'], ''), '<!-- BIC -->'))
@not(empty(coalesce(triggerOutputs()?['body/from/user/id'], '')))
```

### Flujo 2 (respuestas con adjuntos)

```
@not(empty(coalesce(triggerOutputs()?['body/replyToId'], '')))
@greater(length(coalesce(triggerOutputs()?['body/attachments'], json('[]'))), 0)
@not(equals(toLower(coalesce(triggerOutputs()?['body/from/user/id'], '')), 'object-id-cuenta-servicio'))
@not(contains(coalesce(triggerOutputs()?['body/body/content'], ''), '<!-- BIC -->'))
```

**Cada condición va en su propia línea del cuadro de condiciones.** Se evalúan con Y
lógico. Si las juntás en una sola con `and(...)` también funciona, pero cuando falla es
mucho más difícil saber cuál de las cuatro descartó el mensaje.

---

## 6.3 Lectura de la configuración

```
outputs('Configuracion')['teams']['teamId']
outputs('Configuracion')['teams']['channelId']
outputs('Configuracion')['teams']['sitioSharePoint']
outputs('Configuracion')['teams']['canalSoporteId']
outputs('Configuracion')['servicenow']['instancia']
outputs('Configuracion')['servicenow']['tabla']
outputs('Configuracion')['servicenow']['categoria']
outputs('Configuracion')['servicenow']['callerFallbackSysId']
outputs('Configuracion')['servicenow']['correlationDisplay']
outputs('Configuracion')['comportamiento']['maxAdjuntos']
outputs('Configuracion')['comportamiento']['extensionesPermitidas']
```

Se usa `['clave']` y no `?['clave']` a propósito: si falta una clave de configuración,
querés que el flujo falle en el primer uso, no que siga con un valor vacío y cree
incidentes mal formados.

---

## 6.4 Datos del formulario

```
outputs('Formulario_reporte')?['body/data']
outputs('Datos_del_formulario')?['titulo']
outputs('Datos_del_formulario')?['detalle']
outputs('Datos_del_formulario')?['servicio']
outputs('Datos_del_formulario')?['urgencia']
outputs('Datos_del_formulario')?['impacto']
outputs('Datos_del_formulario')?['confirmaCaptura']
```

Quién respondió la tarjeta:

```
outputs('Formulario_reporte')?['body/responder/id']
outputs('Formulario_reporte')?['body/responder/displayName']
outputs('Formulario_reporte')?['body/responder/email']
```

Título recortado a 100 caracteres (`short_description` no admite más):

```
substring(outputs('Datos_del_formulario')?['titulo'], 0, min(length(outputs('Datos_del_formulario')?['titulo']), 100))
```

---

## 6.5 ServiceNow

`caller_id` con respaldo:

```
if(greater(length(coalesce(body('Buscar_usuario_en_ServiceNow')?['result'], json('[]'))), 0), first(body('Buscar_usuario_en_ServiceNow')?['result'])?['sys_id'], outputs('Configuracion')['servicenow']['callerFallbackSysId'])
```

Consulta de usuario por mail:

```
concat('email=', toLower(coalesce(outputs('Perfil_del_usuario')?['body/mail'], '')), '^active=true')
```

Consulta del incidente por hilo:

```
concat('correlation_id=', triggerOutputs()?['body/replyToId'], '^correlation_display=', outputs('Configuracion')['servicenow']['correlationDisplay'], '^ORDERBYDESCsys_created_on')
```

Número y sys_id devueltos por *Crear registro*:

```
coalesce(body('Crear_incidente')?['result']?['number'], body('Crear_incidente')?['number'], 'sin número')
coalesce(body('Crear_incidente')?['result']?['sys_id'], body('Crear_incidente')?['sys_id'])
```

Enlace directo al incidente:

```
concat(outputs('Configuracion')['servicenow']['instancia'], '/nav_to.do?uri=incident.do?sys_id=', outputs('SysId_incidente'))
```

Enlace al portal de autoservicio (si preferís mandar al usuario ahí en vez de a la vista técnica):

```
concat(outputs('Configuracion')['servicenow']['instancia'], '/sp?id=ticket&table=incident&sys_id=', outputs('SysId_incidente'))
```

---

## 6.6 Adjuntos

Filtrar solo imágenes:

```
contains(outputs('Configuracion')['comportamiento']['extensionesPermitidas'], toLower(last(split(coalesce(item()?['name'], 'sin.extension'), '.'))))
```

Limitar la cantidad de adjuntos procesados:

```
take(coalesce(triggerOutputs()?['body/attachments'], json('[]')), outputs('Configuracion')['comportamiento']['maxAdjuntos'])
```

**Ruta relativa al sitio de SharePoint** (la expresión más importante y menos obvia del
proyecto):

```
decodeUriComponent(replace(uriPath(item()?['contentUrl']), uriPath(outputs('Configuracion')['teams']['sitioSharePoint']), ''))
```

Paso a paso, con `contentUrl` =
`https://empresa.sharepoint.com/sites/Soporte/Shared%20Documents/Incidentes/error%20SAP.png`
y `sitioSharePoint` = `https://empresa.sharepoint.com/sites/Soporte`:

| Paso | Resultado |
|---|---|
| `uriPath(contentUrl)` | `/sites/Soporte/Shared%20Documents/Incidentes/error%20SAP.png` |
| `uriPath(sitioSharePoint)` | `/sites/Soporte` |
| `replace(...)` | `/Shared%20Documents/Incidentes/error%20SAP.png` |
| `decodeUriComponent(...)` | `/Shared Documents/Incidentes/error SAP.png` |

Que es exactamente lo que espera el campo *Ruta de acceso del archivo* de SharePoint.

> Si la biblioteca del sitio está en otro idioma, la ruta va a decir `/Documentos compartidos/...`
> en vez de `/Shared Documents/...`. La expresión funciona igual porque toma la ruta real
> de la URL en vez de construirla.

Extensión del archivo en minúsculas:

```
toLower(last(split(item()?['name'], '.')))
```

---

## 6.7 Manejo de errores

Acciones fallidas dentro de un ámbito:

```
result('Alcance_Proceso')
```

Filtrar solo las fallidas:

```
equals(item()?['status'], 'Failed')
```

Primer error, para el mensaje a soporte:

```
first(body('Errores_detectados'))?['name']
first(body('Errores_detectados'))?['error']?['message']
first(body('Errores_detectados'))?['error']?['code']
```

Identificador de la ejecución (el que se le muestra al usuario como referencia):

```
workflow()?['run']?['name']
```

Enlace directo al historial de esa ejecución, útil en el mensaje a soporte:

```
concat('https://make.powerautomate.com/environments/', workflow()?['tags']?['environmentName'], '/flows/', workflow()?['name'], '/runs/', workflow()?['run']?['name'])
```

---

## 6.8 Funciones que conviene tener a mano

| Función | Para qué sirve acá |
|---|---|
| `coalesce(a, b, c)` | Primer valor no nulo. Casi todas las expresiones del proyecto lo usan para tolerar campos ausentes. |
| `json('[]')` | Matriz vacía literal. `coalesce(algo, json('[]'))` evita que `length()` explote con un nulo. |
| `?['clave']` | Acceso seguro: devuelve nulo en vez de fallar si la propiedad no existe. |
| `empty()` / `length()` | Chequear texto o matrices vacíos. |
| `toLower()` | Comparar IDs y mails. Los object ID de Entra pueden llegar en mayúsculas. |
| `uriPath()` | Extraer la ruta de una URL sin parsear a mano. |
| `decodeUriComponent()` | Convertir `%20` en espacios. |
| `take(matriz, n)` | Limitar la cantidad de elementos procesados. |
| `result('Ambito')` | Resultado de cada acción de un ámbito. Solo funciona en acciones que corren *después* del ámbito. |
