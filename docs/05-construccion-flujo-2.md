# 5. Construcción del flujo 2 · Captura de pantalla

Flujo: **BIC-02 Captura de pantalla**
Referencia: [`flows/BIC-02-captura-pantalla.json`](../flows/BIC-02-captura-pantalla.json)

Este flujo se dispara cuando alguien responde **dentro de un hilo** del canal
**adjuntando un archivo**. Busca el incidente que el flujo 1 creó para ese hilo y le
adjunta la imagen.

Es mucho más corto que el flujo 1.

---

## Paso 1 · Disparador

**Cuando se publica un mensaje nuevo en un canal**, mismo equipo y mismo canal que el flujo 1.

### Condiciones de desencadenador

`···` → **Configuración** → **Condiciones de desencadenador**. Son las **opuestas** a las
del flujo 1:

```
@not(empty(coalesce(triggerOutputs()?['body/replyToId'], '')))
```
```
@greater(length(coalesce(triggerOutputs()?['body/attachments'], json('[]'))), 0)
```
```
@not(equals(toLower(coalesce(triggerOutputs()?['body/from/user/id'], '')), 'OBJECT_ID_DE_LA_CUENTA_DE_SERVICIO_EN_MINUSCULAS'))
```
```
@not(contains(coalesce(triggerOutputs()?['body/body/content'], ''), '<!-- BIC -->'))
```

1. Solo respuestas dentro de un hilo.
2. Solo mensajes **con archivos adjuntos**. Sin esto, cada comentario del hilo dispararía
   una consulta a ServiceNow al pedo.
3. y 4. Las mismas dos barreras anti-bucle del flujo 1.

### Control de simultaneidad

**Activado**, grado de paralelismo **25**. Mismo criterio y misma advertencia de
irreversibilidad que en el flujo 1.

---

## Paso 2 · `Configuracion`

**Redactar** con el **mismo objeto** que en el flujo 1.

> Sí, está duplicado. Power Automate no tiene variables compartidas entre flujos sin
> Dataverse. Si te molesta la duplicación y tenés Dataverse disponible, mirá
> [`docs/09-importar-solucion.md`](09-importar-solucion.md): con una solución podés usar
> **variables de entorno**, que sí se comparten. Para dos flujos, duplicar es más simple.
>
> Lo que **no** hay que hacer es dejar los valores dispersos por las acciones: cuando
> cambie la instancia de ServiceNow vas a tener que buscarlos uno por uno.

---

## Paso 3 · `Buscar_incidente_del_hilo`

**ServiceNow → Obtener registros**

| Campo | Valor |
|---|---|
| Tipo de registro | `@outputs('Configuracion')['servicenow']['tabla']` |
| Consulta | `@concat('correlation_id=', triggerOutputs()?['body/replyToId'], '^correlation_display=', outputs('Configuracion')['servicenow']['correlationDisplay'], '^ORDERBYDESCsys_created_on')` |
| Campos | `sys_id,number,short_description,state` |
| Límite | `1` |
| Excluir vínculo de referencia | Sí |

`replyToId` es el ID del mensaje raíz del hilo, que es exactamente lo que el flujo 1
guardó en `correlation_id`. El filtro por `correlation_display` evita chocar con
incidentes creados por otras integraciones que también usen `correlation_id`.

---

## Paso 4 · `Existe_incidente`

**Condición**:

| Izquierda | Operador | Derecha |
|---|---|---|
| `@length(coalesce(body('Buscar_incidente_del_hilo')?['result'], json('[]')))` | es mayor que | `0` |

- Rama "verdadero": **vacía**.
- Rama "falso": **Control → Finalizar**, estado `Cancelado` (nombre `Terminar_sin_incidente`).

Alguien puede adjuntar un archivo en un hilo cualquiera del canal que no corresponda a un
reporte. En ese caso el flujo se cancela sin decir nada. Se usa `Cancelado` y no
`Con errores` a propósito: no es una falla, es un caso normal, y no debe ensuciar el
panel de fallas del flujo.

---

## Paso 5 · `Incidente`, `Numero_incidente`, `SysId_incidente`

Tres **Redactar** encadenados:

```
@first(body('Buscar_incidente_del_hilo')?['result'])
```
```
@outputs('Incidente')?['number']
```
```
@outputs('Incidente')?['sys_id']
```

---

## Paso 6 · `Filtrar_adjuntos_de_imagen`

**Filtrar matriz**, igual que en el flujo 1:

| Campo | Valor |
|---|---|
| Desde | `@take(coalesce(triggerOutputs()?['body/attachments'], json('[]')), outputs('Configuracion')['comportamiento']['maxAdjuntos'])` |
| Filtrar | `@contains(outputs('Configuracion')['comportamiento']['extensionesPermitidas'], toLower(last(split(coalesce(item()?['name'], 'sin.extension'), '.'))))` |

El disparador ya garantizó que hay adjuntos, pero no que sean imágenes: alguien puede
adjuntar un `.docx` o un `.zip`.

---

## Paso 7 · `Hay_imagenes_validas`

**Condición**: `@length(body('Filtrar_adjuntos_de_imagen'))` **es mayor que** `0`.

### Rama "Si es verdadero"

**7a. `Adjuntar_cada_captura`** — **Aplicar a cada uno** sobre
`@body('Filtrar_adjuntos_de_imagen')`, con **control de simultaneidad = 1**.

Adentro, las mismas dos acciones del flujo 1 (paso 15a):

- `Descargar_archivo_de_SharePoint`
- `Adjuntar_a_ServiceNow`

**7b. `Registrar_en_el_incidente`** — ServiceNow → **Actualizar registro**:

| Campo | Valor |
|---|---|
| Tipo de registro | `@outputs('Configuracion')['servicenow']['tabla']` |
| Id. del sistema | `@outputs('SysId_incidente')` |
| `work_notes` | `@concat('Captura de pantalla adjuntada desde Teams por ', triggerOutputs()?['body/from/user/displayName'], ' (', string(length(body('Filtrar_adjuntos_de_imagen'))), ' archivo/s).')` |

Escribir en `work_notes` deja el rastro visible en la línea de tiempo del incidente y,
según la configuración de notificaciones de la instancia, avisa al asignado de que llegó
información nueva.

**7c. `Confirmar_captura_recibida`** — Teams → *Responder con un mensaje en un canal*:

| Campo | Valor |
|---|---|
| Id. de mensaje | `@triggerOutputs()?['body/replyToId']` |
| Mensaje | bloque 4 de [`cards/mensajes-en-hilo.md`](../cards/mensajes-en-hilo.md) |

Ojo con el `Id. de mensaje`: acá va `replyToId` (la **raíz** del hilo), no `id`. Si
pusieras `id` estarías intentando responder a una respuesta, y Teams no anida más de un
nivel.

### Rama "Si es falso"

**`Avisar_formato_no_valido`** — Teams, misma acción, `Id. de mensaje` =
`@triggerOutputs()?['body/replyToId']`, con el bloque 5 de `cards/mensajes-en-hilo.md`.

Este mensaje es el que va a atrapar el caso de la imagen pegada con Ctrl+V… salvo que en
ese caso **el disparador ni siquiera se activa**, porque el mensaje no tiene adjuntos.
Por eso la insistencia con el clip 📎 en la tarjeta y en el mensaje de pedido. Si querés
cubrirlo del todo, ver la mejora opcional de abajo.

---

## Mejora opcional · Detectar la imagen pegada y avisar

Si en las pruebas ves que mucha gente pega la imagen igual, se puede agregar un tercer
flujo muy simple que la detecte y le explique al usuario qué hacer:

- **Disparador**: mensaje nuevo en el canal.
- **Condiciones**:
  ```
  @not(empty(coalesce(triggerOutputs()?['body/replyToId'], '')))
  ```
  ```
  @equals(length(coalesce(triggerOutputs()?['body/attachments'], json('[]'))), 0)
  ```
  ```
  @contains(coalesce(triggerOutputs()?['body/body/content'], ''), '<img ')
  ```
  ```
  @not(contains(coalesce(triggerOutputs()?['body/body/content'], ''), '<!-- BIC -->'))
  ```
- **Acción única**: responder en el hilo:
  > ⚠️ Veo que pegaste una imagen en el mensaje. Así no la puedo recuperar. Volvé a
  > subirla con el clip 📎 (**Adjuntar › Cargar desde este dispositivo**) como archivo.

Es la mejora con mejor relación esfuerzo/beneficio de todo el proyecto. Recomiendo
agregarla después de la primera semana en producción, cuando ya sepas si el problema
aparece en tu organización.

---

## Paso 8 · Guardar y probar

**Guardar** y seguir con [`docs/07-pruebas.md`](07-pruebas.md).
