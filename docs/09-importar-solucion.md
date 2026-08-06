# 9. Alternativa: importar la solución empaquetada

> **Leé esto primero.** Este camino es una comodidad, no el camino recomendado.
> La construcción manual (`docs/04` y `docs/05`) es la que garantiza un resultado
> funcionando. Ver "Limitaciones" al final.

## 9.1 Cuándo tiene sentido

| Usá la solución si… | Usá la construcción manual si… |
|---|---|
| Tu entorno tiene **Dataverse** habilitado. | Tu entorno es solo Power Automate, sin Dataverse. |
| Vas a desplegar en varios entornos (dev → test → prod). | Es un despliegue único. |
| Querés versionar los flujos con Git. | Querés entender qué hace cada paso mientras lo armás. |
| Tenés experiencia importando soluciones. | Es tu primera integración de este tipo. |

Las soluciones de Power Platform **requieren Dataverse en el entorno**. Si tu entorno no
lo tiene, la opción "Soluciones" ni siquiera aparece en el menú lateral: andá directo a
`docs/04`.

## 9.2 Generar el paquete

```bash
python3 scripts/validar.py        # revisa la coherencia interna del proyecto
python3 scripts/build_solution.py # genera dist/BotIncidentesTeamsServiceNow_1_0_0_0.zip
```

El script toma las definiciones de `flows/`, las envuelve en el formato `ClientData` que
espera Power Platform, arma las referencias de conexión y comprime todo junto con
`solution/src/`.

El aviso sobre `shared_servicenowattachments` es esperado: el conector personalizado tiene
un identificador distinto en cada entorno, así que esa conexión se reconecta a mano
después de importar.

## 9.3 Importar

1. **make.powerautomate.com** → verificá el entorno arriba a la derecha.
2. **Soluciones** → **Importar solución** → **Examinar** → el `.zip` de `dist/`.
3. **Siguiente**. Power Platform muestra las **referencias de conexión**: hay que elegir
   una conexión existente o crear una nueva para cada una:
   - Microsoft Teams
   - Office 365 Users
   - SharePoint
   - ServiceNow
4. **Importar**. Tarda entre uno y varios minutos.

## 9.4 Después de importar (obligatorio)

Los flujos entran **desactivados** y con marcadores de posición. Antes de activarlos:

### a) Configuración

Abrí cada flujo → acción `Configuracion` → reemplazá todos los valores `<...>` por los
reales (ver `config/configuracion.ejemplo.json` y `docs/02`, sección 2.3).

### b) Equipo y canal del disparador

En los dos flujos, abrí el disparador y **volvé a elegir el equipo y el canal** desde los
desplegables. Los GUID del paquete son marcadores de posición.

### c) Condiciones de desencadenador

`···` → **Configuración** → **Condiciones de desencadenador**: reemplazá
`<object_id_entra_de_la_cuenta_que_ejecuta_el_flujo>` por el object ID real, **en
minúsculas**. Verificá que estén las cuatro condiciones.

### d) La tarjeta adaptable

La acción `Formulario_reporte` tiene el texto
`<<< PEGAR AQUI EL JSON DE cards/01-formulario-reporte.json >>>` en el campo *Mensaje*.
Reemplazalo por el contenido de [`cards/01-formulario-reporte.json`](../cards/01-formulario-reporte.json).

No se puede empaquetar la tarjeta dentro del JSON del flujo sin que el escapado del JSON
anidado quede ilegible; se deja explícito a propósito.

### e) El conector personalizado de adjuntos

Creá el conector siguiendo
[`connectors/servicenow-attachments/README.md`](../connectors/servicenow-attachments/README.md)
y después, en cada acción `Adjuntar_a_ServiceNow` de los dos flujos, **borrala y volvé a
agregarla** eligiendo la acción `CrearAdjunto` del conector desde la lista. El `apiId` del
paquete es un marcador de posición y no se puede resolver automáticamente.

### f) Activar

Recién ahora, **Activar** los dos flujos y pasar a `docs/07-pruebas.md`.

## 9.5 Limitaciones conocidas de este paquete

Se dicen de frente para que no pierdas tiempo:

1. **No se pudo probar la importación contra un tenant real** desde el entorno donde se
   generó este proyecto. La estructura sigue el formato documentado de soluciones no
   administradas, pero puede necesitar ajustes.
2. **Los nombres internos de algunas operaciones de conector pueden variar entre
   versiones.** En particular `PostReplyToMessage`,
   `PostCardToConversationAndWaitForResponse` y `PostRecord`. Si al abrir un flujo
   importado ves una acción marcada en rojo con "operación no encontrada", borrala y
   volvé a agregarla desde la lista de acciones: los parámetros de la tabla de `docs/04`
   siguen siendo los mismos.
3. **No incluye variables de entorno.** La configuración va en la acción `Configuracion`
   de cada flujo para que el proyecto funcione igual en entornos sin Dataverse. Si querés
   pasarlas a variables de entorno (recomendable para despliegues multi-entorno),
   agregá un bloque `<environmentvariabledefinitions>` en
   `solution/src/customizations.xml` y reemplazá `outputs('Configuracion')[...]` por
   `parameters('bic_Clave (bic_Clave)')`.
4. **La solución es no administrada.** Para producción con despliegue controlado,
   exportala como administrada desde el entorno de desarrollo una vez que funcione.

## 9.6 Si la importación falla

| Mensaje | Causa habitual |
|---|---|
| "No se puede importar en este entorno" | El entorno no tiene Dataverse. Usá `docs/04`. |
| "Falta una dependencia" | Falta el conector de ServiceNow en el entorno o no hay licencia premium. |
| "Publicador no válido" | Ya existe un publicador con el prefijo `bic` y otro nombre. Cambiá `CustomizationPrefix` en `solution/src/solution.xml` y volvé a generar. |
| "Definición de flujo no válida" | Alguna operación de conector no existe en la versión instalada. Ver limitación 2. |

Si te trabás más de media hora con la importación, armá los flujos a mano: son unos
40 minutos con la guía de `docs/04` y `docs/05` al lado, y terminás entendiendo el flujo,
que a la larga vale más.
