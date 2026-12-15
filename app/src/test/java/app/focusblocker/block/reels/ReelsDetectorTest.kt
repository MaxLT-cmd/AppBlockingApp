package app.focusblocker.block.reels

import org.junit.Assert.assertEquals
import org.junit.Test

class ReelsDetectorTest {

    private fun tabBar(selected: String?) =
        InstagramIds.tabs.map { SeenView(it, onScreen = true, selected = it == selected) }

    private val pager = SeenView("clips_viewer_view_pager", onScreen = true)
    private val controls = SeenView("clips_ufi_component", onScreen = true)

    @Test fun reelsTabSelected() =
        assertEquals(ReelsScreen.ReelsTab, ReelsDetector.classify(tabBar("clips_tab") + pager + controls))

    @Test fun reelsTabAfterColdStartWithNothingSelected() =
        assertEquals(ReelsScreen.ReelsTab, ReelsDetector.classify(tabBar(null) + pager))

    @Test fun homeFeedWithReelsPlayerKeptAliveBehind() =
        assertEquals(ReelsScreen.Other, ReelsDetector.classify(tabBar("feed_tab") + pager + controls))

    @Test fun homeFeedWithoutPager() =
        assertEquals(ReelsScreen.Other, ReelsDetector.classify(tabBar("feed_tab")))

    @Test fun reelOpenedFromFeed() =
        assertEquals(ReelsScreen.OpenReel, ReelsDetector.classify(listOf(pager, controls)))

    @Test fun reelOpenedFromFeedWithTabsHidden() {
        // Tab buttons still exist but are hidden behind the full-screen reel.
        val hiddenTabs = InstagramIds.tabs.map { SeenView(it, onScreen = false, selected = it == "feed_tab") }
        assertEquals(ReelsScreen.OpenReel, ReelsDetector.classify(hiddenTabs + pager + controls))
    }

    @Test fun pagerWithoutControlsIsNotAReel() =
        assertEquals(ReelsScreen.Other, ReelsDetector.classify(listOf(pager)))

    @Test fun dmChatWithLeftoverPagerIsNotAReel() =
        assertEquals(
            ReelsScreen.Other,
            ReelsDetector.classify(listOf(pager, controls, SeenView("direct_thread_header", onScreen = true))),
        )

    @Test fun reelSharedInDm() =
        assertEquals(
            ReelsScreen.OpenReel,
            ReelsDetector.classify(
                listOf(
                    pager, controls,
                    SeenView("direct_thread_header", onScreen = true),
                    SeenView("clips_sent_by", onScreen = true),
                ),
            ),
        )

    @Test fun offScreenPagerIsIgnored() =
        assertEquals(
            ReelsScreen.Other,
            ReelsDetector.classify(listOf(SeenView("clips_viewer_view_pager", onScreen = false), controls)),
        )
}
