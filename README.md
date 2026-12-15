# AppBlockingApp

An app to run and install on your phone and get time back.

Focus Blocker is a personal Android app that blocks distracting apps and websites, shows your screen time, and starts or ends focus sessions when you tap an NFC tag. It replaces StayFree with something that keeps everything on your phone.

**Privacy promise:** the app has no internet permission. Android itself blocks every network connection it might try to make, so your data cannot leave the phone. Every build on GitHub checks this automatically and fails if the permission ever appears.

## Status

| Stage | What it does | Status |
| --- | --- | --- |
| 1. Usage graphs | Screen time per app, a 7-day chart split into red (bad) and green (good) time, a card that turns red over your daily bad-app limit, and a Good/bad tab to label apps and categories | Built |
| 2. Blocking | A Focus tab to "block until" a time: Bad and N/A apps are blocked, Good apps stay open. Outside focus, Bad apps are blocked once you pass your daily limit. A red blocked screen covers the app. A session can't be stopped early: it runs to its end time. Screen-time history is also saved in the background, so it keeps growing without opening the app | Built, being tested |
| 3. Instagram Reels blocking | Blocks the Reels tab and reels opened full screen (from your feed, Explore, profiles or DMs), and keeps the rest of Instagram usable. On the Reels tab it taps Instagram's Home tab; on an open reel it presses Back; if you keep trying, it sends you to the home screen. A setting on the Focus tab picks when: Always, During focus, or Off (it can't be switched off during focus). Other feeds (e.g. YouTube Shorts) can follow | Built, being tested |
| 4. NFC focus sessions | Pair stickers in the Focus tab. Tapping a paired tag outside focus offers to start a session (block until a time, defaulting to the length of your last session, or 2 hours the first time). Tapping one during focus offers "End focus now", which is the only way to end early. Tags can't be paired or removed during focus | Built, being tested |
| 5. Strict mode | Blocks the app's own settings and Accessibility settings during a session. No emergency unlock: deleting the app is the only fail-safe | Not started |
| 6. Setup checklist | One screen showing which permissions are granted, with buttons to fix each | Not started |
| 7. Website blocking | Blocks chosen sites in Chrome | Not started |

Later ideas: schedules (e.g. weekdays 9 to 5), several NFC tags for different modes, uninstall protection, a home screen widget, exporting your data to a file.

The full plan is in the [planning doc](https://claude.ai/artifact/UZJ1mLwfLmr6phn5grNGuJ).

## How it works

| Feature | Android capability |
| --- | --- |
| Screen time | `UsageStatsManager` ("Usage access") |
| Spotting a blocked app, website or in-app screen (e.g. Reels) | `AccessibilityService`. For Reels it looks up a few Instagram view ids (names of screen parts, the same for every user); it never reads text |
| Block screen | Full-screen activity / "Display over other apps" |
| Staying alive in the background | Foreground service with a small notification |
| NFC tag tap | The app writes a `focusblocker://tag` link onto the sticker when pairing, so tapping it opens the app; the sticker's serial number must also match a paired tag |
| Storage | SQLite database in the app's private storage, excluded from backups |

Built with Kotlin and Jetpack Compose. Target phone: Pixel 6 on Android 16. Look: "A2" (light teal Material 3, red for bad time, green for good time), from the [design mockups](https://claude.ai/artifact/JGgesTtUNx6neqV2SdoDAC).

## Install on your phone (Windows)

You only do steps 1 to 3 once.

1. **Install Android Studio.** Download it from [developer.android.com/studio](https://developer.android.com/studio) and run the installer with the default options. It needs about 10 GB of disk space. On first launch, let the setup wizard download the Android SDK.
2. **Get the code.** In Android Studio choose **File > New > Project from Version Control**, sign in to GitHub, and pick `MaxLT-cmd/AppBlockingApp`. Wait for the bar at the bottom ("Gradle sync") to finish. The first sync can take 10 minutes.
3. **Prepare the phone.**
    1. On the Pixel open **Settings > About phone** and tap **Build number** 7 times until it says you are a developer.
    2. Go to **Settings > System > Developer options** and switch on **USB debugging**.
    3. Plug the phone into the computer with a USB cable. On the phone, tap **Allow** when asked to allow USB debugging from this computer.
4. **Install the app.** In Android Studio's toolbar, pick your Pixel in the device menu and press the green **Run** button (▶). The app opens on the phone.
5. **Grant Usage access.** The app shows a button that opens the setting. Find **Focus Blocker** and switch on **Permit usage access**, then go back.

To update the app later, pull the latest code (**Git > Pull**) and press **Run** again. Your saved data is kept, as long as you update rather than uninstall.

Notes:
- If Windows doesn't see the phone, install the [Google USB Driver](https://developer.android.com/studio/run/win-usb) from Android Studio's SDK Manager.
- Google Play Protect may warn about an unknown app the first time. Tap **Install anyway**.
- Blocking needs Accessibility switched on: the Focus tab has a button that opens the setting. If Focus Blocker is greyed out there, Android is treating it as an app from outside a store. Fix: **Settings > Apps > Focus Blocker > ⋮ menu > Allow restricted settings**, then try again.

### Alternative: install the APK that GitHub builds

Every push builds a test APK on GitHub (the **Actions** tab, then the latest run, then **focus-blocker-debug-apk** under Artifacts). Android Studio is still the recommended route, because an APK built on GitHub is signed with a different key, and switching between the two means uninstalling first, which wipes the app's data.

## Testing Reels blocking

After updating the app, open **Focus**, check the "Instagram Reels" card is there, and pick **Always**. If Android asks, switch Focus Blocker off and on again in Accessibility settings (the service now needs to see Instagram's screen layout).

1. **Reels tab:** open Instagram and tap the Reels tab. Within a second you should land back on the Home feed with a "Reels are blocked" message.
2. **Reel from the feed:** scroll the Home feed to a reel and tap it so it opens full screen. It should close straight away.
3. **Reel from Explore and from a profile:** open one from each. Both should close.
4. **Reel sent in a DM:** open one a friend sent you. It should close and leave you in the chat.
5. **Keep trying:** tap the Reels tab 3 times quickly. You should end up on the phone's home screen.
6. **Rest of Instagram:** check the Home feed, Stories, DMs, Search and your profile all work and nothing closes by itself.
7. **During focus:** pick **During focus**. Reels should open normally. Start a 30 min focus session (with Instagram marked Good, so the app itself stays open), and Reels should be blocked again. The **Off** option is greyed out until focus ends.
8. **Off:** after focus, pick **Off**. Reels should work.

## If Reels blocking stops working

Instagram updates sometimes rename the parts of the screen this checks. If Reels stop being blocked (or something else in Instagram keeps closing by itself):

1. On the Focus tab, open **Reels not blocked?** and tap **Capture**. Instagram opens.
2. Go to the screen that's wrong (e.g. the Reels tab) and stay on it for 3 seconds.
3. Come back to Focus Blocker and tap **Copy report**, then paste it in a message to Claude, saying which screen it was and what happened.

The report lists only Instagram's version and the names of its screen parts, never text, usernames or messages. The fix is usually a one-line change in `block/reels/InstagramIds.kt`.

## Project layout

```
app/src/main/AndroidManifest.xml         permissions (no INTERNET, on purpose)
app/src/main/java/app/focusblocker/
    MainActivity.kt                      app entry point
    data/UsageReader.kt                  reads screen time from Android
    data/UsageStore.kt                   saves daily totals on the phone
    data/UsageRepository.kt              combines the two
    data/FocusStore.kt                   focus sessions and attempt counts
    data/TagStore.kt                     paired NFC tags
    nfc/                                 pairing a tag, and what happens when one is tapped
    block/BlockPolicy.kt                 decides whether an app is blocked right now
    block/BlockerService.kt              Accessibility service that spots blocked apps
    block/BlockedActivity.kt             the red "blocked" screen
    block/reels/InstagramIds.kt          the Instagram screen names Reels blocking looks for (update here)
    block/reels/ReelsDetector.kt         decides from those whether Reels are showing
    block/reels/ReelsGuard.kt            acts on it: Home tab, Back, or home screen
    data/ReelsSettings.kt                the Always / During focus / Off setting
    work/UsageSaveWorker.kt              saves screen-time history in the background
    ui/                                  screens, chart and theme
.github/workflows/build.yml              builds the app and checks it stays offline
```

## Open questions

These shape stages 2 to 7. Answers can go straight into this list.

Decided (2026-12-11):
- **No emergency unlock** (2026-12-15): sessions run to their end time, or until the NFC tag ends them. Deleting the app is the fail-safe.
- **Focus session length:** time-based, "block until" a chosen time. The tag starts a session and can end it early.
- **What gets blocked:** Bad and N/A apps during focus. Every app starts as Good, so nothing is blocked by mistake.
- **In-app content:** block Instagram Reels first (Max's top priority), leaving the rest of Instagram usable. When it applies is a setting you choose: Always, Only during focus, or Off.
- **NFC tags:** Summerbrite NTAG215 round stickers (504 bytes, rewritable), already bought. Any number can be paired (e.g. home, work, one carried), and any paired tag starts or ends a session. The app writes the tag itself, so no other NFC app is needed.

Still open:


- [ ] **Daily limits:** stage 2 blocks Bad apps once all Bad apps together pass the daily limit (default 1h 30m). Do you also want limits for single apps, like StayFree's usage limits?
- [ ] **Websites:** which sites to block, and do you use any browser other than Chrome?
- [ ] **Editing rules mid-session:** should the block list be locked during a session? (Recommended: yes, or strict mode is easy to undo.)
- [ ] **Do Not Disturb:** should starting a focus session also silence notifications?
- [ ] **History:** keep screen-time history forever, or delete it after a set time (e.g. 1 year)?
