# SmartTube tablet review · 32.99.8

**Start with the overlapping Search field, the guest landing page and the player.** Then invest in background downloads and a visible playback queue. Existing actions already support many of these journeys. The largest gaps appear when people switch screens, change window size or leave the app.

## Evidence and limits

Reviewed the local tablet-touch build based on 14bd30f, including the pending player scrolling and floating-video changes. Those player changes are absent from the published 32.99.8 APK. Tested as a guest on an Android 15 emulator at 2560 × 1600 and a simulated 1040 × 1800 portrait window, with system font scales 1.0 and 1.4. Used touch, rotation, airplane mode, the accessibility hierarchy, earlier playback tests in this session and source inspection. Screenshots are reduced for comparison.

Signed-in feeds, real account switching, long background transfers, TalkBack speech, physical tablet video decoders and manufacturer-specific power management need separate verification. The compact test used a resized display. Actual Android split-screen remains a separate test. Estimates are relative to this project. Small means a contained change, medium spans multiple screens or states, and large involves playback, storage or lifecycle work.

## 1 · Confirmed friction

| Priority and effort | Evidence | Proposed change and acceptance check |
|---|---|---|
| First · small | [Compact Search](search.png) and [larger text](large.png) show the settings and submit buttons over the query “android tablet”. [Full portrait](results.png) fits. | Reserve separate space for the text and actions in lb_search_bar.xml. Collapse secondary actions into More at narrow widths. Type, edit and clear a long query with the keyboard open. The caret and last character must stay visible. |
| First · medium | First launch opened Music. [Guest Home](home.png) and [Subscriptions](subs.png) both used a sad cloud and the same sign-in copy. BrowsePresenter overrides the startup section for a guest without history. | Honor an explicit start preference. Otherwise start online guests on Home with Search, Explore and optional Sign in. Give Subscriptions its own explanation. Reserve connection artwork for network errors. Keep the offline startup shortcut. |
| First · small | [Find videos](empty.png) from Downloads opens a large blank Search page when there is no history. The field needs another tap. | Focus the editor and open the keyboard on this explicit action. Offer recent searches only when permitted, plus a short prompt for a new user. Preserve the existing query when returning via the rail. |
| First · medium | [Player](player.png) stacks a persistent toolbar above the scrolling rows. The title, transport, metadata and recommendations compete for space. [Portrait](portrait.png) benefits from the separate video area. | Keep play, seek, captions, speed and minimize easy to reach. Move infrequent actions into a labeled More sheet. Offer a visible Chapters / Up next entry when available. Ensure scrolling never adjusts volume or minimizes the player. |
| First · small | [Card menu](menu.png) offers “Add/Remove from playlist” and “Subscribe/Unsubscribe from the channel” even in a guest session. The accessibility tree repeats “Context menu” for every card. | Show the action that applies, explain sign-in when required, and name each overflow control “More options for [title]”. Verify with TalkBack, a keyboard and touch. |
| Next · medium | [Settings](settings.png) hides tablet preferences in a small header action beside a grid of TV features. [Tablet options](options.png) opens another list. TabletOptions.order moves each tapped item to the top and reopens the dialog. | Make Tablet a first-class settings destination. Group Playback, Downloads, Appearance and Updates. Add settings search. Replace reverse-order tapping with drag handles, accessible Move up/down, Save and Reset. Cancel must leave the saved order intact. |
| Next · small | The update URL served 32.99.7 immediately after publishing 32.99.8. It now matches the signed build’s prepared manifest for code 2497. AppUpdatePresenter uses the same latest URL for forced and automatic checks. | Show installed version, last successful check and pending download status. On a manual check, request a fresh manifest. Surface a retryable failure separately from “Up to date”. Retain package and signing checks. |

## 2 · Missing features and improvements to existing ones

| Order | Opportunity | What exists and what to add | Acceptance check |
|---|---|---|---|
| 1 · large | Reliable downloads while away | OfflineVideos runs a single in-process queue, saves pending jobs and restores them on Browse. Sorting, multi-delete, Wi-Fi rules and playlist downloads already exist. Add Android-managed background transfers with notification controls, a queue count on Downloads, per-card progress and a distinct “Waiting for Wi-Fi” state. | Lock the screen, disconnect Wi-Fi, restart the process and reconnect. A paused item stays paused. No duplicate files or silent loss. Explain when a server requires restarting a partial transfer. |
| 2 · medium | Up next panel | Play next and playback queue operations exist in VideoMenuPresenter. Make them visible from the player and [mini-player](mini.png). Show what plays next, drag to reorder, remove with Undo and save a queue as a playlist where supported. | Queue three items, move the third to second, minimize, search and expand. The next item and ordering agree everywhere. |
| 3 · medium | Faster Subscriptions and History | Existing settings can hide watched videos and Shorts. Expose temporary All, Unwatched, Live and Shorts filters above Subscriptions, with channel selection and search within the current section. | Switching a temporary filter leaves global settings intact. Returning from a video restores the filter and scroll position. Show a clear way to reset an empty result. |
| 4 · medium | Continue Watching controls | BrowsePresenter builds a local row from 10 seconds through less than 95% watched and falls back to a matching feed shelf. Matching relies on a localized title and English/Spanish names. | Offer Resume, Start over and Hide from this row without deleting history. Prefer a stable shelf identifier when available. Test mixed languages, repeated refresh, account changes and completed videos. |
| 5 · large | Consistent offline playback | OfflinePlayer uses VideoView with its own progress store and MediaController. Online playback uses ExoPlayer. Provide the same seek gestures, speed, progress and mini-player where supported. Offer offline captions when available. | A saved video starts offline, resumes at the expected point, survives rotation and reports completion. Keep shared-device progress and private playback policies explicit. |
| 6 · medium | Shared tablet controls | Downloads and watched cleanup affect a shared library. Tablet export includes theme, Wi-Fi, retention and Home order. The scope differs from full backup. | Label device-wide options and profile-specific options. Preview affected files before enabling cleanup, allow Keep permanently and explain what an export includes before writing or importing it. |
| 7 · small | Localization and readability | OfflinePlayer, OfflineVideos and tablet settings still contain hardcoded English strings. Compact navigation relies on symbols, and mini-player actions sit on top of changing video. | Move user-facing strings into resources, test English and Spanish with long titles and larger fonts, add tooltips to ambiguous controls and check contrast over bright frames. |

## 3 · Keep these behaviors

- [Offline Home](offline.png) waits for Retry. [Empty Downloads](downloads.png) hides Manage. Find videos returned after reconnecting without leaving Downloads.
- Search retained the query across rotation and section changes. Keep the rail or bottom bar and preserve Home scroll. No customizable sidebar is proposed.
- The pending player fix kept recommendations open across repeated swipes. A simulated lost video surface recovered in about 2.5 seconds. Verify on the tablet that originally froze before treating that device issue as resolved.
- Retain the existing TV and remote paths. Make changes to touch layouts conditional on tablet mode.

## 4 · Suggested release sequence

1. **Small fixes and safeguards.** Fix compact Search, guest copy and focus, menu labels, localization and manual update feedback. Validate the pending player fixes on a real tablet.
2. **Watching and discovery.** Simplify the player, surface Chapters and Up next, add temporary feed filters and improve Home ordering. Test these together using a long chaptered video, portrait rotation and mini-player transitions.
3. **Offline reliability.** Move downloads to background execution, expose transfer status and storage rules, then align the offline player with online controls.

Before publishing, automate a narrow Search screenshot, repeated Home refresh with a local and feed resume row, profile dismissal without a scroll jump, offline Retry, and a swipe sequence that waits past the auto-hide timeout. Keep a physical-device check for moving video after minimize, expand, screen lock and return. A passing audio or playback-position check alone cannot detect a frozen picture.
