<div align="center">
  <h1>NexAlloy</h1>
  <img alt="License" src="https://img.shields.io/badge/License-GPL--3.0-blue.svg">
  <a href="https://github.com/LSPosed/LSPosed"><img alt="LSPosed" src="https://img.shields.io/badge/Requires-LSPosed-8700ff.svg"></a>
  <a href="https://github.com/ZaiLinn/NexAlloy"><img alt="GitHub Stars" src="https://img.shields.io/github/stars/ZaiLinn/NexAlloy"></a>
  <br>
</div>

**ZaiLinn's personal fork of [NexAlloy](https://github.com/NexAlloy/NexAlloy) — an LSPosed runtime module, powered by Morphe, ReVanced, and beyond.**

> [!NOTE]
> **Source-only fork.** This repository publishes **source code only** — no prebuilt APKs or releases are provided here. Build it yourself (see [Building](#building)).

>[!IMPORTANT]  
> - This is **NOT an official Morphe or ReVanced project**, do not ask their developers for help.  
> - **Root access** with an **LSPosed-compatible framework** is strictly **required** to use this module!  
> - This is an Xposed-style **runtime hook module**, not a patcher/build-time patch framework.  

## Supported apps

| App | Package | Tested version |
| --- | --- | --- |
| YouTube | `com.google.android.youtube` | 21.45.82 |
| YouTube Music | `com.google.android.apps.youtube.music` | 9.46.51 |
| Reddit | `com.reddit.frontpage` | 2026.39.1 |
| Google Photos | `com.google.android.apps.photos` | — |
| Gmail | `com.google.android.gm` | 2026.11.09.1019722178.Release (fingerprint/unit tests) |
| Instagram | `com.instagram.android` | 457.0.0.55.73 (media downloads) |
| Threads | `com.instagram.barcelona` | — |
| Facebook | `com.facebook.katana` | 588.0.0.42.55 (static/unit tests) |
| Reader for SCP Wiki | `ca.vsong.scpreader` | — |
| Twitch | `tv.twitch.android.app` | 32.2.0 (native/RN ad bindings) |
| Pinterest | `com.pinterest` | 14.45.0 (static/fingerprint/unit tests) |
| Tumblr | `com.tumblr` | 47.3.0.110 (fingerprint/unit tests) |
| X (Twitter) | `com.twitter.android` | 12.46.1-prod.01 and 12.48.0-prod.01 (fingerprint/unit tests and selected device checks) |
| Pixiv | `jp.pxv.android` | 6.205.0 (fingerprint/unit tests) |

> [!TIP]
> The versions above are the validation targets; individual features and server experiments can differ. Facebook 588 has static/fingerprint and unit coverage; legacy 1.27 rules are retained, but older Facebook APKs have not been revalidated. Selected X features were also checked on a connected device. Reddit enables its modern patch set on `2026.30.0` and later; older or unreadable versions fall back to core patches.

## Module settings

**Patch Selection** appears at the top of the module settings, followed by the project description and help. Open an app entry to choose its patches. Force stop and reopen that app after changing a switch.

### X downloads and search filtering

- **Filter Chinese posts** controls the home timeline and conversation replies, preserving the opened conversation's root post.
- **Filter Chinese search results** is a separate switch for **Top**, **Latest** and **Media** searches. Both language filters detect Han characters, including traditional Chinese and Japanese kanji.
- **Download videos and GIFs** adds media saving: open a GIF and choose **⋮ → Save**, or open a video and choose **⋮ → Download Video**. Files are saved to **`Movies/X`**; X serves GIF media as MP4.
- Saving uses a direct network stream and Android MediaStore, so the system Download Manager is not required.

In module version **2.0.158**, device checks confirmed Chinese Top-search filtering, retained English results, the reordered settings page, and complete GIF/video files saved without restoring the removed Download Manager. The Home live/Spaces banner fix was checked on 2.0.155. See [compatibility evidence](testing/facebook-twitter-compatibility.json) for test counts, input versions and validation limits.

## Patches

### YouTube

**Ads & privacy**
- Remove ads (with AI channel filtering and reporting, AiSList)
- SponsorBlock
- Return YouTube Dislike
- DeArrow (alternative titles and thumbnails)
- Remove background playback restrictions
- Sanitize sharing links (remove tracking query parameters)
- Bypass link redirects
- Open links externally
- Open system share sheet
- Disable QUIC protocol
- Spoof device dimensions

**Playback & video**
- Remember video quality changes; show video quality button; show advanced video quality menu; hide Premium video quality label
- Custom playback speed; remember playback speed; playback speed dialog button; replay slower on double-tap
- Force original audio track
- Disable video codecs
- Disable DRC audio
- Skip silence
- Playback buffer settings
- Remember live stream position
- Autoplay control
- Disable playlist autoplay / reverse playlist autoplay

**Player & interaction**
- Add to queue
- Swipe controls
- Seekbar with custom thumb
- Copy video url player button
- Copy video titles and comments
- Open external downloader app
- Download post images, translate posts
- Reload video button
- Disable haptic feedback
- Disable chapter skip on double-tap
- Disable "Continue watching" prompt
- Remove viewer discretion dialog
- Skip live Shorts
- Fullscreen video scale
- Custom player overlay opacity
- Glass-style menus, snackbar tweaks
- App refresh rate

**Captions**
- Disable auto captions
- Preferred caption language
- Auto-translate captions, translated caption pens
- Captions in PiP
- Copy transcript / show transcript
- Stable caption blocks, captions after seek

**Layout & hiding**
- Hide layout components
- Hide video action buttons
- Hide and change navigation buttons
- Change header
- Wide search bar
- Hide Shorts components; disable Shorts resuming on startup; Shorts autoplay control; open Shorts in regular player
- Hide update screen; disable layout updates
- Hide status bar
- Hide timestamp, end screen cards, end screen suggested video, info cards, autoplay preview, rolling number animation
- Hide player popup panels, player overlay buttons, player flyout menu items, related video overlay, ambient mode
- Hide settings menu items, sign-in to TV popup
- Hide related videos
- Live chat translate

**Feed & navigation**
- Feed card layout
- Playback in feeds
- Disable auto feed refresh
- Disable scrolling speed limit
- Restore original titles
- Change start page
- Channel search
- Channel whitelist
- Bypass image region restrictions

**Fixes**
- Back-to-exit gesture, like button, media session stop, delayed ping crash, PiP chat bar, playback speed while playing

### YouTube Music

**Ads & privacy**
- Remove music video ads
- Remove background playback restrictions
- Hide upgrade button, 'Get Music Premium' label
- Sanitize sharing links
- Open system share sheet
- Disable QUIC protocol

**Playback & audio**
- Enable exclusive audio playback
- Skip silence
- Disable DRC audio
- Force original audio
- Crossfade between tracks
- Disable audio ducking
- Pause playback when muted
- Loop playback
- Remember repeat and shuffle state
- Disable swipe to change track in the player and miniplayer
- Disable skipping to the next track when disliking a song
- Queue like filter
- Spoof video streams
- Change start page
- Disable auto captions

**Downloads & features**
- Download songs, albums, and playlists, with external downloader and export options
- Play album songs
- Audio/video switch

**Integrations**
- SponsorBlock
- Return YouTube Dislike

**Lyrics**
- Lyrics enhancements (Apple Music-style lyrics, offset adjustment)

**Layout & hiding**
- Apple Music-style artwork
- Miniplayer: custom color, forced miniplayer, swipe to dismiss, previous/next buttons
- Hide layout components
- Hide music action buttons
- Hide flyout menu components
- Hide settings menu items
- Hide notifications
- Hide and change navigation buttons
- Force portrait orientation

### Reddit

**Core (all supported versions)**
- Hide ads
- Sanitize sharing links
- Start as guest

**Feed** (full feature set)
- Disable home feed auto refresh
- Disable refresh on back
- Keep feed position
- Disable post detail swipe
- Disable bottom bar auto hide
- Keyword filters, flair filters
- Feed auto scroll
- Feed media max height, full-width feed media
- Show flairs in home feed

**Hiding** (full feature set)
- Hide navigation buttons, sidebar components, post buttons
- Hide comment flairs and badges, AutoModerator comments
- Colorize comment indent lines
- Hide community highlights, community menu badge, communities shelf, trending shelves
- Hide interactive posts, related posts section
- Hide answers preview, ask button, "People also search for", Reddit search
- Settings in sidebar
- Hide premium upsells

**Interaction** (full feature set)
- Remember collapsed comments
- Full-screen reply
- Search hidden profiles
- Swipe up for comments
- Media viewer: keep in subreddit, hide components, black background, fade
- Redgifs audio
- High-quality avatars
- Remove subreddit dialog
- Disable screenshot popup

**Misc** (full feature set)
- Download location
- Share post content, copy text
- Customize post layout
- Open links directly / externally, system share sheet
- App icon, custom font, force system font
- Post side panel
- Debugging

### Google Photos
- Spoof Pixel XL (unlock device-specific features)
- Enable DCIM folders backup control

### Gmail
- **Hide ads** disables server ad fetches and suppresses locally cached Promotions ad teasers.
- **Avoid oversized telemetry batches** switches Clearcut telemetry delivery to Gmail's native per-event IPC path so accumulated batches do not hit `TransactionTooLargeException`.

### Instagram
- Hide ads
- Download the active feed photo, carousel slide or video through the post menu (**Download media**, Instagram 457.0.0.55.73).
- Photo downloads refresh media information using the current Instagram session and select a higher-resolution signed candidate when available. The reported example was verified at **2048×1184**, compared with the previous 1080×624 preview. Downloads save to `Pictures/Instagram` or `Movies/Instagram` without the system Download Manager.

### Twitch
- **Hide display ads** removes native feed/display ads and browse Headliners, and collapses dedicated native ad containers.
- **Block video ads** skips client-side native VAST video/audio responses and the React Native VAST player through its completion event.
- Adapted for 32.2.0. Server-stitched live pre-roll/mid-roll ads are not covered by these hooks.

### Tumblr
- **Hide ads** filters sponsored and Blaze posts, native ad placements, ad mediation items and sponsored timeline banners, removes nullable timeline interstitial slots, suppresses ad-free/Premium bottom prompts, and hides the TumblrMart/Premium toolbar icons.
- Uses the existing NexAlloy patch toggles and model fingerprint resolution; pagination and unknown timeline items are preserved.

### Pinterest
- **Hide feed and search ads** removes promoted Pin rows while keeping row IDs, deduplication indexes and pagination aligned.
- **Download videos and original images** upgrades the native **Download image** action to save an available original to `Pictures/Pinterest`, and adds video downloads (highest-resolution progressive MP4) to `Movies/Pinterest`. Known resized CDN image signatures resolve to `/originals/`; an unresolved or failed original does not silently save a thumbnail. The native Save/board action stays separate.
- **Fix network failure callback** completes failed pre-header Cronet requests with their original `CronetException` instead of throwing a `NullPointerException` on a missing `UrlResponseInfo`.
- Adapted for 14.45.0 with static and unit coverage; device verification is pending. Originals are resolved from loaded image URLs and require a valid CDN image response. HLS-only videos and carousel/story child media are not supported by these actions.
- Pinterest is included in LSPosed's recommended scope; reinstall the module and reopen LSPosed to refresh the list.

### Threads
- Hide ads
- Separate simplified and traditional Chinese content filters

### Reader for SCP Wiki
- Hide the bottom ad banner and ad-removal prompts through the app's existing ads-removed state.

### Facebook
- Hide sponsored feed stories and cached ads, Reels/banner ads, in-stream ads, story ads and Marketplace ads.
- Hide the stories tray strip (Create story, Music, friend requests) at the top of the feed.
- Ports the Facebook App Ads Remover 1.27 ad rules and adds 588-specific signature checks. Older rules remain; older host APKs and device behavior require separate validation.

### X (Twitter)
- Hide promoted/RTB/Jetfuel timeline items and conversation ads.
- Filter Han-language posts while keeping the opened conversation's root post. A separate search-results patch controls Top, Latest and Media searches.
- Hide the Home Premium upgrade button, live/Spaces banner and live video carousel.
- Save videos and GIF media through the native Save menu to `Movies/X` (GIF media is provided by X as MP4). Downloads write directly to MediaStore and do not require the system Download Manager.
- Data filtering follows the XHideAds source; host methods resolve through NexAlloy fingerprints and share one set of hooks.
- X 12.48.0 adds two metadata fields to timeline modules. The filter preserves those fields when rebuilding a module after removing items.

### Pixiv
- **Hide ads** disables the obfuscated `!isPremium` ad gate so feed rectangle, manga/novel grid, related-works self-serve, bottom overlay banner and AppLovin interstitial ads stop loading, and keeps the bottom bar flush at the screen bottom.
- **Unlock popular search sort** opens the premium-gated popular sort picker (popular / male-oriented / female-oriented) from the search sort menu, so searches can be ordered by popularity without premium. The gate reads the user-state premium flag only while the menu decides; the chosen order is applied to the search request without further checks.
- Both fingerprints resolve through the user-state class's persisted keys and stable consumer anchors, so they survive app obfuscation changes. Adapted for 6.205.0 with fingerprint and unit coverage; device verification is pending.

## Source layout

Application patches live under `app/src/main/java/io/github/nexalloy/`:

- `morphe/`: YouTube (`youtube/`), YouTube Music (`music/`), Reddit (`reddit/`) and shared patch infrastructure.
- `revanced/`: Facebook (`facebook/`), X (`twitter/`), Tumblr (`tumblr/`), Twitch (`twitch/`), Pinterest (`pinterest/`), Gmail (`gmail/`), Pixiv (`pixiv/`), SCP Reader (`scpreader/`), Instagram/Threads (`meta/`) and Google Photos (`googlephotos/`).
- `AppPatchInfo.kt` registers each app's patch list. Tests mirror the application package directories under `app/src/test/java/io/github/nexalloy/`.

## Building

Requirements: Android SDK, JDK 17+.

```bash
./gradlew assembleRelease
```

- Output: `app/build/outputs/apk/release/app-release.apk`
- Release signing is configured via a `signing.properties` file at the repo root (see `app/build.gradle.kts` for the expected keys). Without it, configure your own signing config.
- The LSPosed module ID is `io.github.zailinn.nexalloy`; enable it for the apps listed above and reboot.

### Fingerprint tests

The module locates hooks with [DexKit](https://luckypray.org/DexKit/en/) fingerprints, which are verified against real APKs placed in `app/binaries/` (not included in this repository):

```bash
./gradlew :app:testDebugUnitTest
```

## Development

See [DEVELOPMENT.md](DEVELOPMENT.md) for the project structure and patch conventions.

## ⭐ Credits

[NexAlloy](https://github.com/NexAlloy/NexAlloy): the upstream project this fork continues (itself evolved from ReVancedXposed).  
[DexKit](https://luckypray.org/DexKit/en/): a high-performance dex runtime parsing library.  
[Morphe](https://morphe.software): Transform Your Android Apps  
[ReVanced](https://revanced.app): Continuing the legacy of Vanced at [revanced.app](https://revanced.app)

## License

GPL-3.0 — see [LICENSE](LICENSE).
