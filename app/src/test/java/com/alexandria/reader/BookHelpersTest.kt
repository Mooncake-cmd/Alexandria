package com.alexandria.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookHelpersTest {
    @Test
    fun naturalOrderSortsNumbersByValue() {
        val names = listOf("p10.jpg", "p2.jpg", "P1.jpg", "p02b.jpg", "capa.jpg")
        assertEquals(listOf("capa.jpg", "P1.jpg", "p2.jpg", "p02b.jpg", "p10.jpg"), names.sortedWith(NaturalOrder))
    }

    @Test
    fun comicPagesIgnoreFoldersMetadataAndNonImages() {
        val entries = listOf(
            "cap1/", "cap1/010.png", "cap1/002.JPG", "cap1/Thumbs.db", "__MACOSX/cap1/._002.JPG",
            "cap1/.hidden.png", "info.txt", "cap2/001.webp"
        )
        assertEquals(listOf("cap1/002.JPG", "cap1/010.png", "cap2/001.webp"), ComicArchive.pageNames(entries))
    }

    @Test
    fun searchIgnoresCaseAndAccents() {
        assertEquals(listOf(0, 7), TextSearch.findAll("Ação e acao", "AÇÃO"))
        assertEquals(listOf(7), TextSearch.findAll("Era um coração", "coracao"))
        assertEquals(emptyList<Int>(), TextSearch.findAll("texto", "  "))
        assertEquals("acao".length, TextSearch.fold("Ação").length)
    }

    @Test
    fun zipPathsResolveRelativeAndEncodedHrefs() {
        assertEquals("OEBPS/Text/cap%201.xhtml".replace("%20", " "), ZipPaths.resolve("OEBPS/Text", "cap%201.xhtml"))
        assertEquals("OEBPS/Images/a.png", ZipPaths.resolve("OEBPS/Text", "../Images/a.png#x"))
        assertEquals("cap.xhtml", ZipPaths.resolve("", "./cap.xhtml"))
        assertEquals("a+b.xhtml", ZipPaths.resolve("", "a+b.xhtml"))
        assertEquals("OEBPS", ZipPaths.dirOf("OEBPS/content.opf"))
        assertEquals("", ZipPaths.dirOf("content.opf"))
    }

    @Test
    fun epubHtmlGetsPolicyFirstAndStyleLast() {
        val html = """<html><head><script>alert(1)</script><title>x</title></head><body><header>h</header></body></html>"""
        val out = EpubHtml.prepare(html, "body{}")
        val policy = out.indexOf("Content-Security-Policy")
        assertTrue(policy in 0 until out.indexOf("<script>"))
        assertTrue(out.indexOf("<style>body{}</style>") in out.indexOf("<title>") until out.indexOf("</head>"))
        assertTrue(out.contains("<header>h</header>"))
    }

    @Test
    fun epubHtmlWithoutHeadGetsOne() {
        val out = EpubHtml.prepare("<html xmlns=\"x\"><body>oi</body></html>", "p{}")
        assertTrue(out.startsWith("<html xmlns=\"x\"><head><meta http-equiv=\"Content-Security-Policy\""))
        assertTrue(out.endsWith("<body>oi</body></html>"))
    }

    @Test
    fun shelvesReuseExistingNames() {
        assertEquals("Ficção", Shelves.resolve("  ficção  ", listOf("Ficção", "Estudos")))
        assertEquals("Novos   livros".replace(Regex("\\s+"), " "), Shelves.resolve("Novos   livros", listOf("Ficção")))
        assertEquals(listOf("b", "C", "d"), listOf("d", "C", "b").sortedWith(Shelves.order))
    }

    @Test
    fun docxGroupsStartNewChunkAtHeadings() {
        fun p(text: String, kind: DocxParagraph.Kind = DocxParagraph.Kind.NORMAL) = DocxParagraph(text, kind, emptyList())
        val paragraphs = listOf(p("Título", DocxParagraph.Kind.TITLE), p("a".repeat(30)), p("b".repeat(30)), p("Seção", DocxParagraph.Kind.HEADING1), p("item", DocxParagraph.Kind.LIST_ITEM))
        val groups = DocxLayout.group(paragraphs, target = 50)
        assertEquals(listOf(listOf("Título", "a".repeat(30)), listOf("b".repeat(30)), listOf("Seção", "item")), groups.map { g -> g.map { it.text } })
        assertEquals("Seção\n\n•  item", DocxLayout.plain(groups.last()))
    }

    @Test
    fun epubRequestRouting() {
        assertEquals(EpubViewer.Route.PASS, EpubViewer.route("data:application/xhtml+xml;base64,AAAA"))
        assertEquals(EpubViewer.Route.PASS, EpubViewer.route("about:blank"))
        assertEquals(EpubViewer.Route.BOOK, EpubViewer.route("https://book.alexandria/OEBPS/a.png"))
        assertEquals(EpubViewer.Route.BLOCK, EpubViewer.route("https://exemplo.com/x.js"))
        assertEquals(EpubViewer.Route.BLOCK, EpubViewer.route("file:///data/data/x"))
        assertEquals(EpubViewer.Route.BLOCK, EpubViewer.route("content://x/y"))
    }

    @Test
    fun pageIsRedrawnOnlyWhenMissingOrZoomedIn() {
        // Sem bitmap: desenha.
        assertTrue(needsRender(false, null, 1080))
        // Quadrinho com imagem menor que a tela (bitmap estreito), pedido na mesma largura: não redesenha
        // (redesenhar sem parar fazia as páginas piscarem).
        assertEquals(false, needsRender(true, 1080, 1080))
        assertEquals(false, needsRender(true, 1080, 1200))
        // Zoom aumentou bastante: desenha mais nítido.
        assertTrue(needsRender(true, 1080, 2160))
        // Bitmap de origem desconhecida: desenha de novo.
        assertTrue(needsRender(true, null, 1080))
    }

    @Test
    fun legacyMobiAttributesBecomeCss() {
        val html = "<html><head><title>x</title></head><body>" +
            "<p width=\"2em\" height=\"1em\" align=\"justify\">Um</p>" +
            "<p width='-20pt' style='color: red;'>Dois</p>" +
            "<div height=\"3\"></div><p>Três</p><img width=\"100\" src=\"a.jpg\"/></body></html>"
        val out = MobiLegacy.upgrade(html)
        assertTrue(out, out.contains("<p align=\"justify\" style=\"text-indent: 2em; margin-top: 1em\">Um</p>"))
        assertTrue(out, out.contains("style=\"text-indent: -20pt; margin-left: 20pt; color: red\">Dois"))
        assertTrue(out, out.contains("<div style=\"margin-top: 3px\"></div>"))
        // Imagens guardam a largura; o estilo padrão dos leitores de MOBI entra no <head>.
        assertTrue(out, out.contains("<img width=\"100\""))
        assertTrue(out, out.contains("<style>${MobiLegacy.BASE_CSS}</style></head>"))
        // Livro com CSS próprio (MOBI novo, AZW3): só os atributos.
        val styled = "<html><head><link rel=\"stylesheet\" href=\"a.css\"/></head><body><p>x</p></body></html>"
        assertEquals(styled, MobiLegacy.upgrade(styled))
        assertEquals(null, MobiLegacy.withUnit("auto"))
    }

    @Test
    fun chapterGetsTheBookLanguageForHyphenation() {
        assertEquals("<html lang=\"pt-BR\" xml:lang=\"pt-BR\"><body/></html>", EpubHtml.withLanguage("<html><body/></html>", "pt_BR"))
        val own = "<html xml:lang=\"en\"><body/></html>"
        assertEquals(own, EpubHtml.withLanguage(own, "pt"))
        assertEquals("<html><body/></html>", EpubHtml.withLanguage("<html><body/></html>", null))
    }

    @Test
    fun oldMobiSplitKeepsEveryPieceAndFixesLinks() {
        val html = "<html><head><title>t</title></head><body><p>Um <a href=\"#b\">ir</a></p><mbp:pagebreak/>" +
            "<p id=\"b\">Dois</p><mbp:pagebreak /><mbp:pagebreak/><h2>T&amp;rês</h2></body></html>"
        val pieces = MobiChapters.split(html)!!
        // Quebras seguidas dão um capítulo vazio: o mesmo número de capítulos que o site.
        assertEquals(4, pieces.size)
        assertEquals("<html><head><title>t</title></head><body><p>Um <a href=\"#b\">ir</a></p></body></html>", pieces[0])
        val linked = MobiChapters.relink(pieces, "part.html")
        assertTrue(linked[0], linked[0].contains("href=\"part-001.html#b\""))
        assertEquals("T&rês", MobiChapters.title(pieces[3]))
        assertEquals(null, MobiChapters.split("<html><body><p>sem quebra</p></body></html>"))
        val opf = "<manifest><item id=\"p\" href=\"part.html\" media-type=\"application/xhtml+xml\"/></manifest><spine><itemref idref=\"p\"/></spine>"
        assertEquals(
            "<manifest><item id=\"p\" href=\"part.html\" media-type=\"application/xhtml+xml\"/>" +
                "<item id=\"p-001\" href=\"part-001.html\" media-type=\"application/xhtml+xml\"/></manifest>" +
                "<spine><itemref idref=\"p\"/><itemref idref=\"p-001\"/></spine>",
            MobiChapters.opfWithPieces(opf, "part.html", 2)
        )
        val ncx = MobiChapters.ncxWithPieces("<ncx><navMap><navPoint><content src=\"part.html#b\"/></navPoint></navMap></ncx>", "part.html", linked)
        assertTrue(ncx, ncx.contains("src=\"part-001.html#b\""))
    }
}
