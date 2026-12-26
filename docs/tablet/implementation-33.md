# Tablet review implementation log

Baseline is touch-2504 (33.3.2). This tracks the whole review. A checked box means the specific behavior was exercised. Unchecked work includes features that exist but still require validation. Nothing in this log implies a published release.

## Implementation and verification scope

The initial checklist below records verification work, including physical and account tests. The dated baseline is the release reviewed. See the final implementation audit at the end for the code delivered, checks performed and scenarios skipped per request.

## Reliability and navigation

- [x] Guest profile hides password setup. Guest search hides subscription scope.
- [x] Distinguish intentional offline browsing and disconnected devices. Leave offline mode from an empty library.
- [ ] Account lock migration. Salted verifiers and stable owner selection implemented, with tests for display-name changes and different emails. Exercise legacy accounts, multiple channels, missing identifiers and credential changes. Keep expensive processing off the UI thread.
- [x] Shared library disclosure and optional per-profile libraries. See Download libraries for remaining account tests.
- [ ] Confirm one automatic update control stays synchronized. Verify current release notes, update history, size, last successful check, install action, stable and experimental channels.
- [ ] Validate search scope, order, query and scroll after process recreation. Test across the full app.
- [x] Unit tests for skipping filtered pages, repeated cursors, page budget and end of feed.
- [ ] Validate continuation against real filtered feeds including an empty first page.
- [ ] Exact section positions, subtle transitions, sidebar highlight, active expanded menu visibility.
- [ ] Persistent offline indicator, last refresh time, collapsible Home rows and undo hidden recommendations.
- [ ] Guest discovery with search, categories, trends, local history and sign-in.

## Profile, search and cards

- [ ] Larger avatar, account details and account cards, active profile indicators, separate preferences and removal, statistics and subscription shortcuts.
- [ ] Incognito session covering histories, progress, statistics, suggestions, downloads and profile changes.
- [x] Live search with keyboard dismissal, redundant suggestions removed, Shorts exclusion and results retained through rotation.
- [ ] Verify active chip visibility on resize, sort styling, clear filters and increased spacing. Add alternative suggestions and history management.
- [ ] Verify duration, upload date, unseen, downloaded, channel, movie, rating, HDR and 4K. Add language filter and progressive subscription history.
- [ ] Verify dimming, watched and queue indicators, ring, progress contrast, spacing, two or three lines, Play next and badge placement.
- [ ] Consistent overflow menus, muted long-press previews and adaptive compact, comfortable and large density across all grids.

## Playback and PiP

- [ ] Animated double-tap seeking, intervals, sensitivity, independent gesture switches, timeline previews, finish time and minimize button.
- [ ] Draggable recommendation panel, reliable scrolling and dismissal. Landscape split with recommendations, chapters, metadata and actions.
- [ ] Search transcript and seek, A–B repeat, chapter loops, normalization, channel quality and playback overrides, intro rules, timestamp sharing and bookmark export.
- [ ] Verify countdown pause, background and PiP continuation, buffering/loading states, double-tap expand, pinch, edge tuck, dialog avoidance and orientation-specific sizes.
- [ ] Dedicated audio-only mode and physical-device regression checks across transitions, rotation, lock and app switching.
- [x] Silent local clip fixtures exercised vertical Shorts navigation, horizontal dismissal, seeking, mute persistence and opening the speed slider. Verify audible behavior and speed changes separately.
- [ ] Adjacent preloading with data/battery policy, first-use hint, transitions, channel navigation, comments, end state, loop and global hiding.

## Downloads

- [x] Selection survives filtering. Confirmation includes hidden titles. Reopened manager retained the last search.
- [ ] Verify status, sort and position, bulk scope and Resume all with actual pending jobs.
- [ ] Drag queue ordering, quality presets, bandwidth limit, aggregate ETA, storage by channel, external destination.
- [ ] Watched cleanup delay, expiry warnings, automatic per-channel limits, multiple subtitle languages and offline playlists.

## Settings and design

- [x] Long choices open in searchable pages. Verified Boot to section filtering.
- [ ] Clarify descriptions, remove TV language, expandable advanced groups, bilingual synonyms, prominent recent changes, reset undo and restart warnings.
- [ ] Verify extended charging, window, storage, sorting and card preference export and restore. Complete portable coverage, precise summary, daily backup status and errors.
- [ ] Standardize radii, 8dp spacing, typography, icons, snackbars, confirmations, contrast, pressed states, chevrons, 48dp targets, motion preferences, TalkBack and Spanish.
- [x] True black, light and system themes. See Tablet themes for verified surfaces.
- [ ] Smart playlists, subscription folders, parental controls, history calendar, reminders, viewing dashboard, multi-device settings sync, keyboard shortcut reference and exportable diagnostics.

## Test environment

Android 15 disposable tablet. Local synthetic video fixtures only for playback. Confirm production sources contain no fixture code before packaging. The initial debug suite passed 44 tests, including six new pagination and account tests. Physical tablet and signed-in testing remain outstanding.

## Playback implementation and verification

- [x] Android 15 emulator with synthetic clips. Drag the split divider, rotate to a stacked layout, and press Back to restore full video. Verify A–B repetition using the clock in the clip.
- [x] Tuck the floating player against the edge and restore it. Minimize to audio only, expand and verify moving frames return. The fixture has silent audio.
- [x] Open gesture controls. Turn global Shorts hiding on and off, confirm menu changes and remain on Appearance after both rebuilds. Fixed stale section indices during recreation.
- [ ] Exercise each gesture and sensitivity setting, storyboard previews, estimated finish time, split-view tabs with long feeds, chapter loop, bookmark JSON export and timestamp sharing. These are implemented but need device coverage.
- [ ] Exercise Shorts first-use hint, comments, channel navigation, hiding in live feeds and network and power saving policies. Adjacent preparation currently requests playback information only.
- [ ] Exercise two-finger pinch and independent orientation sizes, audible continuity, decoder recovery, lock screen and system PiP on hardware.

Normal debug build passed after removing temporary fixture hooks. Both unit suites passed with 46 tests total, including the two new range tests. No release published.

## Download controls

- [x] On the Android 15 emulator, set the automatic download quality to 480p and media speed limit to 512 KiB/s. Both persisted after an APK update. Reset restored 720p and unlimited transfers. All three fixture files remained.
- [x] Storage by channel reported 4.72 MB for three files with unknown author. Check multiple named channels separately.
- [x] Two transfer pacing tests cover shared reservations, idle time, rate changes and disabling. Normal debug build passed, 48 tests passed in total.
- [ ] Verify actual throughput and reconnect behavior, RSS automatic quality and individual channel limits (1–10 newest uploads per check), preference backup round trip and Spanish rendering. Speed limit applies to media streams. Metadata, images and subtitles are excluded.

## Watched cleanup and queue estimates

- [x] Finished a 9-second synthetic clip, enabled one-day cleanup, verified its date, warning count and 48-hour filter. Confirmed Keep permanently on the filtered selection. The warning disappeared and the protected file stayed in Downloads. Reset cleanup to Never.
- [x] Added 3- and 14-day options. Only fully completed videos qualify for watched cleanup. Two unit tests cover deadline and warning boundaries, protection and disabled cleanup.
- [x] Tested aggregate time calculation with known and missing inputs. Debug build and 51 unit tests passed.
- [ ] Verify time estimates in a live serialized queue. Estimates exclude paused jobs, use the requested resolution and duration for queued sizes, and remain hidden without speed or size data. Verify multiple protected selections and actual delayed removal after restart.

## Offline playlists and queue order

- [x] Created a profile playlist from two synthetic downloads. Dragged the first entry below the second, saved, reinstalled the debug APK preserving data, opened Downloads and played the saved list. Verified the red clip advanced to the clock clip in the edited order.
- [ ] Verify append and duplicate suppression, partial availability, profile switching and removal. Downloads uses the existing local playlist store and always plays available files locally.
- [x] Tested persisted job ordering against duplicate, invalid, deleted, paused and failed jobs. Debug build and both suites passed with 52 tests.
- [ ] Verify drag ordering with actual queued WorkManager jobs across restarts, changing constraints and cancellation. The current transfer stays outside the editor.

## Offline subtitles

- [x] On the emulator, searched for Spanish and English in separate queries and verified the saved ES, EN preference. Switched a local synthetic video from Spanish to English and confirmed rendered WebVTT cues in both languages.
- [x] Tests cover device language fallback, preferred order, regional codes, duplicates, disabled downloads, unavailable languages and three-track limit. 55 tests passed. Debug build passed without instrumentation.
- [ ] Verify actual network delivery, TTML, legacy downloads, storage cleanup and backup round trip. Bundled WebVTT renderer shortens long cues. The initial single 104-second test caption was no longer visible after resuming playback. Three-second cues rendered correctly.

## Viewing statistics and calendar

- [x] Enabled tracking and separate calendar opt-in on the guest emulator. Played a complete 9-second offline clip. Profile dashboard reported 00:09 and one completion for the day, week and lifetime. Picking yesterday showed zero. Confirmed reset cleared both totals and calendar, then disabled both switches.
- [x] Unit coverage for separate daily consent, excluding private sessions, clearing counts, midnight, year boundary and the 23-hour daylight saving day. Debug build passed with 57 tests.
- [ ] Verify signed-in account separation, private playback transitions, password-protected settings and online playback. Calendar stores daily aggregates only. A browsable title-by-date history would need a separate data source.

## Shortcuts and diagnostics

- [x] Ctrl + / opened shortcut help from Home and offline playback. Ctrl + D opened Downloads. Ctrl + K paused the synthetic clock, Ctrl + L advanced it 10 seconds, and Ctrl + J returned to the paused frame. Unit test covers seeking bounds. 58 tests passed and debug build succeeded.
- [x] In English Settings, the unaccented Spanish query "diagnostico" found Export diagnostics. Previewed and saved the report via Android Documents to the emulator Downloads folder. Inspected JSON and verified its 13 fields matched preview, with no logs, URLs, accounts, identifiers or history.
- [ ] Verify remaining keyboard commands with hardware and test canceled exports, rotation during export and write errors. Bilingual aliases currently cover selected common controls.

## Home and connectivity

- [x] Local only appeared with intentional offline browsing. Disabling Wi-Fi and data on the emulator produced a persistent Offline label on Downloads, cleared after restoring network. The original default network callback missed changes on this emulator, so the active navigation page listens for system connectivity changes.
- [x] Synthetic Home feed verified the refresh timestamp remained unchanged across Profile and advanced on explicit refresh. Collapse persisted through Profile and refresh, See all worked while collapsed, and re-expansion kept the heading visible. Verified the download badge and menu are separated on portrait and regular cards.
- [x] Removed temporary sample feed hooks, built, ran 58 passing tests and installed the normal debug APK on the emulator. Empty guest Home had no fabricated refresh time.
- [ ] Verify on signed-in feeds with long titles and RTL, compact navigation and date changes. Test row state with remote feeds changing IDs and titles. Undo hidden recommendations and guest discovery shortcuts remain open.

## Local recommendations and guest discovery

- [x] Used the Home overflow menu in a synthetic feed, hid a video repeated in two rows, and restored it to both with Undo. This is profile-local. YouTube feedback remains a separate action. Temporary fixture code removed.
- [x] Guest Home now has discovery, category, Trending, local history and sign-in actions. The guest Trending endpoint returned an empty feed. Verified its fallback offered topic searches and manual retry, and Trending Sports loaded real results.
- [x] Enabled title recording independently from statistics, played a local clip, found its dated entry on guest Home, confirmed clearing it, then disabled recording. Tests cover no consent, restricted playback, deduplication and deletion. Normal debug APK built and 59 tests passed.
- [ ] Verify signed-in account changes, Continue Watching fallback and undo across pagination, calendar filtering of title history and retention at 200 items. Review interactions with other app history clearing commands and incognito.

## Incognito

- [x] Guest profile starts and ends an in-memory session. Verified search results with no old suggestions, previous recents restored on exit, and test query absent from app shared preferences. A second query survived rotation in the active session but was absent after emulator app force-stop and relaunch.
- [x] Synthetic downloaded video started at zero and preserved the original stored 28,839 ms position on exit. New downloads are gated, existing transfers continue. Verified private menu omitted Download.
- [x] Robolectric test checked suppression of recent queries, local title history and viewing totals, plus session shutdown on an account change event. 60 tests passed with normal debug build. Search uses the media library anonymous request path and bypasses its persistent tag wrapper.
- [ ] Verify on signed-in devices, including system restoration after memory pressure, queued playback leaving the session, automatic downloads, existing server-side activity and account transitions. This mode does not promise network anonymity or hide all activity from YouTube.

## Profile locks and account shortcuts

- [x] Password derivation moved to a worker. Tests verify legacy migration and duplicate-name protection, stale/canceled work, password changes via removal and creation, channel page IDs, guest and missing-ID fallback. Unlock state is tied to the selected owner.
- [x] Temporary synthetic profile on Android 15 showed only Unlock profile and Select account. Rejected incorrect input, accepted legacy password, relocked on relaunch and accepted the migrated password. Restored source, confirmed absence of fixture hooks, rebuilt and installed regular debug APK. 63 tests passed.
- [ ] Added email and Subscriptions to the unlocked signed-in Profile view. Real account transitions and missing/changed provider identifiers are unverified. When no stable ID is available the existing fallback uses the display name. Legacy migration can only enumerate profiles known on the device.
- User requested continuing development when testing is blocked. Keep those checks recorded as unverified.

## Profile, smart playlists, subscriptions and updates

- [ ] Active profile indicator and collapsed account removal group with named confirmations. Verify on a signed-in device.
- [ ] Smart playlists rebuild from the current profile’s local lists, deduplicate video IDs and group unwatched, in-progress and downloaded videos. Private mode offers only downloaded items. Missing watch metadata counts as unwatched.
- [ ] Subscriptions filter supports named folders per profile. Select channels from loaded videos. Previously selected channels remain editable when absent from the current page. IDs fall back to names when unavailable. Verify live paging and duplicate display names.
- [ ] Update settings display verified APK size for new downloads. Stable remains the default. Experimental uses releases/download/touch-preview/smarttube-touch.json. Switching sources clears pending UI state and starts a manual check. No preview release was published. Verify switching with actual signed builds.
- [x] Normal debug build succeeded. Existing tests passed (63), with no failures or skips. Git whitespace check passed with CRLF support. These checks do not exercise all the new UI flows.

## Download locations

- [x] New downloads use the app-specific volume selected under Settings → Downloads. Existing transfers retain their volume. Library, storage accounting and playback resolve files across mounted locations. Android removes app-specific files on uninstall.
- [x] Two Robolectric tests cover queued and legacy files, mixed-volume library results, unavailable volumes and rejection of unrelated directories. Android 15 emulator switched to shared storage and all three existing internal videos remained listed. Simplified labels after seeing the emulator report its primary volume as internal shared storage.
- [ ] Physical removable media, unmounting mid-transfer and real network downloads remain unverified. A disconnected volume must be reconnected to resume or remove its pending files.

## Video reminders

- [x] Android 15 emulator, temporary synthetic Home clips. Long press → Remind me later → In an hour. Dismissed permission request, opened reminder from guest Profile, removed it and verified empty state. Incognito hid both menu item and profile inbox.
- [x] Restored normal sources, confirmed no fixture references, rebuilt and installed standard debug APK on emulator. 66 tests passed including token replacement, removal and profile isolation. Git whitespace check passed.
- [ ] WorkManager timing is approximate. Test actual notification delivery, date picker, notification settings shortcut, signed-in accounts and offline playback from inbox. Notifications intentionally omit titles and launch SmartTube. Profile → Video reminders holds the details until removal.

## Channel playback

- [x] Android 15 emulator with temporary synthetic Home clips. Set 1.5× and 30 seconds from Up next → Channel playback settings. After process restart the silent clock showed 31.4 seconds and the player reported 1.5× shortly after loading. Fixed incomplete metadata clearing channel information.
- [x] Restored normal source, checked for fixture references, built and installed normal debug APK. Verified Settings → Playback shows normalization and saved channel rules. Reopened the rule and reset it. Confirmed empty list. 68 tests passed including intro eligibility, normalization precedence and reset.
- [ ] Verify actual adaptive quality selection, audible normalization, resume and explicit timestamp precedence on live provider data. Rules apply on the next streamed video and use channel IDs. The intro rule excludes Shorts, streams, explicit seeks and videos with less than 10 seconds remaining after the intro.

## Card density and hold previews

- [x] Large preset added alongside Compact, Standard and Comfortable. Kept numeric scales. All choices use the same apply path, reopening Appearance. Android 15 emulator confirmed Large rendered three complete columns in Downloads and Compact showed smaller cards. Home test rows also rendered three regular cards across at Large. Carousel layout now compares computed dimensions when the viewport width stays unchanged.
- [x] Optional muted hold preview uses provider rich thumbnails, with no second audio player. Verified on a temporary synthetic Home row using a local drawable. The overlay appeared during a held touch, disappeared on release and the overflow button opened its menu. Reset the preview switch, removed test hooks, installed regular debug build. 68 tests passed. Checked whitespace.
- [ ] Verify actual animated thumbnail URLs, live subscriptions, search results, extra-large text and the two new shortcuts in the quick menu. Cards without a preview URL keep long-press actions.

## Download libraries

- [x] Settings → Downloads explains the shared default and offers a personal library per profile. Existing downloads stay shared. Files can belong to multiple libraries with separate positions, completion and keep flags. Device storage limits, destination and scheduling rules stay shared. This is organizational separation, not encryption. A request to add the same ID can reveal that a local copy exists.
- [x] Android 15 emulator guest switched from three shared clips to an empty personal library. First test found a duplicate transfer after changing storage location. Fixed and retested using synthetic Home cards. Reused the original internal clip with external storage selected. Personal library showed one item. Shared library still showed three. Restored regular debug APK, verified Shared label and no fixture hooks.
- [x] 71 tests passed, including three new cases for cross-volume reuse, shared removal preserving a personal file and position, and hiding personal media. Whitespace check passed.
- [ ] Verify signed-in account changes, cancellation, concurrent transfers, live notifications, cleanup across profiles and removable media. Simultaneous requests for the same pending video from another library require retry after completion.

## Search history paging, title language and recreation

- [x] Android 15 emulator searched for landscape, selected English title language and Exclude Shorts, scrolled the horizontal row, backgrounded the app, killed its background process and reopened from Recents. Verified changed process ID and matching query, filter state and card offsets in the regular debug build. Fixed Leanback keeping an offscreen anchor attached and recentering rows. Saved search state is scoped to the current account and skipped for disabled history and incognito.
- [x] Subscription search delivers pages incrementally in batches of five with a Search older uploads action. Tests cover continuing after the first batch, retry after a failed page, repeated cursors, and cancellation. Normal build passed 74 tests. Temporary coordinate tracing removed, whitespace check passed.
- [ ] Title language uses Android 10+ text classification, excludes incognito and estimates title language rather than speech. Ambiguous or unsupported results are grouped under Undetermined. Verify multilingual feeds, signed-in subscription search, additional scopes, sorting and rows beyond the initial reloaded pages.

## Tablet themes

- [x] Appearance → Tablet theme offers Classic (existing color scheme), True black, Light and Follow system. Classic remains the default. System uses Light by day and True black at night. Playback controls retain a dark background. Added the mode to portable settings and appearance reset.
- [x] Android 15 emulator verified light Home, expanded navigation, profile, search with real results, downloads and its management filter, and Settings. Fixed low contrast section titles, menu icons, search text, row headers and filter. Switched True black and Follow system, changed Android night mode both ways and confirmed Appearance stayed open after adding a settings snapshot. Restored Android day mode and Classic on the emulator. Debug build and 74 tests passed, whitespace check clean.
- [ ] Verify remaining secondary dialogs, standalone activities, physical device, signed-in surfaces, large font and backup round-trip. Some secondary dialogs still use explicit dark styling.

## Viewing limits

Optional daily playback allowance and local quiet hours apply across profiles, including private and offline playback. Settings password protection is optional. Time accounting uses elapsed time, checks every five seconds and counts concurrent players once. Changing the device clock can change the active day. An abrupt exit can lose the last interval.

77 debug tests passed, including timer, midnight and pause coverage. On the Android 15 emulator quiet hours blocked regular videos and Shorts before leaving Home and stopped offline playback. A download played under the daily allowance. Physical PiP expiry and real account switching remain unverified.

## Settings sync

One-way sync uses a primary tablet's daily backup or exported JSON in a shared document provider. Each receiving profile can link a read-only source, preview changes, apply manually and disconnect. No automatic remote overwrite. Test with two real cloud-backed devices pending.

- [x] Android 15 emulator exported tablet JSON, linked the local document, imported, restarted the app and reopened the same source. The updated preview showed Classic, 82% card scale, newest first, es/en subtitles, switch values, scheduling, quality, transfer limits and cleanup impact. Cloud provider propagation is untested.

## Search, reset and accessibility

- [x] Recent searches now offer profile-scoped Clear all with confirmation. Emulator displayed the control and live search results. Empty multiword results suggest a shorter query. When every initial group is filtered out, search follows the first available cursor through up to five more pages. The continuation helper has automated coverage. A live filtered first-page match remains unverified.
- [x] Android 15 emulator displayed the five-second reset grace period and canceled it via Back. Undo postpones committing changes, so no recovery of deleted data is needed. Accessibility services disable the timer and require explicit confirmation.
- [x] Reduce motion controls section fades, refresh animation, gesture feedback, Shorts transition and floating player movement. Also respects Android animator disabling on API 26+. Included in transfer and appearance reset. Verify on hardware with TalkBack.
- [x] Final local pass compiled release Java, assembled the normal debug APK and passed 77 tests with zero skips. No fixture references or whitespace errors. No release published.

## Settings audit follow-up

- Settings exposes semantic page and section headings, single-choice roles and checked states, descriptive Back actions and grouped row labels. Search fields have 48dp minimum height. General, Appearance and Language include restart guidance in English and Spanish.
- The optional layout block adds both divider proportions, both mini-player scales, corner and Shorts mute preference. Documents without the block bypass layout restoration. Player reset clears layout preferences. Two Robolectric tests exercise export, validation, legacy scale fallback, independent orientation sizes, reset and preservation of unrelated keys.
- The receiving tablet requests persistent read access only on Link and import. The backup page listens for worker status changes and keeps the previous successful timestamp visible on failure.
- 79 unit tests passed, including both layout tests. Normal debug APK assembled and release Java compiled. Hardware TalkBack and cloud-backed cross-device propagation remain unchecked.

## Android 15 audit on a fresh emulator

- [x] Exported preferences with the layout block. Canceled the first link and verified the source was unlinked. Linked and imported on the next attempt. The app returned to Backup/Restore and showed the connected state. Daily backup wrote a local document and updated the timestamp on the open page.
- [x] About showed one automatic update selector. Disabled it, switched pages and confirmed Disabled persisted. Re-enabled Home banner mode. Checked stable version, last successful check, installed notes and update history. No newer APK was available for installation.
- [x] Expanded cached English and Spanish settings aliases. In English, “modo oscuro” returned Tablet theme, “bedtime” navigated to viewing limits and “nube” opened the sync row.
- [x] Portrait search with Upload date selected followed by Channels kept the category visible across rotation. Adjusted chip padding and checked 140% font scale. Videos excludes Shorts group members as well as individually tagged Shorts.
- [x] Real guest search for “android tablet” with a nonexistent channel originally produced a retry error after the filtered page budget. Replaced that outcome with the empty state for first-page searches only. Retested the same steps, accepted “android”, cleared the filter and saw results. Two new tests cover capped, repeated, matched and failed initial searches. 81 tests passed, debug APK assembled, release Java compiled, whitespace and fixture checks clean.

## Offline queue audit

- [x] An offline Android 15 emulator loaded three synthetic MP4s, two paused jobs, a waiting job and a failed job. A nonexistent filter showed the centered empty view. Resume all affected both hidden paused jobs. Clear filters restored the grid. Dragging the first waiting item to the bottom persisted across Pause all, Resume all and a process restart. The Waiting status was retained across closing and reopening the manager. Retry failed moved the hidden failed item to Waiting.
- [x] The new confirmation reported four affected downloads with three hidden when searching for Blue. Bulk commands recheck state at confirmation. Restored waiting jobs can be paused and reordered. Settings and the download manager now display free space from the chosen destination. No network media requests were needed.
- [x] The normal debug build, release Java compilation, 82 tests, whitespace check and temporary fixture scan passed. Shut down the disposable emulator while offline. Real network transfers and removable hardware remain unverified.

## Playback and cards audit

- Android 15 tablet emulator with a 105-second silent test clock. Right double tap showed the animated feedback and advanced ten seconds. Reduce motion replaced the animation with a static duration. The seek policy now returns no action at impossible boundaries, instead of treating a failed forward attempt as rewind. Unit tests cover boundaries and the central dead zone.
- Reproduced a frozen clock at the next keyframe after expanding the floating surface. An attempted forced seek stalled playback and was removed for playing video. Releasing the old surface prematurely also produced a decoder error. The final implementation retains the mini-player surface until the main surface is accepted and lets ExoPlayer switch outputs on Android 10+ touch devices. Its own device exclusions remain in effect. Older devices and TV retain the previous decoder reset policy.
- Verified moving frames on first expansion (6.7 to 9.0 seconds), after navigating to Settings and expanding again (22.5 to 24.9 seconds) and after audio-only playback (47.2 to 49.5 seconds). Decoder logs showed one H.264 allocation across the first two transitions. Paused expansion held at 36.9 seconds until Play. Android system PiP also showed advancing video. Profile dialogs left room for the mini-player in portrait and landscape. This does not verify audible continuity.
- Profile and Settings now expose row-level switches and semantic headings. On the emulator the Profile switch toggled on and off. The split divider offers accessibility adjustment in addition to drag. In the expanded sidebar Settings and History remained highlighted and visible in portrait and landscape.
- The quick menu checks Play next separately from Add to queue. Selecting Play next on the regular card also updated the same ID on the Shorts row. Narrow cards used symbols, full text remained available for accessibility and the overflow buttons stayed aligned. Queue tests cover duplicate additions, observer removal, current item preservation and capacity.
- Section filters and subscription folders share stable channel keys and disambiguate duplicate display names. Two unit tests cover name collisions, absent metadata and existing folder membership.

## Final implementation audit

| Review area | Implementation evidence | Verification |
| --- | --- | --- |
| Navigation and Home | BrowseActivity, BrowsePresenter, BrowseFragment, TouchPosition and TabletNavigationActivity handle active destinations, scroll restoration, cached rows, last load time, explicit refresh, offline state, collapse, hide and undo. ErrorDialogFragment supplies guest discovery and fallback actions. | Emulator checks in Home and connectivity, Local recommendations and guest discovery, and Playback and cards. |
| Profile and privacy | ProfilePage, AccountSettingsPresenter and ProfileLock handle identity, locked profiles, preferences and account actions. PrivateSession, PrivateSearch, LocalHistory and DownloadLibraries control local persistence, search and library scope. | Guest and simulated profile checks, account, lock, history and private session unit tests. |
| Updates | AppUpdatePresenter and SettingsPages separate a dismissed banner from a ready APK, expose manual install, size, channels, modes and status. TabletOptions provides notes and history. | Dismissal and build tests plus the stable About page audit. |
| Search and cards | SearchTagsFragment, SearchPresenter, PageContinuation, SubscriptionPages and SectionFilter handle scopes, filters, order, history, suggestions and paging. VideoCardPresenter, ComplexImageCardView and TabletCardLayout implement card density, previews, badges, queue and menu actions. | Real filtered guest search, rotation, process restart, local preview and queue tests. |
| Playback | TabletGestures, TouchControls, TabletPlaybackLayer, PlayerSidePanel, PlayerPanel, PlaybackActivity and PlaybackFragment provide gesture settings, previews, split browsing, countdown, transcript search, ranges, chapters, sharing and bookmarks. ChannelPlayback stores per-channel overrides. | Synthetic playback, range and channel tests documented above. |
| Mini-player and Shorts | FloatingVideo, PlaybackFragment, CustomOverridesRenderersFactory, VideoLoaderController and ShortsPolicy handle output switching, audio only, sizing, tuck, PiP, clip navigation, adjacent format preparation, policy, end states and auto-advance. | Silent fixture, navigation, focus and decoder checks. Adjacent preparation fetches playback information, not entire videos. |
| Downloads | DownloadLibrary, DownloadStorage, DownloadLibraries, OfflineVideos, DownloadWorker, ChannelDownloads, TransferPacer, OfflineCaptions and PlayerPanel provide filtering, bulk and queue operations, pacing, estimates, volume selection, retention, subtitles and offline playlists. | Simulated pending transfers, local media, cleanup and storage tests. |
| Settings and presentation | SettingsPages, TabletSettingsFragment, TabletDefaults, TabletTheme, TabletLayout, TabletOptions and TabletBackupWorker cover navigation, advanced settings, aliases, recent changes, reset grace period, themes, accessibility, transfer and daily status. | Settings, profile, search and document checks. English and Spanish tablet resources have matching keys and formatting arguments for all 600 translatable strings. |
| Additional tools | PlayerPanel smart playlists, SubscriptionFolders, ViewingLimits, ViewingDashboard, LocalHistory, VideoReminders, TabletKeys and TabletDiagnostics. Settings sync is one way through a user-selected shared document with explicit import confirmation. | Local and simulated tests above. No third-party cloud account or service was added. |

### Build and outstanding validation

Normal sources passed both debug unit tasks with **87 tests, zero failures, errors or skips**. Both stfdroid debug and release assembly passed including release vital lint. All eight local APKs passed ZIP integrity checks and their DEX payloads contained the updated player and settings code with no temporary test hooks found. Git whitespace check passed with CRLF support. The disposable emulator was shut down. No tablet deployment, version change, publication or GitHub push.

The user asked to skip blocked testing. Remaining checks include physical codecs, audible playback, true multitouch and TalkBack, signed-in accounts and subscriptions, delivery from real scheduling and download services, removable media, cloud-provider propagation and installation of a newer signed release. Component checks and emulator behavior do not establish end-to-end results for those cases.
