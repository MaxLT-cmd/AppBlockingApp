package app.focusblocker.data

/**
 * Strict mode: while a focus session runs, or once today's bad-app limit is used up,
 * settings in the app can only be made stricter. Anything that would let a blocked app
 * open again (marking it Good, raising the limit) waits until the lock lifts.
 *
 * There is no way round it from inside the app: focus ends at its end time or with a tap of
 * a paired tag, and the limit lock lifts at midnight.
 */
enum class StrictLock {
    /** No lock: every setting can change. */
    None,

    /** A focus session is running. */
    Focus,

    /** Today's bad-app limit is used up; lifts at midnight. */
    Limit;

    val locked: Boolean get() = this != None

    companion object {
        fun of(focusActive: Boolean, badTimeTodayMs: Long, badLimitMs: Long): StrictLock = when {
            focusActive -> Focus
            badTimeTodayMs >= badLimitMs -> Limit
            else -> None
        }
    }
}

/** How strict a label is: Good < N/A < Bad. */
val Label.strictness: Int
    get() = when (this) {
        Label.Good -> 0
        Label.NA -> 1
        Label.Bad -> 2
    }

/** True if a label may change from [from] to [to] under this lock. */
fun StrictLock.allowsLabel(from: Label, to: Label): Boolean = !locked || to.strictness >= from.strictness

/** True if the daily limit may change from [fromMs] to [toMs] under this lock. */
fun StrictLock.allowsLimit(fromMs: Long, toMs: Long): Boolean = !locked || toMs <= fromMs
