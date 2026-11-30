package com.alexandria.reader

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Livro guardado na nuvem (Mensagens salvas ou grupo privado do Telegram). */
data class CloudBook(
    val key: String,
    val name: String,
    val size: Long,
    val format: String,
    val messageId: Int,
    val date: Long,
    /** Quem enviou (num grupo). */
    val sender: String = "",
    /** Mandado pelo próprio Telegram, com #alexandria_livro escrito na legenda. */
    val manual: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().put("key", key).put("name", name).put("size", size).put("format", format).put("messageId", messageId).put("date", date)
        .apply {
            if (sender.isNotEmpty()) put("sender", sender)
            if (manual) put("manual", true)
        }

    companion object {
        fun from(o: JSONObject) = CloudBook(
            o.getString("key"), o.getString("name"), o.optLong("size"), o.optString("format"), o.getInt("messageId"), o.optLong("date"),
            o.optString("sender"), o.optBoolean("manual")
        )
    }
}

/** Vídeo do grupo de uma aba de filmes ou cursos. */
data class CloudVideo(
    val messageId: Int,
    val name: String,
    val size: Long,
    val duration: Int,
    val mime: String,
    val date: Long,
    val sender: String,
    val topic: Int,
    /** Nome que identifica o vídeo no arquivo de posições (o do arquivo, ou o número da mensagem). */
    val keyName: String = name,
    /** Título mostrado: a primeira linha da legenda, como está; sem legenda, o nome do arquivo limpo. */
    val title: String = name,
    /** O resto da legenda (mostrado recolhido). */
    val description: String = ""
) {
    companion object {
        fun from(o: JSONObject) = CloudVideo(
            o.getInt("messageId"), o.optString("name"), o.optLong("size"), o.optDouble("duration", 0.0).toInt(), o.optString("mime"),
            o.optLong("date"), o.optString("sender"), o.optInt("topic"), o.optString("keyName").ifEmpty { o.optString("name") },
            o.optString("title").ifEmpty { o.optString("name") }, o.optString("description")
        )

        fun duration(seconds: Int): String {
            if (seconds <= 0) return ""
            val h = seconds / 3600
            val m = seconds % 3600 / 60
            val s = seconds % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        }
    }
}

/** Grupo privado onde fica a nuvem (o access_hash é preciso para falar com ele). */
data class CloudChat(val id: String, val accessHash: String, val title: String) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("accessHash", accessHash).put("title", title)

    companion object {
        fun from(o: JSONObject?) = o?.let { CloudChat(it.optString("id"), it.optString("accessHash"), it.optString("title")) }?.takeIf { it.id.isNotEmpty() }
    }
}

/** Anúncio oficial do Telegram para o grupo da nuvem (regra 3.3 dos termos da API). */
data class SponsoredItem(
    val id: String,
    val title: String,
    val message: String,
    val url: String,
    val buttonText: String,
    val recommended: Boolean,
    val info: String
) {
    companion object {
        fun from(o: JSONObject) = SponsoredItem(
            o.getString("id"), o.optString("title"), o.optString("message"), o.optString("url"), o.optString("buttonText"),
            o.optBoolean("recommended"), listOf(o.optString("sponsorInfo"), o.optString("additionalInfo")).filter { it.isNotBlank() }.joinToString("\n\n")
        )

        /** Endereços do próprio Telegram abrem sem confirmação (como pede a documentação). */
        fun isTelegramUrl(url: String): Boolean {
            val host = try {
                android.net.Uri.parse(url).host ?: return false
            } catch (e: Exception) {
                return false
            }
            return Regex("(^|\\.)(telegram\\.(org|me|dog)|t\\.me|te\\.?legra\\.ph|graph\\.org|fragment\\.com|telesco\\.pe)$").containsMatchIn(host)
        }
    }
}

/** Falha do Telegram: [code] é o código dele (PHONE_CODE_INVALID, FLOOD_WAIT_…) e [message], em português. */
class CloudException(val code: String, message: String) : Exception(message)

/**
 * Quem fala com o Telegram. O de verdade ([WebViewCloudEngine]) roda o motor do site (GramJS) num
 * WebView escondido; os testes usam um falso. [call] devolve o resultado em JSON.
 */
interface CloudEngine {
    fun call(method: String, args: JSONObject, onProgress: ((Float) -> Unit)?, done: (Result<String>) -> Unit)
}

/** Arquivos que o motor lê (envio) ou grava (download) em pedaços, por um código de uso único. */
object CloudFiles {
    private val reads = ConcurrentHashMap<String, File>()
    private val writes = ConcurrentHashMap<String, File>()
    private val counter = AtomicInteger()

    fun forReading(file: File): String = "r${counter.incrementAndGet()}".also { reads[it] = file }
    fun forWriting(file: File): String = "w${counter.incrementAndGet()}".also { writes[it] = file }
    fun release(token: String) {
        reads.remove(token)
        writes.remove(token)
    }

    fun read(token: String, offset: Long, length: Int): ByteArray {
        val file = reads[token] ?: return ByteArray(0)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(offset)
            val buffer = ByteArray(length)
            var read = 0
            while (read < length) {
                val n = raf.read(buffer, read, length - read)
                if (n < 0) break
                read += n
            }
            return if (read == length) buffer else buffer.copyOf(read)
        }
    }

    fun append(token: String, bytes: ByteArray): Boolean {
        val file = writes[token] ?: return false
        FileOutputStream(file, true).use { it.write(bytes) }
        return true
    }
}

/**
 * Motor de verdade: um WebView escondido com o motor da nuvem (assets/cloud, gerado do código do site
 * por `npm run build:android-cloud`). Só a página do próprio app é carregada nele; a GramJS abre a
 * conexão segura (wss) com os servidores do Telegram.
 */
@SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
class WebViewCloudEngine(context: Context) : CloudEngine {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var ready = false
    private val waiting = mutableListOf<() -> Unit>()
    private val pending = ConcurrentHashMap<String, Pair<((Float) -> Unit)?, (Result<String>) -> Unit>>()
    private val ids = AtomicInteger()

    private inner class Bridge {
        @JavascriptInterface
        fun ready() = main.post {
            ready = true
            waiting.forEach { it() }
            waiting.clear()
        }

        @JavascriptInterface
        fun reply(id: String, json: String) {
            val callback = pending.remove(id) ?: return
            main.post { callback.second(Result.success(json)) }
        }

        @JavascriptInterface
        fun fail(id: String, code: String, message: String) {
            val callback = pending.remove(id) ?: return
            main.post { callback.second(Result.failure(CloudException(code, message))) }
        }

        @JavascriptInterface
        fun progress(id: String, fraction: Double) {
            val callback = pending[id]?.first ?: return
            main.post { callback(fraction.toFloat().coerceIn(0f, 1f)) }
        }

        @JavascriptInterface
        fun read(token: String, offset: Double, length: Int): String =
            Base64.encodeToString(CloudFiles.read(token, offset.toLong(), length), Base64.NO_WRAP)

        @JavascriptInterface
        fun write(token: String, base64: String): Boolean = CloudFiles.append(token, Base64.decode(base64, Base64.NO_WRAP))

        /** Como o celular aparece em Telegram → Configurações → Dispositivos. */
        @JavascriptInterface
        fun device(): String = TelegramCloud.deviceInfo(app).toString()

        @JavascriptInterface
        fun event(name: String) {
            main.post { TelegramCloud.dispatch(name) }
        }
    }

    private fun ensureWebView() {
        if (web != null) return
        web = WebView(app).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true // a GramJS guarda dados temporários no localStorage
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            addJavascriptInterface(Bridge(), "AndroidCloud")
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val url = request.url
                    if (url.host != HOST) return null
                    val name = url.path?.trimStart('/')?.takeIf { it.matches(Regex("[a-z]+\\.(html|js)")) }
                        ?: return WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                    val type = if (name.endsWith(".js")) "text/javascript" else "text/html"
                    return WebResourceResponse(type, "utf-8", app.assets.open("cloud/$name"))
                }

                // Nenhuma outra página abre neste WebView: a ponte com o app fica só com o motor.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            }
            loadUrl("https://$HOST/engine.html")
        }
    }

    override fun call(method: String, args: JSONObject, onProgress: ((Float) -> Unit)?, done: (Result<String>) -> Unit) {
        main.post {
            ensureWebView()
            val send = {
                val id = "c${ids.incrementAndGet()}"
                pending[id] = Pair(onProgress, done)
                web?.evaluateJavascript("alxCloud.call(${JSONObject.quote(id)},${JSONObject.quote(method)},${JSONObject.quote(args.toString())})", null)
                Unit
            }
            if (ready) send() else waiting += send
        }
    }

    companion object {
        const val HOST = "alexandria.cloud"
    }
}

/**
 * Nuvem pelo Telegram no app: login com o api_id/api_hash da própria pessoa, livros e posições nas
 * Mensagens salvas (a mesma lógica e o mesmo formato do site). Tudo é assíncrono e responde na
 * thread principal.
 */
object TelegramCloud {
    /**
     * Identificação deste aparelho no Telegram: "Alexandria · celular (Samsung SM-A225M)", Android 13,
     * versão do app. Assim, em Dispositivos, dá para saber qual login é do celular e qual é do computador.
     */
    fun deviceInfo(context: Context): org.json.JSONObject {
        val maker = android.os.Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = android.os.Build.MODEL.orEmpty()
        val name = if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model".trim()
        return org.json.JSONObject()
            .put("model", "Alexandria · celular (${name.ifEmpty { "Android" }})")
            .put("system", "Android ${android.os.Build.VERSION.RELEASE}")
            .put("version", AppUpdates.installedVersion(context))
    }

    private const val PREFS = "telegram"

    /** Troca do motor nos testes. */
    @Volatile
    var engineFactory: (Context) -> CloudEngine = { WebViewCloudEngine(it) }
    private var engine: CloudEngine? = null

    data class Settings(val apiId: Int, val apiHash: String, val session: String, val name: String, val error: String?, val chat: CloudChat? = null)

    fun settings(context: Context): Settings? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val session = p.getString("session", null) ?: return null
        val chat = p.getString("chat", null)?.let { CloudChat.from(try { JSONObject(it) } catch (e: org.json.JSONException) { null }) }
        return Settings(p.getInt("api_id", 0), p.getString("api_hash", "") ?: "", session, p.getString("name", "") ?: "", p.getString("error", null), chat)
    }


    fun connected(context: Context) = settings(context) != null

    private fun engine(context: Context): CloudEngine = engine ?: engineFactory(context).also { engine = it }

    /** Esquece o motor (testes, ou depois de sair). */
    fun reset() {
        engine = null
    }

    /**
     * Chama o motor. [chat] é a conversa da nuvem desta chamada: o grupo da aba ou, com null, as
     * Mensagens salvas (cada aba tem o seu grupo).
     */
    private fun call(
        context: Context,
        method: String,
        args: JSONObject = JSONObject(),
        onProgress: ((Float) -> Unit)? = null,
        chat: CloudChat? = null,
        done: (Result<String>) -> Unit
    ) {
        val s = settings(context)
        val engine = engine(context)
        val app = context.applicationContext
        val init = JSONObject().put("apiId", s?.apiId ?: 0).put("apiHash", s?.apiHash ?: "").put("session", s?.session ?: "")
            .put("chat", chat?.toJson() ?: JSONObject.NULL)
        val needsSession = method !in setOf("sendCode", "signIn", "password", "finish")
        if (!needsSession) return engine.call(method, args, onProgress, done)
        engine.call("init", init, null) {
            engine.call(method, args, onProgress) { result ->
                result.exceptionOrNull()?.let { e ->
                    if (e is CloudException && e.code.matches(Regex("AUTH_KEY_UNREGISTERED|SESSION_REVOKED|USER_DEACTIVATED|AUTH_KEY_INVALID"))) markError(app)
                    if (e is CloudException && chat != null && e.code.matches(Regex("CHANNEL_PRIVATE|CHANNEL_INVALID"))) {
                        markError(app, "O grupo \"${chat.title}\" não está acessível para esta conta (saiu do grupo ou ele foi apagado). Escolha outro grupo nas opções da aba.")
                    }
                }
                done(result)
            }
        }
    }

    private fun markError(context: Context, message: String = "A sessão do Telegram foi encerrada. Entre de novo.") {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("error", message).apply()
    }

    // ---------- login ----------

    fun sendCode(context: Context, apiId: Int, apiHash: String, phone: String, done: (Result<Unit>) -> Unit) =
        call(context, "sendCode", JSONObject().put("apiId", apiId).put("apiHash", apiHash).put("phone", phone)) { done(it.map { }) }

    /** true = entrou; false = a conta pede a senha de duas etapas. */
    fun signIn(context: Context, code: String, done: (Result<Boolean>) -> Unit) =
        call(context, "signIn", JSONObject().put("code", code)) { r -> done(r.map { JSONObject("{\"v\":$it}").optString("v") == "ok" }) }

    fun password(context: Context, password: String, done: (Result<Unit>) -> Unit) =
        call(context, "password", JSONObject().put("password", password)) { done(it.map { }) }

    /** Conclui o login: guarda a sessão (vale como login neste aparelho) e devolve o nome da conta. */
    fun finish(context: Context, apiId: Int, apiHash: String, done: (Result<String>) -> Unit) {
        val app = context.applicationContext
        call(context, "finish") { r ->
            done(r.map { json ->
                val o = JSONObject(json)
                val name = o.optString("name")
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putInt("api_id", apiId).putString("api_hash", apiHash).putString("session", o.getString("session"))
                    .putString("name", name).remove("error").apply()
                name
            })
        }
    }

    /** Encerra a sessão no Telegram (some de "Dispositivos") e esquece aqui, mesmo sem internet. */
    fun logout(context: Context, done: () -> Unit) {
        val app = context.applicationContext
        LibrarySync.forget(app)
        call(context, "logout") {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
            done()
        }
    }

    // ---------- livros ----------

    fun books(context: Context, chat: CloudChat?, done: (Result<List<CloudBook>>) -> Unit) =
        call(context, "books", chat = chat) { r -> done(r.map { json -> JSONArray(json).let { a -> (0 until a.length()).map { CloudBook.from(a.getJSONObject(it)) } } }) }

    /** Envia o arquivo do livro (se ainda não estiver na nuvem). true = já estava lá. */
    fun upload(context: Context, chat: CloudChat?, name: String, format: String, file: File, onProgress: (Float) -> Unit, done: (Result<Boolean>) -> Unit) {
        val token = CloudFiles.forReading(file)
        val args = JSONObject().put("name", name).put("format", format).put("size", file.length()).put("token", token)
        call(context, "upload", args, onProgress, chat) { r ->
            CloudFiles.release(token)
            done(r.map { JSONObject(it).optBoolean("existed") })
        }
    }

    /** Baixa o livro para [target] (que é apagado antes). */
    fun download(context: Context, chat: CloudChat?, book: CloudBook, target: File, onProgress: (Float) -> Unit, done: (Result<File>) -> Unit) {
        target.parentFile?.mkdirs()
        target.delete()
        val token = CloudFiles.forWriting(target)
        call(context, "download", JSONObject().put("book", book.toJson()).put("token", token), onProgress, chat) { r ->
            CloudFiles.release(token)
            if (r.isFailure) target.delete()
            done(r.map { target })
        }
    }

    fun remove(context: Context, chat: CloudChat?, key: String, done: (Result<Unit>) -> Unit) =
        call(context, "remove", JSONObject().put("key", key), chat = chat) { done(it.map { }) }

    // ---------- posição ----------

    fun pullPosition(context: Context, chat: CloudChat?, key: String, done: (SyncEntry?) -> Unit) {
        val app = context.applicationContext
        call(context, "pullPosition", JSONObject().put("key", key), chat = chat) { r ->
            remember(app, "pull", r.exceptionOrNull())
            done(r.getOrNull()?.takeIf { it != "null" }?.let { json ->
                SyncData.parse("{\"books\":{\"k\":$json}}")["k"]
            })
        }
    }

    fun pushPosition(context: Context, chat: CloudChat?, key: String, entry: SyncEntry) {
        val app = context.applicationContext
        val o = JSONObject().put("format", entry.format).put("position", entry.position).put("exact", entry.exact)
            .put("pageCount", entry.pageCount).put("updated", entry.updated).put("device", entry.device)
        CloudStatus.started()
        call(context, "pushPosition", JSONObject().put("key", key).put("entry", o), chat = chat) { r ->
            remember(app, "push", r.exceptionOrNull())
            CloudStatus.finished(r.exceptionOrNull())
        }
    }

    /** Última gravação/leitura da posição, para Ajustes mostrar se a nuvem está respondendo. */
    data class PositionStatus(val pushAt: Long, val pushError: String?, val pullAt: Long, val pullError: String?)

    fun positionStatus(context: Context): PositionStatus {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return PositionStatus(p.getLong("push_at", 0), p.getString("push_error", null), p.getLong("pull_at", 0), p.getString("pull_error", null))
    }

    private fun remember(context: Context, what: String, error: Throwable?) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getString("session", null) == null) return
        p.edit().putLong("${what}_at", System.currentTimeMillis()).apply {
            if (error == null) remove("${what}_error") else putString("${what}_error", error.message ?: "erro desconhecido")
        }.apply()
    }

    // ---------- grupo privado ----------

    private fun chatResult(r: Result<String>): Result<CloudChat> = r.mapCatching { CloudChat.from(JSONObject(it)) ?: throw IllegalStateException("O Telegram não devolveu o grupo.") }

    /** Cria um grupo privado para a nuvem de uma aba ([title] aparece no Telegram). */
    fun createGroup(context: Context, title: String, done: (Result<CloudChat>) -> Unit) =
        call(context, "createGroup", JSONObject().put("title", title)) { r -> done(chatResult(r)) }

    /** Entra no grupo pelo link de convite (ou o encontra, se a conta já está nele). */
    fun joinGroup(context: Context, link: String, done: (Result<CloudChat>) -> Unit) =
        call(context, "joinGroup", JSONObject().put("link", link)) { r -> done(chatResult(r)) }

    /** Grupos desta conta, para escolher um que já existe. */
    fun groups(context: Context, done: (Result<List<CloudChat>>) -> Unit) =
        call(context, "groups") { r -> done(r.map { json -> JSONArray(json).let { a -> (0 until a.length()).mapNotNull { CloudChat.from(a.getJSONObject(it)) } } }) }

    fun inviteLink(context: Context, chat: CloudChat, done: (Result<String>) -> Unit) =
        call(context, "inviteLink", chat = chat) { r -> done(r.map { JSONObject("{\"v\":$it}").getString("v") }) }

    /** Copia para o grupo os livros e posições das Mensagens salvas. Devolve quantos livros foram. */
    fun copyFromSaved(context: Context, chat: CloudChat, done: (Result<Int>) -> Unit) =
        call(context, "copyFromSaved", chat = chat) { r -> done(r.map { JSONObject(it).optInt("books") }) }

    // ---------- mensagens patrocinadas ----------

    /** A documentação pede para guardar o resultado por 5 minutos. */
    private var sponsoredCache: Triple<Long, String, List<SponsoredItem>>? = null

    /** Anúncios do grupo da nuvem (nas Mensagens salvas, nunca há). Erros viram lista vazia. */
    fun sponsored(context: Context, chat: CloudChat?, done: (List<SponsoredItem>) -> Unit) {
        if (chat == null) return done(emptyList())
        sponsoredCache?.let { (at, id, items) -> if (id == chat.id && System.currentTimeMillis() - at < 5 * 60_000) return done(items) }
        call(context, "sponsored", chat = chat) { r ->
            val items = r.mapCatching { json -> JSONArray(json).let { a -> (0 until a.length()).map { SponsoredItem.from(a.getJSONObject(it)) } } }.getOrDefault(emptyList())
            if (r.isSuccess) sponsoredCache = Triple(System.currentTimeMillis(), chat.id, items)
            done(items)
        }
    }

    fun sponsoredSeen(context: Context, chat: CloudChat, item: SponsoredItem) = call(context, "viewSponsored", JSONObject().put("id", item.id), chat = chat) {}
    fun sponsoredClicked(context: Context, chat: CloudChat, item: SponsoredItem) = call(context, "clickSponsored", JSONObject().put("id", item.id), chat = chat) {}

    // ---------- vídeos (abas de filmes e cursos) ----------

    // ---------- tópicos do grupo (cursos e coleções) ----------

    data class Topics(val forum: Boolean, val topics: List<Playlists.Topic>)

    fun topics(context: Context, chat: CloudChat, done: (Result<Topics>) -> Unit) =
        call(context, "topics", chat = chat) { r ->
            done(r.mapCatching { json ->
                val o = JSONObject(json)
                val a = o.optJSONArray("topics") ?: JSONArray()
                Topics(o.optBoolean("forum"), (0 until a.length()).map { a.getJSONObject(it).let { t -> Playlists.Topic(t.getInt("id"), t.optString("title")) } })
            })
        }

    fun enableTopics(context: Context, chat: CloudChat, done: (Result<Unit>) -> Unit) = call(context, "enableTopics", chat = chat) { done(it.map { }) }

    fun createTopic(context: Context, chat: CloudChat, title: String, done: (Result<Playlists.Topic>) -> Unit) =
        call(context, "createTopic", JSONObject().put("title", title), chat = chat) { r ->
            done(r.mapCatching { JSONObject(it).let { t -> Playlists.Topic(t.getInt("id"), t.optString("title")) } })
        }

    fun renameTopic(context: Context, chat: CloudChat, topicId: Int, title: String, done: (Result<Unit>) -> Unit) =
        call(context, "renameTopic", JSONObject().put("topicId", topicId).put("title", title), chat = chat) { done(it.map { }) }

    // ---------- organização da biblioteca (Mensagens salvas) e avisos em tempo real ----------

    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(String) -> Unit>()

    /** Recebe os avisos do Telegram ("config": outro aparelho mudou a organização). */
    fun addListener(listener: (String) -> Unit) = listeners.add(listener)
    fun removeListener(listener: (String) -> Unit) = listeners.remove(listener)
    fun dispatch(name: String) = listeners.forEach { it(name) }

    fun readConfig(context: Context, done: (Result<LibrarySync.Doc>) -> Unit) =
        call(context, "readConfig") { r -> done(r.mapCatching { LibrarySync.parse(JSONObject("{\"v\":$it}").getString("v")) }) }

    fun writeConfig(context: Context, doc: LibrarySync.Doc, done: (Result<LibrarySync.Doc>) -> Unit) =
        call(context, "writeConfig", JSONObject().put("doc", LibrarySync.serialize(doc))) { r -> done(r.mapCatching { LibrarySync.parse(JSONObject("{\"v\":$it}").getString("v")) }) }

    /** Liga o aviso em tempo real (uma vez por abertura do app). */
    fun watch(context: Context) = call(context, "watch") {}

    /** Posições salvas no grupo (livros e vídeos), pela chave nome+tamanho. */
    fun positions(context: Context, chat: CloudChat?, done: (Result<Map<String, SyncEntry>>) -> Unit) =
        call(context, "positions", chat = chat) { r -> done(r.map { SyncData.parse("{\"books\":$it}") }) }

    /** Tamanho, tipo e nome de um vídeo do grupo, para o player. */
    data class VideoInfo(val name: String, val keyName: String, val size: Long, val mime: String)

    fun videoOpen(context: Context, chat: CloudChat, messageId: Int, done: (Result<VideoInfo>) -> Unit) =
        direct(context, "videoOpen", chat, JSONObject().put("messageId", messageId)) { r ->
            done(r.mapCatching { JSONObject(it).let { o -> VideoInfo(o.optString("name"), o.optString("keyName"), o.getLong("size"), o.optString("mime")) } })
        }

    /** Um pedaço do vídeo (o player lê enquanto baixa). Fora da fila do motor. */
    fun videoRange(context: Context, chat: CloudChat, messageId: Int, offset: Long, length: Int, done: (Result<ByteArray>) -> Unit) =
        direct(context, "range", chat, JSONObject().put("messageId", messageId).put("offset", offset).put("length", length)) { r ->
            done(r.mapCatching { Base64.decode(JSONObject("{\"v\":$it}").getString("v"), Base64.NO_WRAP) })
        }

    /** Chamada que não passa pela fila nem pelo "init": leva a sessão e o grupo nos argumentos. */
    private fun direct(context: Context, method: String, chat: CloudChat, args: JSONObject, done: (Result<String>) -> Unit) {
        val s = settings(context) ?: return done(Result.failure(CloudException("NO_SESSION", "Entre no Telegram em Ajustes.")))
        args.put("chat", chat.toJson()).put("apiId", s.apiId).put("apiHash", s.apiHash).put("session", s.session)
        engine(context).call(method, args, null, done)
    }

    fun videos(context: Context, chat: CloudChat, done: (Result<List<CloudVideo>>) -> Unit) =
        call(context, "videos", chat = chat) { r -> done(r.map { json -> JSONArray(json).let { a -> (0 until a.length()).map { CloudVideo.from(a.getJSONObject(it)) } } }) }
}
