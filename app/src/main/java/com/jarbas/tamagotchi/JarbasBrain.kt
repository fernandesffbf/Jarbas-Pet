package com.jarbas.tamagotchi

import android.content.Context

class JarbasBrain(context: Context) {

    private val engine = JarbasAutonomousEngine(context)

    fun respond(
        userMessage: String,
        history: List<String> = emptyList(),
        isVisiting: Boolean = false,
        generationId: Long = 0L
    ): String {
        return engine.converseTurn(
            userText = userMessage,
            history = history,
            isVisiting = isVisiting,
            generationId = generationId
        ).text
    }
}
