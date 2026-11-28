package com.alexandria.reader

import android.os.Handler
import android.os.Looper

/**
 * Estado da nuvem para o ícone discreto do cabeçalho (o mesmo do site): enviando, tudo enviado (com
 * a hora) ou erro. Conta os envios em andamento para o "enviado" só aparecer quando todos terminarem.
 */
object CloudStatus {
    enum class State { OFF, SENDING, OK, ERROR }

    var state = State.OFF
        private set
    var at = 0L
        private set
    var message: String? = null
        private set
    private var pending = 0
    private val main = Handler(Looper.getMainLooper())
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    fun addListener(listener: () -> Unit) = listeners.add(listener)
    fun removeListener(listener: () -> Unit) = listeners.remove(listener)

    private fun changed() {
        if (Looper.myLooper() == Looper.getMainLooper()) listeners.forEach { it() } else main.post { listeners.forEach { it() } }
    }

    @Synchronized
    fun started() {
        pending++
        state = State.SENDING
        changed()
    }

    @Synchronized
    fun finished(error: Throwable? = null) {
        pending = maxOf(0, pending - 1)
        if (error != null) {
            state = State.ERROR
            at = System.currentTimeMillis()
            message = error.message
        } else if (pending == 0) {
            state = State.OK
            at = System.currentTimeMillis()
            message = null
        }
        changed()
    }

    @Synchronized
    fun off() {
        pending = 0
        state = State.OFF
        changed()
    }

    /** Texto do ícone e da explicação ao tocar. */
    fun describe(): Pair<String, String> {
        val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(at))
        return when (state) {
            State.OFF -> Pair("", "")
            State.SENDING -> Pair("☁↑", "Enviando as mudanças para a nuvem…")
            State.OK -> Pair("☁✓", "Tudo enviado para a nuvem ($time).")
            State.ERROR -> Pair("☁!", "Não foi possível enviar para a nuvem ($time)${message?.let { ": $it" } ?: "."} Tenta de novo sozinho na próxima mudança.")
        }
    }
}
