# SmartTube 33.0.1 · Tablet UX review

**Fix Back, offline Search and text fitting first.** Then make local playlists accessible without starting a video. These changes address navigation, recovery and discovery across the app.

## What was checked

I installed the signed ARM64 release for tag touch-2499, commit 0d93d0c, on an Android 15 tablet emulator. I used guest sessions in English and Spanish, landscape and portrait, 2560 × 1600 and a resized 1040 × 1800 portrait display, system text scales 1.0 and 1.4, airplane mode and a silent video. The screenshots are reduced for comparison. A WebView package update stopped playback during testing. The Android logs attributed that stop to the update, so it is excluded from the app findings.

The review also covers source inspection of settings, filters, queue management, download storage and playback. No live signed-in account, physical tablet, TalkBack speech, real split-screen divider or long-running download was tested in this pass. A resized emulator approximates a smaller window. These are recommendations. No app behavior changed during this review.

## First fixes

| Priority | Observed behavior | Recommended change and acceptance check |
|---|---|---|
| 1 · Navigation | [Android Back with drawer open](st35aft.png) triggered the exit prompt twice in separate attempts. The drawer stayed open. | In BrowseActivity, close the drawer before delegating Back to the exit handler. Check both the hamburger and Explore entry points. One Back restores the same visible cards, scroll offset and playing video without an exit prompt. |
| 1 · Search recovery | [New guest](st35search.png) and [offline query](st35offquery.png) look nearly identical. Submitting “tablet” offline shows no explanation. After reconnecting, [manual resubmission works](st35online.png). | Give Search distinct initial, loading, no results and offline states. Keep the query, show Retry and offer Search downloads offline. Only retry on request. For a first visit offer a short prompt and focus the field on explicit Find videos. Preserve existing results when returning. |
| 1 · Text fitting | [Subscriptions](st35compact.png) is reduced to “Subsc…” with room beside it. [Spanish Settings](st35setes.png) loses its title and splits words. [Up next](st35player.png) gets cut against CC. | Size the header from measured action widths. BrowseActivity reserves 350 dp even in narrow windows. Hide the logo or guest suffix before truncating navigation. Use a list for narrow Settings and put secondary player actions in More when the translated labels no longer fit. Check both languages at 100%, 140% and 200%. |
| 1 · Floating player | The player is visible [before typing](st35min2.png), obscured [while typing](st35keymini.png) and returns when the keyboard closes. This also happens in [landscape](st35keyland.png). | Keep the player above the keyboard using window insets. Where space is tight, offer a compact now-playing line with pause and expand. Restore its original corner on dismissal and keep the query accessible. |
| 2 · Settings search | [Storage returns no matches](st35storage.png), despite [Manage storage and Download limit](st35rules.png). TabletSettings matches visible labels and category titles only. | Index actual settings and common synonyms, including storage, Wi-Fi, retention, subtitles and speed. Show a path under each result and open the exact control. Preserve the query on Back. |
| 2 · Settings hierarchy | [Tablet settings](st35tablet.png) closes when opening Download preferences. Back from [Manage storage](st35manage.png) returns to [the main grid](st35prefsback.png), losing the previous level. | Keep one navigation stack. Back should walk through Download preferences, Tablet and the settings grid. Preserve scroll position and unsaved choices. |
| 2 · Language changes | After switching the app locale to Spanish, [English drawer entries](st35draweres.png) remained alongside Spanish UI until [a cold start](st35restart.png). | Rebuild cached section titles on locale change using section IDs. Confirm the selected section and saved Home order survive. |
| 2 · Home | [The same video appears first in two adjacent rows](st35top.png). There is one Continue Watching header. | When enough alternatives exist, move overlapping recommendations behind unseen cards. Keep Continue Watching, explicit playlists and history intact. Compare by video ID. Do not hide an entire sparse row. |
| 2 · Queue | [No videos queued](st35q2.png) offers Save as local playlist because the current video is included. [Add recommendations](st35qadd.png) offers similar titles without channel or duration. | Show Now playing separately, label the empty action “Save current video”, and put Add videos first. Include channel, duration and a selected count. Confirm what will play next after Save. |
| 2 · Downloads | The [notification permission](st35permission.png) appears before [quality selection](st35quality.png). A user can cancel without starting a transfer. | Ask after the first confirmed download. Briefly explain pause and cancel. Denial must still allow in-app controls. Show remaining storage and the configured limit next to estimates. |

## Smaller improvements

- [Guest Home](st35home.png) has useful actions. “Explore” opens the full navigation drawer. Rename it “Browse categories” or show actual topic shortcuts. Avoid implying that sign-in is required for discovery.
- [Guest Subscriptions](st35subs.png) repeats the section name. Use the center heading to explain the benefit, with a secondary Find channels action.
- [Portrait Settings](st35port.png) leaves unused space on the right and groups TV-specific tools with everyday tablet controls. Center the grid and put Playback, Downloads, Appearance and Account first. Keep remote controls available under Advanced.
- [Spanish Home](st35feed.png) gives the logo space while the guest label is clipped. Drop the separator when the suffix cannot fit. Keep the refresh button beside the title.
- [Empty storage manager](st35manage.png) still offers Sort and Grid. Hide Sort with fewer than two entries. Use Close when launched from Settings. Retain the already-clean empty Downloads page.
- [Floating controls](st35back.png) stay over the picture. Fade them after inactivity, reveal on interaction and keep pause and close accessible to assistive technology. Add an accessible description for the current video and position.
- [Offline Home](st35offhome.png) has a working manual Retry. Reuse this pattern across remote sections. Offer a Downloads shortcut when local files are available.
- Use one consistent queue icon in the player and mini-player, with a count when populated. Keep large touch targets even when labels collapse.
- Keep the fixed sidebar. Preserve the 33.0.1 touch-scroll fix, button-only refresh and Search query retention. Do not add a competing refresh gesture.

## Feature opportunities

| Order | Opportunity | Minimum useful scope |
|---|---|---|
| 1 | Local library outside playback | Add a Local tab within Playlists. Show saved queues, counts, thumbnails and Play all. Support rename, edit and delete. Make guest versus account ownership visible. PlayerPanel currently owns the local list browser. |
| 2 | Searchable chapters and transcripts | Open a chapter sheet directly from the player. Highlight the current section and allow timestamp jumps. Offer transcript search only when a compatible caption track is available. Preserve playback and return to the same position in the list. |
| 3 | Subscription and History search beyond loaded cards | SectionFilter examines loaded items. VideoGridFragment checks pagination against the source index, so sparse matches may not reach the load threshold. Provide “Search more” with a cancel action and a clear end state. Remember filters for this browsing session only. |
| 4 | Offline queue and storage planning | Show Active, Waiting, Paused, Failed and Saved views. Allow pause all, retry failed and prioritizing one item. Before a playlist download, summarize estimated total size, unknown lengths and available space. Exclude protected files from cleanup suggestions. |
| 5 | Time bookmarks | Save named moments from the player with an optional note. Reopen at that timestamp from the local library. Keep them separate from playback history and SponsorBlock markers. |
| 6 | Optional touch lock | A clearly marked lock prevents accidental seeks and swipes during playback. Keep a visible unlock action and an accessible escape route. Rotation lock is a different control. |

## Verification still needed

1. On the original tablet, scroll slowly from controls, tap gaps, fling, switch between chapters and suggestions, then select a card. Repeat in portrait. Check moving frames after minimize, lock and return.
2. With two signed-in accounts, test filters, switching profiles, hidden videos, local playlists, restore, sign-out and private playback. Verify ownership and shared download messaging.
3. With multiple downloads, test denied notifications, Wi-Fi loss, low space, system process termination and cleanup preview. Confirm the last active transfer can be paused from the app.
4. With TalkBack and a hardware keyboard, verify focus order, selected navigation, dialog dismissal, progress announcements, visible focus and recovery from every empty state.
5. In real split-screen, drag the divider with Search, the keyboard and mini-player open. Confirm that titles, controls and focused items remain reachable.
