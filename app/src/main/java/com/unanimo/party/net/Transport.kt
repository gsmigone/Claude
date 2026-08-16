package com.unanimo.party.net

import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

/**
 * Canal de mensajes con el anfitrión. El anfitrión usa un transporte
 * "loopback" que habla directo con el motor, así la interfaz es exactamente
 * la misma jugando de local o conectado por WiFi.
 */
interface Transport {
    val incoming: Flow<JSONObject>
    fun send(msg: JSONObject)
    fun close()
}

sealed interface NetEvent {
    data object Connected : NetEvent
    data class Failed(val reason: String) : NetEvent
    data class Closed(val reason: String) : NetEvent
}
