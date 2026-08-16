package com.unanimo.party.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unanimo.party.game.GameState
import com.unanimo.party.game.Phase
import com.unanimo.party.game.PlayerView
import com.unanimo.party.game.Protocol

@Composable
fun UnanimoApp(vm: GameViewModel) {
    val ui by vm.ui.collectAsState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
        ) {
            when (ui.screen) {
                GameViewModel.Screen.HOME -> HomeScreen(vm)
                GameViewModel.Screen.CONNECTING -> ConnectingScreen(ui, onCancel = { vm.leave() })
                GameViewModel.Screen.GAME -> when (ui.state.phase) {
                    Phase.LOBBY -> LobbyScreen(vm, ui)
                    Phase.PLAYING -> PlayScreen(vm, ui)
                    Phase.RESULTS -> ResultsScreen(vm, ui)
                    Phase.FINAL -> FinalScreen(vm, ui)
                }
            }

            ui.error?.let { msg ->
                AlertDialog(
                    onDismissRequest = { vm.dismissError() },
                    confirmButton = { TextButton(onClick = { vm.dismissError() }) { Text("Listo") } },
                    title = { Text("Ups") },
                    text = { Text(msg) }
                )
            }
        }
    }
}

// ---------------------------------------------------------------------- inicio

@Composable
private fun HomeScreen(vm: GameViewModel) {
    var name by rememberSaveable { mutableStateOf(vm.lastName()) }
    var manualIp by rememberSaveable { mutableStateOf("") }
    val rooms by vm.rooms.collectAsState()

    DisposableEffect(Unit) {
        vm.startScanning()
        onDispose { vm.stopScanning() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text(
            "UNÁNIMO",
            fontSize = 44.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            "Sale una consigna, todos escriben 8 palabras y suman puntos las que se repiten con las de los demás.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(24.dp))

        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(16) },
            label = { Text("Tu nombre") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(20.dp))

        Button(
            onClick = { vm.hostGame(name, "Sala de ${name.ifBlank { "Unánimo" }}") },
            enabled = name.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Text("Crear sala", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            "Uno solo crea la sala. Los demás se conectan desde la misma red WiFi.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )

        Spacer(Modifier.height(28.dp))
        HorizontalDivider()
        Spacer(Modifier.height(20.dp))

        Text("Unirme a una sala", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(10.dp))

        if (rooms.isEmpty()) {
            Text(
                "Buscando salas en la red…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            rooms.forEach { room ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable(enabled = name.isNotBlank()) { vm.joinGame(name, room.host) }
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(room.name, fontWeight = FontWeight.Bold)
                        Text(
                            room.host,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        OutlinedTextField(
            value = manualIp,
            onValueChange = { manualIp = it.trim() },
            label = { Text("…o escribí la IP del anfitrión") },
            placeholder = { Text("192.168.0.15") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = { vm.joinGame(name, manualIp) },
            enabled = name.isNotBlank() && manualIp.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Entrar")
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ConnectingScreen(ui: GameViewModel.Ui, onCancel: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(20.dp))
        Text(ui.connecting, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        TextButton(onClick = onCancel) { Text("Cancelar") }
    }
}

// ------------------------------------------------------------------------ sala

@Composable
private fun LobbyScreen(vm: GameViewModel, ui: GameViewModel.Ui) {
    val state = ui.state

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Text(state.roomName, fontSize = 24.sp, fontWeight = FontWeight.Bold)

        if (ui.iAmHost && ui.hostIp != null) {
            Text(
                "Que los demás entren a ${ui.hostIp}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "Jugadores ${state.players.count { it.connected }}/${Protocol.MAX_PLAYERS}",
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))

        state.players.forEach { p ->
            PlayerRow(
                player = p,
                isMe = p.id == ui.myId,
                isHost = p.id == state.hostId,
                trailing = {
                    if (ui.iAmHost && p.id != state.hostId) {
                        TextButton(onClick = { vm.kick(p.id) }) { Text("Sacar") }
                    }
                }
            )
        }

        Spacer(Modifier.height(20.dp))

        if (ui.iAmHost) {
            HostSettings(vm, state)
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { vm.startRound() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Text(
                    if (state.round == 0) "Empezar" else "Seguir jugando",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            Text(
                "Esperando a que el anfitrión arranque la ronda…",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(24.dp))
        TextButton(onClick = { vm.leave() }) { Text("Salir de la sala") }
    }
}

@Composable
private fun HostSettings(vm: GameViewModel, state: GameState) {
    var seconds by remember(state.secondsTotal) { mutableStateOf(state.secondsTotal.toFloat()) }
    var words by remember(state.wordsPerPlayer) { mutableStateOf(state.wordsPerPlayer.toFloat()) }
    var plurals by remember(state.ignorePlurals) { mutableStateOf(state.ignorePlurals) }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp)) {
            Text("Ajustes de la partida", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))

            Text("Tiempo por ronda: ${seconds.toInt()} s")
            Slider(
                value = seconds,
                onValueChange = { seconds = it },
                onValueChangeFinished = { vm.configure(seconds.toInt(), words.toInt(), plurals) },
                valueRange = 30f..180f,
                steps = 14
            )

            Text("Palabras por jugador: ${words.toInt()}")
            Slider(
                value = words,
                onValueChange = { words = it },
                onValueChangeFinished = { vm.configure(seconds.toInt(), words.toInt(), plurals) },
                valueRange = 4f..10f,
                steps = 5
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = plurals,
                    onCheckedChange = {
                        plurals = it
                        vm.configure(seconds.toInt(), words.toInt(), it)
                    }
                )
                Spacer(Modifier.width(12.dp))
                Text("Perro y perros cuentan igual", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun PlayerRow(
    player: PlayerView,
    isMe: Boolean,
    isHost: Boolean,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(10.dp)
                .background(
                    if (player.connected) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    CircleShape
                )
        )
        Spacer(Modifier.width(12.dp))
        Text(
            buildString {
                append(player.name)
                if (isMe) append(" (vos)")
                if (isHost) append(" ★")
            },
            fontWeight = if (isMe) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (player.waiting) {
            Text(
                "entra la próxima",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text("${player.score}", fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(4.dp))
        trailing()
    }
}

// ---------------------------------------------------------------------- ronda

@Composable
private fun PlayScreen(vm: GameViewModel, ui: GameViewModel.Ui) {
    val state = ui.state
    val me = ui.me
    val submitted = me?.submitted == true
    val waiting = me?.waiting == true

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Ronda ${state.round}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "${state.secondsLeft}s",
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                color = if (state.secondsLeft <= 10) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.secondary
            )
        }

        LinearProgressIndicator(
            progress = {
                if (state.secondsTotal <= 0) 0f
                else state.secondsLeft.toFloat() / state.secondsTotal.toFloat()
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                state.topic,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        when {
            waiting -> Text(
                "Entraste con la ronda empezada. Jugás desde la próxima.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            submitted -> {
                Text("¡Listo! Esperando al resto…", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                vm.myWords.filter { it.isNotBlank() }.forEach {
                    Text("• $it", modifier = Modifier.padding(vertical = 2.dp))
                }
            }

            else -> {
                for (i in 0 until state.wordsPerPlayer) {
                    OutlinedTextField(
                        value = vm.myWords.getOrElse(i) { "" },
                        onValueChange = { vm.setWord(i, it) },
                        label = { Text("Palabra ${i + 1}") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            imeAction = if (i == state.wordsPerPlayer - 1) ImeAction.Done else ImeAction.Next
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    )
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { vm.submit() },
                    enabled = vm.myWords.any { it.isNotBlank() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text("Listo", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        val ready = state.players.count { it.submitted && it.connected && !it.waiting }
        val total = state.players.count { it.connected && !it.waiting }
        Text(
            "$ready de $total ya terminaron",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
    }
}

// ----------------------------------------------------------------- resultados

@Composable
private fun ResultsScreen(vm: GameViewModel, ui: GameViewModel.Ui) {
    val state = ui.state
    val res = state.results
    val nameOf = state.players.associate { it.id to it.name }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Text("Resultados de la ronda ${res?.round ?: state.round}", fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Text(
            res?.topic ?: state.topic,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (res == null || res.rows.isEmpty()) {
            Text("Nadie escribió nada en esta ronda.")
        } else {
            val matched = res.rows.filter { it.points > 0 }
            val alone = res.rows.filter { it.points == 0 }

            if (matched.isEmpty()) {
                Text("¡Ninguna coincidencia! Nadie sumó puntos.")
            } else {
                Text("Coincidencias", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                matched.forEach { row ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(row.display, fontWeight = FontWeight.Bold)
                                Text(
                                    row.playerIds.mapNotNull { nameOf[it] }.joinToString(", "),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Text("+${row.points}", fontWeight = FontWeight.Black, fontSize = 18.sp)
                        }
                    }
                }
            }

            if (alone.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text("Sin coincidir", fontWeight = FontWeight.Bold)
                Text(
                    alone.joinToString(", ") { it.display },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("Puntajes", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        state.players.sortedByDescending { it.score }.forEach { p ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
            ) {
                Text(
                    if (p.id == ui.myId) "${p.name} (vos)" else p.name,
                    modifier = Modifier.weight(1f),
                    fontWeight = if (p.id == ui.myId) FontWeight.Bold else FontWeight.Normal
                )
                val gained = res?.gained?.get(p.id) ?: 0
                if (gained > 0) {
                    Text(
                        "+$gained  ",
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text("${p.score}", fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(24.dp))

        if (ui.iAmHost) {
            Button(
                onClick = { vm.nextRound() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text("Siguiente ronda", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { vm.endGame() }, modifier = Modifier.fillMaxWidth()) {
                Text("Terminar la partida")
            }
        } else {
            Text(
                "Esperando al anfitrión…",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun FinalScreen(vm: GameViewModel, ui: GameViewModel.Ui) {
    val ranking = ui.state.players.sortedByDescending { it.score }
    val top = ranking.firstOrNull()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Fin del juego", fontSize = 28.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(8.dp))
        if (top != null) {
            Text(
                "Ganó ${top.name} con ${top.score} puntos",
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(24.dp))

        ranking.forEachIndexed { i, p ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(12.dp)
                    )
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${i + 1}°", fontWeight = FontWeight.Black, modifier = Modifier.width(40.dp))
                Text(
                    if (p.id == ui.myId) "${p.name} (vos)" else p.name,
                    modifier = Modifier.weight(1f)
                )
                Text("${p.score}", fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(28.dp))

        if (ui.iAmHost) {
            Button(
                onClick = { vm.nextRound() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text("Jugar de nuevo", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { vm.leave() }) { Text("Volver al inicio") }
    }
}
