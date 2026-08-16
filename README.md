# Unánimo — juego de palabras para 2 a 8 jugadores

App Android para jugar al Unánimo entre amigos: sale una consigna, cada uno
escribe sus palabras y suman puntos las que coinciden con las de los demás.

- Hasta **8 jugadores** conectados por **WiFi** (todos en la misma red).
- Uno crea la sala desde su celular; ese teléfono hace de servidor.
- No necesita internet ni cuenta de nada: todo pasa dentro de la red local.

## Cómo se juega

1. Todos abren la app y escriben su nombre.
2. Uno toca **Crear sala**. Le queda la IP en pantalla (ej. `192.168.0.15`).
3. Los demás tocan la sala en la lista (aparece sola en la mayoría de las redes)
   o escriben esa IP y tocan **Entrar**.
4. El anfitrión elige tiempo por ronda, cuántas palabras se escriben y si
   "perro" y "perros" cuentan igual. Después toca **Empezar**.
5. Aparece la consigna (ej. *Cosas que hay en una cocina*) y todos escriben sus
   8 palabras antes de que se acabe el tiempo.
6. La ronda cierra cuando todos tocaron **Listo** o cuando se acaba el reloj.

### Puntaje

- Una palabra que escribieron **N jugadores** vale **N puntos para cada uno**.
- Si nadie más la escribió, no suma nada.
- Repetir la misma palabra en tu propia lista cuenta una sola vez.
- Se ignoran mayúsculas, acentos, signos y los artículos del principio
  ("la heladera" = "heladera"). La `ñ` sí se respeta (`año` ≠ `ano`).

El anfitrión puede seguir con otra ronda, terminar la partida (aparece el
podio) o volver a empezar de cero con los mismos jugadores.

## Descargar el APK

El APK se compila solo en GitHub Actions:

1. Andá a la pestaña **Actions** → workflow **Build APK**.
2. Abrí la última corrida y descargá el artefacto `unanimo-apk`, o corré el
   workflow a mano (**Run workflow**) para que además publique el APK en la
   sección **Releases** con el tag `apk-latest`.
3. Pasale el archivo `unanimo.apk` a cada teléfono, tocalo y aceptá instalar
   desde origen desconocido. Android 8+.

Está firmado con la clave de debug: sirve para instalarlo entre amigos, no para
subirlo a Google Play.

## Compilar en tu máquina

Con Android Studio (o el SDK de Android instalado):

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # tests del motor de juego y del puntaje
```

## Cómo está armado

| Archivo | Qué hace |
| --- | --- |
| `game/GameEngine.kt` | Estado autoritativo de la partida (vive en el anfitrión) |
| `game/Scoring.kt` | Puntaje de la ronda |
| `game/Normalizer.kt` | Compara palabras ignorando acentos, plurales, etc. |
| `game/Topics.kt` | Las consignas |
| `game/Protocol.kt` | Mensajes JSON y snapshot del estado |
| `net/HostServer.kt` | Servidor TCP de la sala (puerto 47238) |
| `net/ClientTransport.kt` | Conexión de los invitados |
| `net/Discovery.kt` | Encuentra salas en la red (mDNS) |
| `ui/` | Pantallas en Jetpack Compose |

El anfitrión también juega: su interfaz usa un transporte "loopback" que habla
directo con el motor, así la pantalla es la misma para todos.

### Si no aparece la sala en la lista

Algunas redes bloquean el multicast que usa el descubrimiento automático. En
ese caso escribí a mano la IP que muestra el anfitrión. Si tampoco conecta,
suele ser que el WiFi tiene aislamiento de clientes (típico en redes de
hoteles o wifi público): probá con un WiFi casero o compartiendo datos desde
un celular.
