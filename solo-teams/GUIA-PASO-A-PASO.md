# Guía paso a paso · Bot de incidentes en Teams

Escrita para alguien que **nunca usó Power Automate**. No saltees secciones.
Tiempo estimado: 45 minutos la primera vez.

Vas a armar **dos flujos**:

| Flujo | Cuándo se dispara | Qué hace |
|---|---|---|
| **A1 · Pedir captura** | Alguien escribe en el canal **sin adjuntar nada** | Le responde en el hilo pidiéndole la captura de pantalla. **2 pasos.** |
| **A2 · Reporte y aviso** | Llega un mensaje **con un archivo adjunto** | Le manda el formulario (título + descripción) y publica el aviso "nuevo incidente" en el canal. **11 pasos.** |

Empezá por el A1, que es cortito y sirve para agarrarle la mano a la herramienta.

---

# Parte 0 · Vocabulario mínimo

Cinco palabras que vas a leer todo el tiempo:

| Palabra | Qué significa |
|---|---|
| **Flujo** | La automatización completa. Equivale a una "receta". |
| **Desencadenador** (*trigger*) | El primer bloque del flujo: el evento que lo arranca. Siempre hay uno solo. |
| **Acción** | Cada bloque siguiente: publicar un mensaje, comparar dos cosas, guardar un valor. |
| **Contenido dinámico** | Los datos que vienen de un paso anterior (el nombre de quien escribió, el texto del mensaje…). Aparecen en una lista cuando hacés clic en un campo. |
| **Expresión** | Una fórmula, parecida a las de Excel. Ej.: `length(...)`, `coalesce(...)`. Se escribe en una pestaña aparte, no en el campo directamente. |

### Cómo escribir una expresión (te va a pasar unas 15 veces)

1. Hacé clic en el campo donde va el valor.
2. Se abre un panelito con dos pestañas: **Contenido dinámico** y **Expresión**
   (en algunas versiones la segunda es un ícono **fx**).
3. Entrá en **Expresión**, pegá la fórmula **sin el `@` del principio** y tocá **Aceptar**.

> En esta guía las expresiones están escritas con `@` adelante (por ejemplo
> `@triggerOutputs()?['body/id']`) porque así es como se ven en la vista de código.
> **Al pegarlas en el campo de expresión, sacá el `@`.** El resto va igual.

### Diseñador nuevo vs. clásico

Power Automate tiene dos diseñadores. El **nuevo** viene activado por defecto: las
acciones se ven como tarjetas chiquitas en una columna y al hacer clic se abre un panel a
la derecha.

Arriba a la derecha de la pantalla de edición hay un interruptor **"Diseñador nuevo"**.
Si lo apagás pasás al **clásico**, donde cada acción se expande en la misma pantalla.

Esta guía sirve para los dos. Donde hay diferencia, lo aclaro. **Si es tu primera vez,
te recomiendo el clásico**: es más fácil ver todo el flujo de una y pegar textos largos.

---

# Parte 1 · Preparación

## 1.1 Cosas que necesitás

- Una cuenta con **Power Automate** y que sea **miembro del equipo de Teams** donde está
  el canal. Si no es miembro, el flujo no ve los mensajes y **no da ningún error**:
  simplemente no pasa nada.
- El canal de Teams creado.

> Estos dos flujos usan **solamente el conector de Microsoft Teams**, que es estándar.
> **No hacen falta licencias premium.**

## 1.2 Ideal: usar una cuenta de servicio

Si podés, armá los flujos con una cuenta genérica (`svc.bot@empresa.com`) en vez de tu
usuario personal. Las conexiones quedan atadas a quien las crea: si mañana te vas o te
cambian la contraseña, los flujos se caen. Si no tenés esa posibilidad, seguí con tu
usuario y anotá la deuda.

## 1.3 Preparar el canal

En Teams, en el canal de reportes:

1. **Editar canal → Descripción**, poné algo así:
   > Canal exclusivo para reportar incidentes. Escribí tu problema en un mensaje nuevo y
   > el bot te va a guiar. La captura se adjunta **con el clip 📎**, nunca pegada con Ctrl+V.

2. Anclá un mensaje con las mismas instrucciones y un ejemplo de reporte bien hecho.

## 1.4 Lo más importante de todo: pegar ≠ adjuntar

Leelo aunque tengas ganas de saltearlo, porque es lo que más soporte va a generar.

| Cómo sube la imagen el usuario | ¿El bot la puede usar? |
|---|---|
| Clip 📎 → *Adjuntar › Cargar desde este dispositivo* | ✅ Sí |
| Ctrl+V / arrastrarla al cuadro de texto | ❌ **No** |

Cuando alguien **adjunta** un archivo, Teams lo sube a la biblioteca de SharePoint del
equipo y el flujo lo ve en la lista de adjuntos del mensaje. Cuando alguien **pega** una
imagen, queda incrustada dentro del texto del mensaje y el conector de Teams no la
expone; recuperarla requeriría permisos de Microsoft Graph sobre todos los canales de la
organización, que es un precio altísimo para esto.

Por eso los mensajes del bot repiten la instrucción del clip tres veces. No es redundancia
por las dudas: es la única defensa que hay.

## 1.5 La otra cosa importante: el bucle infinito

El flujo se dispara cuando **alguien escribe en el canal**… y el propio flujo
**escribe en ese canal**. Si no lo frenás, cada mensaje del bot dispara el flujo otra vez,
que publica otro mensaje, que lo dispara otra vez. En minutos tenés cientos de ejecuciones
y Power Automate te apaga el flujo.

La solución: **todos** los mensajes del bot empiezan con `<!-- BOT -->`, que es un
comentario HTML invisible para el usuario, y el flujo tiene la orden de **ignorar
cualquier mensaje que lo contenga**.

Esa orden se llama **condición de desencadenador** y se carga en un lugar medio escondido.
En esta guía aparece dos veces (una por flujo). **No las saltees.**

---

# Parte 2 · Flujo A1 · Pedir captura

## Paso 1 · Crear el flujo

1. Entrá a **make.powerautomate.com**.
2. Arriba a la derecha, verificá el **entorno** (suele decir el nombre de tu organización).
   Si tenés varios y elegís mal, después no vas a encontrar el flujo.
3. En el menú de la izquierda: **Crear**.
4. Elegí **Flujo de nube automatizado**.
5. **Nombre del flujo:** `Bot incidentes - A1 Pedir captura`
6. En **Elegir el desencadenador del flujo**, buscá: `mensaje nuevo en un canal`
7. Marcá **Cuando se publica un mensaje nuevo en un canal** (Microsoft Teams).
8. **Crear**.

Si es la primera vez que usás Teams en Power Automate, te va a pedir iniciar sesión para
crear la **conexión**. Aceptá los permisos.

## Paso 2 · Configurar el desencadenador

En el bloque del desencadenador vas a ver dos campos:

| Campo | Qué poner |
|---|---|
| **Grupo** (o *Equipo*) | Elegí tu equipo de la lista desplegable |
| **Canal** | Elegí el canal de reportes de la lista desplegable |

> Elegilos siempre **de la lista**, no escribas los IDs a mano. La lista te evita errores
> de tipeo y arma el ID correcto sola.

## Paso 3 · Las condiciones de desencadenador ⚠️

Este es el paso que no se puede saltear.

**En el diseñador clásico:**
1. Clic en los tres puntos `···` de la esquina del bloque del desencadenador.
2. **Configuración**.
3. Bajá hasta **Condiciones de desencadenador** → **Agregar**.

**En el diseñador nuevo:**
1. Clic en el bloque del desencadenador para abrir el panel derecho.
2. Pestaña **Configuración** (arriba del panel).
3. **Condiciones de desencadenador** → **Agregar**.

Vas a agregar **cuatro** condiciones. Cada una va en **su propio renglón**: después de
escribir una, tocá **Agregar** de nuevo para la siguiente.

Pegá estas cuatro, **con el `@` incluido** (acá sí va, es un campo especial):

```
@empty(coalesce(triggerOutputs()?['body/replyToId'], ''))
```
```
@equals(length(coalesce(triggerOutputs()?['body/attachments'], json('[]'))), 0)
```
```
@not(contains(coalesce(triggerOutputs()?['body/body/content'], ''), '<!-- BOT -->'))
```
```
@not(empty(coalesce(triggerOutputs()?['body/from/user/id'], '')))
```

Qué hace cada una, en castellano:

1. **Solo mensajes nuevos, no respuestas dentro de un hilo.** Las respuestas las atiende el
   flujo A2.
2. **Solo mensajes sin archivos adjuntos.** Si el usuario ya mandó la captura, no hay nada
   que pedirle: de eso se encarga el A2.
3. **Ignorar todo mensaje que tenga el marcador `<!-- BOT -->`.** ← Esta es la que evita el
   bucle infinito.
4. **Ignorar mensajes que no vengan de una persona** (avisos del sistema, otros bots).

## Paso 4 · Control de simultaneidad

En la misma pantalla de **Configuración** del desencadenador:

**Control de simultaneidad** → **Activado** → **Grado de paralelismo: 25**

Sin esto, si dos personas reportan al mismo tiempo, la segunda espera a que termine la
primera.

> ⚠️ Una vez que lo activás y guardás, **no se puede volver a desactivar**. Se puede
> cambiar el número, no volver a "sin configurar". Es un límite de la plataforma, no un
> error tuyo. Activalo ahora y listo.

## Paso 5 · La única acción del flujo

1. Debajo del desencadenador, **+ Nuevo paso** (clásico) o el **+** (nuevo).
2. Buscá: `Responder con un mensaje en un canal`
3. Elegí esa acción, de Microsoft Teams.
4. **Renombrala**: `···` → **Cambiar nombre** → escribí `Pedir_la_captura`

> **Los nombres importan.** En el flujo A2 vamos a escribir fórmulas que se refieren a
> las acciones por su nombre. Usá exactamente los nombres de esta guía, con guiones bajos
> y sin acentos.

Completá los campos:

| Campo | Qué poner |
|---|---|
| **Publicar como** | `Bot de flujo` |
| **Publicar en** | `Canal` |
| **Equipo** | tu equipo (de la lista) |
| **Canal** | el canal de reportes (de la lista) |
| **Id. de mensaje** | expresión: `@triggerOutputs()?['body/id']` |
| **Mensaje** | ver abajo |

> Para **Id. de mensaje**: si en la lista de contenido dinámico ves un campo llamado
> **Id. de mensaje** o **Message Id**, elegilo de ahí y evitás escribir la expresión.
> Es lo mismo.

### El texto del mensaje

El campo **Mensaje** tiene una barra de formato arriba (negrita, cursiva, etc.).
Al final de esa barra hay un botón **`</>`** (*Ver código fuente* / *Code view*).

1. Tocá **`</>`**.
2. Pegá esto tal cual:

```html
<!-- BOT -->
<p>👋 Hola <b>@{triggerOutputs()?['body/from/user/displayName']}</b>, recibí tu reporte.</p>
<p>Para seguir necesito la <b>captura de pantalla completa</b> del error. Respondé <u>en este mismo hilo</u> adjuntándola con el clip 📎 (<b>Adjuntar › Cargar desde este dispositivo</b>).</p>
<p>⚠️ No la pegues con Ctrl+V: pegada queda incrustada en el mensaje y no la puedo recuperar. Tiene que ir como <b>archivo adjunto</b>.</p>
<p>Apenas la adjuntes te mando el formulario con el título y la descripción.</p>
```

3. **No vuelvas a la vista normal antes de guardar.** Si lo hacés, el editor reescribe el
   HTML y puede comerse el marcador `<!-- BOT -->`.

## Paso 6 · Guardar y probar

**Guardar** (arriba a la derecha).

Probalo:

1. Andá al canal de Teams y escribí: `Prueba: no puedo abrir el sistema`
2. Esperá hasta un minuto. **El desencadenador no es instantáneo**: revisa el canal cada
   ~60 segundos. Esto es normal, no es una falla.
3. Tenés que ver la respuesta del bot dentro del hilo de tu mensaje.

Si no aparece, andá a **Solución de problemas** al final de esta guía.

**El flujo A1 está listo.** Ya sabés crear un flujo, cargar condiciones de desencadenador
y publicar un mensaje. El A2 es lo mismo, con más pasos.

---

# Parte 3 · Flujo A2 · Reporte y aviso

Este es el flujo principal. **11 pasos.**

## Paso 1 · Crear el flujo

**Crear** → **Flujo de nube automatizado**

- **Nombre:** `Bot incidentes - A2 Reporte y aviso`
- **Desencadenador:** *Cuando se publica un mensaje nuevo en un canal* (el mismo de antes)
- **Grupo** y **Canal**: los mismos que en el A1.

## Paso 2 · Condiciones de desencadenador y simultaneidad

Igual que en el A1 (`···` → **Configuración**), pero acá son **tres** condiciones, y son
distintas:

```
@greater(length(coalesce(triggerOutputs()?['body/attachments'], json('[]'))), 0)
```
```
@not(contains(coalesce(triggerOutputs()?['body/body/content'], ''), '<!-- BOT -->'))
```
```
@not(empty(coalesce(triggerOutputs()?['body/from/user/id'], '')))
```

1. **Solo mensajes que traigan archivos adjuntos.** Y fijate que acá **no** filtramos por
   raíz o respuesta: así el mismo flujo cubre los dos casos —el usuario que adjunta la
   captura de entrada, y el que la manda después de que el A1 se la pide—.
2. y 3. Las mismas dos barreras anti-bucle.

Activá también **Control de simultaneidad = 25**.

## Paso 3 · `Id_del_hilo`

**+ Nuevo paso** → buscá `Redactar` → elegí **Redactar** (*Compose*, de Operaciones de datos).

Renombrala a `Id_del_hilo`.

En **Entradas**, expresión:

```
@coalesce(triggerOutputs()?['body/replyToId'], triggerOutputs()?['body/id'])
```

**Qué hace:** el bot tiene que responder siempre en el hilo del reporte original.
Si el mensaje que llegó es una respuesta dentro de un hilo, el hilo es `replyToId`.
Si es un mensaje nuevo que ya traía la captura, el hilo es su propio `id`.
`coalesce` devuelve el primero de los dos que no esté vacío.

## Paso 4 · `Filtrar_imagenes`

**+ Nuevo paso** → buscá `Filtrar matriz` → **Filtrar matriz** (*Filter array*).

Renombrala a `Filtrar_imagenes`.

| Campo | Valor |
|---|---|
| **Desde** | expresión: `@coalesce(triggerOutputs()?['body/attachments'], json('[]'))` |
| **Filtrar** | ver abajo |

Para **Filtrar**: a la derecha de esa fila hay un botón que dice
**Editar en modo avanzado**. Tocalo. El campo se convierte en uno solo, y ahí pegás:

```
@contains(createArray('png','jpg','jpeg','gif','bmp','webp'), toLower(last(split(coalesce(item()?['name'], 'sin.extension'), '.'))))
```

**Qué hace:** de todos los archivos adjuntos se queda solo con los que tengan extensión de
imagen. Alguien puede adjuntar un Word o un ZIP, y eso no es una captura.

## Paso 5 · `Hay_alguna_imagen`

**+ Nuevo paso** → buscá `Condición` → **Condición** (*Control*).

Renombrala a `Hay_alguna_imagen`.

| Izquierda | Operador | Derecha |
|---|---|---|
| expresión: `@length(body('Filtrar_imagenes'))` | **es mayor que** | `0` |

Ahora prestá atención, porque esto parece un error y no lo es:

- **La rama "Si es verdadero" queda VACÍA.** No pongas nada adentro.
- **En la rama "Si es falso"** van dos acciones.

**Por qué:** si hay imágenes, el flujo simplemente sigue con las acciones que están
*debajo* de la condición. Dejar la rama verdadera vacía nos evita meter las nueve
acciones siguientes adentro de una caja, que es mucho más incómodo de armar y de leer.

### En la rama "Si es falso":

**a)** **Agregar una acción** → *Responder con un mensaje en un canal*.
Renombrala `Avisar_que_no_es_imagen`.

| Campo | Valor |
|---|---|
| Publicar como | `Bot de flujo` |
| Publicar en | `Canal` |
| Equipo / Canal | los tuyos |
| Id. de mensaje | expresión: `@outputs('Id_del_hilo')` |
| Mensaje (vista `</>`) | ver abajo |

```html
<!-- BOT -->
<p>⚠️ Recibí tu archivo pero no es una imagen, así que no lo puedo tomar como captura.</p>
<p>Adjuntá una imagen (png, jpg, jpeg, gif, bmp o webp) con el clip 📎 y sigo desde ahí.</p>
```

**b)** Debajo de esa, **Agregar una acción** → buscá `Finalizar` → **Finalizar**
(*Terminate*, de Control). Renombrala `Terminar_sin_imagen`.

- **Estado:** `Cancelado`

> Se usa `Cancelado` y no `Con errores` a propósito: que alguien adjunte un PDF no es una
> falla del flujo, y no queremos que ensucie el panel de errores.

## Paso 6 · `Captura`

⚠️ **Cuidado:** esta acción va **por debajo de toda la condición**, no adentro de ninguna
rama. En el diseñador, el `+` que tenés que usar es el que está **después** del bloque
completo de la condición.

**Redactar**, renombrada a `Captura`:

```
@first(body('Filtrar_imagenes'))
```

Se queda con la primera imagen. Es la que se va a enlazar desde el aviso.

## Paso 7 · `Formulario`

**+ Nuevo paso** → buscá `tarjeta adaptable y esperar` →
**Publicar una tarjeta adaptable y esperar una respuesta** (Microsoft Teams).

Renombrala a `Formulario`.

| Campo | Valor |
|---|---|
| **Publicar como** | `Bot de flujo` |
| **Publicar en** | `Canal` |
| **Equipo** / **Canal** | los tuyos |
| **Mensaje** | el contenido completo del archivo [`cards/01-formulario-reporte.json`](cards/01-formulario-reporte.json) |
| **Mensaje de actualización** | `✅ Datos recibidos. Estoy publicando el aviso en el canal...` |
| **¿Debería actualizar la tarjeta?** | `Sí` |

Sobre el campo **Mensaje**: abrí el archivo `cards/01-formulario-reporte.json` de este
proyecto, copiá **todo** el contenido (desde la primera `{` hasta la última `}`) y pegalo
ahí. Es un JSON, no un texto con formato: pegalo en el campo tal cual, sin usar el `</>`.

La tarjeta ya trae adentro la fórmula que saluda al usuario por su nombre. Se pega tal
cual y el diseñador la resuelve sola.

### Ajuste importante: el tiempo de espera

Esta acción **deja el flujo esperando** a que alguien complete la tarjeta. Por defecto
espera **30 días**. Bajémoslo:

`···` sobre la acción → **Configuración** → **Duración** → escribí:

```
PT8H
```

(Es "8 horas" en el formato que usa la herramienta: `PT` + número + `H` de horas o `M` de
minutos.)

## Paso 8 · `Datos`

**Redactar**, renombrada a `Datos`:

```
@outputs('Formulario')?['body/data']
```

Acá quedan los valores que cargó el usuario: `titulo` y `detalle`. Tener un solo Redactar
nos evita repetir esa ruta larga cada vez que necesitamos un campo.

## Paso 9 · `Validar_que_responde_el_autor` *(opcional pero recomendado)*

> Si es tu primera vez y querés llegar rápido a algo funcionando, **saltealo** y volvé
> después. El flujo anda igual sin este paso.

El problema que resuelve: la tarjeta se publica en el canal y **cualquiera puede tocarle
el botón**, incluso alguien que no es quien reportó.

**Condición**, renombrada a `Validar_que_responde_el_autor`:

| Izquierda | Operador | Derecha |
|---|---|---|
| `@toLower(coalesce(outputs('Formulario')?['body/responder/id'], ''))` | **es igual a** | `@toLower(coalesce(triggerOutputs()?['body/from/user/id'], ''))` |

- **Rama "Si es verdadero": vacía**, igual que antes.
- **Rama "Si es falso":**
  1. *Responder con un mensaje en un canal*, renombrada `Avisar_autor_incorrecto`,
     con **Id. de mensaje** = `@outputs('Id_del_hilo')` y este texto (vista `</>`):

     ```html
     <!-- BOT -->
     <p>🙋 <b>@{outputs('Formulario')?['body/responder/displayName']}</b>, ese formulario le corresponde a <b>@{triggerOutputs()?['body/from/user/displayName']}</b>, que fue quien subió la captura.</p>
     <p>Si querés reportar otro incidente, publicá un mensaje nuevo en el canal.</p>
     ```
  2. **Finalizar**, renombrada `Terminar_por_autor_incorrecto`, estado `Cancelado`.

## Paso 10 · `Fecha_local` y `Referencia`

Dos **Redactar** seguidas, otra vez por fuera de cualquier rama.

**`Fecha_local`:**

```
@formatDateTime(convertFromUtc(utcNow(), 'Argentina Standard Time'), 'dd/MM/yyyy HH:mm')
```

Power Automate trabaja en UTC. Sin esta conversión, el aviso muestra una hora corrida.
Si no estás en Argentina, cambiá el nombre de la zona (por ejemplo
`SA Pacific Standard Time`, `Central Standard Time (Mexico)`, `Romance Standard Time`).

**`Referencia`:**

```
@concat('INC-', formatDateTime(convertFromUtc(utcNow(), 'Argentina Standard Time'), 'yyyyMMdd-HHmm'))
```

Genera algo como `INC-20260314-1022`.

> **No es un número secuencial.** Un contador de verdad (INC0001, INC0002…) necesita que
> algo lleve la cuenta entre ejecuciones, y hoy no hay ningún sistema donde guardarla.
> La fecha y la hora alcanzan para referirse a un incidente sin ambigüedad. Cuando
> conectes ServiceNow, el número lo va a dar él.

## Paso 11 · `Aviso_en_el_canal`

Esta es la acción que hace lo que pediste: publicar el aviso en el canal.

**+ Nuevo paso** → buscá `Publicar una tarjeta` →
**Publicar una tarjeta en un chat o canal** (Microsoft Teams).

⚠️ **No la confundas** con la del paso 7: esta **no** dice "y esperar una respuesta".

Renombrala a `Aviso_en_el_canal`.

| Campo | Valor |
|---|---|
| **Publicar como** | `Bot de flujo` |
| **Publicar en** | `Canal` |
| **Equipo** / **Canal** | los tuyos |
| **Tarjeta adaptable** | el contenido de [`cards/02-aviso-nuevo-incidente.json`](cards/02-aviso-nuevo-incidente.json) |

Copiá y pegá el archivo completo, igual que en el paso 7.

Esa tarjeta arma el aviso con el título, quién lo reportó, la fecha, la descripción y dos
botones: **📷 Ver la captura** y **💬 Ir a la conversación**.

> **Por qué la captura va como botón y no como imagen dentro de la tarjeta:** la imagen
> vive en la biblioteca de SharePoint del equipo y hace falta estar autenticado para
> verla. Una tarjeta adaptable solo puede mostrar imágenes de URLs públicas, así que si la
> incrustáramos se vería un recuadro roto. El botón abre el archivo con la sesión del
> usuario y funciona siempre.

## Paso 12 · `Confirmar_en_el_hilo`

Última acción: *Responder con un mensaje en un canal*, renombrada `Confirmar_en_el_hilo`.

| Campo | Valor |
|---|---|
| Publicar como / en | `Bot de flujo` / `Canal` |
| Equipo / Canal | los tuyos |
| **Id. de mensaje** | `@outputs('Id_del_hilo')` |
| Mensaje (vista `</>`) | ver abajo |

```html
<!-- BOT -->
<p>✅ Listo <b>@{triggerOutputs()?['body/from/user/displayName']}</b>, publiqué el incidente <b>@{outputs('Referencia')}</b> en el canal.</p>
<p>Si tenés algo más para agregar, respondé en este mismo hilo.</p>
```

## Paso 13 · Guardar

**Guardar**.

Si aparece el **Comprobador de flujos** con advertencias, revisá la sección de errores
frecuentes al final. Las advertencias sobre "acciones sin usar" en las ramas vacías son
esperadas y se ignoran.

---

# Parte 4 · Probar

Hacé estas pruebas **antes** de anunciar el canal. Ideal: con otra persona.

### Prueba 1 · Camino completo

1. Escribí en el canal: `Prueba - no puedo entrar al sistema de facturación`
2. **Esperado:** el bot responde en el hilo pidiendo la captura (flujo A1).
3. Respondé en ese hilo adjuntando una imagen **con el clip 📎**.
4. **Esperado:** aparece la tarjeta del formulario en el canal, saludándote por tu nombre.
5. Completá título y descripción → **Publicar el incidente en el canal**.
6. **Esperado:**
   - La tarjeta se reemplaza por "✅ Datos recibidos…".
   - Aparece en el canal el aviso **🚨 TENEMOS UN NUEVO INCIDENTE** con todos los datos.
   - En el hilo, el bot confirma con la referencia `INC-…`.
7. Tocá **📷 Ver la captura**: tiene que abrir tu imagen.
8. Tocá **💬 Ir a la conversación**: tiene que llevarte al hilo.

### Prueba 2 · Captura desde el principio

1. Escribí un mensaje nuevo **ya con la imagen adjunta**.
2. **Esperado:** el A1 **no** se dispara (no hay que pedir nada) y el A2 te manda el
   formulario directo.

Esto confirma que las condiciones de los dos flujos no se pisan.

### Prueba 3 · Anti-bucle ⚠️

Después de las dos pruebas anteriores, abrí el historial de los dos flujos:
`···` sobre el flujo → **Detalles** → lista de **Ejecuciones**.

**Esperado:** una ejecución por cada mensaje **tuyo**. Ninguna disparada por los mensajes
del bot.

> Si ves ejecuciones que se multiplican solas: **desactivá los dos flujos ya**
> (`···` → **Desactivar**) y revisá la condición del marcador `<!-- BOT -->`.

### Prueba 4 · Archivo que no es imagen

Respondé en un hilo adjuntando un PDF o un Word.
**Esperado:** el bot avisa que necesita una imagen. La ejecución queda como *Cancelada*.

### Prueba 5 · Imagen pegada con Ctrl+V

Respondé en un hilo **pegando** una imagen.
**Esperado:** no pasa nada. El mensaje no tiene adjuntos, así que el A2 no se dispara.

Es el comportamiento previsto, pero es mala experiencia. Si en las pruebas ves que la
gente lo hace seguido, mirá la mejora opcional en el `README.md` de esta carpeta.

### Prueba 6 · Dos personas a la vez

Dos personas reportan casi simultáneamente y una deja su tarjeta sin completar.
**Esperado:** la otra recibe su aviso igual, sin esperar.
Si queda esperando, falta el control de simultaneidad.

### Prueba 7 · Nadie completa la tarjeta

Reportá y no toques la tarjeta.
**Esperado:** a las 8 horas la ejecución termina por tiempo de espera.
Para no esperar tanto, bajá **Duración** a `PT2M`, probá, y volvela a `PT8H`.

---

# Parte 5 · Solución de problemas

## El flujo no se dispara con ningún mensaje

Revisá en este orden:

1. **¿El flujo está activado?** En la lista de flujos tiene que decir *Activado*.
2. **¿La cuenta dueña del flujo es miembro del equipo de Teams?** Es la causa número uno.
   No da error: simplemente no pasa nada.
3. **¿Esperaste un minuto?** El desencadenador consulta cada ~60 segundos.
4. **¿Alguna condición está filtrando de más?** Sacalas todas, mandá un mensaje, y volvé a
   agregarlas **de a una** hasta encontrar la que descarta el mensaje.
5. **¿Equipo y canal correctos?** Volvé a elegirlos de las listas.

## El bot se responde a sí mismo

**Desactivá los dos flujos primero.** Después:

1. Confirmá que la condición del marcador esté en **Configuración → Condiciones de
   desencadenador**, y no como una acción "Condición" adentro del flujo. Una condición
   interna igual dispara la ejecución.
2. Confirmá que el texto sea idéntico: `<!-- BOT -->`, con un espacio de cada lado.
3. Mirá el historial: entrá a una ejecución, abrí la acción del mensaje y fijate en
   **Entradas** si el marcador está. Si no está, el editor te lo borró al volver de la
   vista `</>` a la vista normal. Volvé a pegarlo y guardá **sin** volver a la vista normal.

## La tarjeta se publica pero el flujo queda esperando para siempre

- Fijate que hayas pegado la tarjeta **completa**, incluida la parte final `"actions"`.
  Sin el botón de envío, el flujo no recibe nunca la respuesta.
- Si la tarjeta se ve como texto plano o vacía en Teams, el JSON quedó mal. Pegalo en
  [adaptivecards.io/designer](https://adaptivecards.io/designer/) para encontrar el error.
  Las fórmulas `@{...}` ahí se van a ver como texto literal: eso es normal.

## El mensaje del bot muestra etiquetas HTML (`<p>`, `<b>`)

Lo pegaste en la vista normal en vez de la vista `</>`. Borralo, tocá `</>`, pegalo de
nuevo y guardá sin volver atrás.

## "Se requiere corregir la conexión"

En el menú de la izquierda: **Conexiones**. Buscá la de Microsoft Teams y volvé a
autenticarla. Suele pasar después de un cambio de contraseña.

## El botón "Ver la captura" no abre nada

La expresión `@{outputs('Captura')?['contentUrl']}` de la tarjeta quedó vacía. Mirá en el
historial la salida de la acción `Captura`: si está vacía, es que `Filtrar_imagenes` no
encontró ninguna imagen, y entonces la condición del paso 5 tendría que haber cortado el
flujo. Revisá que el nombre de esa acción sea exactamente `Filtrar_imagenes`.

## Una acción aparece en rojo con "no se encuentra la operación"

Pasa sobre todo si importaste el paquete en vez de armar el flujo a mano: el nombre
interno de esa acción cambió entre versiones del conector. Borrala y volvé a agregarla
desde la lista de acciones; los campos son los mismos de esta guía.

## Cómo investigar cualquier otra cosa

1. `···` sobre el flujo → **Detalles** → **Ejecuciones** → abrí la que falló.
2. Hacé clic en la acción marcada en rojo y leé **Entradas** y **Salidas**.
3. Si el problema parece estar en los datos que manda Teams, abrí el desencadenador y
   mirá **Salida sin procesar**: ahí está el JSON exacto que llegó.
4. Para probar una fórmula sin ejecutar todo, agregá un **Redactar** provisorio con solo
   esa expresión y ejecutá. Es la forma más rápida de aislar un problema.

---

# Parte 6 · Y ahora qué

Cuando esto funcione y quieras conectar ServiceNow, la carpeta raíz de este repositorio
tiene la versión completa: crea el incidente, sube la captura como adjunto y devuelve el
número real de ticket. La estructura de los flujos es la misma, así que lo que aprendiste
acá se aplica igual.
