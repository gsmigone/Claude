# Bot de incidentes en Teams · Power Automate

Este repositorio tiene **dos versiones** del mismo bot. Elegí por dónde entrar:

| Versión | Qué hace | Requisitos |
|---|---|---|
| 🟢 **[`solo-teams/`](solo-teams/)** | Recibe el reporte, pide título, descripción y captura, y publica el aviso de nuevo incidente **en el mismo canal**. | Solo el conector estándar de Teams. **Sin licencia premium.** |
| 🔵 **Raíz de este repositorio** (lo que sigue abajo) | Todo lo anterior **más** la creación del incidente en ServiceNow, con la captura adjunta y el número real de ticket. | Conector de ServiceNow (premium) + usuario de integración. |

Si estás empezando, andá a **[`solo-teams/GUIA-PASO-A-PASO.md`](solo-teams/GUIA-PASO-A-PASO.md)**:
es una guía click por click para alguien que nunca usó Power Automate. Las dos versiones
comparten la misma estructura, así que después migrar a ServiceNow es incremental.

---

# Versión con ServiceNow

Proyecto para un "bot" de reporte de incidentes en un canal de Microsoft Teams,
construido **únicamente con Power Automate y ServiceNow**, sin Copilot Studio ni
registro de un bot en Azure Bot Service.

Cuando un usuario escribe en el canal de reportes, el flujo le responde en el hilo,
le muestra un formulario (tarjeta adaptable) para el **título** y el **detalle** del
incidente, le pide la **captura de pantalla completa**, crea el incidente en
ServiceNow y le devuelve el número de ticket.

---

## Cómo se ve para el usuario

```
Usuario   ─ "No puedo entrar a SAP desde ayer"
   │
Bot       ─ 👋 Hola Juan, recibí tu reporte. Te envié un formulario al canal.
   │
Bot       ─ [ 🛠️ Tarjeta: Título* / Detalle* / Servicio / Urgencia* / Impacto* ]
   │        ↳ Juan la completa y presiona "Crear incidente en ServiceNow"
   │
Bot       ─ ✅ Incidente INC0012345 creado.
   │        📷 Falta la captura: respondé en este hilo adjuntándola con el clip 📎
   │
Usuario   ─ [adjunta captura.png en el hilo]
   │
Bot       ─ 📎 Listo, adjunté 1 archivo al incidente INC0012345.
```

---

## Contenido del repositorio

| Ruta | Qué es |
|---|---|
| `docs/` | Guía de construcción paso a paso. **Empezá por acá.** |
| `flows/BIC-01-recepcion-reporte.json` | Definición del flujo 1 (recepción, formulario, creación del incidente). |
| `flows/BIC-02-captura-pantalla.json` | Definición del flujo 2 (captura adjuntada en el hilo). |
| `cards/01-formulario-reporte.json` | Tarjeta adaptable del formulario. Se pega tal cual en la acción. |
| `cards/02-confirmacion.json` | Tarjeta de confirmación (opcional). |
| `cards/mensajes-en-hilo.md` | HTML de todas las respuestas del bot en el hilo. |
| `config/configuracion.ejemplo.json` | Único lugar donde se cargan IDs, instancia, categoría, etc. |
| `config/mapeo-servicenow.md` | Mapeo campo a campo Teams → tabla `incident`. |
| `connectors/servicenow-attachments/` | Conector personalizado para adjuntar archivos a ServiceNow. |
| `solution/` + `scripts/build_solution.py` | Empaquetado opcional como solución de Power Platform. |
| `scripts/build_paquete_teams.py` | Empaquetado de la versión `solo-teams/` como paquete de importación heredado. |
| `scripts/validar.py` | Valida que los JSON del repo estén bien formados y coherentes entre sí (las dos versiones). |

### Orden de lectura

1. [`docs/01-arquitectura.md`](docs/01-arquitectura.md) — cómo funciona y por qué así.
2. [`docs/02-requisitos.md`](docs/02-requisitos.md) — licencias, permisos, datos a juntar.
3. [`docs/03-configuracion-servicenow.md`](docs/03-configuracion-servicenow.md) — usuario de integración, categoría, campos.
4. [`docs/04-construccion-flujo-1.md`](docs/04-construccion-flujo-1.md) — armado del flujo 1 en el diseñador.
5. [`docs/05-construccion-flujo-2.md`](docs/05-construccion-flujo-2.md) — armado del flujo 2.
6. [`docs/06-expresiones.md`](docs/06-expresiones.md) — todas las expresiones, listas para copiar.
7. [`docs/07-pruebas.md`](docs/07-pruebas.md) — plan de pruebas antes de habilitar el canal.
8. [`docs/08-solucion-de-problemas.md`](docs/08-solucion-de-problemas.md) — los errores típicos.
9. [`docs/09-importar-solucion.md`](docs/09-importar-solucion.md) — alternativa: importar la solución empaquetada.

---

## Lo que tenés que hacer vos

Como acordamos, la parte de Teams (equipo, canal, permisos) queda de tu lado.
Concretamente, el proyecto necesita que cargues:

- El **ID del equipo** y el **ID del canal** de reportes.
- La **URL del sitio de SharePoint** del equipo (donde Teams guarda los adjuntos).
- El **object ID de Entra** de la cuenta que va a ejecutar los flujos.
- La **instancia de ServiceNow**, el **usuario de integración** y la **categoría** definitiva.

Todo eso va en un solo lugar: la acción `Configuracion` al principio de cada flujo.
El formato está en [`config/configuracion.ejemplo.json`](config/configuracion.ejemplo.json).

---

## Dos cosas importantes antes de empezar

**1. Las imágenes pegadas con Ctrl+V no se pueden recuperar.**
En Teams, una imagen *pegada* en el cuerpo del mensaje queda como *hosted content* de
Microsoft Graph y no aparece en los adjuntos que ve Power Automate. Una imagen *subida*
con el clip 📎 sí, porque va a la biblioteca de SharePoint del equipo. Por eso todos los
textos del bot insisten con el clip. Es la fuente número uno de fallas en este diseño y
está explicado en detalle en `docs/01-arquitectura.md`.

**2. Sin Copilot Studio no hay conversación real.**
Power Automate no mantiene un diálogo por turnos. El "bot" es una tarjeta adaptable con
todos los campos juntos más una segunda vuelta para la captura. La experiencia es buena,
pero no es un chat: no entiende respuestas libres del usuario. Las alternativas y sus
límites están comparadas en `docs/01-arquitectura.md`.

---

## Estado de verificación

Las definiciones JSON de `flows/` fueron escritas contra el esquema de Power Automate
y validadas sintácticamente (`scripts/validar.py`), pero **no pudieron probarse contra
un tenant real** desde este entorno. Los nombres internos de algunas operaciones de
conector (`PostReplyToMessage`, `PostCardToConversationAndWaitForResponse`, `PostRecord`)
pueden variar entre versiones del conector.

Por eso **la guía de construcción manual (`docs/04` y `docs/05`) es el camino recomendado**:
armás los flujos en el diseñador eligiendo las acciones de la lista, y usás los JSON de
`flows/` como referencia de qué va en cada campo. Las tarjetas, las expresiones, el mapeo
de ServiceNow y el conector personalizado sí son directamente reutilizables tal cual están.
