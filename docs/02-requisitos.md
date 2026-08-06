# 2. Requisitos y datos a juntar antes de empezar

## 2.1 Licencias y permisos

| Necesidad | Detalle |
|---|---|
| **Power Automate Premium** | Para la cuenta que va a ser dueña de los flujos. El conector de ServiceNow y los conectores personalizados son premium. |
| **Miembro del equipo de Teams** | La cuenta dueña de los flujos tiene que ser **miembro del equipo** donde está el canal. Si no, el disparador no ve los mensajes. |
| **Permiso de escritura en el sitio de SharePoint del equipo** | Se cumple automáticamente por ser miembro del equipo. |
| **Usuario de integración en ServiceNow** | Con permisos de creación en `incident`, lectura en `sys_user` y escritura en `sys_attachment`. Ver `docs/03`. |
| **Creación de conectores personalizados en el entorno** | Si está bloqueado por política, usar la opción HTTP descrita en `connectors/servicenow-attachments/README.md`. |

## 2.2 Cuenta de servicio: usala, no uses tu usuario

Los flujos deben ser propiedad de una **cuenta de servicio** (por ejemplo
`svc.botincidentes@empresa.com`), no de una persona.

Motivos concretos:

- Las conexiones de Teams, SharePoint y ServiceNow quedan atadas al usuario que las creó.
  Si esa persona se va o le revocan la licencia, **los flujos se caen**.
- El bot publica mensajes "en nombre de" quien ejecuta el flujo. Con `poster: Flow bot`
  aparece como bot, pero las acciones sobre SharePoint se registran con esa identidad.
- La condición de desencadenador que evita el bucle infinito compara contra el object ID
  de esa cuenta. Tiene que ser estable.

Esa cuenta necesita: licencia de Power Automate Premium, licencia de Teams, y ser
miembro del equipo.

## 2.3 Planilla de datos a completar

Juntá estos valores **antes** de abrir el diseñador. Van todos a la acción
`Configuracion` de los dos flujos.

### Teams / Microsoft 365

| Dato | Cómo obtenerlo | Ejemplo |
|---|---|---|
| `teamId` | En Teams: `···` del equipo → **Obtener vínculo al equipo**. El GUID está en el parámetro `groupId=` de la URL. | `a1b2c3d4-...` |
| `channelId` | `···` del canal → **Obtener vínculo al canal**. Es el tramo `19:...@thread.tacv2` de la URL, **decodificado** (`%3a` → `:`, `%40` → `@`). | `19:abc123@thread.tacv2` |
| `sitioSharePoint` | En el canal → pestaña **Archivos** → **Abrir en SharePoint**. Copiar hasta el nombre del sitio, sin `/Shared Documents`. | `https://empresa.sharepoint.com/sites/Soporte` |
| `canalSoporteId` | Igual que `channelId`, pero del canal privado donde el bot avisa los errores técnicos. | `19:def456@thread.tacv2` |
| `cuentaServicioAadId` | Portal de Entra → Usuarios → la cuenta de servicio → **Id. de objeto**. | `f0e1d2c3-...` |

> **Truco para `channelId` y `teamId`:** también podés crear un flujo temporal con el
> disparador de Teams, elegir el equipo y el canal desde el desplegable, ejecutarlo una
> vez y mirar los IDs en la vista de código (`···` → **Ver código**). Es más rápido que
> decodificar URLs a mano.

### ServiceNow

| Dato | Cómo obtenerlo | Ejemplo |
|---|---|---|
| `instancia` | URL de la instancia, sin barra final. | `https://empresa.service-now.com` |
| `categoria` | El valor **interno** (no la etiqueta) de la categoría que definas. Ver `docs/03`. | `software` |
| `subcategoria` | Opcional. Dejar `""` si no se usa. | `email` |
| `assignmentGroupSysId` | `sys_id` del grupo de asignación. Opcional; dejar `""` para que actúen las reglas de asignación de la instancia. | `287ee6fe...` |
| `callerFallbackSysId` | `sys_id` de un usuario genérico, para cuando el mail de Teams no existe en `sys_user`. | `62826bf0...` |

Para obtener un `sys_id`: abrí el registro en ServiceNow, clic derecho en el
encabezado → **Copy sys_id**.

## 2.4 Configuración del canal de Teams (tu parte)

Recomendaciones para que el diseño funcione bien en la práctica:

1. **Canal exclusivo de reportes.** Ningún otro tipo de conversación: cada mensaje raíz
   dispara un formulario.
2. **Descripción del canal:**
   > Canal exclusivo para reportar incidentes. Escribí tu problema en un mensaje nuevo y
   > el bot te va a enviar un formulario. Adjuntá la captura **con el clip 📎**, no la
   > pegues con Ctrl+V.
3. **Mensaje anclado** con las mismas instrucciones y un ejemplo de reporte bien hecho.
4. **Moderación del canal:** si activás moderación para que los usuarios solo puedan
   iniciar hilos nuevos y no respondan a los ajenos, se reduce mucho el ruido.
   Ojo: la cuenta de servicio tiene que quedar como **moderadora** para poder publicar.
5. **No** uses un canal privado ni compartido para la primera versión. El disparador de
   Teams tiene comportamientos distintos en canales privados y compartidos, y complica
   el diagnóstico.

## 2.5 Límites que conviene conocer

| Límite | Valor | Impacto |
|---|---|---|
| Frecuencia de sondeo del disparador de Teams | ~1 minuto (no es instantáneo) | El acuse de recibo puede tardar hasta un minuto en aparecer. Es esperable, no es una falla. |
| Espera máxima de "esperar una respuesta" | 30 días | Se acota a 8 h en la configuración de la acción. |
| Tamaño de archivo en acciones de Power Automate | 100 MB | Muy por encima de cualquier captura. |
| Tamaño de adjunto en ServiceNow | Según `glide.attachment.max_size` | Verificalo: muchas instancias lo bajan a 5-10 MB. |
| Ejecuciones simultáneas configuradas | 25 | Ver `docs/01`, sección 1.6. |
