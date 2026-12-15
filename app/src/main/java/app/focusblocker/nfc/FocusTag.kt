package app.focusblocker.nfc

import android.content.Context
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import androidx.core.content.IntentCompat
import java.io.IOException

/**
 * What goes on a focus tag, and helpers to read one.
 *
 * Pairing writes a small link, focusblocker://tag, onto the sticker. When the phone touches a
 * sticker with that link, Android opens [TagActivity] even if the app is closed. The link alone
 * proves nothing: the app also checks the sticker's serial number against the paired list.
 */
object FocusTag {
    const val SCHEME = "focusblocker"
    const val HOST = "tag"

    /** NFC is on this phone and switched on. */
    fun nfcOn(context: Context): Boolean = NfcAdapter.getDefaultAdapter(context)?.isEnabled == true

    /** The phone has NFC at all. */
    fun hasNfc(context: Context): Boolean = NfcAdapter.getDefaultAdapter(context) != null

    /** The tag Android handed us with an NFC intent, if any. */
    fun tagFrom(intent: Intent): Tag? =
        IntentCompat.getParcelableExtra(intent, NfcAdapter.EXTRA_TAG, Tag::class.java)

    /** The tag's built-in serial number as hex, e.g. "04A1B2C3D4E580". */
    fun idOf(tag: Tag): String = tag.id.joinToString("") { "%02X".format(it) }

    private fun message(context: Context) = NdefMessage(
        arrayOf(
            NdefRecord.createUri("$SCHEME://$HOST"),
            // Makes sure this app, and no other, opens when the tag is tapped.
            NdefRecord.createApplicationRecord(context.packageName),
        )
    )

    /** Writes the focus link onto [tag]. Throws [TagWriteException] with a message for the user. */
    fun write(context: Context, tag: Tag) {
        val msg = message(context)
        try {
            val ndef = Ndef.get(tag)
            if (ndef != null) {
                ndef.connect()
                try {
                    if (!ndef.isWritable) throw TagWriteException("This tag is locked, so the app can't write to it. Try another sticker.")
                    if (ndef.maxSize < msg.byteArrayLength) throw TagWriteException("This tag is too small. Try another sticker.")
                    ndef.writeNdefMessage(msg)
                } finally {
                    runCatching { ndef.close() }
                }
                return
            }
            val formatable = NdefFormatable.get(tag)
                ?: throw TagWriteException("This kind of tag isn't supported. NTAG215 stickers work.")
            formatable.connect()
            try {
                formatable.format(msg)
            } finally {
                runCatching { formatable.close() }
            }
        } catch (e: TagWriteException) {
            throw e
        } catch (e: IOException) {
            throw TagWriteException("The tag moved away before it was written. Hold the phone still on it and try again.")
        } catch (e: Exception) {
            throw TagWriteException("Couldn't write to this tag. Hold the phone still on it and try again.")
        }
    }
}

class TagWriteException(message: String) : Exception(message)
