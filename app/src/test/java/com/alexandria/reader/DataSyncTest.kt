package com.alexandria.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DataSyncTest {
    private val book = "livro-a"
    private fun mark(name: String, created: Long = 100, position: Long = 50) =
        DataSync.LocalMark(book, DataSync.BOOKMARK, name, "", "", position, created)
    private fun note(text: String, created: Long = 200) = DataSync.LocalMark(book, DataSync.NOTE, "", "trecho", text, 70, created)

    @Test
    fun localMarksAreAddedRenamedAndRemoved() {
        val m = mark("Marcador 1")
        val n = note("minha nota")
        val doc = DataSync.markChanges(emptyMap(), mapOf(m.id to m, n.id to n), setOf(book), emptyList(), now = 1000, seed = false)
        assertEquals(setOf(m.id, n.id), doc.keys)
        assertEquals("minha nota", doc[n.id]!!.text)
        // Renomeado aqui: vale a hora nova.
        val renamed = mark("Capítulo 3")
        val doc2 = DataSync.markChanges(doc, mapOf(renamed.id to renamed, n.id to n), setOf(book), listOf(m.id, n.id), now = 2000, seed = false)
        assertEquals("Capítulo 3", doc2[m.id]!!.name)
        assertEquals(2000L, doc2[m.id]!!.updated)
        // Apagado aqui, com o livro ainda aqui: vira "removido".
        val doc3 = DataSync.markChanges(doc2, mapOf(n.id to n), setOf(book), listOf(m.id, n.id), now = 3000, seed = false)
        assertTrue(doc3[m.id]!!.removed)
        // O livro saiu do aparelho (marcadores foram junto): não apaga na nuvem.
        val doc4 = DataSync.markChanges(doc2, emptyMap(), emptySet(), listOf(m.id, n.id), now = 3000, seed = false)
        assertTrue(doc4.values.none { it.removed })
        // Primeira vez: nada é apagado.
        val doc5 = DataSync.markChanges(doc2, emptyMap(), setOf(book), listOf(m.id, n.id), now = 3000, seed = true)
        assertTrue(doc5.values.none { it.removed })
    }

    @Test
    fun planBringsMarksOfBooksThatAreHere() {
        val m = mark("Marcador 1")
        val other = DataSync.LocalMark("livro-b", DataSync.BOOKMARK, "X", "", "", 1, 5)
        val doc = DataSync.markChanges(emptyMap(), mapOf(m.id to m, other.id to other), setOf(book, "livro-b"), emptyList(), 1000, false)
        // Aparelho que só tem o livro A, sem marcadores: recebe o de A.
        val plan = DataSync.markPlan(doc, emptyMap(), setOf(book))
        assertEquals(listOf(m.id), plan.add.map { DataSync.markId(it.book, it.kind, it.created, it.position) })
        // Renomeado e apagado em outro aparelho.
        val renamed = doc + (m.id to doc[m.id]!!.copy(name = "Novo", updated = 2000))
        assertEquals("Novo", DataSync.markPlan(renamed, mapOf(m.id to m), setOf(book)).change.single().name)
        val removed = doc + (m.id to doc[m.id]!!.copy(removed = true, updated = 2000))
        assertEquals(listOf(m.id), DataSync.markPlan(removed, mapOf(m.id to m), setOf(book)).remove)
    }

    @Test
    fun ownTimeIsPublishedAtMostEveryFiveMinutesUnlessUrgent() {
        val first = DataSync.ownStats(null, mapOf("2026-11-28" to 600L), mapOf(book to 600L), DataSync.NO_RESETS, now = 1_000_000, urgent = false)!!
        assertEquals(600L, first.books[book])
        // Um minuto depois, mesmo dia: espera.
        assertNull(DataSync.ownStats(first, mapOf("2026-11-28" to 660L), mapOf(book to 660L), DataSync.NO_RESETS, 1_060_000, false))
        // Urgente (ou um dia novo): publica.
        assertEquals(660L, DataSync.ownStats(first, mapOf("2026-11-28" to 660L), mapOf(book to 660L), DataSync.NO_RESETS, 1_060_000, true)!!.books[book])
        assertTrue(DataSync.ownStats(first, mapOf("2026-11-28" to 600L, "2026-11-29" to 60L), mapOf(book to 660L), DataSync.NO_RESETS, 1_060_000, false) != null)
        // Nada mudou: não publica.
        assertNull(DataSync.ownStats(first, mapOf("2026-11-28" to 600L), mapOf(book to 600L), DataSync.NO_RESETS, 9_000_000, true))
        // O livro saiu daqui: o tempo dele continua publicado, menos se foi zerado depois.
        val kept = DataSync.ownStats(first, mapOf("2026-11-28" to 600L, "2026-11-29" to 1L), emptyMap(), DataSync.NO_RESETS, 2_000_000, true)!!
        assertEquals(600L, kept.books[book])
        val dropped = DataSync.ownStats(first, mapOf("2026-11-28" to 600L, "2026-11-29" to 1L), emptyMap(), DataSync.Resets(0, mapOf(book to 1_500_000L)), 2_000_000, true)!!
        assertNull(dropped.books[book])
    }

    @Test
    fun otherDevicesAddUpButNotBeforeAReset() {
        val stats = mapOf(
            "eu" to DataSync.Stats(5000, mapOf("2026-11-28" to 300L), mapOf(book to 300L)),
            "pc" to DataSync.Stats(5000, mapOf("2026-11-28" to 600L, "2026-11-27" to 900L), mapOf(book to 1500L)),
            "velho" to DataSync.Stats(1000, mapOf("2026-11-01" to 900L), mapOf(book to 900L))
        )
        val resets = DataSync.Resets(2000, emptyMap())
        // O próprio aparelho não conta (o tempo dele vem do banco); o publicado antes do "zerar" também não.
        assertEquals(mapOf("2026-11-28" to 600L, "2026-11-27" to 900L), DataSync.othersDays(stats, "eu", resets))
        assertEquals(1500L, DataSync.othersBook(stats, "eu", resets, book))
        assertEquals(0L, DataSync.othersBook(stats, "eu", DataSync.Resets(2000, mapOf(book to 6000L)), book))
        assertEquals(mapOf("2026-11-28" to 900L, "2026-11-27" to 900L), DataSync.withOthers(mapOf("2026-11-28" to 300L), DataSync.othersDays(stats, "eu", resets)))
    }

    @Test
    fun docKeepsMarksStatsAndResetsThroughJsonAndMerge() {
        val m = mark("Marcador 1")
        val n = note("nota")
        val doc = LibrarySync.EMPTY.copy(
            marks = DataSync.markChanges(emptyMap(), mapOf(m.id to m, n.id to n), setOf(book), emptyList(), 1000, false),
            stats = mapOf("app-1" to DataSync.Stats(1000, mapOf("2026-11-28" to 60L), mapOf(book to 60L))),
            resets = DataSync.Resets(10, mapOf(book to 20L))
        )
        val back = LibrarySync.parse(LibrarySync.serialize(doc))
        assertEquals(doc.marks, back.marks)
        assertEquals(doc.stats, back.stats)
        assertEquals(doc.resets, back.resets)
        // Junção: marcador mais novo vence; tempo de cada aparelho, o publicado por último; "zerar", o mais tardio.
        val other = back.copy(
            marks = back.marks + (m.id to back.marks[m.id]!!.copy(name = "Novo", updated = 5000)),
            stats = mapOf("app-1" to DataSync.Stats(900, emptyMap(), emptyMap()), "pc" to DataSync.Stats(2000, mapOf("2026-11-28" to 30L), emptyMap())),
            resets = DataSync.Resets(5, mapOf(book to 40L))
        )
        val merged = LibrarySync.merge(doc, other)
        assertEquals("Novo", merged.marks[m.id]!!.name)
        assertEquals(60L, merged.stats["app-1"]!!.days["2026-11-28"])
        assertEquals(setOf("app-1", "pc"), merged.stats.keys)
        assertEquals(DataSync.Resets(10, mapOf(book to 40L)), merged.resets)
        // Documento antigo (sem as partes novas) continua lendo.
        assertTrue(LibrarySync.parse("""{"tabs":{},"books":{}}""").marks.isEmpty())
    }
}
