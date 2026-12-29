package io.github.whitemoon319.yinli

import android.content.Context
import okhttp3.*
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * EAPI client modelled on Tingyu v2.0.49 nativeBridge/api/eapi.js (AGPL-3.0, 4927dec).
 * iPhone client envelope, AES-128-ECB payload, stable device identifiers inside the body.
 */
internal object CloudEapi {
    const val BASE = "https://interface.music.163.com"
    private const val KEY = "e82ckenh8dichen8"
    const val UA = "NeteaseMusic 9.0.90/5038 (iPhone; iOS 16.2; zh_CN)"
    val cookieKeys = setOf(
        "MUSIC_U","MUSIC_A","MUSIC_A_T","__csrf","NMTID","WNMCID","WEVNSM","_ntes_nuid","_ntes_nnid",
        "MUSIC_R_U","deviceId","sDeviceId","WM_TID","WM_NI","WM_NIKE")

    private fun hex(bytes: ByteArray, upper: Boolean) = bytes.joinToString("") {
        (it.toInt() and 255).toString(16).padStart(2, '0').let { s -> if (upper) s.uppercase() else s }
    }

    fun encrypt(uri: String, text: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(("nobody" + uri + "use" + text + "md5forencrypt").toByteArray(Charsets.UTF_8))
        val payload = uri + "-36cd479b6b5-" + text + "-36cd479b6b5-" + hex(digest, false)
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(KEY.toByteArray(Charsets.UTF_8), "AES"))
        return hex(cipher.doFinal(payload.toByteArray(Charsets.UTF_8)), true)
    }

    /** Decrypts the outer envelope for local tests; callers still verify the MD5 digest. */
    fun decrypt(uri: String, params: String): JSONObject {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(KEY.toByteArray(Charsets.UTF_8), "AES"))
        val payload = String(cipher.doFinal(params.chunked(2).map { it.toInt(16).toByte() }.toByteArray()), Charsets.UTF_8)
        val parts = payload.split("-36cd479b6b5-")
        require(parts.size == 3 && parts[0] == uri)
        val expect = hex(MessageDigest.getInstance("MD5").digest(("nobody" + uri + "use" + parts[1] + "md5forencrypt").toByteArray(Charsets.UTF_8)), false)
        require(parts[2] == expect)
        return JSONObject(parts[1])
    }

    private fun random(length: Int, alphabet: String, rng: SecureRandom): String =
        buildString { repeat(length) { append(alphabet[rng.nextInt(alphabet.length)]) } }

    /** Device identifiers persist across requests and processes, as required by the EAPI anti-risk check. */
    class Device private constructor(private val data: JSONObject, private val persist: (JSONObject) -> Unit) {
        val deviceId: String = data.getString("deviceId")
        val nuid: String = data.getString("nuid")
        val wnmcid: String = data.getString("wnmcid")
        var nmtid: String = data.optString("nmtid")
            private set
        @Synchronized fun rememberNmtid(value: String) {
            if (value.isEmpty() || value.length > 4096 || value.any { it.code !in 33..126 } || value == nmtid) return
            nmtid = value
            data.put("nmtid", value)
            persist(JSONObject(data.toString()))
        }
        companion object {
            private const val FILE = "yinli-ne-device.json"
            private val lock = Any()
            @Volatile private var cached: Device? = null
            private fun fresh(old: JSONObject?): JSONObject {
                val rng = SecureRandom()
                fun keep(k: String, ok: (String) -> Boolean, make: () -> String): String {
                    val current = old?.optString(k).orEmpty()
                    return if (ok(current)) current else make()
                }
                return JSONObject()
                    .put("deviceId", keep("deviceId", { Regex("[a-z0-9]{16,32}").matches(it) }) { random(16, "abcdefghijklmnopqrstuvwxyz0123456789", rng) })
                    .put("nuid", keep("nuid", { Regex("[0-9a-f]{32}").matches(it) }) { random(32, "0123456789abcdef", rng) })
                    .put("wnmcid", keep("wnmcid", { Regex("[a-z.0-9]{12,48}").matches(it) }) { random(6, "abcdefghijklmnopqrstuvwxyz", rng) + "." + System.currentTimeMillis() + ".01.0" })
                    .put("nmtid", keep("nmtid", { it.length in 1..4096 && it.all { c -> c.code in 33..126 } }) { "" })
            }
            @JvmStatic fun memory() = Device(fresh(null)) {}
            fun open(ctx: Context): Device = synchronized(lock) {
                cached?.let { return it }
                val file = File(ctx.noBackupFilesDir, FILE)
                val old = runCatching { JSONObject(file.readText()) }.getOrNull()
                val state = fresh(old)
                if (old == null || old.toString() != state.toString()) runCatching { file.store(state.toString().toByteArray()) }
                Device(state) { next -> runCatching { file.store(next.toString().toByteArray()) } }.also { cached = it }
            }
        }
    }

    fun header(device: Device, jar: Map<String, String>): JSONObject {
        val nuid = jar["_ntes_nuid"]?.takeIf { it.isNotBlank() } ?: device.nuid
        val header = JSONObject()
            .put("osver", "16.2")
            .put("deviceId", jar["deviceId"]?.takeIf { it.isNotBlank() } ?: device.deviceId)
            .put("appver", "9.0.90")
            .put("versioncode", "140")
            .put("mobilename", "")
            .put("buildver", (System.currentTimeMillis() / 1000).toString())
            .put("resolution", "1920x1080")
            .put("__csrf", jar["__csrf"].orEmpty())
            .put("os", "iPhone OS")
            .put("channel", "distribution")
            .put("requestId", System.currentTimeMillis().toString() + "_" + String.format(java.util.Locale.US, "%04d", SecureRandom().nextInt(10000)))
            .put("_ntes_nuid", nuid)
            .put("_ntes_nnid", jar["_ntes_nnid"]?.takeIf { it.isNotBlank() } ?: (nuid + "," + System.currentTimeMillis()))
            .put("WNMCID", jar["WNMCID"]?.takeIf { it.isNotBlank() } ?: device.wnmcid)
            .put("WEVNSM", jar["WEVNSM"]?.takeIf { it.isNotBlank() } ?: "1.0.0")
            .put("__remember_me", "true")
            .put("ntes_kaola_ad", "1")
        val nmtid = jar["NMTID"]?.takeIf { it.isNotBlank() } ?: device.nmtid
        if (nmtid.isNotEmpty()) header.put("NMTID", nmtid)
        for (key in cookieKeys) {
            val value = jar[key]
            if (!value.isNullOrEmpty() && !header.has(key)) header.put(key, value)
        }
        return header
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20").replace("*", "%2A").replace("%7E", "~")

    private fun cookieHeader(header: JSONObject): String {
        val out = ArrayList<Pair<String, String>>()
        val names = header.keys()
        while (names.hasNext()) {
            val name = names.next()
            if (!header.isNull(name)) {
                val value = header.optString(name)
                if (value.isNotEmpty()) out.add(name to value)
            }
        }
        return out.joinToString("; ") { encode(it.first) + "=" + encode(it.second) }
    }

    fun cookieMap(cookie: String): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()
        for (part in cookie.split(';')) {
            val name = part.substringBefore('=').trim()
            val value = part.substringAfter('=', "").trim()
            if (name in cookieKeys && value.isNotEmpty() && value.length <= 8192 && value.none { it == '\r' || it == '\n' }) map[name] = value
        }
        return map
    }

    class Reply(val body: JSONObject, val setCookies: List<String>)

    /** Performs an EAPI call. Caller owns jar locking and decides which cookies may become session. */
    fun call(http: OkHttpClient, device: Device, jar: Map<String, String>, path: String, data: JSONObject,
             active: (Call) -> Unit): Reply {
        val uri = if (path.startsWith("/api/")) path else "/api/" + path.trimStart('/')
        val h = header(device, jar)
        val payload = JSONObject()
        val keys = data.keys()
        while (keys.hasNext()) { val k = keys.next(); payload.put(k, data.get(k)) }
        payload.put("header", h)
        val req = Request.Builder()
            .url(BASE + "/eapi" + uri.removePrefix("/api"))
            .header("User-Agent", UA).header("Referer", "https://music.163.com/")
            .header("Cookie", cookieHeader(h))
            .post(FormBody.Builder().add("params", encrypt(uri, payload.toString())).build()).build()
        val call = http.newCall(req)
        active(call)
        call.execute().use { r ->
            val setCookies = r.headers("Set-Cookie")
            for (raw in setCookies) {
                val m = Regex("(?:^|;\\s*)NMTID=([^;]+)").find(raw) ?: continue
                device.rememberNmtid(m.groupValues[1].trim())
            }
            val raw = r.body?.source()?.let { s -> if (s.request(262145L)) null else runCatching { JSONObject(String(s.readByteArray(), Charsets.UTF_8)) }.getOrNull() }
            return Reply(CloudApi.response(r.code, raw), setCookies)
        }
    }
}
