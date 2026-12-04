#!/usr/bin/env python3
"""Regenerate TwitchHermesEdits.kt from the pinned Lurk transforms and the local Twitch HBC bundle."""

from pathlib import Path
import json
import re
import subprocess
import sys
import tempfile

UPSTREAM = "3f41bdeabba5e86fbe285578bdfa2a077a08f546"

if len(sys.argv) != 4:
    raise SystemExit("usage: generate_twitch_hermes_edits.py <Lurk checkout> <stock index.android.bundle> <Gradle compiler lib>")
upstream, bundle, compiler_lib = (Path(arg).resolve() for arg in sys.argv[1:])
revision = subprocess.check_output(["git", "-C", str(upstream), "rev-parse", "HEAD"], text=True).strip()
if revision != UPSTREAM:
    raise SystemExit(f"Lurk must be checked out at {UPSTREAM}")

root = upstream / "patches/src/main/kotlin/io/github/jordanwoodson/patches"
twitch = root / "twitch"

def transform(path, function, keys):
    source = (twitch / path).read_text()
    constants = [re.search(r'^private const val '+key+r' = .+$', source, re.M)[0] for key in keys]
    start = source.index("internal fun HermesBundle." + function + "(")
    return "\n".join(constants) + "\n" + source[start:]

with tempfile.TemporaryDirectory() as work:
    work = Path(work)
    definitions = {
        "Highlights": ("highlights/HideChatHighlightsPatch.kt", "hideChatHighlights",
                       ("HYPE_TRAIN", "LEADERBOARDS", "SUB_NOTICES", "PINNED_CHEERS", "WATCH_STREAKS")),
        "Mature": ("mature/HideMatureWarningPatch.kt", "hideMatureGate", ("KEY",)),
        "Controls": ("player/HidePlayerButtonsPatch.kt", "hidePlayerButtons", ("CLIP", "CAST", "SHARE", "CHAT_MODE_POPUP")),
    }
    sources = []
    for name, spec in definitions.items():
        path = work / (name + ".kt")
        path.write_text("package io.github.jordanwoodson.patches.twitch.shared\n\n" + transform(*spec))
        sources.append(path)

    (work / "PatchException.kt").write_text(
        "package app.morphe.patcher.patch\nclass PatchException(message: String): RuntimeException(message)\n"
    )
    (work / "Generate.kt").write_text("""package io.github.jordanwoodson.patches.twitch.shared
import io.github.jordanwoodson.patches.twitch.clips.*
import java.io.File

fun main(args: Array<String>) {
    val bundle = HermesBundle(File(args[0]).readBytes())
    bundle.hideClipDiscoveryTabs()
    bundle.hideClipShelves()
    bundle.hideBitsInterface()
    bundle.hideSubscriptionInterface()
    bundle.hideChatHighlights()
    bundle.hideMatureGate()
    bundle.hidePlayerButtons()
    with(bundle) {
        // Lurk's RN chat wrapper sets these same two props. Apply only the timestamp option at their reads.
        val row = function("ChatMessageRowComponent")
        val show = instructions(row).single { it.propertyId() == stringId("showTimestamp") }
        check(show.bytes.size == 6)
        val showRegister = show.bytes[1]
        replaceAt(row, "chat_timestamps", show.offset, show.bytes,
            byteArrayOf(0x95.toByte(), showRegister, 0x95.toByte(), showRegister, 0x95.toByte(), showRegister))
        falseProperty("ChatMessageRowComponent", "hideTimestamp", "chat_timestamps")
        replace("useClipAutoAdvance", "autoplay_next_video_off", hex("44 0c 07 01 ${id8("enabled")}"), hex("96 0c 10 0c 0c"))
        val enqueue = matchingFunction(hex("34 05 00 89 08 01 34 06 01 3b 09 06"))
        check(enqueue.name == "enqueue")
        returnUndefined(enqueue, "disable_analytics")
        val flush = matchingFunction(hex("34 03 00 93 00 93 0c 93 05 3b 01 03"))
        check(flush.name == "flush")
        returnUndefined(flush, "disable_analytics")
    }
    File(args[1]).writeText(bundle.manifest())
}
""")
    classpath = ":".join(map(str, sorted(compiler_lib.glob("*.jar"))))
    jar = work / "transform.jar"
    subprocess.run(["java", "-cp", classpath, "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
        "-no-stdlib", "-no-reflect", "-classpath", classpath, "-d", str(jar),
        *map(str, sorted((root / "shared/hermes").glob("*.kt"))),
        str(twitch / "shared/Hermes.kt"), str(twitch / "clips/HermesInterface.kt"),
        str(work / "PatchException.kt"), str(work / "Generate.kt"), *map(str, sources)], check=True)
    subprocess.run(["java", "-cp", f"{jar}:{classpath}",
        "io.github.jordanwoodson.patches.twitch.shared.GenerateKt", str(bundle), str(work / "edits.json")], check=True)
    manifest = json.loads((work / "edits.json").read_text())

groups = {
    "hide_clips": "CLIPS",
    "hide_tipping": "BITS",
    "hide_subscription_upsells": "SUBSCRIPTIONS",
    "disable_analytics": "ANALYTICS",
    "autoplay_next_video_off": "AUTOPLAY",
    "hide_mature_warning": "MATURE_WARNING",
    "chat_timestamps": "TIMESTAMPS",
    **dict.fromkeys(("hide_sub_notices", "hide_watch_streaks", "hide_hype_train",
                     "hide_leaderboards", "hide_pinned_cheers"), "CHAT_HIGHLIGHTS"),
    **dict.fromkeys(("hide_share_button", "hide_cast_button", "hide_clip_button",
                     "hide_chat_mode_popup"), "PLAYER_BUTTONS"),
}
target = (
    Path(__file__).resolve().parents[1] /
    "app/src/main/java/io/github/nexalloy/revanced/twitch/TwitchHermesEdits.kt"
)
length = f"{bundle.stat().st_size:,}".replace(",", "_")
header = f'''package io.github.nexalloy.revanced.twitch

// Generated from Lurk's GPL-3.0 Hermes transforms for the exact Twitch 32.2.0 bundle.
// Upstream revision: {UPSTREAM}.
internal const val TWITCH_HERMES_SIZE = {length}
internal const val TWITCH_HERMES_SHA256 = "{manifest['sourceSha256']}"

internal enum class TwitchHermesFeature {{
    ANALYTICS, AUTOPLAY, BITS, CHAT_HIGHLIGHTS, CLIPS, MATURE_WARNING, PLAYER_BUTTONS, SUBSCRIPTIONS, TIMESTAMPS,
}}

internal data class TwitchHermesEdit(
    val feature: TwitchHermesFeature,
    val offset: Int,
    val original: String,
    val replacement: String,
)

internal val twitchHermesEdits = listOf(
'''
rows = []
for edit in manifest["edits"]:
    feature = groups[edit["key"]]
    rows.append(
        f'    TwitchHermesEdit(TwitchHermesFeature.{feature}, {edit["offset"]}, '
        f'"{edit["original"]}", "{edit["replacement"]}"),\n'
    )
target.write_text(header + "".join(rows) + ")\n")
