package com.alexandria.reader

import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * MOBI antigo (Mobipocket): o conversor entrega o livro inteiro num capítulo só, com as quebras de
 * página do livro marcadas (`<mbp:pagebreak/>`). Aqui o livro é dividido nessas quebras, como o site
 * (foliate-js) faz: os dois ficam com os mesmos capítulos, e a posição sincronizada bate.
 */
object MobiChapters {
    private val pagebreak = Regex("(?i)<\\s*(?:mbp:)?pagebreak[^>]*>")
    private val bodyOpen = Regex("(?i)<body(\\s[^>]*)?>")
    private val bodyClose = Regex("(?i)</body\\s*>")
    private val idAttr = Regex("(?i)\\sid\\s*=\\s*[\"']([^\"']+)[\"']")
    private val localHref = Regex("(?i)(\\shref\\s*=\\s*)([\"'])#([^\"']+)\\2")
    private val heading = Regex("(?is)<h([1-6])(\\s[^>]*)?>(.*?)</h\\1\\s*>")
    private val tags = Regex("<[^>]+>")

    /** Divide o HTML nas quebras de página, cada pedaço um documento completo. Null se não houver quebra. */
    fun split(html: String): List<String>? {
        val open = bodyOpen.find(html) ?: return null
        val bodyStart = open.range.last + 1
        val bodyEnd = bodyClose.findAll(html).lastOrNull()?.range?.first?.takeIf { it >= bodyStart } ?: html.length
        val breaks = pagebreak.findAll(html).map { it.range.first }.filter { it in bodyStart until bodyEnd }.toList()
        if (breaks.isEmpty()) return null
        val prefix = html.substring(0, bodyStart)
        val starts = listOf(bodyStart) + breaks
        return starts.mapIndexed { i, start ->
            val end = if (i + 1 < starts.size) starts[i + 1] else bodyEnd
            prefix + html.substring(start, end).replace(pagebreak, "") + "</body></html>"
        }
    }

    /** Nome do pedaço [index] de [name] ("part00000.html" → "part00000-001.html"; o primeiro fica igual). */
    fun pieceName(name: String, index: Int): String {
        if (index == 0) return name
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        return "$stem-${index.toString().padStart(3, '0')}$ext"
    }

    /** Links internos (#âncora) que foram parar em outro pedaço passam a apontar para o arquivo certo. */
    fun relink(pieces: List<String>, fileName: String): List<String> {
        val owner = HashMap<String, Int>()
        pieces.forEachIndexed { i, p -> idAttr.findAll(p).forEach { owner.putIfAbsent(it.groupValues[1], i) } }
        return pieces.mapIndexed { i, p ->
            localHref.replace(p) { m ->
                val target = owner[m.groupValues[3]]
                if (target == null || target == i) m.value
                else "${m.groupValues[1]}${m.groupValues[2]}${pieceName(fileName, target)}#${m.groupValues[3]}${m.groupValues[2]}"
            }
        }
    }

    /** Título de um pedaço: o primeiro título (h1 a h6) dele, se houver. */
    fun title(piece: String): String? = heading.find(piece)?.groupValues?.get(3)
        ?.replace(tags, " ")?.let { unescape(it) }
        ?.replace(Regex("\\s+"), " ")?.trim()?.take(80)?.ifEmpty { null }

    private val entity = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|amp|lt|gt|quot|apos|nbsp);")
    private fun unescape(text: String) = entity.replace(text) { m ->
        when (val e = m.groupValues[1]) {
            "amp" -> "&"; "lt" -> "<"; "gt" -> ">"; "quot" -> "\""; "apos" -> "'"; "nbsp" -> " "
            else -> (if (e.startsWith("#x")) e.drop(2).toIntOrNull(16) else e.drop(1).toIntOrNull())
                ?.takeIf { Character.isValidCodePoint(it) }?.let { String(Character.toChars(it)) } ?: m.value
        }
    }

    /**
     * Copia o EPUB convertido de [source] para [target], dividindo o capítulo único nas quebras de
     * página. Sem quebras (ou num MOBI novo, já em capítulos), só copia.
     */
    fun splitEpub(source: File, target: File) {
        target.delete()
        ZipFile(source).use { zip ->
            val book = EpubPackage.read(zip)
            val chapter = book.chapters.singleOrNull()
            val html = chapter?.let { zip.getInputStream(zip.getEntry(it)).use { s -> String(s.readBytes(), Charsets.UTF_8) } }
            val pieces = html?.let { split(it) }
            if (chapter == null || pieces == null) {
                source.copyTo(target, overwrite = true)
                return
            }
            val dir = chapter.substringBeforeLast('/', "")
            val name = chapter.substringAfterLast('/')
            val prefix = if (dir.isEmpty()) "" else "$dir/"
            val linked = relink(pieces, name)
            val replaced = HashMap<String, ByteArray>()
            linked.forEachIndexed { i, p -> replaced[prefix + pieceName(name, i)] = p.toByteArray(Charsets.UTF_8) }
            val opfPath = zip.getInputStream(zip.getEntry("META-INF/container.xml")).use { EpubPackage.rootFile(it) }
            if (opfPath != null) {
                val opf = zip.getInputStream(zip.getEntry(opfPath)).use { String(it.readBytes(), Charsets.UTF_8) }
                replaced[opfPath] = opfWithPieces(opf, name, linked.size).toByteArray(Charsets.UTF_8)
                ncxPath(opf, opfPath)?.let { ncx ->
                    zip.getEntry(ncx)?.let { entry ->
                        val text = zip.getInputStream(entry).use { String(it.readBytes(), Charsets.UTF_8) }
                        replaced[ncx] = ncxWithPieces(text, name, linked).toByteArray(Charsets.UTF_8)
                    }
                }
            }
            write(zip, target, replaced)
        }
    }

    private fun ncxPath(opf: String, opfPath: String): String? {
        val item = Regex("(?i)<item\\b[^>]*media-type\\s*=\\s*[\"']application/x-dtbncx\\+xml[\"'][^>]*>").find(opf) ?: return null
        val href = Regex("(?i)\\shref\\s*=\\s*[\"']([^\"']+)[\"']").find(item.value)?.groupValues?.get(1) ?: return null
        return ZipPaths.resolve(ZipPaths.dirOf(opfPath), href)
    }

    /** Manifesto e ordem de leitura com os pedaços no lugar do capítulo único. */
    fun opfWithPieces(opf: String, name: String, count: Int): String {
        val quoted = Regex.escape(name)
        val item = Regex("(?i)<item\\b[^>]*\\shref\\s*=\\s*[\"']$quoted[\"'][^>]*>").find(opf) ?: return opf
        val id = Regex("(?i)\\sid\\s*=\\s*[\"']([^\"']+)[\"']").find(item.value)?.groupValues?.get(1) ?: return opf
        val items = (1 until count).joinToString("") {
            "<item id=\"$id-${it.toString().padStart(3, '0')}\" href=\"${pieceName(name, it)}\" media-type=\"application/xhtml+xml\"/>"
        }
        var out = opf.replaceRange(item.range, item.value + items)
        val itemref = Regex("(?i)<itemref\\b[^>]*\\sidref\\s*=\\s*[\"']${Regex.escape(id)}[\"'][^>]*>").find(out) ?: return out
        val refs = (1 until count).joinToString("") { "<itemref idref=\"$id-${it.toString().padStart(3, '0')}\"/>" }
        out = out.replaceRange(itemref.range, itemref.value + refs)
        return out
    }

    /** Sumário: as entradas que já existiam apontam para o pedaço certo; sem sumário, um por título. */
    fun ncxWithPieces(ncx: String, name: String, pieces: List<String>): String {
        val owner = HashMap<String, Int>()
        pieces.forEachIndexed { i, p -> idAttr.findAll(p).forEach { owner.putIfAbsent(it.groupValues[1], i) } }
        val src = Regex("(?i)(\\ssrc\\s*=\\s*[\"'])${Regex.escape(name)}#([^\"']+)([\"'])")
        val relinked = src.replace(ncx) { m ->
            val target = owner[m.groupValues[2]] ?: 0
            "${m.groupValues[1]}${pieceName(name, target)}#${m.groupValues[2]}${m.groupValues[3]}"
        }
        if (Regex("(?i)<navPoint\\b").containsMatchIn(relinked)) return relinked
        val points = pieces.mapIndexedNotNull { i, p -> title(p)?.let { i to it } }
        if (points.isEmpty()) return relinked
        val escape = { s: String -> s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;") }
        val nav = points.mapIndexed { order, (i, t) ->
            "<navPoint id=\"alx$i\" playOrder=\"${order + 1}\"><navLabel><text>${escape(t)}</text></navLabel><content src=\"${pieceName(name, i)}\"/></navPoint>"
        }.joinToString("")
        val empty = Regex("(?i)<navMap\\s*/>").find(relinked)
        if (empty != null) return relinked.replaceRange(empty.range, "<navMap>$nav</navMap>")
        val open = Regex("(?i)<navMap[^>]*>").find(relinked) ?: return relinked
        return relinked.substring(0, open.range.last + 1) + nav + relinked.substring(open.range.last + 1)
    }

    private fun write(zip: ZipFile, target: File, replaced: Map<String, ByteArray>) {
        val tmp = File(target.path + ".part")
        ZipOutputStream(tmp.outputStream().buffered()).use { out ->
            // "mimetype" primeiro e sem compressão, como pede o EPUB.
            zip.getEntry("mimetype")?.let { entry ->
                val bytes = zip.getInputStream(entry).use { it.readBytes() }
                out.putNextEntry(ZipEntry("mimetype").apply {
                    method = ZipEntry.STORED
                    size = bytes.size.toLong()
                    compressedSize = bytes.size.toLong()
                    crc = CRC32().apply { update(bytes) }.value
                })
                out.write(bytes)
                out.closeEntry()
            }
            val written = HashSet<String>().apply { add("mimetype") }
            for (entry in zip.entries()) {
                if (!written.add(entry.name)) continue
                out.putNextEntry(ZipEntry(entry.name))
                val bytes = replaced[entry.name]
                if (bytes != null) out.write(bytes) else zip.getInputStream(entry).use { it.copyTo(out) }
                out.closeEntry()
            }
            for ((path, bytes) in replaced) {
                if (!written.add(path)) continue
                out.putNextEntry(ZipEntry(path))
                out.write(bytes)
                out.closeEntry()
            }
        }
        if (!tmp.renameTo(target)) throw java.io.IOException("Não foi possível gravar o EPUB do MOBI")
    }
}
