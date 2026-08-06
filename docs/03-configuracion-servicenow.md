# 3. Configuración de ServiceNow

## 3.1 Usuario de integración

Creá un usuario de servicio dedicado, por ejemplo `svc_teams_bot`:

**User Administration › Users › New**

| Campo | Valor |
|---|---|
| User ID | `svc_teams_bot` |
| First name | `Bot` |
| Last name | `Teams Incidentes` |
| Email | una casilla real, monitoreada |
| Web service access only | ✅ (impide el inicio de sesión interactivo) |
| Internal Integration User | ✅ (si tu versión lo tiene: no consume licencia) |
| Active | ✅ |

### Roles

| Rol | Para qué |
|---|---|
| `itil` | Crear y actualizar incidentes. |
| `snc_platform_rest_api_access` | Habilita la REST API en instancias que la restringen. |
| El rol que indique `glide.attachment.role` | Solo si esa propiedad del sistema está definida. Habilita escribir en `sys_attachment`. |

**No le des `admin`.** Si tu organización prefiere algo más acotado que `itil`, alcanza
con un rol propio que tenga:

- `create` sobre `incident`
- `write` sobre `incident` (para las notas de trabajo del flujo 2)
- `read` sobre `sys_user`
- `create` + `read` sobre `sys_attachment`

### Verificación rápida

Desde una terminal, con las credenciales del usuario de integración:

```bash
# 1. ¿Puede leer usuarios?
curl -s -u 'svc_teams_bot:CLAVE' \
  'https://empresa.service-now.com/api/now/table/sys_user?sysparm_query=active=true&sysparm_limit=1'

# 2. ¿Puede crear incidentes?
curl -s -u 'svc_teams_bot:CLAVE' -X POST \
  -H 'Content-Type: application/json' \
  -d '{"short_description":"Prueba bot Teams","category":"inquiry"}' \
  'https://empresa.service-now.com/api/now/table/incident'

# 3. ¿Puede adjuntar? (usar el sys_id devuelto por el paso 2)
curl -s -u 'svc_teams_bot:CLAVE' -X POST \
  -H 'Content-Type: image/png' --data-binary '@captura.png' \
  'https://empresa.service-now.com/api/now/attachment/file?table_name=incident&table_sys_id=SYS_ID&file_name=captura.png'
```

Si el paso 3 devuelve `403`, revisá `glide.attachment.role` y las ACL de `sys_attachment`.
Conviene resolver esto **antes** de armar los flujos: es el punto que más se traba.

## 3.2 Propiedades del sistema a revisar

**System Properties › All Properties**, filtrando por nombre:

| Propiedad | Qué mirar |
|---|---|
| `glide.attachment.max_size` | Tamaño máximo en MB. Si está en 5, una captura 4K puede no entrar. |
| `glide.attachment.extensions` | Lista blanca de extensiones. Si existe, tienen que estar `png`, `jpg`, `jpeg`. |
| `glide.attachment.role` | Si tiene valor, el usuario de integración necesita ese rol. |
| `glide.security.file.mime_type.validation` | Con validación estricta, el `Content-Type` que se envía debe coincidir con el contenido real. Si te da problemas, mandá `image/png` en vez de `application/octet-stream`. |

## 3.3 La categoría

Vos vas a definir la categoría final. Para configurarla:

1. **System Definition › Dictionary**, buscá tabla `incident`, columna `category`.
2. En **Choices** (opciones) vas a ver pares *Label* (lo que ve el usuario) / *Value*
   (el valor interno).
3. **En el flujo va el `Value`, no el `Label`.** Si ponés la etiqueta, ServiceNow guarda
   el campo vacío o rechaza el registro según cómo esté configurado el diccionario.

Valores estándar de una instancia sin personalizar:
`inquiry`, `software`, `hardware`, `network`, `database`.

Ese valor va en `Configuracion.servicenow.categoria`.

### Si querés que el usuario elija la categoría desde Teams

Es un cambio chico y vale la pena:

1. En `cards/01-formulario-reporte.json`, agregá un `Input.ChoiceSet` con `id: "categoria"`
   y una opción por cada categoría, con `value` = el valor interno de ServiceNow:

   ```json
   {
     "type": "Input.ChoiceSet",
     "id": "categoria",
     "style": "compact",
     "isRequired": true,
     "errorMessage": "Elegí una categoría.",
     "choices": [
       { "title": "Software / aplicaciones", "value": "software" },
       { "title": "Equipo o periférico", "value": "hardware" },
       { "title": "Red, VPN, internet", "value": "network" },
       { "title": "Otra consulta", "value": "inquiry" }
     ]
   }
   ```

2. En la acción `Crear_incidente`, cambiá el valor de `category` por:

   ```
   @coalesce(outputs('Datos_del_formulario')?['categoria'], outputs('Configuracion')['servicenow']['categoria'])
   ```

   Así, si algún día sacás el campo de la tarjeta, sigue funcionando con la categoría fija.

## 3.4 Prioridad: no la mandes, dejá que la calcule ServiceNow

La tarjeta pide **urgencia** e **impacto** en el lenguaje del usuario
("no puedo trabajar", "solo a mí"). ServiceNow calcula `priority` a partir de esos dos
campos con su matriz de prioridad (`Data Lookup Definitions › Priority Lookup Rules`).

El flujo **no** escribe `priority`. Si lo hiciera, se sobrescribiría igual o se generaría
una inconsistencia con la matriz. Si querés cambiar cómo se prioriza, ajustá la matriz en
ServiceNow, no el flujo.

Matriz por defecto:

| Impacto ↓ / Urgencia → | 1 Alta | 2 Media | 3 Baja |
|---|---|---|---|
| **1 Alto** | 1 Crítica | 2 Alta | 3 Moderada |
| **2 Medio** | 2 Alta | 3 Moderada | 4 Baja |
| **3 Bajo** | 3 Moderada | 4 Baja | 5 Planificación |

## 3.5 Vista para el equipo de soporte

Para que la mesa de ayuda vea de dónde vienen estos tickets, creá una vista o un módulo
filtrado:

**Filtro:** `correlation_display = Teams-BotIncidentes`

También sirve para medir: cuántos incidentes entran por Teams, cuántos quedan sin captura
(`correlation_display = Teams-BotIncidentes` y sin adjuntos), tiempos de resolución
comparados con otros canales.

## 3.6 Detección de duplicados (opcional, recomendable después)

Como el canal es abierto, es probable que varias personas reporten la misma caída.
Una **Business Rule** *before insert* sobre `incident` puede detectar incidentes
recientes con la misma `short_description` y `correlation_display`, y sugerirlo en las
notas de trabajo. Queda fuera del alcance de este proyecto, pero es la primera mejora
que suele pedirse una vez que el bot está en producción.
