package com.rhythm.app.nfc

import android.net.Uri
import android.nfc.FormatException
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import java.io.IOException

/**
 * Strict NFC tag URI contract & NDEF writer for Rhythm.
 *
 * Tag payload format: `rhythm://log/<uuid>`
 */
object NfcTags {
    const val SCHEME = "rhythm"
    const val HOST = "log"

    private val UUID_REGEX = Regex(
        "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
    )

    fun isValidUuid(value: String?): Boolean = value != null && UUID_REGEX.matches(value)

    fun uriFor(rhythmId: String): String {
        require(isValidUuid(rhythmId)) { "Rhythm id must be a valid UUID." }
        return "$SCHEME://$HOST/$rhythmId"
    }

    /**
     * Strictly parses `rhythm://log/<uuid>` from an Android [Uri].
     * Rejects mismatched scheme/host, extra path segments, query strings, fragments, or non-UUIDs.
     */
    fun parseRhythmId(uri: Uri?): String? {
        if (uri == null) return null
        if (!SCHEME.equals(uri.scheme, ignoreCase = true)) return null
        if (!HOST.equals(uri.host, ignoreCase = true)) return null
        if (uri.query != null || uri.fragment != null) return null
        val segments = uri.pathSegments
        if (segments == null || segments.size != 1) return null
        val candidate = segments[0]
        return candidate.takeIf { isValidUuid(it) }
    }

    /**
     * Pure-Kotlin string parser suitable for JVM unit tests without Robolectric.
     */
    fun parseRhythmId(rawUri: String?): String? {
        if (rawUri.isNullOrBlank()) return null
        val prefix = "$SCHEME://$HOST/"
        if (!rawUri.startsWith(prefix, ignoreCase = true)) return null
        val tail = rawUri.substring(prefix.length)
        if (tail.contains('/') || tail.contains('?') || tail.contains('#')) return null
        return tail.takeIf { isValidUuid(it) }
    }

    fun buildNdefMessage(rhythmId: String): NdefMessage {
        val uriRecord = NdefRecord.createUri(uriFor(rhythmId))
        return NdefMessage(arrayOf(uriRecord))
    }

    fun writeTag(tag: Tag, rhythmId: String): Result<Unit> {
        if (!isValidUuid(rhythmId)) {
            return Result.failure(IllegalArgumentException("Rhythm id must be a valid UUID."))
        }
        val message = buildNdefMessage(rhythmId)
        val byteSize = message.toByteArray().size

        val ndef = Ndef.get(tag)
        if (ndef != null) {
            return writeToNdef(ndef, message, byteSize)
        }

        val formatable = NdefFormatable.get(tag)
        if (formatable != null) {
            return formatAndWrite(formatable, message)
        }

        return Result.failure(
            UnsupportedOperationException("This NFC tag does not support NDEF."),
        )
    }

    private fun writeToNdef(ndef: Ndef, message: NdefMessage, byteSize: Int): Result<Unit> {
        return try {
            ndef.connect()
            if (!ndef.isWritable) {
                return Result.failure(IllegalStateException("This NFC tag is read-only."))
            }
            if (ndef.maxSize < byteSize) {
                return Result.failure(
                    IllegalStateException("NFC tag is too small ($byteSize bytes needed, ${ndef.maxSize} available)."),
                )
            }
            ndef.writeNdefMessage(message)
            Result.success(Unit)
        } catch (e: IOException) {
            Result.failure(e)
        } catch (e: FormatException) {
            Result.failure(e)
        } catch (e: SecurityException) {
            Result.failure(e)
        } finally {
            runCatching { ndef.close() }
        }
    }

    private fun formatAndWrite(formatable: NdefFormatable, message: NdefMessage): Result<Unit> {
        return try {
            formatable.connect()
            formatable.format(message)
            Result.success(Unit)
        } catch (e: IOException) {
            Result.failure(e)
        } catch (e: FormatException) {
            Result.failure(e)
        } catch (e: SecurityException) {
            Result.failure(e)
        } finally {
            runCatching { formatable.close() }
        }
    }
}
