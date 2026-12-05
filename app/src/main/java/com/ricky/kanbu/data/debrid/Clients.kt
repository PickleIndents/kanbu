package com.ricky.kanbu.data.debrid

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.Instant

// ---- Small helpers shared by the clients ----

private suspend fun OkHttpClient.send(request: Request, service: String): Pair<Int, String> = withContext(Dispatchers.IO) {
    try {
        newCall(request).execute().use { it.code to it.body?.string().orEmpty() }
    } catch (e: IOException) {
        throw DebridException("Couldn't reach $service")
    }
}

private fun form(vararg pairs: Pair<String, String>): RequestBody =
    FormBody.Builder().apply { pairs.forEach { (k, v) -> add(k, v) } }.build()

private fun JsonElement?.obj(): JsonObject? = this as? JsonObject
private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
private fun JsonObject.double(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull
private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.let { it.booleanOrNull ?: it.longOrNull?.let { n -> n != 0L } }
private fun JsonObject.arr(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()

private fun isMagnet(link: String) = link.trim().startsWith("magnet:", ignoreCase = true)
private fun isVideoPath(path: String?) = path?.substringAfterLast('.', "")?.lowercase()?.let { it in VIDEO_EXTENSIONS } == true
private val RD_FAILED = setOf("error", "magnet_error", "virus", "dead")
private fun label(status: String) = status.replace('_', ' ').replaceFirstChar { it.uppercase() }
private fun epochOf(iso: String?): Long? = iso?.let { runCatching { Instant.parse(it).epochSecond }.getOrNull() }

// ---- Real-Debrid: device-code sign-in with the public open-source client id ----

class RealDebridClient(private val http: OkHttpClient, private val json: Json, private val store: DebridManager) : DebridClient {
    override val service = DebridService.REAL_DEBRID

    companion object {
        private const val CLIENT_ID = "X245A4XAIBGVM" // Real-Debrid's client id for open-source apps
        private const val OAUTH = "https://api.real-debrid.com/oauth/v2"
        private const val API = "https://api.real-debrid.com/rest/1.0"
        private const val GRANT = "http://oauth.net/grant_type/device/1.0"

        suspend fun deviceCode(http: OkHttpClient, json: Json): DeviceCode {
            val (code, body) = http.send(Request.Builder().url("$OAUTH/device/code?client_id=$CLIENT_ID&new_credentials=yes").build(), "Real-Debrid")
            if (code != 200) throw DebridException("Real-Debrid returned HTTP $code")
            val o = json.parseToJsonElement(body).jsonObject
            return DeviceCode(
                userCode = o.str("user_code")!!, verifyUrl = o.str("verification_url") ?: "https://real-debrid.com/device",
                intervalSeconds = (o.long("interval") ?: 5).toInt(), expiresInSeconds = (o.long("expires_in") ?: 600).toInt(),
                state = mapOf("device_code" to o.str("device_code")!!),
            )
        }

        /** Null until you've approved the code on real-debrid.com/device. */
        suspend fun poll(http: OkHttpClient, json: Json, code: DeviceCode): Map<String, String>? {
            val device = code.state.getValue("device_code")
            val (status, body) = http.send(Request.Builder().url("$OAUTH/device/credentials?client_id=$CLIENT_ID&code=$device").build(), "Real-Debrid")
            if (status != 200) return null
            val creds = json.parseToJsonElement(body).jsonObject
            val clientId = creds.str("client_id") ?: return null
            val secret = creds.str("client_secret") ?: return null
            return token(http, json, clientId, secret, device)
        }

        private suspend fun token(http: OkHttpClient, json: Json, clientId: String, secret: String, code: String): Map<String, String> {
            val request = Request.Builder().url("$OAUTH/token")
                .post(form("client_id" to clientId, "client_secret" to secret, "code" to code, "grant_type" to GRANT)).build()
            val (status, body) = http.send(request, "Real-Debrid")
            if (status != 200) throw DebridException("Real-Debrid sign-in failed (HTTP $status)")
            val t = json.parseToJsonElement(body).jsonObject
            return mapOf(
                "client_id" to clientId, "client_secret" to secret,
                "access_token" to t.str("access_token")!!, "refresh_token" to t.str("refresh_token")!!,
                "expires_at" to (System.currentTimeMillis() / 1000 + (t.long("expires_in") ?: 3600)).toString(),
            )
        }
    }

    private suspend fun accessToken(force: Boolean = false): String {
        val expiresAt = store.get(service, "expires_at")?.toLongOrNull() ?: 0
        val current = store.get(service, "access_token")
        if (!force && current != null && expiresAt > System.currentTimeMillis() / 1000 + 60) return current
        val fresh = token(
            http, json,
            store.get(service, "client_id") ?: throw DebridException("Sign in to Real-Debrid again"),
            store.get(service, "client_secret") ?: throw DebridException("Sign in to Real-Debrid again"),
            store.get(service, "refresh_token") ?: throw DebridException("Sign in to Real-Debrid again"),
        )
        store.put(service, fresh)
        return fresh.getValue("access_token")
    }

    private suspend fun api(path: String, method: String = "GET", body: RequestBody? = null): String {
        for (attempt in 0..1) {
            val request = Request.Builder().url(API + path).header("Authorization", "Bearer ${accessToken(force = attempt > 0)}")
                .method(method, body ?: if (method == "POST") form() else null).build()
            val (code, text) = http.send(request, "Real-Debrid")
            if (code == 401 && attempt == 0) continue
            if (code !in 200..299) {
                val message = runCatching { json.parseToJsonElement(text).jsonObject.str("error") }.getOrNull()
                throw DebridException("Real-Debrid: ${message ?: "HTTP $code"}")
            }
            return text
        }
        throw DebridException("Sign in to Real-Debrid again")
    }

    override suspend fun user(): DebridUser {
        val u = json.parseToJsonElement(api("/user")).jsonObject
        return DebridUser(u.str("username") ?: "Real-Debrid", u.str("type") == "premium", epochOf(u.str("expiration")))
    }

    override suspend fun items(): List<DebridItem> =
        json.parseToJsonElement(api("/torrents?limit=200")).jsonArray.mapNotNull { it.obj() }.map { t ->
            val status = t.str("status") ?: ""
            DebridItem(t.str("id")!!, t.str("filename") ?: "?", t.long("bytes") ?: 0, ((t.double("progress") ?: 0.0) / 100).toFloat(),
                status.replace('_', ' ').replaceFirstChar { it.uppercase() }, status == "downloaded")
        }

    override suspend fun files(item: DebridItem): List<DebridFile> {
        val info = json.parseToJsonElement(api("/torrents/info/${item.id}")).jsonObject
        val links = info.arr("links").map { it.jsonPrimitive.content }
        val selected = info.arr("files").mapNotNull { it.obj() }.filter { it.bool("selected") == true }
        // One link per selected file, in order; archives come back as a single link.
        return if (links.size == selected.size) selected.zip(links) { f, l ->
            DebridFile(f.str("path")!!.substringAfterLast('/'), f.long("bytes") ?: 0, l)
        } else links.map { DebridFile(item.name, item.size, it) }
    }

    override suspend fun streamUrl(file: DebridFile): String =
        json.parseToJsonElement(api("/unrestrict/link", "POST", form("link" to file.ref))).jsonObject.str("download")
            ?: throw DebridException("Real-Debrid couldn't unlock this file")

    override suspend fun add(link: String): AddResult {
        if (isMagnet(link)) {
            val id = json.parseToJsonElement(api("/torrents/addMagnet", "POST", form("magnet" to link.trim()))).jsonObject.str("id")!!
            api("/torrents/selectFiles/$id", "POST", form("files" to "all"))
            val name = runCatching { json.parseToJsonElement(api("/torrents/info/$id")).jsonObject.str("filename") }.getOrNull()
            return AddResult.Added(name ?: "Magnet added")
        }
        val u = json.parseToJsonElement(api("/unrestrict/link", "POST", form("link" to link.trim()))).jsonObject
        return AddResult.Unlocked(listOf(DebridFile(u.str("filename") ?: "File", u.long("filesize") ?: 0, link.trim())))
    }

    override suspend fun delete(item: DebridItem) { api("/torrents/delete/${item.id}", "DELETE") }

    private suspend fun info(id: String): JsonObject = json.parseToJsonElement(api("/torrents/info/$id")).jsonObject

    override suspend fun prepare(magnet: String, infoHash: String): Prepared {
        val hash = infoHash.lowercase()
        val existing = json.parseToJsonElement(api("/torrents?limit=200")).jsonArray.mapNotNull { it.obj() }
            .firstOrNull { it.str("hash")?.lowercase() == hash }
        val id = existing?.str("id")
            ?: json.parseToJsonElement(api("/torrents/addMagnet", "POST", form("magnet" to magnet))).jsonObject.str("id")
            ?: throw DebridException("Real-Debrid didn't add the torrent")
        var t = info(id)
        for (i in 0 until 4) {
            if (t.str("status") != "magnet_conversion") break
            delay(1000)
            t = info(id)
        }
        if (t.str("status") == "waiting_files_selection") {
            // Only the videos: subtitles and extras would each need their own link.
            val videos = t.arr("files").mapNotNull { it.obj() }.filter { isVideoPath(it.str("path")) }.mapNotNull { it.long("id") }
            api("/torrents/selectFiles/$id", "POST", form("files" to videos.joinToString(",").ifEmpty { "all" }))
            // Cached torrents are "downloaded" within a second or two.
            for (i in 0 until 5) {
                delay(if (i == 0) 500L else 1000L)
                t = info(id)
                if (t.str("status") == "downloaded" || (t.str("status") ?: "") in RD_FAILED) break
            }
        }
        val status = t.str("status") ?: ""
        if (status in RD_FAILED) throw DebridException("Real-Debrid: ${label(status).lowercase()}")
        if (status != "downloaded") return Prepared.Pending(label(status), ((t.double("progress") ?: 0.0) / 100).toFloat())
        return Prepared.Ready(files(DebridItem(id, t.str("filename") ?: "", t.long("bytes") ?: 0, 1f, "Downloaded", true)))
    }

}

// ---- AllDebrid: PIN sign-in ----

class AllDebridClient(private val http: OkHttpClient, private val json: Json, private val apiKey: String) : DebridClient {
    override val service = DebridService.ALLDEBRID

    companion object {
        private const val BASE = "https://api.alldebrid.com"
        private const val AGENT = "kanbu"

        private fun data(json: Json, text: String): JsonObject {
            val o = json.parseToJsonElement(text).jsonObject
            if (o.str("status") != "success") {
                val err = o["error"].obj()
                throw DebridException("AllDebrid: ${err?.str("message") ?: "request failed"}")
            }
            return o["data"].obj() ?: JsonObject(emptyMap())
        }

        suspend fun pin(http: OkHttpClient, json: Json): DeviceCode {
            val (_, body) = http.send(Request.Builder().url("$BASE/v4/pin/get?agent=$AGENT").build(), "AllDebrid")
            val d = data(json, body)
            return DeviceCode(d.str("pin")!!, d.str("user_url") ?: "https://alldebrid.com/pin/", 5, (d.long("expires_in") ?: 600).toInt(),
                mapOf("check" to d.str("check")!!, "pin" to d.str("pin")!!))
        }

        suspend fun poll(http: OkHttpClient, json: Json, code: DeviceCode): Map<String, String>? {
            val request = Request.Builder().url("$BASE/v4/pin/check?agent=$AGENT")
                .post(form("check" to code.state.getValue("check"), "pin" to code.state.getValue("pin"))).build()
            val d = data(json, http.send(request, "AllDebrid").second)
            if (d.bool("activated") != true) return null
            return d.str("apikey")?.let { mapOf("apikey" to it) }
        }
    }

    private suspend fun call(path: String, body: RequestBody? = null): JsonObject {
        val request = Request.Builder().url("$BASE$path".toHttpUrl().newBuilder().addQueryParameter("agent", AGENT).build())
            .header("Authorization", "Bearer $apiKey").apply { if (body != null) post(body) }.build()
        return data(json, http.send(request, "AllDebrid").second)
    }

    override suspend fun user(): DebridUser {
        val u = call("/v4/user")["user"].obj() ?: throw DebridException("AllDebrid: no account info")
        return DebridUser(u.str("username") ?: "AllDebrid", u.bool("isPremium") == true, u.long("premiumUntil")?.takeIf { it > 0 })
    }

    override suspend fun items(): List<DebridItem> = call("/v4.1/magnet/status", form()).arr("magnets").mapNotNull { it.obj() }.map { m ->
        val code = m.long("statusCode")?.toInt() ?: 0
        val size = m.long("size") ?: 0
        val progress = if (code == 4) 1f else if (size > 0) ((m.long("downloaded") ?: 0).toFloat() / size) else 0f
        DebridItem(m.str("id")!!, m.str("filename") ?: "?", size, progress, m.str("status") ?: "", code == 4)
    }

    override suspend fun files(item: DebridItem): List<DebridFile> {
        val magnet = call("/v4.1/magnet/files", form("id[]" to item.id)).arr("magnets").firstOrNull()?.obj() ?: return emptyList()
        magnet["error"].obj()?.let { throw DebridException("AllDebrid: ${it.str("message")}") }
        val out = mutableListOf<DebridFile>()
        fun walk(nodes: List<JsonElement>) {
            nodes.mapNotNull { it.obj() }.forEach { n ->
                val children = n.arr("e")
                if (children.isNotEmpty()) walk(children)
                else n.str("l")?.let { out += DebridFile(n.str("n") ?: "file", n.long("s") ?: 0, it) }
            }
        }
        walk(magnet.arr("files"))
        return out
    }

    override suspend fun streamUrl(file: DebridFile): String {
        val d = call("/v4/link/unlock", form("link" to file.ref))
        if (d.str("delayed") != null) throw DebridException("AllDebrid is still preparing this file, try again in a minute")
        return d.str("link") ?: throw DebridException("AllDebrid couldn't unlock this file")
    }

    override suspend fun add(link: String): AddResult {
        if (isMagnet(link)) {
            val m = call("/v4/magnet/upload", form("magnets[]" to link.trim())).arr("magnets").firstOrNull()?.obj()
            m?.get("error").obj()?.let { throw DebridException("AllDebrid: ${it.str("message")}") }
            return AddResult.Added(m?.str("name") ?: "Magnet added")
        }
        val d = call("/v4/link/unlock", form("link" to link.trim()))
        return AddResult.Unlocked(listOf(DebridFile(d.str("filename") ?: "File", d.long("filesize") ?: 0, link.trim())))
    }

    override suspend fun delete(item: DebridItem) { call("/v4/magnet/delete", form("id" to item.id)) }

    override suspend fun prepare(magnet: String, infoHash: String): Prepared {
        // Uploading a magnet that's already in the account returns the same id.
        val m = call("/v4/magnet/upload", form("magnets[]" to magnet)).arr("magnets").firstOrNull()?.obj()
            ?: throw DebridException("AllDebrid didn't add the torrent")
        m["error"].obj()?.let { throw DebridException("AllDebrid: ${it.str("message")}") }
        val id = m.str("id") ?: throw DebridException("AllDebrid didn't add the torrent")
        if (m.bool("ready") == true) return Prepared.Ready(files(DebridItem(id, m.str("name") ?: "", m.long("size") ?: 0, 1f, "Ready", true)))
        val item = items().firstOrNull { it.id == id }
        if (item?.ready == true) return Prepared.Ready(files(item))
        return Prepared.Pending(item?.status?.ifBlank { null } ?: "Queued", item?.progress ?: 0f)
    }
}

// ---- Premiumize: API key ----

class PremiumizeClient(private val http: OkHttpClient, private val json: Json, private val apiKey: String) : DebridClient {
    override val service = DebridService.PREMIUMIZE
    private val base = "https://www.premiumize.me/api"

    private suspend fun call(path: String, query: Map<String, String> = emptyMap(), body: RequestBody? = null): JsonObject {
        val url = "$base$path".toHttpUrl().newBuilder().addQueryParameter("apikey", apiKey)
            .apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        val (_, text) = http.send(Request.Builder().url(url).apply { if (body != null) post(body) }.build(), "Premiumize")
        val o = json.parseToJsonElement(text).jsonObject
        if (o.str("status") == "error") throw DebridException("Premiumize: ${o.str("message") ?: "request failed"}")
        return o
    }

    override suspend fun user(): DebridUser {
        val a = call("/account/info")
        val until = a.long("premium_until")?.takeIf { it > 0 }
        return DebridUser("Customer ${a.str("customer_id") ?: ""}".trim(), until != null && until > System.currentTimeMillis() / 1000, until)
    }

    override suspend fun items(): List<DebridItem> = call("/transfer/list").arr("transfers").mapNotNull { it.obj() }.map { t ->
        val status = t.str("status") ?: ""
        val ready = status == "finished" || status == "seeding"
        DebridItem(t.str("id")!!, t.str("name") ?: "?", 0, if (ready) 1f else (t.double("progress") ?: 0.0).toFloat(),
            (t.str("message") ?: status).replaceFirstChar { it.uppercase() }, ready,
            extra = t.str("folder_id") ?: t.str("file_id")?.let { "file:$it" })
    }

    override suspend fun files(item: DebridItem): List<DebridFile> {
        val extra = item.extra ?: return emptyList()
        if (extra.startsWith("file:")) {
            val f = call("/item/details", mapOf("id" to extra.removePrefix("file:")))
            return listOfNotNull(f.str("link")?.let { DebridFile(f.str("name") ?: item.name, f.long("size") ?: 0, it) })
        }
        val out = mutableListOf<DebridFile>()
        suspend fun walk(folderId: String, depth: Int) {
            call("/folder/list", mapOf("id" to folderId)).arr("content").mapNotNull { it.obj() }.forEach { c ->
                if (c.str("type") == "folder") { if (depth < 3) walk(c.str("id")!!, depth + 1) }
                else c.str("link")?.let { out += DebridFile(c.str("name") ?: "file", c.long("size") ?: 0, it) }
            }
        }
        walk(extra, 0)
        return out
    }

    // Premiumize already gives direct links.
    override suspend fun streamUrl(file: DebridFile): String = file.ref

    override suspend fun add(link: String): AddResult {
        if (isMagnet(link)) {
            val t = call("/transfer/create", body = form("src" to link.trim()))
            return AddResult.Added(t.str("name") ?: "Magnet added")
        }
        val d = call("/transfer/directdl", body = form("src" to link.trim()))
        return AddResult.Unlocked(d.arr("content").mapNotNull { it.obj() }.mapNotNull { c ->
            c.str("link")?.let { DebridFile(c.str("path")?.substringAfterLast('/') ?: "File", c.long("size") ?: 0, it) }
        })
    }

    override suspend fun delete(item: DebridItem) { call("/transfer/delete", body = form("id" to item.id)) }

    override suspend fun prepare(magnet: String, infoHash: String): Prepared {
        // Cached (or finished in your cloud): direct links straight away.
        val direct = runCatching { call("/transfer/directdl", body = form("src" to magnet)) }.getOrNull()
        val files = direct?.arr("content").orEmpty().mapNotNull { it.obj() }.mapNotNull { c ->
            c.str("link")?.let { DebridFile(c.str("path")?.substringAfterLast('/') ?: "File", c.long("size") ?: 0, it) }
        }
        if (files.isNotEmpty()) return Prepared.Ready(files)
        val hash = infoHash.lowercase()
        val existing = call("/transfer/list").arr("transfers").mapNotNull { it.obj() }
            .firstOrNull { it.str("src")?.lowercase()?.contains(hash) == true }
        if (existing == null) {
            call("/transfer/create", body = form("src" to magnet))
            return Prepared.Pending("Queued", 0f)
        }
        val status = existing.str("status") ?: ""
        if (status == "error") throw DebridException("Premiumize: ${existing.str("message") ?: "the transfer failed"}")
        return Prepared.Pending(label(existing.str("message") ?: status), (existing.double("progress") ?: 0.0).toFloat())
    }
}

// ---- TorBox: API key; torrents and web downloads ----

class TorBoxClient(private val http: OkHttpClient, private val json: Json, private val apiKey: String) : DebridClient {
    override val service = DebridService.TORBOX
    private val base = "https://api.torbox.app/v1/api"

    private suspend fun call(path: String, body: RequestBody? = null): JsonObject {
        val (code, text) = http.send(
            Request.Builder().url(base + path).header("Authorization", "Bearer $apiKey").apply { if (body != null) post(body) }.build(), "TorBox",
        )
        val o = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: throw DebridException("TorBox returned HTTP $code")
        if (o.bool("success") == false || code == 401) throw DebridException("TorBox: ${o.str("detail") ?: "request failed"}")
        return o
    }

    override suspend fun user(): DebridUser {
        val d = call("/user/me")["data"].obj() ?: throw DebridException("TorBox: no account info")
        return DebridUser(d.str("email") ?: "TorBox", (d.long("plan") ?: 0) > 0, epochOf(d.str("premium_expires_at")))
    }

    private fun parse(list: JsonElement?, kind: String): List<Pair<DebridItem, JsonObject>> =
        (list as? JsonArray).orEmpty().mapNotNull { it.obj() }.map { t ->
            val ready = t.bool("download_finished") == true || t.bool("download_present") == true
            DebridItem(t.str("id")!!, t.str("name") ?: "?", t.long("size") ?: 0, if (ready) 1f else (t.double("progress") ?: 0.0).toFloat(),
                (t.str("download_state") ?: "").replace('_', ' ').replaceFirstChar { it.uppercase() }, ready, extra = kind) to t
        }

    private suspend fun all(): List<Pair<DebridItem, JsonObject>> =
        parse(call("/torrents/mylist?bypass_cache=true")["data"], "torrent") +
            runCatching { parse(call("/webdl/mylist?bypass_cache=true")["data"], "webdl") }.getOrDefault(emptyList())

    override suspend fun items(): List<DebridItem> = all().map { it.first }

    override suspend fun files(item: DebridItem): List<DebridFile> {
        val raw = all().firstOrNull { it.first.id == item.id && it.first.extra == item.extra }?.second ?: return emptyList()
        return raw.arr("files").mapNotNull { it.obj() }.map { f ->
            DebridFile(f.str("short_name") ?: f.str("name")?.substringAfterLast('/') ?: "file", f.long("size") ?: 0, "${item.extra}:${item.id}:${f.str("id")}")
        }
    }

    override suspend fun streamUrl(file: DebridFile): String {
        val (kind, id, fileId) = file.ref.split(":", limit = 3)
        val path = if (kind == "webdl") "/webdl/requestdl?token=$apiKey&web_id=$id&file_id=$fileId"
        else "/torrents/requestdl?token=$apiKey&torrent_id=$id&file_id=$fileId"
        return call(path).str("data") ?: throw DebridException("TorBox couldn't make a link for this file")
    }

    override suspend fun add(link: String): AddResult {
        val o = if (isMagnet(link)) {
            call("/torrents/createtorrent", MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("magnet", link.trim()).build())
        } else {
            call("/webdl/createwebdownload", MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("link", link.trim()).build())
        }
        return AddResult.Added(o["data"].obj()?.str("name") ?: o.str("detail") ?: "Added")
    }

    override suspend fun delete(item: DebridItem) {
        val body = buildJsonObject {
            if (item.extra == "webdl") put("webdl_id", item.id.toLong()) else put("torrent_id", item.id.toLong())
            put("operation", "delete")
        }.toString().toRequestBody("application/json".toMediaType())
        call(if (item.extra == "webdl") "/webdl/controlwebdownload" else "/torrents/controltorrent", body)
    }

    private suspend fun torrent(id: String): JsonObject? = call("/torrents/mylist?id=$id&bypass_cache=true")["data"].obj()
    private fun finished(t: JsonObject?) =
        t != null && (t.bool("download_finished") == true || t.bool("download_present") == true) && t.arr("files").isNotEmpty()

    override suspend fun prepare(magnet: String, infoHash: String): Prepared {
        val hash = infoHash.lowercase()
        var t = (call("/torrents/mylist?bypass_cache=true")["data"] as? JsonArray).orEmpty().mapNotNull { it.obj() }
            .firstOrNull { it.str("hash")?.lowercase() == hash }
        if (t == null) {
            val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("magnet", magnet).addFormDataPart("seed", "3").build() // 3 = don't seed
            val id = call("/torrents/createtorrent", body)["data"].obj()?.str("torrent_id") ?: throw DebridException("TorBox didn't add the torrent")
            t = torrent(id)
            // Cached torrents finish within a second or two.
            for (i in 0 until 4) {
                if (finished(t)) break
                delay(if (i == 0) 500L else 1000L)
                t = torrent(id)
            }
        }
        val id = t?.str("id") ?: throw DebridException("TorBox lost the torrent")
        if (!finished(t)) return Prepared.Pending(label(t.str("download_state") ?: "Queued"), (t.double("progress") ?: 0.0).toFloat())
        return Prepared.Ready(t.arr("files").mapNotNull { it.obj() }.map { f ->
            DebridFile(f.str("short_name") ?: f.str("name")?.substringAfterLast('/') ?: "file", f.long("size") ?: 0, "torrent:$id:${f.str("id")}")
        })
    }
}
