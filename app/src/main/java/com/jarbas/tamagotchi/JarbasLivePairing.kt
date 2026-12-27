package com.jarbas.tamagotchi

import java.util.UUID

data class RoomPairToken(val token: String, val expiresAtMs: Long, val role: String = "VISITOR")

object JarbasLivePairing {
    fun generateToken(ttlMinutes: Long = 10L) =
        RoomPairToken("ROOM-${UUID.randomUUID().toString().take(6).uppercase()}", System.currentTimeMillis() + ttlMinutes * 60_000L)

    fun isValid(token: RoomPairToken?, nowMs: Long = System.currentTimeMillis()) =
        token != null && token.token.startsWith("ROOM-") && nowMs < token.expiresAtMs

    fun canStartDuel(isPaired: Boolean, pairedFriendsCount: Int, activeToken: RoomPairToken?) =
        isPaired && pairedFriendsCount > 0 && isValid(activeToken)
}
