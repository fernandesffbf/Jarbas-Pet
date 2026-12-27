package com.jarbas.tamagotchi

import android.content.Context

class JarbasMemory(context: Context) {

    private val store = JarbasAtomicStore(context)

    fun load(): JarbasVitalState = store.loadState()

    fun save(state: JarbasVitalState): Boolean = store.saveState(state)
}
