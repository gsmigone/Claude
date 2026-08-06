# 1. Arquitectura

## 1.1 El problema de fondo

Un bot conversacional "de verdad" mantiene el estado de una conversación por turnos:
pregunta, escucha, repregunta. Eso lo dan Copilot Studio o un bot propio registrado en
Azure Bot Service. **Con Power Automate solo, no existe ese mecanismo**: cada ejecución
de un flujo arranca por un disparador y termina.

Hay una sola pieza de Power Automate que se acerca: la acción de Teams
**"Publicar una tarjeta adaptable y esperar una respuesta"**. Esa acción deja la ejecución
del flujo esperando (hasta 30 días) a que alguien complete la tarjeta. Eso alcanza para
pedir varios datos de una sola vez de forma guiada.

Lo que **no** puede hacer una tarjeta adaptable es recibir un archivo: Adaptive Cards no
tiene un control de subida de archivos en Teams. De ahí sale la forma del diseño.

## 1.2 Diseño elegido: dos flujos, un hilo como hilo conductor

```
                          CANAL DE TEAMS "Reporte de incidentes"
                          ─────────────────────────────────────

  ┌───────────────────────────── FLUJO 1 · Recepción ──────────────────────────────┐
  │                                                                                │
  │  Disparador: mensaje NUEVO en el canal                                         │
  │   Condiciones: es raíz (no respuesta) · no es del bot · no tiene el marcador    │
  │        │                                                                       │
  │        ├─▶ Office 365 Users · perfil del autor (mail, área, puesto)             │
  │        ├─▶ Teams · responder en el hilo: acuse de recibo                        │
  │        ├─▶ Teams · publicar TARJETA y ESPERAR RESPUESTA                         │
  │        │       título* · detalle* · servicio · urgencia* · impacto*             │
  │        ├─▶ Validar que responde el mismo que abrió el reporte                   │
  │        ├─▶ ServiceNow · buscar sys_user por mail  →  caller_id                  │
  │        ├─▶ ServiceNow · CREAR INCIDENTE                                         │
  │        │       correlation_id = id del mensaje raíz de Teams  ◀── clave         │
  │        └─▶ ¿el mensaje original traía adjuntos?                                 │
  │                SÍ  → descargar de SharePoint → adjuntar → confirmar             │
  │                NO  → confirmar + pedir la captura en el hilo                    │
  └────────────────────────────────────────────────────────────────────────────────┘

  ┌───────────────────────────── FLUJO 2 · Captura ────────────────────────────────┐
  │                                                                                │
  │  Disparador: mensaje NUEVO en el canal                                         │
  │   Condiciones: ES respuesta de hilo · TIENE adjuntos · no es del bot            │
  │        │                                                                       │
  │        ├─▶ ServiceNow · buscar incident donde correlation_id = replyToId        │
  │        │       si no hay ninguno → cancelar en silencio                         │
  │        ├─▶ SharePoint · descargar cada imagen                                   │
  │        ├─▶ Conector personalizado · adjuntar al incidente                       │
  │        ├─▶ ServiceNow · nota de trabajo "captura adjuntada por X"               │
  │        └─▶ Teams · confirmar en el hilo                                         │
  └────────────────────────────────────────────────────────────────────────────────┘
```

### La idea central

**El `correlation_id` del incidente guarda el ID del mensaje raíz de Teams.**

Cuando alguien responde dentro de un hilo, el mensaje trae `replyToId`, que es
exactamente el ID de ese mensaje raíz. Así, el flujo 2 puede encontrar el incidente
correspondiente con una sola consulta a ServiceNow, sin necesidad de Dataverse, sin
listas de SharePoint auxiliares y sin estado guardado en ningún lado.

**ServiceNow es el almacén de estado.** No hace falta ninguna otra herramienta.

`correlation_id` y `correlation_display` son campos estándar de la tabla `incident`,
así que no hay que crear campos personalizados.

## 1.3 Por qué dos flujos y no uno

Se podría hacer todo en un flujo, dejándolo esperar la captura con un bucle
`Hasta` que consulte el canal cada minuto. Se descartó porque:

- Cada iteración consume una acción de API contra los límites del tenant.
- Si el usuario tarda una hora, el flujo queda una hora abierto y contando.
- Si nunca adjunta, el flujo termina en *timeout* y aparece como falla.
- Varios reportes simultáneos multiplican los bucles abiertos.

Con dos flujos, el flujo 1 termina en segundos y el flujo 2 se dispara solo cuando
efectivamente llega un archivo. Si la captura llega tres días después, funciona igual.

## 1.4 El detalle que rompe todo: pegar vs. adjuntar

Este punto merece leerse dos veces porque es el que más soporte genera.

| Cómo sube la imagen el usuario | Dónde queda | ¿La ve Power Automate? |
|---|---|---|
| Clip 📎 → *Adjuntar › Cargar desde este dispositivo* | Biblioteca de documentos de SharePoint del equipo | ✅ Sí, en `body/attachments` con la URL del archivo |
| Ctrl+V / arrastrar la imagen al cuadro de texto | *Hosted content* de Microsoft Graph, incrustado en el HTML del mensaje | ❌ No aparece en `attachments` |
| Captura con la herramienta de recorte y pegada | Igual que Ctrl+V | ❌ No |

Recuperar un *hosted content* requiere llamar a Microsoft Graph
(`/teams/{id}/channels/{id}/messages/{id}/hostedContents/{id}/$value`) con el conector
HTTP con Microsoft Entra ID (premium) y consentimiento de administrador para
`ChannelMessage.Read.All`. Es viable, pero agrega un permiso de aplicación de alcance
amplio sobre todos los canales del tenant, cosa que la mayoría de las áreas de seguridad
no aprueban para un caso como este.

**Decisión del proyecto:** no se usa Graph. Se le pide explícitamente al usuario que
adjunte el archivo con el clip, en la tarjeta y en los dos mensajes del bot, y si igual
llega algo que no se puede procesar, el bot lo avisa con un mensaje claro en vez de
fallar en silencio. Conviene además dejarlo escrito en la descripción del canal y en un
mensaje anclado.

## 1.5 Sobre el bucle infinito

El flujo se dispara con "mensaje nuevo en el canal" y **el propio flujo publica
mensajes en ese canal**. Sin protección, cada mensaje del bot dispara una nueva
ejecución, que publica otro mensaje, y así hasta que Power Automate apaga el flujo por
exceso de ejecuciones.

Hay tres barreras, todas configuradas como **condiciones de desencadenador**
(no como condiciones dentro del flujo, para que la ejecución ni siquiera arranque):

1. **Marcador HTML.** Todos los mensajes del bot empiezan con `<!-- BIC -->`, un
   comentario HTML invisible para el usuario. El disparador descarta cualquier mensaje
   que lo contenga.
2. **Autor.** Se descartan los mensajes cuyo autor sea la cuenta de servicio que ejecuta
   los flujos.
3. **Raíz vs. respuesta.** El flujo 1 solo procesa mensajes raíz; el flujo 2, solo
   respuestas con adjuntos.

Las tres son redundantes a propósito. La primera es la que realmente hay que cuidar:
si alguien edita un mensaje del bot y le saca el marcador, vuelve el problema.

## 1.6 Concurrencia

La acción "esperar una respuesta" mantiene la ejecución abierta mientras el usuario
completa la tarjeta. Por defecto, un flujo procesa los disparos **de a uno**: si Juan
deja la tarjeta sin completar, el reporte de María queda encolado.

Por eso hay que activar el **control de simultaneidad del disparador** en 25
(`Configuración del disparador → Control de simultaneidad → Activado → 25`).

⚠️ Una vez activado el control de simultaneidad en un flujo, **no se puede desactivar**.
Se puede cambiar el número, no volver al estado "sin configurar". Es un límite conocido
de la plataforma, no un error.

Además, la acción del formulario tiene un **tiempo de espera de 8 horas** (`PT8H`).
Sin eso, una tarjeta que nadie completa deja la ejecución viva 30 días.

## 1.7 Qué se descartó y por qué

| Alternativa | Por qué no |
|---|---|
| Copilot Studio | No está disponible. Es la herramienta correcta si algún día se consigue: da conversación real, reconocimiento de intención y sigue usando Power Automate por detrás. |
| Bot propio en Azure Bot Service | Requiere desarrollo, hosting y registro de aplicación. Fuera del alcance. |
| Formulario de Microsoft Forms enlazado en el canal | Saca al usuario del canal, no permite responder en el hilo y complica la correlación. |
| Un solo flujo con bucle `Hasta` esperando la captura | Consume acciones, falla por *timeout*, no escala. Ver 1.3. |
| Guardar el estado en una lista de SharePoint o Dataverse | Innecesario: `correlation_id` de ServiceNow ya cumple esa función. |
| Leer la imagen pegada vía Microsoft Graph | Requiere permiso de aplicación amplio sobre todos los canales. Ver 1.4. |
| Adjuntar el archivo con la acción "Crear registro" sobre `sys_attachment` | La API de ServiceNow no permite subir el binario por esa vía; el contenido va troceado en `sys_attachment_doc`. No es viable desde el conector estándar. |

## 1.8 Licencias

Ambos flujos usan el conector de **ServiceNow**, que es **premium**. La cuenta que
ejecuta los flujos necesita **Power Automate Premium** (antes "por usuario") o que el
entorno tenga **Power Automate Process** asignado al flujo.

El conector personalizado de adjuntos también es premium. No agrega una licencia
adicional: alcanza con la misma.
