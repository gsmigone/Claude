# Mapeo de campos · Teams → ServiceNow (`incident`)

## Campos que escribe el flujo 1

| Campo `incident` | Origen | Expresión / valor |
|---|---|---|
| `short_description` | Campo *Título* de la tarjeta | `substring(outputs('Datos_del_formulario')?['titulo'], 0, min(length(...), 100))` |
| `description` | Campo *Detalle* + bloque de contexto | `outputs('Descripcion_del_incidente')` |
| `category` | Configuración (o tarjeta, si la habilitás) | `outputs('Configuracion')['servicenow']['categoria']` |
| `subcategory` | Configuración | `outputs('Configuracion')['servicenow']['subcategoria']` |
| `caller_id` | `sys_user` resuelto por mail | `outputs('Caller_sys_id')` |
| `contact_type` | Fijo | `chat` |
| `urgency` | Campo *¿Cuánto te afecta?* | `outputs('Datos_del_formulario')?['urgencia']` → `1` \| `2` \| `3` |
| `impact` | Campo *¿A quiénes afecta?* | `outputs('Datos_del_formulario')?['impacto']` → `1` \| `2` \| `3` |
| `assignment_group` | Configuración (opcional) | `outputs('Configuracion')['servicenow']['assignmentGroupSysId']` |
| `correlation_id` | **ID del mensaje raíz de Teams** | `triggerOutputs()?['body/id']` |
| `correlation_display` | Fijo | `Teams-BotIncidentes` |

## Campos que escribe el flujo 2

| Campo | Valor |
|---|---|
| `work_notes` | `Captura de pantalla adjuntada desde Teams por <nombre> (<n> archivo/s).` |
| *(adjunto)* | Registro en `sys_attachment` vía Attachment API |

## Campos que el flujo NO escribe a propósito

| Campo | Por qué |
|---|---|
| `priority` | La calcula ServiceNow con la matriz urgencia × impacto. Escribirla generaría inconsistencia. |
| `state` | Queda en el valor por defecto de la instancia (normalmente *New*). Cambiarlo desde el bot saltea el flujo de trabajo del proceso. |
| `opened_by` | Lo completa ServiceNow con el usuario de integración. Es correcto: quien *abrió* el registro es la integración; quien *reporta* es `caller_id`. |
| `assigned_to` | Lo define la mesa de ayuda o las reglas de asignación. |
| `cmdb_ci` | Requeriría que el usuario elija un elemento de configuración, cosa que no sabe hacer. El campo *Servicio afectado* de la tarjeta va como texto en `description`. |

## Contenido del campo `description`

```
<detalle escrito por el usuario en la tarjeta>

------------------------------------------------------------
ORIGEN: Microsoft Teams - canal de reporte de incidentes
Usuario: Juan Pérez (juan.perez@empresa.com)
Área: Administración
Puesto: Analista de cuentas a pagar
Servicio afectado: SAP
Fecha del reporte: 2026-03-14T13:22:05.123Z
Mensaje original: No puedo entrar a SAP desde ayer a la tarde
Hilo de Teams: https://teams.microsoft.com/l/message/19%3A...
```

El **enlace al hilo** es la parte más útil para la mesa de ayuda: permite volver a la
conversación y pedir aclaraciones ahí mismo, sin cambiar de herramienta.

## Si querés llevar el *Servicio afectado* a un campo propio

1. En ServiceNow, creá un campo de texto en `incident`, por ejemplo `u_servicio_reportado`.
2. En la acción `Crear_incidente`, agregá el parámetro y asignale
   `@outputs('Datos_del_formulario')?['servicio']`.

Se puede reportar y filtrar por ese campo, cosa que con el texto embebido en
`description` no se puede.

## Campos de auditoría útiles para reportes

| Filtro | Para qué |
|---|---|
| `correlation_display = Teams-BotIncidentes` | Todos los incidentes originados en el bot. |
| `correlation_display = Teams-BotIncidentes ^ contact_type = chat` | Idem, redundante pero útil si hay otras integraciones de chat. |
| `correlation_display = Teams-BotIncidentes ^ sys_created_on > hace 7 días` | Volumen semanal del canal. |
| Incidentes del bot sin registros en `sys_attachment` | Cuántos usuarios no adjuntan la captura. Es la métrica que dice si hace falta el flujo 3 de `docs/05`. |
