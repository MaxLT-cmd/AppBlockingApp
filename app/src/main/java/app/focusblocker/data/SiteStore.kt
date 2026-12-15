package app.focusblocker.data

import android.content.Context

/**
 * Websites the user has listed, each with a Good / N/A / Bad label. Sites that aren't listed
 * count as Good, like apps. Kept in the app's private settings on the phone.
 */
class SiteStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("sites", Context.MODE_PRIVATE)

    fun all(): Map<String, Label> = prefs.all.mapNotNull { (site, value) ->
        val label = (value as? String)?.let { v -> Label.entries.firstOrNull { it.name == v } }
        label?.let { site to it }
    }.toMap()

    fun set(site: String, label: Label) = prefs.edit().putString(site, label.name).apply()

    fun remove(site: String) = prefs.edit().remove(site).apply()
}

/** Turning what the user types, or what Chrome's address bar shows, into a site name. */
object Sites {
    /**
     * "https://www.Reddit.com/r/x" -> "reddit.com". Returns null if it doesn't look like a
     * website (no dot, spaces, odd characters).
     */
    fun normalize(input: String): String? {
        val host = hostOf(input) ?: return null
        if ('.' !in host || host.startsWith('.') || host.endsWith('.')) return null
        if (!host.all { it.isLetterOrDigit() || it == '.' || it == '-' }) return null
        return host
    }

    /**
     * The host in an address bar's text, without "www.". Chrome shows either "reddit.com/r/x"
     * or the full "https://www.reddit.com/r/x", depending on its settings.
     */
    fun hostOf(text: String): String? {
        var s = text.trim().lowercase()
        if (s.isEmpty() || ' ' in s) return null
        s = s.substringAfter("://")
        s = s.substringBefore('/').substringBefore('?').substringBefore('#')
        s = s.substringAfter('@').substringBefore(':')
        s = s.removePrefix("www.").trimEnd('.')
        return s.ifEmpty { null }
    }

    /**
     * The listed site that covers [host], if any: "reddit.com" covers "old.reddit.com" too.
     * When several match, the most specific one wins (so "m.example.com" can differ from
     * "example.com").
     */
    fun match(host: String, sites: Map<String, Label>): Pair<String, Label>? =
        sites.entries
            .filter { (site, _) -> host == site || host.endsWith(".$site") }
            .maxByOrNull { it.key.length }
            ?.let { it.key to it.value }
}
