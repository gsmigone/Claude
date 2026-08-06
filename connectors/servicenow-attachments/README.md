# Conector personalizado: ServiceNow Attachments

## Por qué hace falta

El **conector estándar de ServiceNow** de Power Automate tiene acciones para crear, leer,
actualizar y borrar registros, pero **no tiene ninguna acción para adjuntar archivos**.
La captura de pantalla se sube con la *Attachment API* REST de ServiceNow
(`POST /api/now/attachment/file`), que hay que exponer de alguna de estas dos formas:

| Opción | Ventaja | Desventaja |
|---|---|---|
| **A. Conector personalizado** (este directorio) | Usuario y contraseña quedan guardados en la **conexión**, cifrados, fuera del flujo. Reutilizable por otros flujos. Se puede compartir por rol. | Hay que crearlo una vez. |
| **B. Acción HTTP** (premium) | Cero configuración previa. | La credencial queda **dentro de la definición del flujo**, visible para cualquiera que pueda editarlo. Solo aceptable con Azure Key Vault. |

Se recomienda la opción A.

---

## Opción A · Crear el conector personalizado

1. Editar `apiDefinition.swagger.json` y reemplazar el valor de `host`
   por tu instancia, sin `https://` y sin barra final:

   ```json
   "host": "miempresa.service-now.com"
   ```

2. En **make.powerautomate.com** → *Más* → **Conectores personalizados** →
   **Nuevo conector** → **Importar un archivo de OpenAPI**.
3. Nombre: `ServiceNow Attachments`. Archivo: `apiDefinition.swagger.json`.
4. Pestaña **Seguridad**: tipo de autenticación **Básica**.
   Etiquetas de los parámetros: `Usuario` y `Contraseña`.
   *(Si tu instancia usa OAuth 2.0, ver la sección de más abajo.)*
5. **Crear conector**.
6. Pestaña **Probar** → **Nueva conexión** → usuario y contraseña del usuario de
   integración → probar `CrearAdjunto` contra un incidente de prueba.
7. Anotar el **identificador del conector**. Aparece en la URL de la página del conector:

   ```
   .../connections/custom/shared_servicenow-2dattachments-5f<hash>/...
   ```

   Ese `shared_...` es el valor que reemplaza a
   `<REEMPLAZAR_POR_EL_ID_DEL_CONECTOR_PERSONALIZADO>` en los archivos de `flows/`.
   Si construís los flujos a mano en el diseñador no necesitás este dato:
   simplemente elegís la acción del conector desde la lista.

---

## Opción B · Acción HTTP en vez del conector

Reemplazar la acción `Adjuntar_a_ServiceNow` por una acción **HTTP**:

| Campo | Valor |
|---|---|
| Método | `POST` |
| URI | `@{concat(outputs('Configuracion')['servicenow']['instancia'], '/api/now/attachment/file?table_name=incident&table_sys_id=', outputs('SysId_incidente'), '&file_name=', encodeUriComponent(item()?['name']))}` |
| Encabezados | `Content-Type: application/octet-stream` |
| Cuerpo | `@body('Descargar_archivo_de_SharePoint')` |
| Autenticación | `Básica` → usuario y contraseña |

⚠️ Con esta opción la contraseña queda en la definición del flujo. Como mínimo,
guardala en **Azure Key Vault** y leela con el conector de Key Vault antes de la
llamada, o marcá la entrada de la acción como **secreta**
(*Configuración de la acción → Entradas seguras*), que evita que se vea en el
historial de ejecuciones pero **no** en el diseñador.

---

## Autenticación con OAuth 2.0 (alternativa a Básica)

Si la política de seguridad no permite autenticación básica:

1. En ServiceNow: **System OAuth › Application Registry** → *Create an OAuth API endpoint for external clients*.
2. Anotar `Client ID` y `Client Secret`.
3. En el conector personalizado, pestaña **Seguridad**:
   - Tipo: `OAuth 2.0`, proveedor de identidad `Genérico Oauth 2`.
   - URL de autorización: `https://miempresa.service-now.com/oauth_auth.do`
   - URL de token: `https://miempresa.service-now.com/oauth_token.do`
   - URL de actualización: `https://miempresa.service-now.com/oauth_token.do`
   - Ámbito: `useraccount`
4. Copiar la **URL de redirección** que muestra Power Automate y pegarla en el
   registro OAuth de ServiceNow.

---

## Permisos mínimos del usuario de integración en ServiceNow

El usuario `svc_teams_bot` necesita:

- Rol para crear en la tabla `incident` (típicamente `itil`, o un rol propio más acotado).
- Lectura sobre `sys_user` (para resolver el `caller_id` por mail).
- **Escritura sobre `sys_attachment`**. Revisar la propiedad del sistema
  `glide.attachment.role` — si está definida, el usuario debe tener ese rol.
- Si hay restricción por tipo de archivo, revisar `glide.attachment.extensions`
  y `glide.attachment.max_size` (por defecto 1024 MB, pero muchas instancias lo bajan).

Se recomienda **no** darle `admin`.
