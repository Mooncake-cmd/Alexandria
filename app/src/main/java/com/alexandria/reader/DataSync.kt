package com.alexandria.reader

import org.json.JSONObject

/**
 * Marcadores, anotações e tempo de leitura entre aparelhos (as mesmas regras do site, em
 * core/dataSync.ts). Vão no mesmo arquivo da organização da biblioteca (alexandria-config.json).
 *
 * - Marcadores e anotações: cada um tem um id fixo (livro + hora de criação + posição) e a hora da
 *   última mudança; vale a mais recente. Apagar deixa uma marca de "removido".
 * - Tempo de leitura: tempo não se junta por "o mais recente"; cada aparelho publica só o próprio
 *   tempo (por dia e por livro), e cada um mostra o seu mais o dos outros.
 * - Zerar as estatísticas (ou o tempo de um livro) vale em todos: fica a hora em [Resets], e cada
 *   aparelho apaga o seu ao ver; o tempo dos outros publicado antes disso deixa de contar.
 */
object DataSync {
    const val BOOKMARK = "bookmark"
    const val NOTE = "note"

    data class Mark(
        val book: String,
        val kind: String,
        val name: String,
        val excerpt: String,
        val text: String,
        val position: Long,
        val created: Long,
        val removed: Boolean,
        val updated: Long
    )

    /** Tempo publicado por um aparelho: segundos por dia e por livro. */
    data class Stats(val updated: Long, val days: Map<String, Long>, val books: Map<String, Long>)

    data class Resets(val all: Long, val books: Map<String, Long>) {
        fun forBook(key: String) = maxOf(all, books[key] ?: 0L)
    }

    val NO_RESETS = Resets(0, emptyMap())

    /** Marcador ou anotação como está neste aparelho. */
    data class LocalMark(val book: String, val kind: String, val name: String, val excerpt: String, val text: String, val position: Long, val created: Long) {
        val id get() = markId(book, kind, created, position)
    }

    fun markId(book: String, kind: String, created: Long, position: Long) = "${kind.first()}:${book.take(16)}:$created:$position"

    /** Intervalo mínimo entre duas publicações do tempo deste aparelho (o tempo muda a cada minuto lido). */
    const val STATS_EVERY = 5 * 60_000L

    // ---------- JSON ----------

    fun parseMarks(o: JSONObject?): Map<String, Mark> {
        val out = LinkedHashMap<String, Mark>()
        o ?: return out
        for (id in o.keys()) o.optJSONObject(id)?.let {
            out[id] = Mark(it.optString("book"), it.optString("kind", BOOKMARK), it.optString("name"), it.optString("excerpt"), it.optString("text"),
                it.optLong("position"), it.optLong("created"), it.optBoolean("removed"), it.optLong("updated"))
        }
        return out
    }

    fun marksJson(marks: Map<String, Mark>): JSONObject {
        val o = JSONObject()
        for ((id, m) in marks.toSortedMap()) {
            val j = JSONObject().put("book", m.book).put("kind", m.kind).put("position", m.position).put("created", m.created)
                .put("removed", m.removed).put("updated", m.updated)
            if (m.kind == NOTE) j.put("excerpt", m.excerpt).put("text", m.text) else j.put("name", m.name)
            o.put(id, j)
        }
        return o
    }

    private fun longs(o: JSONObject?): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        o ?: return out
        for (k in o.keys()) out[k] = o.optLong(k)
        return out
    }

    private fun longsJson(m: Map<String, Long>): JSONObject = JSONObject().also { o -> for ((k, v) in m.toSortedMap()) o.put(k, v) }

    fun parseStats(o: JSONObject?): Map<String, Stats> {
        val out = LinkedHashMap<String, Stats>()
        o ?: return out
        for (device in o.keys()) o.optJSONObject(device)?.let {
            out[device] = Stats(it.optLong("updated"), longs(it.optJSONObject("days")), longs(it.optJSONObject("books")))
        }
        return out
    }

    fun statsJson(stats: Map<String, Stats>): JSONObject {
        val o = JSONObject()
        for ((device, s) in stats.toSortedMap()) o.put(device, JSONObject().put("updated", s.updated).put("days", longsJson(s.days)).put("books", longsJson(s.books)))
        return o
    }

    fun parseResets(o: JSONObject?): Resets = if (o == null) NO_RESETS else Resets(o.optLong("all"), longs(o.optJSONObject("books")))

    fun resetsJson(r: Resets): JSONObject = JSONObject().put("all", r.all).put("books", longsJson(r.books))

    // ---------- junção ----------

    fun mergeMarks(a: Map<String, Mark>, b: Map<String, Mark>): Map<String, Mark> {
        val out = LinkedHashMap(a)
        for ((k, v) in b) if (out[k].let { it == null || v.updated > it.updated }) out[k] = v
        return out
    }

    fun mergeStats(a: Map<String, Stats>, b: Map<String, Stats>): Map<String, Stats> {
        val out = LinkedHashMap(a)
        for ((k, v) in b) if (out[k].let { it == null || v.updated > it.updated }) out[k] = v
        return out
    }

    fun mergeResets(a: Resets, b: Resets): Resets {
        val books = LinkedHashMap(a.books)
        for ((k, v) in b.books) books[k] = maxOf(books[k] ?: 0L, v)
        return Resets(maxOf(a.all, b.all), books)
    }

    // ---------- marcadores e anotações ----------

    private fun sameContent(e: Mark, m: LocalMark) = !e.removed && e.name == m.name && e.excerpt == m.excerpt && e.text == m.text

    /**
     * Mudanças de marcadores e anotações feitas aqui desde o espelho. [hadMarks]: ids que o aparelho
     * tinha na última vez (os que sumiram foram apagados aqui, se o livro ainda está aqui; sem o
     * livro, sumiram junto com ele e não contam). Na primeira vez ([seed]) nada é apagado e o que já
     * está na nuvem ganha.
     */
    fun markChanges(mirror: Map<String, Mark>, local: Map<String, LocalMark>, books: Set<String>, hadMarks: Collection<String>, now: Long, seed: Boolean): Map<String, Mark> {
        val out = LinkedHashMap(mirror)
        for ((id, m) in local) {
            val e = out[id]
            if (e != null && (e.removed || seed || sameContent(e, m))) continue
            out[id] = Mark(m.book, m.kind, m.name, m.excerpt, m.text, m.position, m.created, false, if (seed) LibrarySync.SEED else now)
        }
        if (!seed) for (id in hadMarks) {
            val e = out[id] ?: continue
            if (id !in local && !e.removed && e.book in books) out[id] = e.copy(removed = true, updated = now)
        }
        return out
    }

    data class MarkPlan(val add: List<Mark>, val remove: List<String>, val change: List<Mark>)

    /** O que mudar aqui para os marcadores e anotações ficarem como no documento (só nos livros daqui). */
    fun markPlan(marks: Map<String, Mark>, local: Map<String, LocalMark>, books: Set<String>): MarkPlan {
        val add = mutableListOf<Mark>()
        val remove = mutableListOf<String>()
        val change = mutableListOf<Mark>()
        for ((key, e) in marks) {
            if (e.book !in books) continue
            // O id é sempre o calculado dos dados (um id diferente no arquivo não duplica marcadores).
            val id = markId(e.book, e.kind, e.created, e.position)
            if (id != key && marks.containsKey(id)) continue
            val mine = local[id]
            when {
                e.removed -> if (mine != null) remove += id
                mine == null -> add += e
                !sameContent(e, mine) -> change += e
            }
        }
        return MarkPlan(add, remove, change)
    }

    // ---------- tempo de leitura ----------

    /**
     * O tempo que este aparelho publica: o do banco daqui ([days], [books]). Livros que não estão mais
     * aqui guardam o que já tinham publicado, menos os zerados depois disso. Null: não publicar agora
     * (nada mudou, ou mudou há menos de [STATS_EVERY] e não é urgente).
     */
    fun ownStats(previous: Stats?, days: Map<String, Long>, books: Map<String, Long>, resets: Resets, now: Long, urgent: Boolean): Stats? {
        val keep = LinkedHashMap<String, Long>()
        previous?.books?.forEach { (k, v) -> if (k !in books && v > 0 && resets.forBook(k) <= previous.updated) keep[k] = v }
        val newBooks = LinkedHashMap(keep).apply { putAll(books.filterValues { it > 0 }) }
        val newDays = days.filterValues { it > 0 }
        if (previous != null && previous.days == newDays && previous.books == newBooks) return null
        val newDay = previous == null || newDays.keys.any { it !in previous.days }
        if (previous != null && !urgent && !newDay && now - previous.updated < STATS_EVERY) return null
        return Stats(now, newDays, newBooks)
    }

    /** Tempo dos outros aparelhos que ainda vale (publicado depois do último "zerar"). */
    fun othersDays(stats: Map<String, Stats>, me: String, resets: Resets): Map<String, Long> {
        val out = HashMap<String, Long>()
        for ((device, s) in stats) {
            if (device == me || s.updated < resets.all) continue
            for ((day, sec) in s.days) out[day] = (out[day] ?: 0L) + sec
        }
        return out
    }

    fun othersBook(stats: Map<String, Stats>, me: String, resets: Resets, key: String): Long {
        val since = resets.forBook(key)
        return stats.entries.filter { it.key != me && it.value.updated >= since }.sumOf { it.value.books[key] ?: 0L }
    }

    /** Dias daqui somados aos dos outros aparelhos. */
    fun withOthers(local: Map<String, Long>, others: Map<String, Long>): Map<String, Long> {
        val out = HashMap(local)
        for ((day, sec) in others) out[day] = (out[day] ?: 0L) + sec
        return out
    }
}
