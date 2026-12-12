package io.github.libretv.libretv.data.backup

import android.content.ContentValues
import android.database.Cursor
import io.github.libretv.libretv.data.SettingsStore
import io.github.libretv.libretv.data.db.LibreTVDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** The playlists whose channels couldn't be reloaded after a restore (the restore itself completed). */
data class RestoreResult(val failedPlaylists: List<String> = emptyList(), val pinCleared: Boolean = false)

/**
 * One file with everything a viewer set up: playlists (with their logins), favourites, recent channels,
 * own groups, group choices, hidden / renamed / reordered channels and manual guide links, extra guide
 * sources, where films and episodes were stopped, watched marks, each title's audio and subtitle choice,
 * and all settings: what a move to a new install carries. Channels,
 * programmes and the film lists are not saved, they load again from the provider; recordings stay behind.
 *
 * A plain (format 2) backup never carries the parental PIN hash, so a leaked plain backup can't be
 * brute-forced for the PIN; with a [password] the whole backup — PIN hash included — is encrypted
 * (AES-256-GCM under a key derived with PBKDF2-HMAC-SHA256, implemented by hand on `Mac` so it works
 * on every API level). Format 1 plain backups (with the old unsalted PIN hash inside) still restore;
 * the PIN hash they carry is dropped on the way in.
 */
class Backup(private val db: LibreTVDatabase, private val settings: SettingsStore, private val appVersion: String) {

    /** Tables copied row by row. */
    private val tables = listOf(
        "playlist", "favorite", "history", "group_pref", "custom_group", "custom_group_member", "profile", "kids_group",
        "watch_progress", "vod_mark", "title_pref",
    )

    /**
     * The backup as JSON. With no [password] it's plain (format 2) and the settings carry no PIN hash;
     * with one, the same JSON (PIN hash included) is encrypted inside the format-2 envelope.
     */
    suspend fun toJson(nowMs: Long = System.currentTimeMillis(), password: String? = null): String {
        val plain = plainJson(nowMs, includePin = password != null)
        return if (password == null) plain else encrypt(plain, password, nowMs)
    }

    private suspend fun plainJson(nowMs: Long, includePin: Boolean): String = withContext(Dispatchers.IO) {
        val sql = db.openHelper.readableDatabase
        val out = JSONObject()
            .put("app", io.github.libretv.libretv.APP_NAME)
            .put("format", FORMAT)
            .put("version", appVersion)
            .put("createdAt", nowMs)
        val t = JSONObject()
        for (table in tables) t.put(table, rows(sql.query("SELECT * FROM `$table`")))
        // Only the guide links the viewer added: the playlists' own guides come back with the playlists.
        t.put("epg_source", rows(sql.query("SELECT * FROM epg_source WHERE origin = 'MANUAL'")))
        out.put("tables", t)
        // The playlists' own guide sources are recreated (with new ids) when they reload; hand-assigned guide
        // channels point at them by id, so keep which old id belonged to which playlist.
        out.put("autoSources", rows(sql.query("SELECT id, playlistId FROM epg_source WHERE origin = 'AUTO' AND playlistId IS NOT NULL")))
        out.put(
            "channels",
            rows(
                sql.query(
                    "SELECT playlistId, stableKey, hidden, customSort, name, renamed, epgOverride, ownNumber FROM channel " +
                        "WHERE hidden = 1 OR customSort IS NOT NULL OR renamed = 1 OR epgOverride IS NOT NULL OR ownNumber IS NOT NULL",
                ),
            ),
        )
        // A plain backup never carries the parental PIN hashes (D14): they stay on this TV only.
        val raw = settings.exportRaw().let { if (includePin) it else it - PIN_SETTING_KEYS }
        out.put("settings", encodeSettings(raw))
        out.toString(1)
    }

    private fun encrypt(plain: String, password: String, nowMs: Long): String {
        val salt = ByteArray(SALT_BYTES).also { java.security.SecureRandom().nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { java.security.SecureRandom().nextBytes(it) }
        val key = pbkdf2HmacSha256(password, salt, ITERATIONS, KEY_BYTES)
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec(key, "AES"), javax.crypto.spec.GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return JSONObject()
            .put("app", io.github.libretv.libretv.APP_NAME)
            .put("format", FORMAT)
            .put("createdAt", nowMs)
            .put("encrypted", true)
            .put("kdf", "PBKDF2-HMAC-SHA256")
            .put("iterations", ITERATIONS)
            .put("salt", base64Encode(salt))
            .put("iv", base64Encode(iv))
            .put("ciphertext", base64Encode(ciphertext))
            .toString(1)
    }

    private fun decrypt(root: JSONObject, password: String?): String {
        require(password != null && password.isNotEmpty()) { "This backup needs its password" }
        require(root.optString("kdf") == "PBKDF2-HMAC-SHA256") { "Unknown backup encryption" }
        val iterations = root.getInt("iterations")
        require(iterations in 1..MAX_ITERATIONS) { "Bad backup encryption parameters" }
        val salt = base64Decode(root.getString("salt"))
        val iv = base64Decode(root.getString("iv"))
        val key = pbkdf2HmacSha256(password, salt, iterations, KEY_BYTES)
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE, javax.crypto.spec.SecretKeySpec(key, "AES"), javax.crypto.spec.GCMParameterSpec(128, iv))
        return String(cipher.doFinal(base64Decode(root.getString("ciphertext"))), Charsets.UTF_8)
    }

    /**
     * Standard Base64 (with padding), written out: `java.util.Base64` and `java.time` arrived with
     * API 26 and LibreTV runs from API 24 (see NoJavaTimeTest), and `android.util.Base64` varies.
     */
    private fun base64Encode(data: ByteArray): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val out = StringBuilder((data.size + 2) / 3 * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else 0
            out.append(alphabet[b0 ushr 2])
            out.append(alphabet[(b0 shl 4 or (b1 ushr 4)) and 0x3F])
            out.append(if (i + 1 < data.size) alphabet[(b1 shl 2 or (b2 ushr 6)) and 0x3F] else '=')
            out.append(if (i + 2 < data.size) alphabet[b2 and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    private fun base64Decode(text: String): ByteArray {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val clean = text.filter { it != '=' }
        val out = ByteArray(clean.length * 6 / 8)
        var acc = 0
        var bits = 0
        var n = 0
        for (c in clean) {
            val v = alphabet.indexOf(c)
            require(v >= 0) { "Bad backup encoding" }
            acc = (acc shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out[n++] = (acc ushr bits).toByte()
            }
        }
        return out.copyOf(n)
    }

    /** PBKDF2-HMAC-SHA256 by hand on `Mac` (present since API 1), so no `SecretKeyFactory` availability question. */
    internal fun pbkdf2HmacSha256(password: String, salt: ByteArray, iterations: Int, keyBytes: Int): ByteArray {
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(javax.crypto.spec.SecretKeySpec(password.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val out = ByteArray(keyBytes)
        var block = 1
        var offset = 0
        while (offset < out.size) {
            var u = mac.doFinal(salt + byteArrayOf((block ushr 24).toByte(), (block ushr 16).toByte(), (block ushr 8).toByte(), block.toByte()))
            val t = u.copyOf()
            repeat(iterations - 1) {
                u = mac.doFinal(u)
                for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
            }
            val n = minOf(mac.macLength, out.size - offset)
            t.copyInto(out, offset, 0, n)
            offset += n
            block++
        }
        return out
    }

    private fun checkHeader(root: JSONObject) {
        require(root.optString("app") == io.github.libretv.libretv.APP_NAME) { "Not a ${io.github.libretv.libretv.APP_NAME} backup" }
        require(root.optInt("format") in 1..FORMAT) { "This backup was made by a newer ${io.github.libretv.libretv.APP_NAME}" }
    }

    private suspend fun importSettings(root: JSONObject) {
        settings.importRaw(decodeSettings(root.optJSONObject("settings") ?: JSONObject()))
    }

    /** Whether [json] is an encrypted backup (its password is needed to restore it). */
    fun isEncrypted(json: String): Boolean = runCatching { JSONObject(json).optBoolean("encrypted") }.getOrDefault(false)

    /**
     * Replaces everything with [json]. [reloadPlaylist] fetches a playlist's channels and guide again
     * (the real sync); the channel choices are applied once the channels are back. A playlist whose
     * reload fails is reported in the result (by name) and the rest still restore.
     */
    suspend fun restore(json: String, password: String? = null, reloadPlaylist: suspend (Long) -> Unit): RestoreResult {
        val outer = JSONObject(json)
        checkHeader(outer)
        val encrypted = outer.optBoolean("encrypted")
        val root = if (encrypted) JSONObject(decrypt(outer, password)) else outer
        checkHeader(root)
        val t = root.getJSONObject("tables")
        withContext(Dispatchers.IO) {
            val sql = db.openHelper.writableDatabase
            // One transaction for clearing and filling: if any row can't be written, nothing is lost.
            sql.beginTransaction()
            try {
                for (table in CLEAR_ORDER) sql.execSQL("DELETE FROM `$table`")
                // A restored playlist counts as not loaded until its reload finishes: a restore cut short
                // then loads it at the next start, instead of it looking loaded with no channels.
                for (table in tables) insertAll(sql, table, t.optJSONArray(table)) { if (table == "playlist") it.putNull("lastSyncAt") }
                insertAll(sql, "epg_source", t.optJSONArray("epg_source")) { it.put("activeGeneration", 0); it.putNull("lastSyncAt") }
                sql.setTransactionSuccessful()
            } finally {
                sql.endTransaction()
            }
        }
        importSettings(root)
        // A plain backup carries no PIN hash (new ones) or an old unsalted one (format 1): either way
        // the PIN does not come across — pinCleared tells the caller to say so. The lockout state is
        // dropped too: it was counted against the PIN that isn't coming across.
        val hadPin = settings.settings.first().let { it.pinHash != null || it.pinRecoveryHash != null }
        val pinCleared = if (!encrypted && hadPin) {
            settings.update {
                it.copy(pinHash = null, pinRecoveryHash = null, pinFailures = 0, pinBlockedUntilMs = 0L, pinBackoffLevel = 0)
            }
            true
        } else false

        val playlists = t.optJSONArray("playlist") ?: JSONArray()
        val names = HashMap<Long, String>()
        val playlistIds = (0 until playlists.length()).map {
            val p = playlists.getJSONObject(it)
            names[p.getLong("id")] = p.optString("name")
            p.getLong("id")
        }
        val failed = mutableListOf<String>()
        for (id in playlistIds) {
            runCatching { reloadPlaylist(id) }.onFailure { failed += names[id] ?: id.toString() }
        }
        applyChannelChoices(root)
        return RestoreResult(failedPlaylists = failed, pinCleared = pinCleared)
    }

    /** Hidden, sorted, renamed channels, their guide links and own numbers: once the channels are there. */
    private suspend fun applyChannelChoices(root: JSONObject) {
        val channels = root.optJSONArray("channels") ?: JSONArray()
        val oldAutoSource = HashMap<Long, Long>() // old guide source id -> its playlist
        root.optJSONArray("autoSources")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { oldAutoSource[it.getLong("id")] = it.getLong("playlistId") } }
        withContext(Dispatchers.IO) {
            val sql = db.openHelper.writableDatabase
            for (i in 0 until channels.length()) {
                val c = channels.getJSONObject(i)
                val override = c.optString("epgOverride").takeIf { !c.isNull("epgOverride") && it.isNotEmpty() }
                    ?.let { remapGuideRef(it, oldAutoSource) }
                sql.execSQL(
                    "UPDATE channel SET hidden = ?, customSort = ?, renamed = ?, " +
                        "name = CASE WHEN ? = 1 THEN ? ELSE name END, epgOverride = ?, " +
                        "epgRef = CASE WHEN ? = 'none' THEN NULL ELSE COALESCE(?, epgRef) END, " +
                        "ownNumber = ?, number = COALESCE(?, number) WHERE playlistId = ? AND stableKey = ?",
                    arrayOf<Any?>(
                        c.optInt("hidden"), if (c.isNull("customSort")) null else c.getInt("customSort"), c.optInt("renamed"),
                        c.optInt("renamed"), c.optString("name"), override, override, override,
                        c.optInt("ownNumber").takeIf { c.has("ownNumber") && !c.isNull("ownNumber") },
                        c.optInt("ownNumber").takeIf { c.has("ownNumber") && !c.isNull("ownNumber") },
                        c.getLong("playlistId"), c.getString("stableKey"),
                    ),
                )
            }
        }
    }


    /** "oldSourceId:xmltvId" pointing at a playlist's own guide → the same channel in that guide's new source. */
    private suspend fun remapGuideRef(ref: String, oldAutoSource: Map<Long, Long>): String {
        val sourceId = ref.substringBefore(':').toLongOrNull() ?: return ref
        val playlistId = oldAutoSource[sourceId] ?: return ref
        val newId = db.epg().autoSource(playlistId)?.id ?: return ref
        return "$newId:${ref.substringAfter(':')}"
    }


    companion object {
        /** A table's rows as JSON. */
        internal fun rows(cursor: Cursor): JSONArray = cursor.use { c ->
            val arr = JSONArray()
            while (c.moveToNext()) {
                val o = JSONObject()
                for (i in 0 until c.columnCount) {
                    val name = c.getColumnName(i)
                    when (c.getType(i)) {
                        Cursor.FIELD_TYPE_NULL -> o.put(name, JSONObject.NULL)
                        Cursor.FIELD_TYPE_INTEGER -> o.put(name, c.getLong(i))
                        Cursor.FIELD_TYPE_FLOAT -> o.put(name, c.getDouble(i))
                        Cursor.FIELD_TYPE_STRING -> o.put(name, c.getString(i))
                        else -> Unit // no blobs in these tables
                    }
                }
                arr.put(o)
            }
            arr
        }

        internal fun insertAll(sql: androidx.sqlite.db.SupportSQLiteDatabase, table: String, arr: JSONArray?, adjust: (ContentValues) -> Unit = {}) {
            if (arr == null) return
            // Columns this version has: a backup from a newer LibreTV may carry extra ones.
            val columns = sql.query("PRAGMA table_info(`$table`)").use { c -> buildSet { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name"))) } }
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val cv = ContentValues()
                for (k in o.keys()) {
                    if (k !in columns) continue
                    when (val v = o.get(k)) {
                        JSONObject.NULL -> cv.putNull(k)
                        is Int -> cv.put(k, v.toLong())
                        is Long -> cv.put(k, v)
                        is Double -> cv.put(k, v)
                        is Boolean -> cv.put(k, if (v) 1L else 0L)
                        else -> cv.put(k, v.toString())
                    }
                }
                adjust(cv)
                sql.insert(table, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE, cv)
            }
        }

        const val FORMAT = 2

        /** DataStore keys a plain backup never carries. */
        private val PIN_SETTING_KEYS = setOf("parental_pin_hash", "parental_recovery_hash")

        private const val SALT_BYTES = 16
        private const val IV_BYTES = 12
        private const val KEY_BYTES = 32

        /** PBKDF2 iterations: well above a guessing spree, light enough for a slow TV box. */
        private const val ITERATIONS = 210_000

        /** A hostile backup file can't ask for more work than this. */
        private const val MAX_ITERATIONS = 2_000_000

        /** Every table, children before parents, cleared before a restore. */
        private val CLEAR_ORDER = listOf(
            "title_pref", "vod_mark", "watch_progress",
            "kids_group", "profile", "custom_group_member", "custom_group", "group_pref", "history", "favorite",
            "programme", "epg_channel", "epg_source", "channel", "playlist",
        )

        /** Settings with their types, so numbers come back as the same kind (Int vs Long). */
        fun encodeSettings(values: Map<String, Any>): JSONObject {
            val o = JSONObject()
            for ((k, v) in values) {
                val (type, value) = when (v) {
                    is Boolean -> "b" to v
                    is Int -> "i" to v
                    is Long -> "l" to v
                    is Float -> "f" to v.toDouble()
                    is Double -> "d" to v
                    is String -> "s" to v
                    is Set<*> -> "ss" to JSONArray(v.map { it.toString() })
                    else -> continue
                }
                o.put(k, JSONObject().put("t", type).put("v", value))
            }
            return o
        }

        fun decodeSettings(o: JSONObject): Map<String, Any> = buildMap {
            for (k in o.keys()) {
                val e = o.getJSONObject(k)
                val value: Any = when (e.getString("t")) {
                    "b" -> e.getBoolean("v")
                    "i" -> e.getInt("v")
                    "l" -> e.getLong("v")
                    "f" -> e.getDouble("v").toFloat()
                    "d" -> e.getDouble("v")
                    "s" -> e.getString("v")
                    "ss" -> e.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                    else -> continue
                }
                put(k, value)
            }
        }
    }
}
