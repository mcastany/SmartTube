# SmartTube Touch tablet audit

**Recommendation.** Keep the Home video cards, Downloads library, media services and TV controls. Give touch users a visible navigation path and a simpler player. The most urgent problem is that a working offline library looks unreachable after a network failure.

Tested the local tablet-touch working tree (32.99, stfdroidDebug, arm64, app.smarttube.fdroid) on Annex_Play_Tablet_API35, Android 15, 2560 × 1600 at 320 dpi. Landscape and portrait, gesture navigation, no account sign-in. Tests used ADB touch events, keyboard input, screenshots, Android connectivity state and source review. No physical tablet was changed. The recommendations below are proposed work.

## What happened on the emulator

| Journey | Evidence and result |
|---|---|
| First use | The initial destination was Music. The first card had a large white focus treatment. There was no visible menu button. An inset swipe opened the drawer, and scrolling to the top revealed Downloads. A swipe toward the edge closed it. Tapping the content behind it dismissed the drawer without playing that video. An extreme-edge swipe also revealed system bars. |
| Offline launch | With airplane mode on and no default network, a force-stop and launch displayed [a Java networking exception](cold.jpg). [Downloads was above the visible menu](coldmenu.jpg). It still worked via swipe, scroll, tap. This was an entry-point failure, not loss of saved media. |
| Empty library | [One tiny placeholder card](empty.jpg) gave no visible instructions. Its explanatory toast requires tapping the empty state. |
| Search and menu | [Tapping the field opened the keyboard](keyboard.jpg). Search returned results for Big Buck Bunny. [Holding the Blender result](long.jpg) exposed Download at the top. Tapping it dismissed the menu and briefly showed a toast. The result card supplied no continuing transfer feedback. |
| Online playback | Tapping the result played it. Tapping the picture exposed controls. The return arrow reached Home. In [portrait](controls.jpg) the time and playback statistics overlap action icons. [Landscape](widecontrols.jpg) has more room but still shows two dense icon rows, a separate toolbar and part of the results beneath. |
| Saved video | The test produced a roughly 29 MB MP4 and local thumbnail. With no network, [the saved card](real.jpg) displayed the original thumbnail, duration, title, Complete and channel. [Long press](realhold.jpg) exposed Details and Delete. Details showed the description, source and IDs. A long title scrolls horizontally when focused. |
| Offline playback | The film played without connectivity. [Scrubbing to 5:35](seek.jpg) worked. Returning to Downloads and [reopening at 0:01](reopen.jpg) lost the position. The local player has different controls and a persistent Downloads button. A separate generated clip continued through rotation. |
| Deletion | On the generated clip, Keep retained the file. A second attempt with Delete removed the card and restored the empty state. The Blender film was left on the emulator. |
| Remote | The [expandable D-pad](remote.jpg) works as a fallback but occupies content space and gives little indication of what the symbols do. |

### Two issues to fix first

![Cold launch with no network](cold.jpg)

Replace this screen with “You’re offline”, **Open Downloads** and **Retry**. When saved items exist, show them immediately and offer Retry without blocking browsing. On reconnect, keep the current selection. Never expose a stack trace in this surface.

![Portrait player with overlapping controls](controls.jpg)

Place Back and the title at the top, play/pause and skip in the center, then time, scrubber and a small set of primary actions at the bottom. Move the clock, technical stats and secondary actions into More. In portrait use the area below the picture for metadata and related videos. Provide an explicit fullscreen toggle.

## Implementation order and acceptance checks

### 1. Make navigation and playback usable without a remote

- **BrowseActivity, BrowseFragment, LeanbackActivity.** Add a persistent menu affordance and labeled Home, Search and Downloads destinations. Use a rail when the available width supports it and bottom navigation when compact. Highlight the active destination. Keep the existing drawer for secondary sections. Retain the requested direct Home action in the player, label it Home, and make system Back return to the originating list and scroll position. Back first dismisses keyboard, popup, drawer or playback controls. Move the virtual remote to an optional accessibility or input setting after verifying all touch paths.
- **SidebarTouch, BaseGridView, AppDialogActivity.** Scope interception to the drawer handle or a safe edge outside the system back region. The current 72 dp start zone and 42 dp threshold compete with horizontal video rows. Convert raw coordinates to window-local coordinates before comparing with view bounds in multi-window. Lock direction after touch slop, pass vertical scroll through, cancel the child once on takeover, and handle extra pointers, cancellation and RTL. Use the actual visible panel bounds for outside taps. Dismiss navigation after selection, but keep multi-select settings open while editing.
- **PlaybackActivity, PlaybackFragment.** Replace the fixed bottom 72 dp tap exclusion and recursive clickable-view scan with explicit control bounds and a gesture layer behind the controls. Single tap toggles chrome, double tap seeks with feedback, and drag previews time before committing. A tap on an action must never also toggle chrome. Respect system insets, subtitles, timeout while interacting, and TalkBack. Preserve D-pad and media key dispatch for TV and keyboard users.
- **Release check.** Reach every primary destination without a gesture. Run horizontal carousel, vertical scroll, edge swipe, outside tap, long press, single tap and double tap in both orientations. No accidental playback, overlapping text, double action or lost list position.

### 2. Protect the offline library and unify playback

- **OfflinePlayer.** Save position by video ID on pause, exit and periodically. Offer Resume and Start over, clear progress near completion, and display watch progress separately from download progress. Start with a shared controls component. Reuse the main playback engine for local files only after it can open a local URI without login, metadata refresh or network dependencies. Preserve the existing player as a fallback during migration.
- **OfflineVideos.** The current single-thread executor and in-memory jobs disappear on process death. Introduce a persisted queue with stable IDs, byte counts, selected tracks, retry state and cancellation. Schedule transfers using an Android background mechanism appropriate to the target SDK and user-initiated work. Resolve fresh stream URLs on retry. Resume only after validating range support and file identity. Otherwise restart transparently. Never persist signed URLs or account tokens. Recover interrupted entries and safely clean up orphaned temporary files.
- **Storage.** Keep app_offline MP4s, .thumb files and offline preferences. Index existing entries without moving or redownloading them. Preserve the application ID and signing key. Keep local-only files playable when metadata is missing. Preflight space for separate audio, video and merged output. Publish Complete only after validation and atomic promotion. Delete media, thumbnail, metadata and watch progress together. Expose storage used, file size, quality and free space. Make profile sharing explicit before enabling multi-user use.
- **DownloadCardPresenter, SettingsGridFragment, OfflineMetadata.** Keep the same thumbnail proportions, duration badge, title and channel as Home. Add a visible overflow action alongside long press. Show Queued, percentage or bytes received, Finalizing, Complete, Cancel and actionable failure states. Separate active and saved items, add sorting and an empty-state Browse button. Replace 500 ms polling with observable updates keyed by ID. Display date, source and chapters in a readable Details sheet, with raw identifiers under More. Use stable two-line titles without automatic scrolling. Keep unavailable fields optional.
- **Release check.** Upgrade over a populated library. Verify cold launch offline, playback after reboot, rotation, resume at 5:35 within a few seconds, interrupted transfer, duplicate requests, low space, expired URLs, confirmed cancellation, deletion and a missing thumbnail. Test progressive and separate-track downloads. Preserve an explicit unsupported state for live and unavailable formats.

### 3. Finish the tablet experience

- Make the whole card a single tap target. Replace TV focus zoom on touch with pressed feedback. Keep visible focus for hardware keyboard and remote. Use consistent overflow actions on search results, channels and downloads. Put destructive and account-changing actions away from frequently tapped controls.
- Provide a visible page heading, clear-search button, keyboard submit, persistent query on return and explanations for empty, offline or failed results. In settings, expose named switches and current values. Let nested panels return one level before closing. Avoid a full-width TV overlay for a short list.
- Size grids from window width and font scale. Aim for at least 48 dp touch targets with separation. Support cutouts, gesture bars, landscape, portrait, split screen and resizing without losing a selection. Label and order every actionable control for TalkBack. Announce state changes without reading every percentage point. Test large text, high contrast, RTL, reduced motion and keyboard-only operation.
- Keep tablet UI changes behind an input/layout choice. Retain TV behavior and test switching between touch, keyboard and remote without relaunching.

## Verification limits

One emulator and one public film establish a working path. They do not establish format coverage, reliable background downloading, account isolation, full-film completion, audible sync or multi-touch behavior. No signed-in changes, real-device tests, low-storage injection, interrupted active transfers, TalkBack, split-screen, RTL, TV or large-library performance tests were run. Those remain release gates. Networking and automatic rotation were restored.
