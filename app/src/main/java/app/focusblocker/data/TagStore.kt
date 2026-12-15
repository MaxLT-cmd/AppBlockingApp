package app.focusblocker.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One NFC sticker paired with the app. [id] is the tag's built-in serial number, in hex. */
class PairedTag(val id: String, val name: String, val addedAt: Long)

/**
 * The NFC tags that may start and end focus sessions. Only a tag whose serial number is in
 * this list counts, so a copy of the link written on another tag does nothing.
 * Kept in the app's private settings on the phone.
 */
class TagStore private constructor(context: Context) {

    companion object {
        @Volatile private var instance: TagStore? = null

        fun get(context: Context): TagStore =
            instance ?: synchronized(this) {
                instance ?: TagStore(context.applicationContext).also { instance = it }
            }
    }

    private val prefs = context.getSharedPreferences("tags", Context.MODE_PRIVATE)

    fun all(): List<PairedTag> {
        val raw = prefs.getString("paired", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                PairedTag(o.getString("id"), o.optString("name", "Tag"), o.optLong("addedAt", 0L))
            }
        }.getOrDefault(emptyList())
    }

    fun find(id: String): PairedTag? = all().firstOrNull { it.id == id }

    /** Adds a tag, or renames it if it's already paired. */
    @Synchronized
    fun add(id: String, name: String, now: Long = System.currentTimeMillis()) {
        val list = all().filterNot { it.id == id } + PairedTag(id, name, find(id)?.addedAt ?: now)
        save(list)
    }

    @Synchronized
    fun remove(id: String) = save(all().filterNot { it.id == id })

    /** A name for the next tag: "Tag 1", "Tag 2"... */
    fun nextName(): String {
        val taken = all().map { it.name }.toSet()
        return generateSequence(1) { it + 1 }.map { "Tag $it" }.first { it !in taken }
    }

    private fun save(list: List<PairedTag>) {
        val array = JSONArray()
        list.sortedBy { it.addedAt }.forEach {
            array.put(JSONObject().put("id", it.id).put("name", it.name).put("addedAt", it.addedAt))
        }
        prefs.edit().putString("paired", array.toString()).apply()
    }
}
