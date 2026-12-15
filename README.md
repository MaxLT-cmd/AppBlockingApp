# AppBlockingApp

An app to run and install on your phone and get time back.

Focus Blocker is a personal Android app that blocks distracting apps and websites, shows your screen time, and starts or ends focus sessions when you tap an NFC tag. It replaces StayFree with something that keeps everything on your phone.

**Privacy promise:** the app has no internet permission. Android itself blocks every network connection it might try to make, so your data cannot leave the phone. Every build on GitHub checks this automatically and fails if the permission ever appears.

## Status

| Stage | What it does | Status |
| --- | --- | --- |
| 1. Usage graphs | Screen time per app, a 7-day chart split into red (bad) and green (good) time, a card that turns red over your daily bad-app limit, and a Good/bad tab to label apps and categories | Built |
| 2. Blocking | A Focus tab to "block until" a time: Bad and N/A apps are blocked, Good apps stay open. Outside focus, Bad apps are blocked once you pass your daily limit. A red blocked screen covers the app. A session can't be stopped early: it runs to its end time. Screen-time history is also saved in the background, so it keeps growing without opening the app | Built, being tested |
| 3. NFC focus sessions | Pair stickers in the Focus tab. Tapping a paired tag outside focus offers to start a session (block until a time, defaulting to the length of your last session, or 2 hours the first time). Tapping one during focus offers "End focus now", which is the only way to end early. Tags can't be paired or removed during focus | Built, being tested |
| 4. Strict mode | During a focus session, and once today's bad-app limit is used up (until midnight), the Good/bad tab only lets you make things stricter: you can mark apps Bad or N/A and lower the limit, but not mark them Good or raise the limit. A running session can be made longer but not shorter. Switching Accessibility off is deliberately left possible. No emergency unlock: the session ends at its end time or with a tag | Built, being tested |
| 5. Setup checklist | A Setup tab that checks Usage access, Accessibility (the blocker), battery (unrestricted, so Android doesn't pause the app), NFC, and that at least one tag is paired. Anything off turns red with a button to fix it, the tab shows a red count, and the Usage tab shows a warning strip | Built, being tested |
| 6. Website blocking | List sites in the Good/bad tab (Bad by default). They follow the app rules: Bad and N/A sites are blocked during focus, Bad sites once the daily limit is used up, and strict mode applies (you can add sites or make them stricter, not remove them). The Accessibility service reads Chrome's address bar to spot them. No emergency unlock | Built, being tested |

Later ideas: schedules (e.g. weekdays 9 to 5), several NFC tags for different modes, uninstall protection, a home screen widget, exporting your data to a file.

The full plan is in the [planning doc](https://claude.ai/artifact/UZJ1mLwfLmr6phn5grNGuJ).

## How it works

| Feature | Android capability |
| --- | --- |
| Screen time | `UsageStatsManager` ("Usage access") |
| Spotting a blocked app or website | `AccessibilityService` (for websites it reads only Chrome's address bar) |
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

## Install from GitHub (no computer needed for updates)

Every merge to `main` builds a signed APK and publishes it as a **GitHub Release**. You download it on the phone and tap it to install. Updates install over the top and keep your data.

### One-time: make the signing key (on the Windows PC)

Android only lets an update install over the top if it is signed with the same key every time. This key lives only on your PC and in your repo's private GitHub secrets, never in the code.

1. **Create the key in Android Studio.** Open the project, then **Build > Generate Signed App Bundle or APK...**, pick **APK**, **Next**, then **Create new...** under "Key store path". Fill in:
    - **Key store path:** click the folder icon, pick your **Documents** folder, and name the file `focusblocker-release.jks`.
    - **Password** and **Confirm:** a new password. Write it down or save it in a password manager.
    - **Alias:** `focusblocker`
    - **Key password:** the same password as above.
    - **First and Last Name:** anything, for example your first name. Leave the rest empty.
    
    Click **OK**. The file is now in Documents. Click **Cancel** to close the rest of the wizard; you don't need to build anything.
2. **Copy the key as text.** Open **PowerShell** (Start menu, type PowerShell) and paste this line, then press Enter. It copies the key to the clipboard as text:
    ```powershell
    [Convert]::ToBase64String([IO.File]::ReadAllBytes([Environment]::GetFolderPath("MyDocuments") + "\focusblocker-release.jks")) | Set-Clipboard
    ```
3. **Add two secrets on GitHub.** In a browser go to the repo, then **Settings > Secrets and variables > Actions > New repository secret**:
    - Name `SIGNING_KEYSTORE_BASE64`, value: paste (Ctrl+V). **Add secret**.
    - **New repository secret** again. Name `SIGNING_STORE_PASSWORD`, value: the password from step 1. **Add secret**.
4. **Back up the key.** Keep `focusblocker-release.jks` and its password somewhere safe (a USB stick, cloud drive or password manager). If it's lost, a new key works, but the phone would need one uninstall, which wipes the app's history.
5. **Make the first release.** On GitHub open **Actions > Release > Run workflow** (branch `main`) and press the green button. After about 5 minutes a release appears. From then on, every merge to `main` makes a new one by itself.

### One-time: switch the phone to the GitHub version

The version Android Studio installed is signed with a different key, so it has to go once. **This deletes the app's saved history and settings** (Good/bad choices, paired tags, websites).

1. If a focus session is running, end it first with a tag (or wait for it to end).
2. **Uninstall the old app:** long-press Focus Blocker, **App info > Uninstall**.
3. **Download:** on the phone, open Chrome, go to `github.com/MaxLT-cmd/AppBlockingApp/releases/latest` and sign in to GitHub if asked (the repo is private). Under **Assets**, tap `FocusBlocker-<version>.apk`.
4. **Install:** tap the download when it finishes (or open it from **Files > Downloads**). The first time, Android asks to allow Chrome to install unknown apps: tap **Settings**, switch on **Allow from this source**, and go back. Tap **Install**. If Google Play Protect warns about an unknown app, tap **More details > Install anyway**.
5. **Allow restricted settings** before switching on Accessibility (Android blocks it for apps from outside a store): **Settings > Apps > Focus Blocker > ⋮ menu (top right) > Allow restricted settings**, and confirm with your PIN or fingerprint.
6. Open Focus Blocker and work through the **Setup** tab: Usage access, Accessibility, battery, NFC and pairing a tag again.

### Updating later

1. When a new version is merged, open `github.com/MaxLT-cmd/AppBlockingApp/releases/latest` in Chrome on the phone.
2. Tap the APK under **Assets**, then open it and tap **Update**. Don't uninstall first: updating over the top keeps your data.

Notes:
- After switching, don't press **Run** in Android Studio for this phone any more. That installs the differently signed debug version, which can't install over the top and would ask you to uninstall.
- After an update, glance at the **Setup** tab to check everything is still green.
- Every push also builds a test debug APK (**Actions** tab, **Build** run, **focus-blocker-debug-apk**). That one is for checking builds, not for installing.

## Testing strict mode

1. **During focus:** mark one app (say YouTube) Bad, then start a 15 min session. Open **Good/bad**: a red "Strict mode until ..." card is at the top. YouTube's **Good** button is greyed out and tapping it shows a "Strict mode" message; **N/A** is greyed too. Mark another app Bad: that works, and it's blocked straight away.
2. **Categories and Reset:** during focus, try setting a category from Bad to Good: it's refused. An app you marked Bad whose category is Good shows "Own choice" without **Reset**.
3. **Limit:** during focus, tap the daily limit. Only the same or lower times can be picked.
4. **Focus tab:** shows a "Strict mode is on" card.
5. **Ending:** tap a paired tag and choose **End focus now** (or wait for the end time). The Good/bad tab unlocks within about 15 seconds.
6. **Limit lock:** set the limit to 15 min and use a Bad app until it's blocked. Open **Good/bad**: it says "Strict mode until midnight" and the same rules apply. Next day it unlocks.

## Testing the setup checklist

1. Open the app. A fourth tab, **Setup**, is at the bottom right. If anything is off, it has a red number and the **Usage** tab shows a red "settings need fixing" strip at the top. Tap **Fix** on the strip: it opens Setup.
2. **Accessibility:** switch Focus Blocker off in **Settings > Accessibility**, come back. The Accessibility line turns red. Tap **Open Accessibility**, switch it back on, come back: it turns green within a moment.
3. **Battery:** if the Battery line is red, tap **Allow background use** and choose **Allow**. It turns green. (To test again: **Settings > Apps > Focus Blocker > App battery usage**, pick **Optimised**.)
4. **NFC:** pull down the quick settings and switch NFC off while the Setup tab is open. The NFC line turns red within about 2 seconds. **Turn on NFC** opens the NFC setting.
5. **Paired tag:** with no tags paired, **Pair a tag** jumps to the Focus tab, where tags are paired.
6. When everything is green, the red number and the warning strip disappear.

## Testing website blocking

After updating, if sites aren't blocked, switch **Focus Blocker** off and on again in **Settings > Accessibility**: the service now needs to read Chrome's address bar, and Android may ask you to allow that.

1. **Add a site:** in **Good/bad**, scroll to **Websites in Chrome**, tap **Add a website**, type `reddit.com` and keep it **Bad**. Try `https://www.YouTube.com/watch?v=x` too: it's saved as `youtube.com`.
2. **Focus:** start a 15 min session, open Chrome and go to reddit.com. Chrome goes back a page and the red screen says "reddit.com is blocked". `old.reddit.com` is blocked too. Another site, such as wikipedia.org, opens normally.
3. **N/A:** mark a second site N/A. It's blocked during focus and open outside it.
4. **Typing isn't judged:** during focus, type `reddit.com` in Chrome's address bar without pressing Enter. Nothing happens until the page loads.
5. **Strict mode:** during focus, the remove button (✕) and **Good** are greyed out for listed sites and show the "Strict mode" message. Adding a new site works and it's blocked straight away.
6. **Daily limit:** end focus (tag or end time), set the limit to 15 min and use a Bad app until the limit is used up. Bad sites are now blocked in Chrome, N/A sites aren't. Next day they open again.
7. **Ending:** when focus ends, the blocked screen turns green and offers to open Chrome.

Known gaps: only Chrome is checked (other browsers can be marked Bad as apps). Time on a site isn't counted on its own: it counts as Chrome time.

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
    data/SiteStore.kt                    listed websites and how a site name is read from an address
    nfc/                                 pairing a tag, and what happens when one is tapped
    block/BlockPolicy.kt                 decides whether an app is blocked right now
    block/BlockerService.kt              Accessibility service that spots blocked apps
    block/BlockedActivity.kt             the red "blocked" screen
    work/UsageSaveWorker.kt              saves screen-time history in the background
    setup/SetupChecks.kt                 the setup checklist's checks, and the settings that fix them
    ui/                                  screens, chart and theme
.github/workflows/build.yml              builds the app and checks it stays offline
```

## Open questions

These shape stages 2 to 6. Answers can go straight into this list.

Decided (2026-12-11):
- **No emergency unlock** (2026-12-15): sessions run to their end time, or until the NFC tag ends them. Deleting the app is the fail-safe.
- **Focus session length:** time-based, "block until" a chosen time. The tag starts a session and can end it early.
- **What gets blocked:** Bad and N/A apps during focus. Every app starts as Good, so nothing is blocked by mistake.
- **NFC tags:** Summerbrite NTAG215 round stickers (504 bytes, rewritable), already bought. Any number can be paired (e.g. home, work, one carried), and any paired tag starts or ends a session. The app writes the tag itself, so no other NFC app is needed.

Still open:


- [ ] **Daily limits:** stage 2 blocks Bad apps once all Bad apps together pass the daily limit (default 1h 30m). Do you also want limits for single apps, like StayFree's usage limits?
- [ ] **Websites:** do you use any browser other than Chrome? Only Chrome is checked for now.
- [ ] **Editing rules mid-session:** should the block list be locked during a session? (Recommended: yes, or strict mode is easy to undo.)
- [ ] **Do Not Disturb:** should starting a focus session also silence notifications?
- [ ] **History:** keep screen-time history forever, or delete it after a set time (e.g. 1 year)?
