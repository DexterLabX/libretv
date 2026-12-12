package io.github.libretv.libretv.data

import io.github.libretv.libretv.data.db.ChannelEntity
import java.security.MessageDigest

/** Parental control: a 4-digit PIN that locks chosen channels, groups and the settings. */
object Parental {
    const val PIN_LENGTH = 4

    private const val SALT_BYTES = 16
    private const val VERSION = "v2"

    /**
     * What is stored instead of the PIN itself: `v2:<salt-hex>:<hash-hex>` — a fresh random salt per
     * secret (PIN and recovery word each get their own), and SHA-256(salt ‖ secret) as the hash.
     */
    fun hash(pin: String): String = hashSecret(pin, "pin:")

    fun matches(settings: AppSettings, pin: String): Boolean = verify(settings.pinHash, pin, "pin:")

    /** The recovery word as stored; case and spaces around it don't matter. */
    fun recoveryHash(word: String): String = hashSecret(word.trim().lowercase(), "recovery:")

    /** "Forgot PIN?": the word set in Settings → Parental control. */
    fun recovers(settings: AppSettings, word: String): Boolean =
        word.isNotBlank() && verify(settings.pinRecoveryHash, word.trim().lowercase(), "recovery:")

    /**
     * A pre-salt stored value (`<reason>:<hex>` from an older install) that still matches [secret]:
     * the `v2:` value to save in its place, so the accepted-once secret is re-stored salted. Null when
     * the stored value is already `v2:`, absent, or doesn't match.
     */
    fun migratedPinHash(settings: AppSettings, pin: String): String? =
        if (isLegacy(settings.pinHash) && matches(settings, pin)) hash(pin) else null

    fun migratedRecoveryHash(settings: AppSettings, word: String): String? =
        if (isLegacy(settings.pinRecoveryHash) && recovers(settings, word)) recoveryHash(word) else null

    private fun isLegacy(stored: String?): Boolean = stored != null && !stored.startsWith("$VERSION:")

    private fun hashSecret(secret: String, prefix: String): String {
        val salt = ByteArray(SALT_BYTES).also { java.security.SecureRandom().nextBytes(it) }
        return "$VERSION:${salt.toHex()}:${digest(prefix, salt, secret).toHex()}"
    }

    private fun verify(stored: String?, secret: String, prefix: String): Boolean {
        if (stored == null) return false
        val parts = stored.split(":")
        val expected: ByteArray = if (parts.size == 3 && parts[0] == VERSION) {
            val salt = parts[1].decodeHex() ?: return false
            digest(prefix, salt, secret)
        } else {
            // An older install's unsalted hash: SHA-256("<prefix-with-word-for-pin/recovery><secret>").
            // The legacy strings were "libretv-pin:<pin>" and "libretv-recovery:<word>".
            val legacyPrefix = if (prefix == "pin:") "libretv-pin:" else "libretv-recovery:"
            MessageDigest.getInstance("SHA-256").digest((legacyPrefix + secret).toByteArray())
        }
        val actual = (if (parts.size == 3 && parts[0] == VERSION) parts[2] else stored).decodeHex() ?: return false
        return MessageDigest.isEqual(expected, actual)
    }

    private fun digest(prefix: String, salt: ByteArray, secret: String): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(prefix.toByteArray())
        md.update(salt)
        md.update(secret.toByteArray())
        return md.digest()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }

    private fun String.decodeHex(): ByteArray? {
        if (length % 2 != 0) return null
        return ByteArray(length / 2) { i ->
            val hi = Character.digit(this[2 * i], 16); val lo = Character.digit(this[2 * i + 1], 16)
            if (hi < 0 || lo < 0) return null
            (hi shl 4 or lo).toByte()
        }
    }

    fun channelKey(channel: ChannelEntity) = "${channel.playlistId}:${channel.stableKey}"
    fun groupKey(playlistId: Long, group: String) = "$playlistId|$group"

    /** The channel, or its group, is locked (and a PIN is set). */
    fun locked(settings: AppSettings, channel: ChannelEntity): Boolean {
        if (settings.pinHash == null) return false
        return channelKey(channel) in settings.lockedChannels ||
            (channel.groupName != null && groupKey(channel.playlistId, channel.groupName) in settings.lockedGroups)
    }
}

/**
 * Wrong-PIN lockout state, persisted in the settings so closing LibreTV doesn't reset it.
 * After [MAX_TRIES] wrong PINs in a row the PIN pad waits; each new run of wrong PINs doubles the
 * wait ([PAUSE_MS], then 2×, 4×…) up to [MAX_PAUSE_MS]. A right PIN resets failures and the level.
 */
data class PinLockout(
    val failures: Int = 0,
    val blockedUntilMs: Long = 0L,
    val level: Int = 0,
) {
    /** How long the pad still has to wait at [nowMs]; 0 = it takes digits. */
    fun waitMs(nowMs: Long): Long = (blockedUntilMs - nowMs).coerceAtLeast(0)

    fun onResult(ok: Boolean, nowMs: Long): PinLockout = when {
        ok -> PinLockout()
        failures + 1 >= MAX_TRIES -> copy(
            failures = 0,
            blockedUntilMs = nowMs + pauseMs(level),
            level = level + 1,
        )
        else -> copy(failures = failures + 1)
    }

    companion object {
        const val MAX_TRIES = 5
        const val PAUSE_MS = 60_000L
        const val MAX_PAUSE_MS = 900_000L

        fun pauseMs(level: Int): Long =
            if (level >= 4) MAX_PAUSE_MS else minOf(PAUSE_MS shl level, MAX_PAUSE_MS)
    }
}
