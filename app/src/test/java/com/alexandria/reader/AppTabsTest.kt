package com.alexandria.reader

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Abas da tela inicial: lista conferida, códigos novos, livros por aba e migração do grupo antigo. */
@RunWith(RobolectricTestRunner::class)
class AppTabsTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val group = CloudChat("777", "1", "Biblioteca")

    @Before
    fun setUp() {
        for (name in listOf("tabs", "telegram")) context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        context.deleteDatabase("alexandria.db")
    }

    @Test
    fun mainTabAlwaysFirstAndInheritsTheOldGroup() {
        assertEquals(listOf(AppTab("livros", "Livros", "livros", null)), AppTabs.normalize(null))
        assertEquals(group, AppTabs.normalize("lixo", group)[0].chat)
        val json = JSONArray()
            .put(JSONObject().put("id", "filmes").put("name", "Filmes").put("type", "filmes").put("chat", group.toJson()))
            .put(JSONObject().put("id", "livros").put("name", "Meus livros").put("type", "cursos"))
            .put(JSONObject().put("id", "filmes").put("name", "repetida").put("type", "livros"))
            .put(JSONObject().put("id", "").put("name", "sem id"))
            .put(JSONObject().put("id", "x").put("name", " ").put("type", "esquisito"))
        val tabs = AppTabs.normalize(json.toString())
        assertEquals(listOf("livros", "filmes", "x"), tabs.map { it.id })
        assertEquals(listOf("Meus livros", "Filmes", "Livros"), tabs.map { it.name })
        assertEquals(listOf("livros", "filmes", "livros"), tabs.map { it.type })
        assertEquals(group, tabs[1].chat)
    }

    @Test
    fun newIdsAreUniqueWithoutAccents() {
        assertEquals("filmes-da-familia", AppTabs.newId("Filmes da Família", emptyList()))
        assertEquals("filmes-2", AppTabs.newId("Filmes", listOf("filmes")))
        assertEquals("livros-2", AppTabs.newId("Livros", emptyList()))
        assertEquals("aba", AppTabs.newId("!!!", emptyList()))
    }

    @Test
    fun storeSavesCurrentTabAndMigratesTheOldGroup() {
        context.getSharedPreferences("telegram", Context.MODE_PRIVATE).edit().putString("session", "s").putString("chat", group.toJson().toString()).commit()
        assertEquals(group, AppTabs.all(context)[0].chat)
        AppTabs.save(context, AppTabs.all(context) + AppTab("cursos", "Cursos", AppTabs.COURSES, null))
        AppTabs.setCurrent(context, "cursos")
        assertEquals("cursos", AppTabs.current(context).id)
        // Aba de vídeos aberta: o que chegar de fora vai para a aba principal de livros.
        assertEquals(AppTabs.MAIN, AppTabs.importTab(context))
        AppTabs.update(context, AppTabs.MAIN) { it.copy(chat = null, name = "Biblioteca") }
        assertNull(AppTabs.all(context)[0].chat)
        assertEquals("Biblioteca", AppTabs.all(context)[0].name)
        // Aba que não existe mais: volta para a principal.
        AppTabs.setCurrent(context, "sumiu")
        assertEquals(AppTabs.MAIN, AppTabs.current(context).id)
        assertEquals(Pair(true, null), AppTabs.cloudOf(context, AppTabs.MAIN))
        assertEquals(Pair(false, null), AppTabs.cloudOf(context, "cursos"))
    }

    @Test
    fun booksBelongToTabsAndComeBackWhenATabIsDeleted() {
        LibraryDatabase(context).use { db ->
            val a = db.add("Dom Casmurro.txt", "content://a", "txt")!!
            val b = db.add("Watchmen.cbz", "content://b", "cbz", 10, "hqs")!!
            assertEquals(AppTabs.MAIN, db.find(a)!!.tab)
            assertEquals("hqs", db.find(b)!!.tab)
            db.setTab(a, "hqs")
            assertEquals(2, db.moveTab("hqs"))
            assertEquals(listOf(AppTabs.MAIN, AppTabs.MAIN), db.all().map { it.tab })
        }
    }

    @Test
    fun syncRulesMatchTheSite() {
        val main = AppTab("livros", "Livros", "livros", null)
        val movies = AppTab("filmes", "Filmes", "filmes", group)
        fun book(tab: String = "livros", shelf: String = "", finished: Boolean = false) = LibrarySync.Local("Moby.epub", 10, tab, shelf, finished)
        // Primeira vez: o que já está na nuvem ganha.
        val phone = LibrarySync.localChanges(LibrarySync.EMPTY, mapOf("k" to book("livros", "Clássicos")), listOf(main, movies), emptyList(), emptyList(), 5000, false).first
        val pc = LibrarySync.localChanges(phone, mapOf("k" to book()), listOf(main), emptyList(), emptyList(), 9000, true).first
        assertEquals("Clássicos", pc.books["k"]!!.shelf)
        val plan = LibrarySync.plan(pc, mapOf("k" to book()), listOf(main))
        assertEquals(listOf(LibrarySync.Update("k", "livros", "Clássicos", false)), plan.update)
        assertEquals(listOf("livros", "filmes"), plan.tabs!!.map { it.id })
        // Removido e aba apagada viram marcas com hora nova.
        val after = LibrarySync.localChanges(pc, emptyMap(), listOf(main), listOf("k"), listOf("livros", "filmes"), 200, false)
        assertEquals(true, after.second)
        assertEquals(true, after.first.books["k"]!!.removed)
        assertEquals(true, after.first.tabs["filmes"]!!.deleted)
        // Livro baixado da nuvem assume a organização de lá.
        val arrived = LibrarySync.localChanges(phone, mapOf("k" to book()), listOf(main), emptyList(), emptyList(), 900, false).first
        assertEquals("Clássicos", arrived.books["k"]!!.shelf)
        // Ida e volta pelo JSON, e documento estragado vira vazio.
        assertEquals(phone, LibrarySync.parse(LibrarySync.serialize(phone)))
        assertEquals(LibrarySync.EMPTY, LibrarySync.parse("{lixo"))
    }

    @Test
    fun firstSyncKeepsTheTabGroupWhicheverDeviceComesFirst() {
        val phoneMain = AppTab("livros", "Livros", "livros", group)
        val pcMain = AppTab("livros", "Livros", "livros", null)
        fun round(remote: LibrarySync.Doc, mirror: LibrarySync.Doc, tab: AppTab, seed: Boolean): Pair<LibrarySync.Doc, LibrarySync.Plan> {
            val base = if (seed) LibrarySync.merge(remote, mirror) else mirror
            val mine = LibrarySync.localChanges(base, emptyMap(), listOf(tab), emptyList(), emptyList(), 5000, seed).first
            val merged = LibrarySync.merge(mine, remote)
            return Pair(merged, LibrarySync.plan(merged, emptyMap(), listOf(tab)))
        }
        for ((first, second) in listOf(phoneMain to pcMain, pcMain to phoneMain)) {
            val (m1, _) = round(LibrarySync.EMPTY, LibrarySync.EMPTY, first, true)
            val (m2, p2) = round(m1, LibrarySync.EMPTY, second, true)
            assertEquals("777", m2.tabs["livros"]!!.chat?.id)
            assertEquals("777", (p2.tabs ?: listOf(second))[0].chat?.id)
            val (_, p3) = round(m2, m1, first, false)
            assertEquals("777", (p3.tabs ?: listOf(first))[0].chat?.id)
        }
        // Empate entre abas: a com grupo ganha; mudança com hora nova continua valendo.
        val withGroup = LibrarySync.Doc(mapOf("livros" to LibrarySync.Tab("Livros", "livros", group, 0, false, 1)), emptyMap())
        val without = LibrarySync.Doc(mapOf("livros" to LibrarySync.Tab("Livros", "livros", null, 0, false, 1)), emptyMap())
        assertEquals("777", LibrarySync.merge(without, withGroup).tabs["livros"]!!.chat?.id)
        assertEquals("777", LibrarySync.merge(withGroup, without).tabs["livros"]!!.chat?.id)
        val left = LibrarySync.Doc(mapOf("livros" to LibrarySync.Tab("Livros", "livros", null, 0, false, 9000)), emptyMap())
        assertNull(LibrarySync.merge(withGroup, left).tabs["livros"]!!.chat)
    }
}
