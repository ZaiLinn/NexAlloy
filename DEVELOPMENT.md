# Development Guide

## Project Structure

The primary hook entry point is [MainHook.kt](app/src/main/java/io/github/nexalloy/MainHook.kt).

### Patch Organization and Conventions

Patches adhere to a specific structure:

```text
📦your.patches.app.category
 ├ Fingerprints.kt
 └ SomePatch.kt
```

-   **Project-specific patches:** [app/src/main/java/io/github/nexalloy/morphe](app/src/main/java/io/github/nexalloy/morphe)
-   **Upstream patches:** [Morphe patch sources](morphe-patches/patches/src/main/kotlin/app/morphe/patches)

The Morphe submodule provides upstream patch sources and shared extension code.

### Contoso Patch Example

#### Add Contoso to module scope

- `app/src/main/AndroidManifest.xml`: Query package for module settings
- `app/src/main/res/values/arrays.xml`: Xposed scope recommendation
- `README.md`

#### `Fingerprints.kt`
```kotlin
package io.github.nexalloy.morphe.contoso.misc.unlock.plus

import io.github.nexalloy.morphe.Fingerprint

internal object IsPlusUnlockedFingerprint : Fingerprint(
    returnType = "Z",
    strings = listOf("genius"),
)
```

#### `UnlockPlusPatch.kt`
```kotlin
package io.github.nexalloy.morphe.contoso.misc.unlock.plus

import de.robv.android.xposed.XC_MethodReplacement.returnConstant
import io.github.nexalloy.patch

val UnlockPlus = patch(name = "Unlock Plus") {
    IsPlusUnlockedFingerprint.hookMethod(returnConstant(true))
}
```

#### `ContosoHook.kt`
```kotlin
package io.github.nexalloy.morphe.contoso

import io.github.nexalloy.morphe.contoso.misc.unlock.plus.UnlockPlus

val ContosoPatches = arrayOf(UnlockPlus)
```

#### `AppPatchInfo.kt`
```kotlin
import io.github.nexalloy.morphe.contoso.ContosoPatches

val appPatchConfigurations = listOf(
    // ...
    AppPatchInfo("Contoso", "com.contoso.app", ContosoPatches)
)

```

### Porting Upstream Fingerprints

Declare reusable fingerprints as named `object`s extending `Fingerprint`. Use the
constructor arguments for the method signature, class constraints, strings, and
instruction filters. Inside a patch, `SomeFingerprint.hookMethod(...)` resolves and
hooks the method. In a DexKit context, `SomeFingerprint()` and
`SomeFingerprint.run()` resolve a unique method. See [FingerprintCompat.kt](app/src/main/java/io/github/nexalloy/morphe/FingerprintCompat.kt).

- Use DEX descriptors such as `"Z"` and `"Landroid/view/View;"` for types.
  `parameters = emptyList()` matches a method with no parameters. A descriptor
  fragment ending in `;`, such as `"/MusicActivity;"`, matches a type suffix.
- Use `definingClass` for a known class or descriptor fragment, and
  `classFingerprint` to search the classes found by another fingerprint.
- Declare method modifiers with `accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL)`.
  The constructor matches the exact set of flags.
- `strings = listOf("text")` matches full literals in any order. Use
  `strings = listOf(string("text", StringComparisonType.CONTAINS))` when
  porting a substring match.
- Use `custom = { ... }` for additional DexKit `MethodMatcher` criteria. If
  resolution needs multiple queries or further Kotlin filtering, expose the
  result with a direct finder such as `findMethodDirect` or `findClassDirect`.

#### Resource literals

Use `resourceLiteral` to resolve resource IDs when the fingerprint runs.
`MainHook` initializes the resource mapping before applying patches.

```kotlin
internal object ToolbarFingerprint : Fingerprint(
    returnType = "V",
    filters = listOf(resourceLiteral(ResourceType.ID, "toolbar")),
)
```

#### Instruction filters and method resolution

Use `methodCall`, `fieldAccess`, and `opcode` to describe instructions. The
filters match in declaration order and can specify locations such as
`MatchAfterImmediately()` relative to the previous match.

Use `@StrictQuery` when instruction order or distance should disambiguate
method candidates.

```kotlin
@StrictQuery
internal object MotionEventFingerprint : Fingerprint(
    definingClass = "/MusicActivity;",
    filters = listOf(
        methodCall(smali = "Landroid/view/MotionEvent;->getY()F"),
        methodCall(
            smali = "Landroid/view/View;->setTranslationY(F)V",
            location = MatchAfterWithin(8),
        ),
    ),
)
```

Call `MotionEventFingerprint()` to resolve the method. If multiple candidates
remain after signature filtering, `@StrictQuery` checks the instruction sequence
to narrow them down. A single candidate resolves directly.

Use `match()` or `instructionMatches` when you need the matched instructions or
need to validate the sequence even for a single candidate.

### Extension Modules

Shared extension code lives in [morphe-patches/extensions](morphe-patches/extensions) and is organized into modules by app.

### Module Settings (Compose)

The module's own settings UI is Jetpack Compose; there are no XML preference
screens anymore. Two activities render the UI ([SettingsActivity.kt](app/src/main/java/io/github/nexalloy/activity/SettingsActivity.kt)
for the app list, [AppPatchSettingsActivity.kt](app/src/main/java/io/github/nexalloy/activity/AppPatchSettingsActivity.kt)
per app), and [SettingsSchema.kt](app/src/main/java/io/github/nexalloy/activity/SettingsSchema.kt)
holds the data model:

- `AppPatchInfo.userPatches()` lists the toggleable patches of an app; each
  toggle's preference key is the **patch name**, with the patch's `use` value
  as the default.
- `SettingSection` / `PatchToggle` describe what Compose renders; the UI is a
  pure function of `SettingsState`, and `readSettingsState` re-reads it from
  `SharedPreferences` after every mutation.
- Reddit resolves its version-specific patch set through
  `availableSettings(installedPackage, prefs)` before building the schema.

At runtime, [PatchExecutor.kt](app/src/main/java/io/github/nexalloy/PatchExecutor.kt)
reads the same keys via `xposed.getRemotePreferences(packageName)` in
`selectEnabledPatches`. Keep the schema and the executor in sync: a patch
only appears in the UI when `isToggleable` is set.

This UI is separate from the ReVanced-style **in-host** settings that some
patches (YouTube Music) inject into the host app; those still use
`PreferenceScreen` and the `addresources` conventions described below.

## Unit Testing

Place original APKs in `app/binaries/` and prefix their filenames with the
package name. The fingerprint test runner supports YouTube
(`com.google.android.youtube`), YouTube Music
(`com.google.android.apps.youtube.music`), and Reddit
(`com.reddit.frontpage`). See [FingerprintsKtTest.kt](app/src/test/java/io/github/nexalloy/FingerprintsKtTest.kt).

```sh
./gradlew :app:testDebugUnitTest --tests io.github.nexalloy.FingerprintsKtTest
```

Check the matched descriptors in `app/build/reports/fingerprints/testDebugUnitTest.json`.

Fingerprint and hook tests silently skip (assumeTrue) when the APKs in
`app/binaries/` are missing, so a green run can be entirely skipped. After
running the full suite, verify that nothing was silently skipped:

```sh
./gradlew :app:testDebugUnitTest
python3 tools/check_test_skips.py
```

### CI

Host APKs are never in git: `app/binaries/.gitignore` drops `*.apk`, and the root
`.gitignore` drops `*.apks`/`*.apkm`. The suite is therefore split into two tiers:

- **APK-free** — tests that do not open a host archive. Runs on a stock GitHub runner.
- **Fingerprint** — tests that open an APK from `app/binaries/`. Needs a runner where
  that folder is populated.

The split is derived from the test sources at configuration time: a file that mentions
`FilePathArgumentsProvider`, `ApkContext` or a `binaries` path counts as APK-dependent,
so a new fingerprint test joins the second tier without a build-file edit.

```sh
# APK-free tier
./gradlew :app:testDebugUnitTest -Pnexalloy.skipApkTests=true

# Fingerprint tier (requires app/binaries/)
./gradlew :app:testDebugUnitTest
```

`.github/workflows/ci.yml` runs the APK-free tier on `ubuntu-latest`. Its fingerprint
job is skipped unless a self-hosted runner is registered with the `nexalloy-binaries`
label and the repository variable `NEXALLOY_SELF_HOSTED_RUNNER` is set to `true`.

### Patch bodies are not executed in unit tests

`PatchExecutor` takes an `android.app.Application`, and the stub `android.jar` throws
`Stub!` from that constructor; the module has no mocking library or Robolectric, so no
`patch { ... }` body can run in a JVM unit test. Patch behaviour is gated statically
instead: `PatchPreferenceToggleabilityTest` reads the sources to check that a top-level
patch registering a preference is toggleable, and ratchets the number of such patches that
no test mentions. Closing the gap needs either Robolectric (unit-test speed, heavy
dependency) or an on-device/instrumented tier that runs patch bodies against a real host.

## Startup cache and prefetch

Debug resolves fingerprints on every process start and does not reuse persisted
prefetch plans. Release reuses results only when the identity matches. Stamped apps
(every registered app in `app/build.gradle.kts`) use a per-app identity: host update
time, the app's patch code stamp and the shared infrastructure stamp. A module
reinstall therefore only re-indexes the host apps whose patch code (or shared
fingerprint infrastructure) changed; module size/mtime/version no longer matter for
them. Unstamped packages fall back to the module-wide identity: host update time,
module APK installation path/size/mtime, commit, module version and cache schema.
Query identities include the fingerprint's full JVM name or the finder's JVM
owner and property name. Keep those identities consistent across all accessors.
Apps with every toggleable patch disabled skip the cold-start toast, native index
and prefetch entirely; re-enabling a patch for such an app requires its restart.

Successful patches record the fingerprint objects they demand, including calls
made by their dependencies. A later Release rescan selects only learned plans
for currently enabled patches, capped at 128 objects and a 1000 ms scheduling
budget. The first launch without plans resolves on demand. Plans retain names
across invalidation, never method descriptors. Warm hits can skip finder bodies,
so they do not remove dependencies recorded on a cold launch.

One prefetch worker limits contention with the patch thread. The per-bridge
query-cache lock remains reentrant for parent fingerprints. A scheduling budget
cannot interrupt a native query already in progress; workers must finish before
the final cache snapshot is saved or their bridge is closed.

The query cache retains up to 1024 entries, allocated on demand. The previous
512-entry limit evicted 135 entries in a measured YouTube pass. Revisit capacity
using the eviction/work metrics rather than increasing speculative concurrency.

## Device startup benchmarks

Connect one authorized rooted device with the signed Release module enabled.
The script leaves feature settings and host data intact; `fresh` removes only
the module query cache, while `rescan` removes its identity and preserves plans.

```sh
python3 -m unittest discover -s tools -p 'test_*.py'
python3 tools/benchmark_startup.py --label release-warm --rounds 5
python3 tools/benchmark_startup.py --label release-rescan --mode rescan --rounds 3
python3 tools/benchmark_startup.py --label first-install --mode fresh --rounds 1
```

Reports and raw logs are under `app/build/reports/startup/`. Warmups are retained
but excluded from medians. Reports identify the installed APK, host versions,
process/user, battery temperature and screen state. Module initialization and
`am start -W` first-frame time are separate measurements; neither establishes
that streamed content is ready or that every feature works. Failed launches and
unexpected cold/warm modes make the script return a nonzero exit status.
Here "warm" means a warm fingerprint cache: the host process is restarted, so
Android can still report `LaunchState: COLD`. Android's own `am start -W` wait can
time out before a long rescan finishes. That first-frame value remains null and
is labelled `timeout`; `--require-first-frame` makes missing frame data fail the
run instead of accepting an initialization-only measurement.

`NexAlloy startup:` JSON records persistent cache hits/misses, lazy native bridge
creation, per-stage times, prefetch planned/started/completed/used counts, query
lock waiting, cache eviction and inclusive query work. Parent-query time also
appears in the child's inclusive work, so that sum is not CPU or startup time.

## Functional device regression

Use `testing/functional_cases.json` for playback, background audio, captions,
player controls, Reddit settings search, downloads and filters. Record an actual
observation and evidence for each case; `blocked` and `not_run` remain distinct
from a pass. A previous APK's report cannot accept results from a new APK.

```sh
python3 tools/record_functional_result.py --case music.background --status passed \
  --detail 'Playback advanced while the launcher was visible for 15 seconds'
```

The recorder saves a screenshot, foreground activity, installed module identity
and host version under `app/build/reports/functional/`. Restore any settings
changed for a test and pass `--settings-restored` when recording that case.

## Runtime Hook & Fingerprint Discipline

1. **Narrow Base DexKit Queries (Heap & Stack Safety)**
   - Always constrain base `Fingerprint` queries using `accessFlags`, `returnType`, `parameters`, `definingClass`, or `strings` so native candidate counts stay in single digits (`<= 10`).
   - Instruction `filters` decode FlatBuffers instructions per candidate on the JVM side; overly broad base queries can exhaust the host heap and trigger GC/stack crashes at runtime.
   - Use `@StrictQuery` when instruction sequences disambiguate multiple candidates, `@SkipTest` for intentional multi-match (`matchAll`) fingerprints, `@AllowAbstract` only for interface/abstract methods invoked via reflection (never hook abstract methods), and `@RequireAppVersion` / `@TargetApp` for version/host scoping.
2. **Fail-Closed Runtime Semantics**
   - Unlike build-time patchers, Xposed hooks cannot add interfaces to host classes or synthesize bytecode classes at runtime. Translate upstream helper interfaces via `before`/`after` hooks, `scopedHook`, or `WeakReference`-backed proxies (`createProxy`).
   - Prefer install-time setting checks when a disabled feature would otherwise hook high-frequency UI, layout, or touch methods.
   - YouTube swipe controls register their settings before the all-off installation check. Keep the host when any zone, swipe seeking, the replay button or supported legacy video swipe needs it; the replay swipe sub-option can change live. Only swipe seeking needs the scrubber bridge.
   - Music A-B loop resolves members during startup, then uses `SwitchableHookGroup` to install/remove draw, formatter, seek and touch hooks with its live preference. Retain the preference listener strongly and keep the shared video observers. Disabling cancels long presses and clears stale loop points. Do not resolve DexKit fingerprints from the preference listener after the startup bridge has closed.
   - `watchHookSettings` retains live preference listeners and updates removable hook groups, including on preference removal/reset. Managed scoped hooks own both the outer and inner native registrations; do not leave a shared inner dispatcher installed after disabling them.
   - YouTube timestamp hiding has no time-counter hook while off. Haptic feedback installs each operation only for its enabled disable option, and global Vibrator hooks only when all five options are enabled. A weak constructor tracker remains to suppress/restore existing tap-and-hold handlers on live changes.
   - Reddit keyword text collection is independent of community filtering. Flair collection remains active for remember-seen even with empty filter rules; secondary fetch hooks remain available for home flair display. Removing rules must not clear remembered flairs or disable another consumer's hooks.
3. **Patch Ordering, Resources & UI Constraints**
   - Feature patches that register entries onto `PreferenceScreen` must run **before** `SettingsHook` (which closes `PreferenceScreen`), and `FeatureOverride` must run after patches that register `insertLiteralOverride` rules.
   - All preference title/summary keys must exist under `morphe-patches/patches/src/main/resources/addresources` (do not invent missing keys; `key = null` preferences must keep `titleKey` / `summaryKey` null unless explicitly provided).
   - Locale-overridden `Configuration` contexts must retain module `ResourcesLoader` / asset paths so module drawables and layouts remain resolvable.
   - Place only plain `.apk` files in `app/binaries/` (never `.apkm` or `.apks` split bundles, which break `FingerprintsKtTest`).
   - Do not add horizontal slide transitions to the Reddit settings dialog (intentionally omitted to avoid rendering ghosting).


## Facebook and X compatibility checks

Facebook ad filtering is registered through `AppPatchInfo`, the existing per-app
patch toggles, the Xposed scope list and Android package queries. The five Facebook
patches reuse `PatchExecutor`, the cached direct finders and `hookMethod`; no
second discovery/cache/settings service is bundled.

The 1.27 ad anchors remain in `revanced/facebook/ad/Fingerprints.kt`. On 588, reject
static `(int)->String` string-table helpers and distinguish void Reels dispatchers
from the `ListenableFuture` query factory. Legacy ad-break state-machine rules run
only below major version 588. Keep these legacy paths when adding newer bindings.
The old `fb_in_content_ads` render anchor cannot hook the three-argument event
builder bearing the same literal on 588.

Use an extracted **base.apk** from each supplied APKS for the focused tests:

```sh
ANDROID_HOME=/path/to/android-sdk \
FACEBOOK_TEST_APK=/path/to/facebook-588-base.apk \
X_TEST_APK=/path/to/x-12.46.1-base.apk \
./gradlew --offline --no-daemon :app:testDebugUnitTest \
  --tests 'io.github.nexalloy.revanced.facebook.ad.*' \
  --tests 'io.github.nexalloy.revanced.twitter.*' \
  --tests 'io.github.nexalloy.PatchPlanAndRegistryTest'
```

`X12461FingerprintTest` checks all twelve named fingerprints and the conversation
finder against the supplied 12.46.1 APK. The model regression covers independent
ad/language filtering, conversation root preservation, supplementary Han text,
module metadata and null child preservation. Shared hook installation is marked
complete only after each boundary hook succeeds; missing/ambiguous Home scope
bindings fail visibly instead of installing an inert filter.

These checks do not establish device behavior, server experiment coverage or
compatibility of unprovided older Facebook APKs. The input identities, matched
methods and test results are recorded in `testing/facebook-twitter-compatibility.json`.


### X Home live banner follow-up (2.0.155)

The original video-carousel switch does not control the Home live/Spaces pill.
On the supplied 12.46.1 build, `BroadcastPillPressScale` identifies its UI class;
the 14-argument `(Flow, callbacks, Modifier, boolean, Composer, int, int)` function
is the complete Home bar renderer. The patch skips this whole composable while
retaining the original switch hooks as the legacy path. Its patch name stays
unchanged so existing preferences survive the update. Actual player methods
are not hooked.

Device verification observed the red Home LIVE banner on 2.0.154 and its absence
without a blank row on 2.0.155. The installed hook logged its first invocation.
See `testing/facebook-twitter-compatibility.json` for the exact input/artifact
identities and before/after REA screen Evidence. This is a Home header check;
GIF downloading was outside the 2.0.155 port; the follow-up below adds it.


### X media downloads and search filtering (2.0.158)

The media patch resolves video/GIF model variants, downloadability, gallery Save,
and the immersive video action through semantic fingerprints. It enables the
native Save menu for downloadable GIFs, selects the highest bitrate MP4 variant,
and writes directly to MediaStore `Movies/X`. It reuses the shared background
executor and toast helpers. Downloads do not use the Downloads provider, which
was removed on the connected device. Pending MediaStore rows are removed on
failure, and empty/truncated responses fail validation before publishing.

`Filter Chinese search results` is registered separately from `Filter Chinese
posts`, preserving the existing preference key. The shared URT batch hook admits
SEARCH_TOP, SEARCH_LATEST and SEARCH_MEDIA; the new flag alone controls language
filtering in those scopes. People/list searches and profile scopes are excluded.
The legacy ad patch retains its existing scope. Han classification follows the
donor behavior, including traditional Chinese and Japanese kanji.

Patch Selection is ordered before explanatory preferences on the module's main
settings page. See the compatibility report for build, tests and device evidence.


### Application namespace layout and Tumblr (2.0.165)

Keep YouTube, YouTube Music and Reddit under `io.github.nexalloy.morphe` with
shared infrastructure. Other application patch packages and mirrored tests live
under `io.github.nexalloy.revanced`. Update `AppPatchInfo` imports and preserve
both namespaces' `FingerprintsKt` holder classes in release builds. Existing
patch display names, which identify user preferences, are unchanged.

Tumblr 47.3.0.110 exposes `getTimelineObjects(): List` on concrete rumblr models.
The shared hook filters exact ad enum types and the wrapper's sponsored-label
flag without mutating source lists or pagination. Unknown/null entries and failed
model reads are retained. `WrappedTimelineResponse.getInterstitialAd` is nullable;
its separate slot returns null. `AdFreePromptView.show()` and
`PremiumPromptView.show()` transition their bottom sheets from hidden (5) to
collapsed (4); skipping these methods and hiding their own views suppresses the
upsell without touching subscription/account state. `com.tumblr` must appear in
both manifest queries and `META-INF/xposed/scope.list`; reinstall the module and
reopen LSPosed to refresh recommended apps, then select Tumblr.

IG photo saving now refreshes authenticated media-info candidates in the download
worker, preserves returned signed URLs, and selects only higher-area photos for
the active media ID. Session authorization is attached only to the fixed
Instagram media-info endpoint, with redirects disabled; it is never logged or
forwarded to CDN downloads. The example photo was saved at 2048x1184 (238487 bytes)
on 2.0.160, compared with 1080x624 (101032 bytes) previously. 2.0.162 also uses a
bounded streaming reader compatible with older supported Android releases.

The two toolbar entry points use the shipped resource names
`tumblrmart_button_top_bar` and `premium_button_top_bar`. The patch hides only
views with those resource IDs from the main activity's view tree after creation
and after layout changes, including asynchronous fragment binding. A device
check found that framework View attachment/visibility hooks on 2.0.163 did not
hide these icons, so the patch uses the host's actual `RootActivity.onCreate` entry point instead.
`JumpoffActivity` is only a launcher trampoline and does not own this toolbar.

### Twitch 32.2.0 (2.0.166)

`revanced/twitch/` reuses the app registry, patch toggles, DexKit cache and hook DSL.
Native AdEdge responses use the existing `zr.a` no-ad outcome after parsing (so
response bodies are consumed). Only display and VAST success outcomes change;
errors remain intact. Browse filtering guards merged lambda `ajj` branch 26 and
its typed Optional payload; other branches remain untouched. Native ad containers
collapse to zero height. RN `TwitchVideoAdView.setVastXml` skips player creation
and posts the matching generated/legacy completion event. A weak per-view gate
deduplicates props and cancels stale callbacks; event failure falls back to host
playback. Do not equate these hooks with removing server-stitched live segments.

Run `TWITCH_TEST_APK=/path/base.apk ./gradlew :app:testDebugUnitTest --tests
'io.github.nexalloy.revanced.twitch.*'`. The 32.2.0 obfuscated bindings require
revalidation on other Twitch versions. Add Twitch to LSPosed scope after installing.
All work after the user's local-only instruction stays uncommitted/unpushed.
