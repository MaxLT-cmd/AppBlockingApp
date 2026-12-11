package app.focusblocker.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

/** How an app's time is judged. N/A is neither good nor bad. */
enum class Label(val display: String) { Good("Good"), NA("N/A"), Bad("Bad") }

/**
 * App categories as Android reports them. Everything starts as Good, so nothing (including
 * important background apps) is ever blocked by mistake; the user marks what is Bad or N/A.
 */
enum class Category(val id: Int, val display: String, val default: Label) {
    Social(ApplicationInfo.CATEGORY_SOCIAL, "Social media", Label.Good),
    Video(ApplicationInfo.CATEGORY_VIDEO, "Video", Label.Good),
    News(ApplicationInfo.CATEGORY_NEWS, "News & books", Label.Good),
    Game(ApplicationInfo.CATEGORY_GAME, "Games", Label.Good),
    Audio(ApplicationInfo.CATEGORY_AUDIO, "Music & audio", Label.Good),
    Image(ApplicationInfo.CATEGORY_IMAGE, "Photos", Label.Good),
    Maps(ApplicationInfo.CATEGORY_MAPS, "Maps", Label.Good),
    Productivity(ApplicationInfo.CATEGORY_PRODUCTIVITY, "Productivity", Label.Good);

    companion object {
        fun of(id: Int): Category? = entries.firstOrNull { it.id == id }
    }
}

/**
 * Stores Good / N/A / Bad choices per category and per app (an app's own choice wins),
 * and the daily limit for bad apps. All on the phone.
 */
class LabelRepository(context: Context) {
    private val store = UsageStore.get(context)
    private val pm = context.applicationContext.packageManager
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var badLimitMs: Long
        get() = prefs.getLong("bad_limit_ms", 90 * 60_000L)
        set(value) = prefs.edit().putLong("bad_limit_ms", value).apply()

    fun categoryOf(pkg: String): Category? = try {
        Category.of(pm.getApplicationInfo(pkg, 0).category)
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    fun categoryLabels(): Map<Category, Label> {
        val saved = HashMap<Int, Label>()
        store.readableDatabase.rawQuery("SELECT category, label FROM category_label", null).use { c ->
            while (c.moveToNext()) saved[c.getInt(0)] = Label.valueOf(c.getString(1))
        }
        return Category.entries.associateWith { saved[it.id] ?: it.default }
    }

    fun appLabels(): Map<String, Label> {
        val result = HashMap<String, Label>()
        store.readableDatabase.rawQuery("SELECT pkg, label FROM app_label", null).use { c ->
            while (c.moveToNext()) result[c.getString(0)] = Label.valueOf(c.getString(1))
        }
        return result
    }

    fun setCategoryLabel(category: Category, label: Label) {
        store.writableDatabase.execSQL(
            "INSERT OR REPLACE INTO category_label (category, label) VALUES (?, ?)",
            arrayOf<Any>(category.id, label.name),
        )
    }

    /** Pass null to go back to following the app's category. */
    fun setAppLabel(pkg: String, label: Label?) {
        if (label == null) {
            store.writableDatabase.execSQL("DELETE FROM app_label WHERE pkg = ?", arrayOf<Any>(pkg))
        } else {
            store.writableDatabase.execSQL(
                "INSERT OR REPLACE INTO app_label (pkg, label) VALUES (?, ?)",
                arrayOf<Any>(pkg, label.name),
            )
        }
    }

    /** A snapshot that can label many apps quickly. */
    fun resolver(): LabelResolver = LabelResolver(appLabels(), categoryLabels(), ::categoryOf)
}

class LabelResolver(
    val appLabels: Map<String, Label>,
    val categoryLabels: Map<Category, Label>,
    private val categoryOf: (String) -> Category?,
) {
    private val cache = HashMap<String, Label>()

    fun labelOf(pkg: String): Label = cache.getOrPut(pkg) {
        appLabels[pkg] ?: categoryOf(pkg)?.let { categoryLabels[it] } ?: Label.Good
    }
}
