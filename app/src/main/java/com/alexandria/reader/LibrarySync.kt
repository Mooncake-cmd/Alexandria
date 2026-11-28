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
    data class Doc(val tabs: Map<String, Tab>, val books: Map<String, Book>)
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
        return Doc(tabs, books)
    }

    fun serialize(doc: Doc): String {
        val tabs = JSONObject()
        for ((id, t) in doc.tabs.toSortedMap()) tabs.put(id, JSONObject().put("name", t.name).put("type", t.type).put("chat", t.chat?.toJson() ?: JSONObject.NULL)
            .put("order", t.order).put("deleted", t.deleted).put("updated", t.updated))
        val books = JSONObject()
        for ((key, b) in doc.books.toSortedMap()) books.put(key, JSONObject().put("name", b.name).put("size", b.size).put("tab", b.tab).put("shelf", b.shelf)
            .put("finished", b.finished).put("removed", b.removed).put("updated", b.updated))
        return JSONObject().put("format", "alexandria-config").put("version", 1).put("tabs", tabs).put("books", books).toString()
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
        return Doc(tabs, books)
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
        return Pair(Doc(outTabs, outBooks), changed)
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
            val changedHere = plan.tabs != null || plan.update.isNotEmpty() || plan.remove.isNotEmpty()
            val finish = { saved: Doc, error: Throwable? ->
                val after = snapshot(db).first.keys
                p.edit().putString("doc", serialize(saved)).putString("keys", JSONArray(after.toList()).toString())
                    .putString("tabs", JSONArray(AppTabs.all(app).map { it.id }).toString()).putBoolean("seeded", true).putInt("version", VERSION).apply()
                running = false
                CloudStatus.finished(error)
                done(changedHere)
                if (again) {
                    again = false
                    main.post { syncNow(app, db, remove) }
                }
            }
            if (serialize(merged) == serialize(remote)) finish(merged, null)
            else TelegramCloud.writeConfig(app, merged) { written -> finish(written.getOrDefault(merged), written.exceptionOrNull()) }
        }
    }

    /** Esquece o espelho (ao sair do Telegram): a próxima conta começa do zero. */
    fun forget(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
}
