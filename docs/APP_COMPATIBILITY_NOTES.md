# App Compatibility & Verification Notes

Per-app version notes and historical verification logs split out from [DEVELOPMENT.md](../DEVELOPMENT.md).

## Facebook & X (Twitter)

Facebook ad filtering is registered through `AppPatchInfo`, per-app patch toggles, the Xposed scope list, and Android package queries. The Facebook patches reuse `PatchExecutor`, cached direct finders, and `hookMethod` with no separate discovery/cache/settings service.

The 1.27 ad anchors remain in `revanced/facebook/ad/Fingerprints.kt`. On 588, reject static `(int)->String` string-table helpers and distinguish void Reels dispatchers from the `ListenableFuture` query factory. Legacy ad-break state-machine rules run only below major version 588; keep these legacy paths when adding newer bindings. The old `fb_in_content_ads` render anchor cannot hook the three-argument event builder bearing the same literal on 588.

Use an extracted **base.apk** from each supplied APKS for focused tests:

```sh
ANDROID_HOME=/path/to/android-sdk \
FACEBOOK_TEST_APK=/path/to/facebook-588-base.apk \
X_TEST_APK=/path/to/x-12.46.1-base.apk \
./gradlew --offline --no-daemon :app:testDebugUnitTest \
  --tests 'io.github.nexalloy.revanced.facebook.ad.*' \
  --tests 'io.github.nexalloy.revanced.twitter.*' \
  --tests 'io.github.nexalloy.PatchPlanAndRegistryTest'
```

`X12461FingerprintTest` checks all twelve named fingerprints and the conversation finder against the supplied 12.46.1 APK. The model regression covers independent ad/language filtering, conversation root preservation, supplementary Han text, module metadata, and null child preservation. Shared hook installation is marked complete only after each boundary hook succeeds; missing/ambiguous Home scope bindings fail visibly instead of installing an inert filter.

These checks do not establish device behavior, server experiment coverage, or compatibility of unprovided older Facebook APKs. Input identities, matched methods, and test results are recorded in `testing/facebook-twitter-compatibility.json`.

### X Home Live Banner (2.0.155)

The original video-carousel switch does not control the Home live/Spaces pill. On 12.46.1, `BroadcastPillPressScale` identifies its UI class; the 14-argument `(Flow, callbacks, Modifier, boolean, Composer, int, int)` function is the complete Home bar renderer. The patch skips this whole composable while retaining the original switch hooks as the legacy path. Its patch name stays unchanged so existing preferences survive updates; actual player methods are not hooked.

### X Media Downloads & Search Filtering (2.0.158)

The media patch resolves video/GIF model variants, downloadability, gallery Save, and the immersive video action through semantic fingerprints. It enables the native Save menu for downloadable GIFs, selects the highest-bitrate MP4 variant, and writes directly to MediaStore `Movies/X` (reusing shared background executor and toast helpers; does not use the Downloads provider). Pending MediaStore rows are removed on failure, and empty/truncated responses fail validation before publishing.

`Filter Chinese search results` is registered separately from `Filter Chinese posts`, preserving the existing preference key. The shared URT batch hook admits `SEARCH_TOP`, `SEARCH_LATEST`, and `SEARCH_MEDIA`; the new flag alone controls language filtering in those scopes (people/list searches and profile scopes are excluded). Han classification follows the donor behavior, including traditional Chinese and Japanese kanji.

## Instagram (2.0.160–2.0.162)

IG photo saving refreshes authenticated media-info candidates in the download worker, preserves returned signed URLs, and selects only higher-area photos for the active media ID. Session authorization is attached only to the fixed Instagram media-info endpoint with redirects disabled; it is never logged or forwarded to CDN downloads. Uses a bounded streaming reader compatible with older supported Android releases.

## Tumblr 47.3.0.110 (2.0.163–2.0.165)

Tumblr 47.3.0.110 exposes `getTimelineObjects(): List` on concrete rumblr models. The shared hook filters exact ad enum types and the wrapper's sponsored-label flag without mutating source lists or pagination; unknown/null entries and failed model reads are retained. `WrappedTimelineResponse.getInterstitialAd` is nullable and its separate slot returns null.

`AdFreePromptView.show()` and `PremiumPromptView.show()` transition their bottom sheets from hidden (5) to collapsed (4); skipping these methods and hiding their own views suppresses the upsell without touching subscription/account state.

The two toolbar entry points use shipped resource names `tumblrmart_button_top_bar` and `premium_button_top_bar`. The patch hides only views with those resource IDs from the main activity's view tree after creation and layout changes (including asynchronous fragment binding), hooking `RootActivity.onCreate` directly (`JumpoffActivity` is only a launcher trampoline). `com.tumblr` must appear in both manifest queries and `META-INF/xposed/scope.list`.

## Twitch 32.2.0 (2.0.166)

`revanced/twitch/` reuses the app registry, patch toggles, DexKit cache, and hook DSL. Native AdEdge responses use the existing `zr.a` no-ad outcome after parsing (consuming response bodies); only display and VAST success outcomes change while errors remain intact. Browse filtering guards merged lambda `ajj` branch 26 and its typed Optional payload. Native ad containers collapse to zero height.

RN `TwitchVideoAdView.setVastXml` skips player creation and posts the matching generated/legacy completion event; a weak per-view gate deduplicates props and cancels stale callbacks, with event failure falling back to host playback. These hooks do not remove server-stitched live segments.

```sh
TWITCH_TEST_APK=/path/base.apk ./gradlew :app:testDebugUnitTest --tests 'io.github.nexalloy.revanced.twitch.*'
```

The 32.2.0 obfuscated bindings require revalidation on other Twitch versions. Add Twitch to LSPosed scope after installing.
