# 8. Solución de problemas

Ordenado por probabilidad de que te pase.

---

## Síntoma 1 · El bot se responde a sí mismo / cientos de ejecuciones

**Acción inmediata:** desactivá los dos flujos desde la lista de flujos
(`···` → **Desactivar**). No pierdas tiempo diagnosticando con el bucle corriendo.

**Causa:** falta o falla la condición de desencadenador del marcador.

**Revisá:**

1. Que la condición esté cargada en **Configuración → Condiciones de desencadenador**,
   no dentro del flujo. Una condición interna igual dispara la ejecución.
2. Que el marcador de los mensajes del bot sea **idéntico** al de la condición.
   `<!-- BIC -->` con un espacio de cada lado, exacto.
3. Que el HTML del mensaje se haya guardado con el marcador. En el historial, mirá la
   **entrada** de la acción `Acuse_de_recibo`: si el editor lo eliminó al pasar de vista
   HTML a vista enriquecida, volvé a pegarlo con el botón `</>` y guardá sin volver a la
   vista enriquecida.
4. Que el object ID de la cuenta de servicio esté **en minúsculas** en la condición
   (se compara con `toLower()`).

**Después de arreglar:** borrá las ejecuciones en curso si quedaron encoladas
(`···` → **Cancelar** sobre las ejecuciones en ejecución) antes de reactivar.

---

## Síntoma 2 · El flujo no se dispara con ningún mensaje

Verificá en orden:

1. **¿El flujo está activado?** Después de guardar, un flujo nuevo puede quedar
   desactivado.
2. **¿La cuenta dueña del flujo es miembro del equipo?** Es la causa más frecuente. Si no
   es miembro, el disparador no ve nada y no da error: simplemente no pasa nada.
3. **¿Equipo y canal correctos?** En la vista de código, comprobá `poller/groupId` y
   `poller/channelId` contra los IDs reales.
4. **¿Alguna condición de desencadenador está descartando todo?** Sacalas todas
   temporalmente, mandá un mensaje, y volvé a agregarlas de a una hasta encontrar cuál
   filtra de más. La más habitual: el object ID mal copiado (con llaves `{}`, con
   mayúsculas, o el ID de la aplicación en vez del del usuario).
5. **¿Esperaste un minuto?** El disparador sondea; no es instantáneo.
6. **¿La conexión de Teams está sana?** *Datos → Conexiones*: si aparece
   "Se requiere corregir", volvé a autenticarla.

---

## Síntoma 3 · "El aprovisionamiento de la conexión ha fallado" / la conexión pide reautenticación seguido

Pasa cuando el dueño del flujo es una persona y le cambió la contraseña, le expiró el
token o le sacaron la licencia.

**Solución:** pasá los flujos a una cuenta de servicio (`docs/02`, sección 2.2) y
recreá las conexiones con esa cuenta. Si la política del tenant fuerza MFA en la cuenta
de servicio, hay que exceptuarla o usar una identidad administrada donde esté disponible.

---

## Síntoma 4 · La tarjeta se publica pero el flujo no sigue

La acción "esperar una respuesta" queda esperando indefinidamente.

- **La tarjeta no tiene ningún `Action.Submit`.** Sin botón de envío, el flujo no recibe
  nada nunca. Verificá que el bloque `actions` de la tarjeta esté presente.
- **La tarjeta tiene un error de sintaxis** y Teams la muestra como texto plano o vacía.
  Pegá el JSON en [adaptivecards.io/designer](https://adaptivecards.io/designer/)
  (elegí *Microsoft Teams* como host) para validarla. Ojo: las expresiones `@{...}` del
  proyecto van a aparecer como texto literal ahí; eso es normal.
- **El usuario ya la respondió pero desde otro cliente.** Las tarjetas en el cliente móvil
  a veces no refrescan el estado; el flujo sí recibió la respuesta. Mirá el historial.

---

## Síntoma 5 · `caller_id` inválido o el incidente se crea sin solicitante

- El campo `caller_id` espera un **sys_id**, no un mail ni un nombre. Verificá que
  `Caller_sys_id` devuelva un GUID de 32 caracteres.
- El mail de Entra no coincide con el de `sys_user`. Mirá la salida de
  `Buscar_usuario_en_ServiceNow`: si `result` viene vacío, el problema es el mapeo.
  Probá con `user_name=` (`docs/04`, paso 10).
- El `callerFallbackSysId` está vacío o mal copiado, así que cuando no encuentra al
  usuario manda una cadena vacía.

---

## Síntoma 6 · La categoría queda vacía en ServiceNow

Estás mandando la **etiqueta** en vez del **valor interno**. `Software` no es lo mismo
que `software`. Ver `docs/03`, sección 3.3.

Lo mismo aplica a `urgency` e `impact`: van `"1"`, `"2"`, `"3"`, no `"Alta"`.

---

## Síntoma 7 · Falla la descarga del archivo de SharePoint (404)

La expresión de la ruta es lo primero a revisar. Poné un **Redactar** temporal justo antes
de la descarga con:

```
@decodeUriComponent(replace(uriPath(item()?['contentUrl']), uriPath(outputs('Configuracion')['teams']['sitioSharePoint']), ''))
```

Ejecutá y mirá qué devuelve. Tiene que ser algo como
`/Shared Documents/NombreDelCanal/archivo.png`.

Causas típicas:

| Causa | Cómo se ve | Solución |
|---|---|---|
| `sitioSharePoint` con barra final | la ruta empieza con `//` | Sacar la barra final. |
| `sitioSharePoint` apunta a la biblioteca y no al sitio | la ruta pierde `/Shared Documents` | Debe terminar en `/sites/NombreDelSitio`. |
| Biblioteca en español | la ruta dice `/Documentos compartidos/...` | Correcto, no lo toques: la expresión toma la ruta real. |
| El archivo se subió a la carpeta personal del usuario | la ruta apunta a otro sitio | Pasa cuando se adjunta desde OneDrive en vez del dispositivo. Pedir que suban el archivo desde el equipo. |
| Falta de permisos | 403 en vez de 404 | La cuenta de servicio tiene que ser miembro del equipo. |

---

## Síntoma 8 · El adjunto falla en ServiceNow

| Código | Significado | Solución |
|---|---|---|
| `401` | Credenciales inválidas | Recrear la conexión del conector personalizado. |
| `403` | Sin permiso sobre `sys_attachment` | Revisar `glide.attachment.role` y las ACL. Ver `docs/03`, sección 3.1. |
| `400` | Falta `table_sys_id` o `file_name` | Verificar que `SysId_incidente` no esté vacío. |
| `413` | Archivo demasiado grande | Revisar `glide.attachment.max_size`. |
| Se adjunta pero está corrupto | El binario se mandó como texto | El cuerpo tiene que ser `@body('Descargar_archivo_de_SharePoint')` directo, sin `string()`, sin `base64()` y sin comillas alrededor. |

Probá siempre primero con `curl` (`docs/03`, sección 3.1). Si `curl` funciona y el flujo
no, el problema está en el flujo; si `curl` tampoco, el problema está en ServiceNow.

---

## Síntoma 9 · La captura llega pero no se adjunta a ningún incidente

El flujo 2 corre y se cancela sin hacer nada. Causas:

1. **El incidente no tiene `correlation_id`.** Mirá el incidente en ServiceNow: si el
   campo está vacío, el flujo 1 no lo está escribiendo. Es la causa más común.
2. **El usuario adjuntó la captura antes de completar la tarjeta** (caso C5 de las
   pruebas): cuando llegó el archivo, el incidente todavía no existía.
3. **El `correlation_display` no coincide** entre los dos flujos. Los dos objetos
   `Configuracion` tienen que tener el mismo valor.
4. **Respondió en el hilo equivocado.** `replyToId` apunta a otro mensaje raíz.

Para diagnosticar: en el historial del flujo 2, mirá la entrada de
`Buscar_incidente_del_hilo` y copiá la consulta generada. Pegala en ServiceNow en el
filtro de la lista de incidentes y fijate si devuelve algo.

---

## Síntoma 10 · Los reportes se procesan de a uno / la gente espera

Falta el control de simultaneidad en el disparador (`docs/04`, paso 1b).

Recordá: una vez activado no se puede desactivar, solo cambiar el número. Si necesitás
volver atrás, hay que recrear el flujo. Por eso conviene activarlo desde el principio y
no "probar sin él".

---

## Síntoma 11 · El mensaje del bot muestra etiquetas HTML

Pegaste el HTML en la vista de texto enriquecido en vez de la vista de código.
En el editor del campo *Mensaje*, botón `</>` y pegar ahí. Después **no** vuelvas a la
vista enriquecida antes de guardar: el editor reescapa el contenido.

---

## Síntoma 12 · "Flow checker" marca advertencias

Las habituales en este proyecto y qué hacer:

| Advertencia | Qué hacer |
|---|---|
| "Acción sin usar" sobre las ramas vacías de `Validar_que_responde_el_autor` / `Existe_incidente` | Ignorar: la rama vacía es intencional. |
| "El flujo usa conectores premium" | Correcto, ver `docs/01`, sección 1.8. |
| "Este flujo puede provocar un bucle infinito" | Confirmá que las condiciones de desencadenador estén cargadas y seguí. El verificador no las evalúa. |
| "Nombre de acción con caracteres especiales" | Los nombres de este proyecto usan guiones bajos justamente por eso. Si renombraste algo con espacios o acentos, arreglalo. |

---

## Cómo diagnosticar cualquier otra cosa

1. **Historial de ejecuciones** (`···` sobre el flujo → *Ejecuciones*). Abrí la que falló.
2. Expandí la acción marcada en rojo y leé **Entradas** y **Salidas**.
3. Si el problema está en el disparador, mirá su **Salida sin procesar**: ahí ves el JSON
   exacto que mandó Teams, con los nombres reales de las propiedades.
4. Para probar una expresión sin ejecutar todo el flujo, agregá un **Redactar** temporal
   con solo esa expresión y ejecutá. Es la forma más rápida de aislar un problema.
5. Si un valor llega vacío, subí por la cadena: ¿está vacío en `Datos_del_formulario`?
   ¿Y en la salida cruda de `Formulario_reporte`? El punto donde deja de estar es el
   problema real.
