package app.focusblocker.block.reels

/** One Instagram view the detector found: its id (as in [InstagramIds]) and two flags. */
data class SeenView(val id: String, val onScreen: Boolean, val selected: Boolean = false)

/** What part of Instagram is showing, as far as Reels blocking cares. */
enum class ReelsScreen {
    /** The Reels tab (bottom bar, Reels selected). */
    ReelsTab,

    /** A reel opened full screen from the feed, Explore, a profile or a DM. */
    OpenReel,

    /** Anything else: feed, stories, DMs, profiles, search, posts. Left alone. */
    Other,
}

/**
 * Decides from the views on screen whether Instagram is showing Reels. Pure logic with no
 * Android calls, so it can be unit tested (see ReelsDetectorTest).
 */
object ReelsDetector {

    fun classify(views: List<SeenView>): ReelsScreen {
        fun anyOnScreen(ids: List<String>) = views.any { it.onScreen && it.id in ids }

        val tabs = views.filter { it.id in InstagramIds.tabs }
        val tabBarOnScreen = tabs.any { it.onScreen }
        // Prefer a selected tab that's on screen; otherwise any tab Instagram still marks selected.
        val selectedTab = (tabs.firstOrNull { it.onScreen && it.selected } ?: tabs.firstOrNull { it.selected })?.id
        val pager = anyOnScreen(InstagramIds.reelPager)
        val controls = anyOnScreen(InstagramIds.reelControls)

        if (tabBarOnScreen) {
            // Right after Instagram starts, no tab reports itself selected yet. Pages of tabs that
            // aren't showing are hidden, so a reel player on screen then means the Reels tab.
            return when {
                selectedTab == InstagramIds.REELS_TAB -> ReelsScreen.ReelsTab
                selectedTab == null && pager -> ReelsScreen.ReelsTab
                else -> ReelsScreen.Other
            }
        }

        // No tab bar: a full-screen page. It's a reel if the player and its controls are showing.
        if (!pager || !controls) return ReelsScreen.Other
        // A shared reel opened from a DM: the chat may still count as on screen behind it.
        if (anyOnScreen(InstagramIds.sharedReel)) return ReelsScreen.OpenReel
        // In a DM chat, a reel player left over behind it isn't really showing.
        if (anyOnScreen(InstagramIds.directMessages)) return ReelsScreen.Other
        return ReelsScreen.OpenReel
    }
}
