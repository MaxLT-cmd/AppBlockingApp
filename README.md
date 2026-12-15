# AppBlockingApp

An app to run and install on your phone and get time back.

Focus Blocker is a personal Android app that blocks distracting apps and websites, shows your screen time, and starts or ends focus sessions when you tap an NFC tag. It replaces StayFree with something that keeps everything on your phone.

**Privacy promise:** the app has no internet permission. Android itself blocks every network connection it might try to make, so your data cannot leave the phone. Every build on GitHub checks this automatically and fails if the permission ever appears.

## Status

| Stage | What it does | Status |
| --- | --- | --- |
| 1. Usage graphs | Screen time per app, a 7-day chart split into red (bad) and green (good) time, a card that turns red over your daily bad-app limit, and a Good/bad tab to label apps and categories | Built |
| 2. Blocking | A Focus tab to "block until" a time: Bad and N/A apps are blocked, Good apps stay open. Outside focus, Bad apps are blocked once you pass your daily limit. A red blocked screen covers the app. Emergency unlock: wait 15 minutes, then focus ends and the limit is off for the rest of the day. Screen-time history is also saved in the background, so it keeps growing without opening the app | Built, being tested |
| 3. In-app content blocking | Blocks Instagram Reels but keeps the rest of Instagram usable: the Accessibility service spots the Reels screen and sends you back. A setting picks when: Always, Only during focus, or Off. Other feeds (e.g. YouTube Shorts) can follow. Instagram updates may occasionally break detection | Not started, top priority after stage 2 |
| 4. NFC focus sessions | Tap the tag, pick "block until" a time, and the session runs until then; only another tap of the tag ends it early | Not started |
| 5. Strict mode | Blocks the app's own settings and Accessibility settings during a session; 15-minute emergency unlock if the tag is lost | Not started |
| 6. Setup checklist | One screen showing which permissions are granted, with buttons to fix each | Not started |
| 7. Website blocking | Blocks chosen sites in Chrome | Not started |

Later ideas: schedules (e.g. weekdays 9 to 5), several NFC tags for different modes, uninstall protection, a home screen widget, exporting your data to a file.

The full plan is in the [planning doc](https://claude.ai/artifact/UZJ1mLwfLmr6phn5grNGuJ).

## How it works

| Feature | Android capability |
| --- | --- |
| Screen time | `UsageStatsManager` ("Usage access") |
| Spotting a blocked app, website or in-app screen (e.g. Reels) | `AccessibilityService` |
| Block screen | Full-screen activity / "Display over other apps" |
| Staying alive in the background | Foreground service with a small notification |
| NFC tag tap | NFC intent filter reading a `focus://` link on the tag |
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

## Project layout

```
app/src/main/AndroidManifest.xml         permissions (no INTERNET, on purpose)
app/src/main/java/app/focusblocker/
    MainActivity.kt                      app entry point
    data/UsageReader.kt                  reads screen time from Android
    data/UsageStore.kt                   saves daily totals on the phone
    data/UsageRepository.kt              combines the two
    data/FocusStore.kt                   focus sessions, emergency unlock, attempt counts
    block/BlockPolicy.kt                 decides whether an app is blocked right now
    block/BlockerService.kt              Accessibility service that spots blocked apps
    block/BlockedActivity.kt             the red "blocked" screen
    work/UsageSaveWorker.kt              saves screen-time history in the background
    ui/                                  screens, chart and theme
.github/workflows/build.yml              builds the app and checks it stays offline
```

## Open questions

These shape stages 2 to 7. Answers can go straight into this list.

Decided (2026-12-11):
- **Focus session length:** time-based, "block until" a chosen time. The tag starts a session and can end it early.
- **What gets blocked:** Bad and N/A apps during focus. Every app starts as Good, so nothing is blocked by mistake.
- **In-app content:** block Instagram Reels first (Max's top priority), leaving the rest of Instagram usable. When it applies is a setting you choose: Always, Only during focus, or Off.
- **NFC tags:** Summerbrite NTAG215 round stickers (504 bytes, rewritable), already bought.

Still open:


- [ ] **Daily limits:** stage 2 blocks Bad apps once all Bad apps together pass the daily limit (default 1h 30m). Do you also want limits for single apps, like StayFree's usage limits?
- [ ] **Websites:** which sites to block, and do you use any browser other than Chrome?
- [ ] **Editing rules mid-session:** should the block list be locked during a session? (Recommended: yes, or strict mode is easy to undo.)
- [ ] **Emergency unlock:** stage 2 allows it any number of times, each with a 15-minute wait. Keep that, or only once a day?
- [ ] **Do Not Disturb:** should starting a focus session also silence notifications?
- [ ] **Tag placement:** one tag (e.g. on your desk, away from where you sit), or more than one? (Max has a 30-pack of NTAG215 stickers.)
- [ ] **History:** keep screen-time history forever, or delete it after a set time (e.g. 1 year)?
