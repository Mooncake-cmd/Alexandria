package com.alexandria.reader

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sincronização da organização da biblioteca entre aparelhos (as mesmas regras do site, em
 * core/librarySync.ts): abas, aba/prateleira/Estante de cada livro e livros removidos, num arquivo
 * das Mensagens salvas. Cada item tem a hora da última mudança e vale a mais recente.
 */
object LibrarySync {
    data class Book(val name: String, val size: Long, val tab: String, val shelf: String, val finished: Boolean, val removed: Boolean, val updated: Long)
    data class Tab(val name: String, val type: String, val chat: CloudChat?, val order: Int, val deleted: Boolean, val updated: Long)
    data class Doc(
        val tabs: Map<String, Tab>,
        val books: Map<String, Book>,
        /** Marcadores e anotações (ver [DataSync]). */
        val marks: Map<String, DataSync.Mark> = emptyMap(),
        /** Tempo de leitura publicado por aparelho. */
        val stats: Map<String, DataSync.Stats> = emptyMap(),
        val resets: DataSync.Resets = DataSync.NO_RESETS
    )
    data class Local(val name: String, val size: Long, val tab: String, val shelf: String, val finished: Boolean)
    data class Update(val key: String, val tab: String, val shelf: String, val finished: Boolean)
    data class Plan(val remove: List<String>, val update: List<Update>, val tabs: List<AppTab>?)

    const val SEED = 1L
    val EMPTY = Doc(emptyMap(), emptyMap())

    fun parse(json: String?): Doc {
        val o = try {
            JSONObject(json ?: return EMPTY)
        } catch (e: org.json.JSONException) {
            return EMPTY
        }
        val tabs = LinkedHashMap<String, Tab>()
        o.optJSONObject("tabs")?.let { t ->
            for (id in t.keys()) t.optJSONObject(id)?.let {
                tabs[id] = Tab(it.optString("name"), it.optString("type", AppTabs.BOOKS), CloudChat.from(it.optJSONObject("chat")), it.optInt("order"), it.optBoolean("deleted"), it.optLong("updated"))
            }
        }
        val books = LinkedHashMap<String, Book>()
        o.optJSONObject("books")?.let { b ->
            for (key in b.keys()) b.optJSONObject(key)?.let {
                books[key] = Book(it.optString("name"), it.optLong("size"), it.optString("tab", AppTabs.MAIN), it.optString("shelf"), it.optBoolean("finished"), it.optBoolean("removed"), it.optLong("updated"))
            }
        }
        return Doc(tabs, books, DataSync.parseMarks(o.optJSONObject("marks")), DataSync.parseStats(o.optJSONObject("stats")), DataSync.parseResets(o.optJSONObject("resets")))
    }

    fun serialize(doc: Doc): String {
        val tabs = JSONObject()
        for ((id, t) in doc.tabs.toSortedMap()) tabs.put(id, JSONObject().put("name", t.name).put("type", t.type).put("chat", t.chat?.toJson() ?: JSONObject.NULL)
            .put("order", t.order).put("deleted", t.deleted).put("updated", t.updated))
        val books = JSONObject()
        for ((key, b) in doc.books.toSortedMap()) books.put(key, JSONObject().put("name", b.name).put("size", b.size).put("tab", b.tab).put("shelf", b.shelf)
            .put("finished", b.finished).put("removed", b.removed).put("updated", b.updated))
        return JSONObject().put("format", "alexandria-config").put("version", 1).put("tabs", tabs).put("books", books)
            .put("marks", DataSync.marksJson(doc.marks)).put("stats", DataSync.statsJson(doc.stats)).put("resets", DataSync.resetsJson(doc.resets)).toString()
    }

    /** Versão das regras da primeira sincronização (subir faz os aparelhos refazerem a primeira vez). */
    const val VERSION = 2

    /**
     * Em cada item, vale o mudado por último. Empate: o primeiro, menos numa aba, em que a que tem
     * grupo ganha da que não tem (o grupo é a informação que não se pode perder).
     */
    fun merge(a: Doc, b: Doc): Doc {
        val tabs = LinkedHashMap(a.tabs)
        for ((k, v) in b.tabs) if (tabs[k].let { it == null || v.updated > it.updated || (v.updated == it.updated && it.chat == null && v.chat != null) }) tabs[k] = v
        val books = LinkedHashMap(a.books)
        for ((k, v) in b.books) if (books[k].let { it == null || v.updated > it.updated }) books[k] = v
        return Doc(tabs, books, DataSync.mergeMarks(a.marks, b.marks), DataSync.mergeStats(a.stats, b.stats), DataSync.mergeResets(a.resets, b.resets))
    }

    private fun same(e: Book, b: Local) = !e.removed && e.tab == b.tab && e.shelf == b.shelf && e.finished == b.finished
    private fun same(e: Tab, t: AppTab, order: Int) = !e.deleted && e.name == t.name && e.type == t.type && e.chat?.id == t.chat?.id && e.order == order

    /** Mudanças deste aparelho desde o espelho (na primeira vez, o que já está na nuvem ganha). */
    fun localChanges(mirror: Doc, books: Map<String, Local>, tabs: List<AppTab>, hadKeys: Collection<String>, hadTabs: Collection<String>, now: Long, seed: Boolean): Pair<Doc, Boolean> {
        val outBooks = LinkedHashMap(mirror.books)
        val outTabs = LinkedHashMap(mirror.tabs)
        var changed = false
        val stamp = if (seed) SEED else now
        val had = hadKeys.toSet()
        for ((key, b) in books) {
            val e = outBooks[key]
            // Na primeira vez, ou num livro que acabou de chegar (baixado da nuvem), vale o que a nuvem
            // sabe dele. Só um livro removido e importado de novo volta a valer daqui.
            if (e != null && (same(e, b) || seed || (key !in had && !e.removed))) continue
            outBooks[key] = Book(b.name, b.size, b.tab, b.shelf, b.finished, false, stamp)
            changed = true
        }
        for (key in hadKeys) {
            val e = outBooks[key] ?: continue
            if (key !in books && !e.removed) {
                outBooks[key] = e.copy(removed = true, updated = now)
                changed = true
            }
        }
        tabs.forEachIndexed { order, t ->
            val e = outTabs[t.id]
            if (e != null && same(e, t, order)) return@forEachIndexed
            if (e != null && seed) {
                // Na primeira vez a nuvem ganha, menos quando ela só sabe a aba sem grupo e aqui há um grupo.
                if (e.updated <= SEED && e.chat == null && t.chat != null && e.type == t.type) {
                    outTabs[t.id] = e.copy(chat = t.chat, updated = SEED + 1)
                    changed = true
                }
                return@forEachIndexed
            }
            outTabs[t.id] = Tab(t.name, t.type, t.chat, order, false, stamp)
            changed = true
        }
        val present = tabs.map { it.id }.toSet()
        for (id in hadTabs) {
            val e = outTabs[id] ?: continue
            if (id !in present && !e.deleted && id != AppTabs.MAIN) {
                outTabs[id] = e.copy(deleted = true, updated = now)
                changed = true
            }
        }
        return Pair(mirror.copy(tabs = outTabs, books = outBooks), changed)
    }

    /** O que mudar neste aparelho para ficar como o documento combinado. */
    fun plan(doc: Doc, books: Map<String, Local>, tabs: List<AppTab>): Plan {
        val live = doc.tabs.filter { !it.value.deleted }
        val known = setOf(AppTabs.MAIN) + live.keys
        val remove = mutableListOf<String>()
        val update = mutableListOf<Update>()
        for ((key, b) in books) {
            val e = doc.books[key] ?: continue
            if (e.removed) remove += key
            else {
                // Livro numa aba apagada (ou ainda desconhecida aqui) fica na principal.
                val tab = if (e.tab in known) e.tab else AppTabs.MAIN
                if (tab != b.tab || e.shelf != b.shelf || e.finished != b.finished) update += Update(key, tab, e.shelf, e.finished)
            }
        }
        val wanted = live.entries.sortedWith(compareBy<Map.Entry<String, Tab>> { if (it.key == AppTabs.MAIN) 0 else 1 }.thenBy { it.value.order }.thenBy { it.key })
            .map { (id, t) -> AppTab(id, t.name, if (id == AppTabs.MAIN) AppTabs.BOOKS else t.type, t.chat) }.toMutableList()
        if (wanted.none { it.isMain }) tabs.firstOrNull { it.isMain }?.let { wanted.add(0, it) }
        val same = wanted.size == tabs.size && wanted.indices.all { i -> wanted[i].id == tabs[i].id && wanted[i].name == tabs[i].name && wanted[i].type == tabs[i].type && wanted[i].chat?.id == tabs[i].chat?.id }
        return Plan(remove, update, if (same || doc.tabs.isEmpty()) null else wanted)
    }

    // ---------- no aparelho ----------

    private const val PREFS = "librarysync"
    private val main = Handler(Looper.getMainLooper())
    private var running = false
    private var startedAt = 0L
    private var again = false

    /** Esquece uma rodada em andamento (testes). */
    fun reset() {
        running = false
        again = false
    }
    /** Enquanto aplica o que veio de fora, as mudanças na biblioteca não contam como locais. */
    var applying = false
        private set

    private fun snapshot(db: LibraryDatabase): Pair<Map<String, Local>, Map<String, LibraryItem>> {
        val books = LinkedHashMap<String, Local>()
        val items = LinkedHashMap<String, LibraryItem>()
        for (item in db.all()) {
            if (item.fileSize <= 0) continue
            val key = SyncData.key(item.name, item.fileSize)
            books[key] = Local(item.name, item.fileSize, item.tab, item.shelf, item.finished)
            items[key] = item
        }
        return Pair(books, items)
    }

    /**
     * Uma rodada: junta o daqui com o da nuvem, aplica a diferença e grava se precisar. [remove]
     * tira um livro deste aparelho (com as cópias); [done] recebe se algo mudou aqui.
     */
    fun syncNow(context: Context, db: LibraryDatabase, remove: (LibraryItem) -> Unit, done: (Boolean) -> Unit = {}) {
        if (!TelegramCloud.connected(context)) {
            CloudStatus.off()
            return done(false)
        }
        // Uma rodada sem resposta há mais de 2 minutos (conexão perdida) não trava as próximas.
        if (running && System.currentTimeMillis() - startedAt < 120_000) {
            again = true
            return done(false)
        }
        running = true
        startedAt = System.currentTimeMillis()
        CloudStatus.started()
        val app = context.applicationContext
        TelegramCloud.readConfig(context) { result ->
            val remote = result.getOrNull()
            if (remote == null) {
                running = false
                CloudStatus.finished(result.exceptionOrNull() ?: IllegalStateException("sem resposta"))
                return@readConfig done(false)
            }
            val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val mirror = parse(p.getString("doc", null))
            val hadKeys = p.getString("keys", null)?.let { s -> JSONArray(s).let { a -> (0 until a.length()).map { a.getString(it) } } }.orEmpty()
            val hadTabs = p.getString("tabs", null)?.let { s -> JSONArray(s).let { a -> (0 until a.length()).map { a.getString(it) } } }.orEmpty()
            val (books, items) = snapshot(db)
            val tabs = AppTabs.all(app)
            // Primeira vez (ou regras novas): compara com o que já está na nuvem, para a nuvem ganhar.
            val seed = !p.getBoolean("seeded", false) || p.getInt("version", 1) < VERSION
            val base = if (seed) merge(remote, mirror) else mirror
            val mine = localChanges(base, books, tabs, if (seed) emptyList() else hadKeys, if (seed) emptyList() else hadTabs, System.currentTimeMillis(), seed).first
            val merged = merge(mine, remote)
            val plan = plan(merged, books, tabs)
            applying = true
            try {
                plan.tabs?.let { wanted ->
                    AppTabs.save(app, wanted)
                    if (wanted.none { it.id == AppTabs.current(app).id }) AppTabs.setCurrent(app, AppTabs.MAIN)
                }
                for (u in plan.update) {
                    val item = items[u.key] ?: continue
                    if (item.tab != u.tab) db.setTab(item.id, u.tab)
                    if (item.shelf != u.shelf) db.setShelf(item.id, u.shelf)
                    if (item.finished != u.finished) db.setFinished(item.id, u.finished)
                }
                for (key in plan.remove) items[key]?.let(remove)
            } finally {
                applying = false
            }
            val data = syncData(app, db, p, base, remote, merged)
            val changedHere = plan.tabs != null || plan.update.isNotEmpty() || plan.remove.isNotEmpty() || data.changedHere
            val final = data.doc
            val finish = { saved: Doc, error: Throwable? ->
                val after = snapshot(db).first.keys
                p.edit().putString("doc", serialize(saved)).putString("keys", JSONArray(after.toList()).toString())
                    .putString("tabs", JSONArray(AppTabs.all(app).map { it.id }).toString()).putBoolean("seeded", true).putInt("version", VERSION)
                    .putString("marks", JSONArray(localMarks(db).keys.toList()).toString()).putBoolean("dataSeeded", true)
                    .putString("appliedResets", DataSync.resetsJson(saved.resets).toString()).remove("pendingResets").apply()
                othersCache = null
                running = false
                CloudStatus.finished(error)
                done(changedHere)
                if (again) {
                    again = false
                    main.post { syncNow(app, db, remove) }
                }
            }
            if (serialize(final) == serialize(remote)) finish(final, null)
            else TelegramCloud.writeConfig(app, final) { written -> finish(written.getOrDefault(final), written.exceptionOrNull()) }
        }
    }

    // ---------- marcadores, anotações e tempo (DataSync) ----------

    private class DataResult(val doc: Doc, val changedHere: Boolean)

    /** Marcadores e anotações deste aparelho, pela chave do livro. */
    private fun localMarks(db: LibraryDatabase): Map<String, DataSync.LocalMark> {
        val keys = db.all().filter { it.fileSize > 0 }.associate { it.id to SyncData.key(it.name, it.fileSize) }
        val out = LinkedHashMap<String, DataSync.LocalMark>()
        for (b in db.allBookmarks()) keys[b.itemId]?.let { key ->
            DataSync.LocalMark(key, DataSync.BOOKMARK, b.name, "", "", b.position, b.createdAt).let { out[it.id] = it }
        }
        for (n in db.allNotes()) keys[n.itemId]?.let { key ->
            DataSync.LocalMark(key, DataSync.NOTE, "", n.excerpt, n.text, n.position.toLong(), n.createdAt).let { out[it.id] = it }
        }
        return out
    }

    private fun readResets(json: String?): DataSync.Resets = try {
        DataSync.parseResets(json?.let { JSONObject(it) })
    } catch (e: org.json.JSONException) {
        DataSync.NO_RESETS
    }

    /**
     * Junta marcadores, anotações e tempo: aplica aqui os "zerar" de outros aparelhos, publica o tempo
     * deste e traz os marcadores e anotações dos livros que estão aqui.
     */
    private fun syncData(app: Context, db: LibraryDatabase, p: android.content.SharedPreferences, base: Doc, remote: Doc, merged: Doc): DataResult {
        val now = System.currentTimeMillis()
        val device = deviceId(app)
        val firstTime = !p.getBoolean("dataSeeded", false)
        val pending = readResets(p.getString("pendingResets", null))
        val resets = DataSync.mergeResets(merged.resets, pending)
        // Na primeira vez, os "zerar" antigos já valeram para o tempo daqui (não apaga nada).
        val applied = if (firstTime) resets else DataSync.mergeResets(readResets(p.getString("appliedResets", null)), pending)
        var cleared = false
        applying = true
        try {
            if (resets.all > applied.all) {
                db.clearStatistics()
                cleared = true
            }
            val byKey = db.all().filter { it.fileSize > 0 }.associateBy { SyncData.key(it.name, it.fileSize) }
            for ((key, at) in resets.books) if (at > maxOf(applied.all, applied.books[key] ?: 0L) && at > resets.all) {
                byKey[key]?.let { if (it.readingSeconds > 0) { db.clearBookTime(it.id); cleared = true } }
            }
        } finally {
            applying = false
        }
        val items = db.all().filter { it.fileSize > 0 }
        val byKey = items.associateBy { SyncData.key(it.name, it.fileSize) }
        val books = byKey.keys
        val local = localMarks(db)
        val hadMarks = p.getString("marks", null)?.let { s -> JSONArray(s).let { a -> (0 until a.length()).map { a.getString(it) } } }.orEmpty()
        val marks = DataSync.markChanges(base.marks, local, books, hadMarks, now, firstTime)
        val previous = (base.stats[device] ?: remote.stats[device])
        val own = DataSync.ownStats(previous, db.readingDays(), byKey.mapValues { it.value.readingSeconds }, resets, now, urgent = true)
        val stats = if (own != null) base.stats + (device to own) else base.stats
        val mine = base.copy(marks = marks, stats = stats, resets = resets)
        val doc = merged.copy(
            marks = DataSync.mergeMarks(mine.marks, remote.marks),
            stats = DataSync.mergeStats(mine.stats, remote.stats),
            resets = DataSync.mergeResets(resets, remote.resets)
        )
        val plan = DataSync.markPlan(doc.marks, local, books)
        applying = true
        try {
            val dbIds = HashMap<String, Long>()
            val keys = items.associate { it.id to SyncData.key(it.name, it.fileSize) }
            for (b in db.allBookmarks()) keys[b.itemId]?.let { dbIds[DataSync.markId(it, DataSync.BOOKMARK, b.createdAt, b.position)] = b.id }
            for (n in db.allNotes()) keys[n.itemId]?.let { dbIds[DataSync.markId(it, DataSync.NOTE, n.createdAt, n.position.toLong())] = n.id }
            for (m in plan.add) {
                val item = byKey[m.book] ?: continue
                if (m.kind == DataSync.NOTE) db.insertNote(item.id, m.excerpt, m.text, m.position.toInt(), m.created)
                else db.insertBookmark(item.id, m.name, m.position, m.created)
            }
            for (id in plan.remove) {
                val dbId = dbIds[id] ?: continue
                if (id.startsWith("n:")) db.removeNote(dbId) else db.removeBookmark(dbId)
            }
            for (m in plan.change) {
                val dbId = dbIds[DataSync.markId(m.book, m.kind, m.created, m.position)] ?: continue
                if (m.kind == DataSync.NOTE) db.updateNote(dbId, m.text) else db.renameBookmark(dbId, m.name)
            }
        } finally {
            applying = false
        }
        val othersChanged = DataSync.othersDays(doc.stats, device, doc.resets) != DataSync.othersDays(base.stats, device, base.resets)
        return DataResult(doc, cleared || plan.add.isNotEmpty() || plan.remove.isNotEmpty() || plan.change.isNotEmpty() || othersChanged)
    }

    /** Pede que o tempo de leitura seja zerado em todos os aparelhos (todo, ou só o do livro [key]). */
    fun requestReset(context: Context, key: String?) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val current = readResets(p.getString("pendingResets", null))
        val next = if (key == null) current.copy(all = now) else current.copy(books = current.books + (key to now))
        p.edit().putString("pendingResets", DataSync.resetsJson(next).toString()).apply()
        othersCache = null
    }

    /** Id deste aparelho para o tempo de leitura (fora dos backups: dois aparelhos nunca têm o mesmo). */
    @Synchronized
    fun deviceId(context: Context): String {
        val file = java.io.File(context.noBackupFilesDir, "alexandria-device-id")
        file.takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val id = "app-" + java.util.UUID.randomUUID().toString().take(12)
        file.writeText(id)
        return id
    }

    private var othersCache: Pair<String, Doc>? = null

    private fun mirrorDoc(context: Context): Doc? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val json = p.getString("doc", null) ?: return null
        othersCache?.let { if (it.first == json) return it.second }
        return parse(json).also { othersCache = json to it }
    }

    private fun effectiveResets(context: Context, doc: Doc): DataSync.Resets =
        DataSync.mergeResets(doc.resets, readResets(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("pendingResets", null)))

    /** Segundos lidos por dia nos outros aparelhos (para somar à sequência e ao total daqui). */
    fun othersDays(context: Context): Map<String, Long> {
        if (!TelegramCloud.connected(context)) return emptyMap()
        val doc = mirrorDoc(context) ?: return emptyMap()
        return DataSync.othersDays(doc.stats, deviceId(context), effectiveResets(context, doc))
    }

    /** Segundos lidos de um livro nos outros aparelhos. */
    fun othersBook(context: Context, item: LibraryItem): Long {
        if (item.fileSize <= 0 || !TelegramCloud.connected(context)) return 0
        val doc = mirrorDoc(context) ?: return 0
        return DataSync.othersBook(doc.stats, deviceId(context), effectiveResets(context, doc), SyncData.key(item.name, item.fileSize))
    }

    /** Esquece o espelho (ao sair do Telegram): a próxima conta começa do zero. */
    fun forget(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
}
