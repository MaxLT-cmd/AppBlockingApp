package app.focusblocker.block.reels

/**
 * Every Instagram screen name the Reels blocker relies on. **When an Instagram update breaks
 * Reels blocking, this is the only file that should need to change.**
 *
 * The names are Android "view ids" inside the Instagram app, written without the
 * `com.instagram.android:id/` prefix. They're the same for every user and never contain
 * anything personal. To find new ones, use "Capture Instagram screen" on the Focus tab and
 * read the report it copies (see the README, "If Reels blocking stops working").
 *
 * Last checked against Instagram 451 (October 2026).
 */
object InstagramIds {
    const val PACKAGE = "com.instagram.android"

    /** Bottom tab buttons. A tab bar on screen means a top-level page, not a full-screen viewer. */
    const val HOME_TAB = "feed_tab"
    const val REELS_TAB = "clips_tab"
    val tabs = listOf(HOME_TAB, REELS_TAB, "direct_tab", "search_tab", "profile_tab")

    /**
     * The vertical, swipeable reel player. Instagram keeps the Reels tab's player alive (and
     * reported as on screen) behind other pages, so on its own it doesn't prove Reels are showing.
     */
    val reelPager = listOf("clips_viewer_view_pager", "clips_view_pager")

    /** Buttons and labels drawn over a playing reel. At least one must be on screen with the player. */
    val reelControls = listOf(
        "clips_ufi_component",
        "clips_author_username",
        "clips_caption_component",
        "clips_captions_component",
        "clips_video_container",
        "clips_viewer_action_bar",
    )

    /** Only on screen when a reel someone sent you in a DM is open. */
    val sharedReel = listOf(
        "clips_sent_by",
        "reel_viewer_message_composer",
        "reply_bar_container_scroll_view",
        "sender_username_or_fullname",
    )

    /** A DM chat or the inbox. A reel player "behind" these isn't really showing. */
    val directMessages = listOf(
        "direct_thread_header",
        "row_thread_composer_edittext",
        "message_composer_reply_bar_container",
        "row_thread_composer_container",
        "direct_thread_toolbar",
        "thread_message_list",
        "direct_inbox_recycler_view",
    )

    /** Every name the detector looks up. */
    val all: List<String> = (tabs + reelPager + reelControls + sharedReel + directMessages).distinct()

    fun fullId(name: String) = "$PACKAGE:id/$name"
}
