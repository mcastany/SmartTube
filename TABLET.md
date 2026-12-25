# SmartTube Touch

This local branch builds the stfdroid flavor as app.smarttube.fdroid. It can coexist with SmartTube Stable. Build with JDK 17 and the Android SDK configured in local.properties.

```sh
sh gradlew :smarttubetv:assembleStfdroidDebug
```

## SmartTube 33.3.0

- Long-press a saved video and choose Select downloads. Search or sort the library and confirm bulk deletion. Download next moves a queued item ahead of other waiting jobs.
- Settings → Downloads controls offline browsing, charging requirements and the daily start window. Offline browsing routes navigation to local media. It leaves background jobs and update checks enabled.
- Opt in from a channel video’s download dialog to check for new uploads roughly every six hours. Each check queues up to three recent releases at up to 720p. Rules follow the profile. Saved files are shared on the device.
- Search can filter recent subscriptions (up to five feed pages), local downloads and video types. Longest sorts each returned page. Local recent queries follow the profile and history preferences.
- Tap a Short to pause or resume, double-tap to like and swipe vertically to change clips. Playback settings control automatic Shorts advancement and the five-second countdown for regular videos.
- Privacy offers opt-in local viewing totals. Backup/restore can write portable tablet preferences daily to a file selected in Android. The file excludes credentials, viewing totals and history. Stopping backups keeps the file.

## SmartTube 33.0.0 tablet controls

- Guests can start on Home, search, explore or sign in. In compact Search, use the keyboard search action to submit the query.
- **Up next** opens the queue in the player and the floating window. Add recommendations, then drag or use the arrow buttons to reorder them. Swipe an entry away to remove it. Undo restores the latest removal. Save applies edits. Saved playlists include the playing video. Local playlists and hidden Continue watching items are separate for guests and each account, even when appearance settings are shared. They are stored on this installation. The local identifier uses the account ID, email and channel name. A renamed channel can appear as a new profile. Loading one replaces upcoming entries while preserving playback.
- **Chapters** appears in Up next when the video has chapter data. Speed and captions are in the player toolbar. The sleep timer is under More.
- Filter the videos loaded in Subscriptions or History by title, channel, watch status, live status or Shorts. Reset clears temporary filters. The Continue watching menu can resume, restart or hide a video. Restore hidden entries in Settings → Privacy.
- Background transfers use Android WorkManager. Allow notifications to pause or cancel from the notification. Android can delay jobs when connectivity, storage or power is constrained. A server that rejects resuming causes a fresh transfer.
- **Downloads → Manage** searches titles and channels and shows storage usage. Set a limit or change automatic cleanup under **Settings → Downloads**. Estimates vary by encoding. The library, offline playback positions and cleanup settings are shared across profiles. Keep permanently protects a file from automatic cleanup. Cleanup runs when Browse restores the library.
- Offline playback supports double-tap seeking, speed, system picture-in-picture on supported devices and one compatible VTT or TTML caption track when available. Caption selection prefers the device language.
- **Find settings** searches tablet controls and settings categories. Updates shows the installed version, latest successful check and pending or failed checks. A manual check requests a fresh GitHub manifest.

Search opens inside Browse. Switch sections and return to keep your query and results during the session. Back from Search restores the previous section and scroll position. Changing accounts clears Search.

Video grids and horizontal rows size cards to fit the available width after padding and gaps. Horizontal rows still scroll. On an Android 15 tablet emulator, sample Subscriptions cards fit in two columns in portrait and three to five columns across landscape layouts.

- Open **Settings → Appearance** to arrange loaded Home rows or choose an OLED color scheme. Download rules are in Downloads and update checks are in About. Drag rows or use the arrow buttons, then choose Save. Cancel leaves your previous order in place. New, unrecognized row titles follow the saved order.
- **Continue watching** shows up to 24 recent local videos from 10 seconds in to just under 95% complete. It uses saved playback positions. Live streams, Shorts, private playback and disabled history are excluded from new entries.
- Refreshing Home keeps a single Continue Watching row. Closing the profile menu preserves unchanged Continue Watching cards and their scroll position. Use the refresh button next to the Home title to reload. Home keeps cached content while offline. If Home cannot load, reconnect and tap **Retry**. There is no automatic Home retry loop.
- Minimize to browse during playback. Drag to a corner, pinch to resize, tap or double-tap to expand, or flick outward past a side edge to close. Previous, play/pause and next are along the bottom of the floating window.
- Downloads offer a maximum resolution of 360p, 480p, 720p or 1080p. Use the menu on a finite playlist to load its pages and confirm the queue. Live videos, unavailable formats and existing files may be skipped. Wi-Fi only applies to offline video downloads.
- Watched cleanup defaults to **Never**. After enabling it, completed offline videos are eligible for removal after 1, 7 or 30 days when Browse resumes. This affects the shared download library. Pausing an unfinished replay clears the completion date.
- Export and import use the Android document picker. The JSON file contains the color scheme, saved Home row order, Wi-Fi rule and retention period. It excludes accounts, watch history, app update sources and media files. Backup/Restore transfers portable settings, local playlists and bookmarks. It keeps passwords, login sessions, device links and update sources on the destination. Legacy XML-only backups cannot be restored. Keep older backup files private.
- Automatic update downloads still require Android installation approval. New release notes appear once after an upgrade.

### Tablet previews

[Empty Downloads](docs/tablet/32.99.6/stfempty.png) · [Offline Home](docs/tablet/32.99.6/stoffhome.png) · [Portrait drawer](docs/tablet/32.99.6/stmenuP.png) · [Landscape drawer](docs/tablet/32.99.6/stmenuL.png) · [Settings](docs/tablet/32.99.6/stfset.png)

## Watching and saving

- Use Menu, Home, Search, Subscriptions, Downloads, Settings and Profile in the bottom bar. Wide landscape windows move these shortcuts to a side rail. You can also swipe inward from the left edge to open navigation. Swipe toward the edge or tap outside to dismiss it.
- Tap a video to toggle playback controls. Home and Download sit at the top of the player. Use the remote icon for directional controls.
- Hold a video in Browse and choose Download to queue it without starting playback.
- When the tablet has no active network, the app opens Downloads. Tap a completed card to resume local playback. Tap the three dots or hold a card for Details, Delete or Cancel download. Choose Keep to dismiss the confirmation.
- Use the overflow button to pause, resume or retry. Reopening Browse restores the download queue. A partial transfer can continue when the server supplies a matching strong ETag and accepts a byte range. Otherwise the transfer restarts. Files are private to the app and shared across its profiles. Removing app data or uninstalling removes the files.
- The downloader supports direct MP4 or compatible separate AVC and MP4 audio streams. Live, upcoming and streaming-only videos may be unavailable. Percentages use known stream lengths. Unknown lengths show transferred megabytes.
- A saved card uses the original thumbnail when available, with a video frame as fallback. Available public metadata is saved separately from the MP4 at download time. Earlier downloads may have fewer fields.

## Tablet UI verification

Tested the ARM64 debug build on an Android 15 tablet emulator. The [original audit](docs/tablet/README.md) records the baseline before these changes.

- [Portrait Home](docs/tablet/home4.jpg) keeps the existing rows, search and account controls.
- [Portrait player](docs/tablet/play5.jpg) and [landscape player](docs/tablet/wide5.jpg) show the same stream across rotation. Check that the time labels stay clear of both action rows.
- [Downloads after offline startup](docs/tablet/offline5.jpg) still shows the local thumbnail and metadata. [Playback after relaunch](docs/tablet/offlineplay5.jpg) resumed at 5:45.
- Rotate Downloads from portrait to landscape and back. Check that a tap plays the card and the overflow button opens the action menu without starting playback.

## SmartTube 33.1.0

- Playlists → Local lists saved queues and bookmarks for the active account or guest. Choose a list to play, edit, rename or delete it. Offline playback skips videos without a downloaded file. A saved queue snapshot can be reopened here. Private playback does not create one.
- In the player, open More for a timestamp bookmark, touch lock or stop after this video. Back unlocks. Open Chapters to search and jump. Transcript search uses the preferred available WebVTT or TTML track and depends on caption availability.
- In History or Subscriptions choose Filter → Search more to keep loading pages. Cancel stops further pages. Filters last for the current browsing session.
- Downloads → Manage filters by status and offers pause all, retry failed and a view of watched, unprotected videos. Select a queued video to prioritize it. Notifications are optional.
- Settings → Appearance offers compact, standard and comfortable video cards. Search settings for storage, Wi-Fi, retention, speed or subtitles.
- Keyboard shortcuts use Ctrl with F for Search, H for Home, D for Downloads, comma for Settings and R to refresh Home. During playback Ctrl+J and Ctrl+L seek ten seconds and Ctrl+K pauses or resumes.

## Tablet navigation

- Settings displays categories and controls side by side in landscape when at least 720 dp of content width is available. In portrait or narrow windows, tap a category to enter its page and use Back to return. Find settings opens a matching control and highlights it. Remote control, key mapping and frame rate tools are in Advanced.
- Tap **See all** above a video row to browse its cards in a scrollable grid. Use Back to return to the row.
- Swipe up on a Short for the next clip or down for the previous one. **Settings → Playback → Auto-advance Shorts** is enabled by default. Turn it off to repeat the current Short. Open recommendations, player buttons and the seek bar keep their own touch controls.

## Current touch styling

The bottom bar uses icons in compact windows and adds labels when space permits. A tinted background marks the current destination, and the open drawer highlights the selected section. The header leaves space for the section name on narrow screens. Video cards use two levels of contrast for titles and metadata.

Emulator captures after the visual review include [landscape rows](docs/tablet/uifwide.jpg), [portrait rows](docs/tablet/uifport.jpg), [sidebar](docs/tablet/uimenu.jpg), [Downloads](docs/tablet/uifdl.jpg), [search](docs/tablet/uifsearch.jpg) and [player](docs/tablet/uifplayer.jpg).

## Tablet touch controls

- Scroll the drawer vertically and tap a section to navigate. When every entry fits, the list stays still. Search keeps the same rail or bottom bar. Home reuses its recommendations during the browsing session. Tap the refresh arrow beside Home to refresh the feed. Vertical swipes only scroll. Tap the overflow icon for video options or the channel metadata to open the channel when linked.
- Open Downloads from the rail or bottom bar and tap Manage beside the heading to open the storage summary and list. Sort by date, size or duration. Select completed items to remove several after confirmation.
- Double tap either side to seek ten seconds. Hold for temporary 2× playback. With controls hidden, slide vertically on the left to change brightness or on the right to adjust volume. Swipe up through the center to open chapters and recommendations, even when controls are hidden. Scroll back to the controls to resume auto-hide.
- Tap the center button to play or pause. Use the top bar to expand additional controls, lock rotation, or minimize the video. The down arrow in portrait opens chapters and suggestions below the video.

### Regression checks

1. Open the drawer and rotate between landscape and portrait. Check that Home is visible, Downloads appears only in the compact navigation, and a long swipe leaves the selection unchanged.
2. Scroll down a feed and across a row. Open a video and return. Check both row offsets and the title bar.
3. Pause playback, double tap the right side, and check the elapsed time. Open suggestions, rotate, and enter picture-in-picture. Check that playback remains accessible while browsing.
4. Pause a transfer and restart. Verify the paused card and resume it. Check the transfer validator tests in MediaTransferTest for full responses, partial responses and invalid ranges.

## Floating playback

Press Back, tap ▣ or swipe down through the middle third of a video with the controls hidden. The same online player stays active while you browse, open a channel or search. Drag the video to a corner, tap the center to expand, or use the pause and close controls. The left and right thirds retain the brightness and volume gestures.

Leaving for the Android home screen requests system PiP on supported devices with PiP permission. The offline file player is a separate activity.

[Landscape](docs/tablet/touch/miniReleasesmall.png) · [Portrait](docs/tablet/touch/rotateFinalsmall.png) · [Search](docs/tablet/touch/searchAgainsmall.png) · [Android PiP](docs/tablet/touch/nativeFinalsmall.png)

## SmartTube Touch releases

In Settings → About → GitHub Releases repository enter the public repository as owner/repository. The initial build can also set this with `-PtouchRepository=owner/repository`. An empty source skips automatic checks. Use About to check manually or change update notifications. On launch the existing updater checks the latest public release, downloads the matching APK and offers installation. Android may request permission to install from this source.

For the next build use a strictly increasing version code and keep the original signing key. The 32.99.1 local build uses code 2490 and the same local Android debug key as 32.99. Use `-PtouchLocalSigning=true` only for local builds that need compatibility with this key. For independent public distribution configure a dedicated release signing key before distributing the first build.

Example for the next local update, with apksigner from the Android SDK on PATH:

```sh
sh gradlew :smarttubetv:assembleStfdroidRelease -PtouchVersionCode=2491 -PtouchVersionName=32.99.2 -PtouchRepository=OWNER/REPO -PtouchLocalSigning=true
python3 tools/touch_release.py OWNER/REPO --change "Describe the update"
```

The script verifies signatures and prepares files locally. Attach the APKs and smarttube-touch.json from smarttubetv/build/touch-releases/touch-2491 to the same GitHub release with tag touch-2491. Mark that release as latest. Each manifest points to the exact tag so a later publication cannot change the APK for a previous manifest.

## Tablet regression checks

Use a disposable Android 15 tablet emulator in English with SmartTube installed. Dismiss Android’s first full-screen prompt before starting. The script uses adb -e and writes PNGs to the specified directory. Keep captures private if they contain personal information.

```sh
python3 tools/tablet_smoke.py compact --out /tmp/compact
python3 tools/tablet_smoke.py offline --out /tmp/offline
python3 tools/tablet_smoke.py profile --out /tmp/guest
```

Compact Search temporarily changes the emulator window and font scale. Offline starts from a connected guest without cached Home recommendations, enables airplane mode, restores connectivity and checks that Retry remains available. The guest profile check starts on Home with Find videos visible.

- For a populated Home, scroll horizontally to a known card. Run `python3 tools/tablet_smoke.py profile --anchor "Card title" --out /tmp/profile`. Use `--avatar` for the accessibility label of a signed-in profile. The check compares the card bounds before and after the dialog.
- For a feed that supplies a Continue watching shelf alongside an unfinished local video, use `python3 tools/tablet_smoke.py home --local "Local card" --feed "Feed-only card" --out /tmp/home`. Keep the row first and use a local title visible after refreshing. The local row takes precedence. The script counts visible row headers after three refreshes.
- Start a video with several recommendation rows in landscape. Wait for controls to hide. Run `python3 tools/tablet_smoke.py player --anchor title_text --timeout 10 --out /tmp/player` with the configured controls timeout in seconds. The check scrolls from the controls, taps a row title, swipes three more times and taps the gutter beside a card. It verifies the same card remains in position past the timeout.
- On a physical tablet, use a moving test clip. Minimize, browse, expand, lock and unlock. Check actual frame motion at each step. A moving time counter alone cannot detect a frozen surface.
