// Adapted from JoFSlash/morphe-patches (GPL-3.0):
// - patches/src/main/kotlin/app/jofslash/patches/quora/reading/ReadingPatches.kt
// - extensions/quora/src/main/java/app/jofslash/extension/quora/ReadingPatch.java
package io.github.nexalloy.revanced.quora

import android.webkit.WebView
import app.morphe.extension.shared.Logger
import io.github.nexalloy.patch
import java.util.concurrent.atomic.AtomicInteger

/**
 * Quora renders its content in a WebView. Each patch injects one script into every page
 * that hides one kind of feed content. The scripts keep Quora's stable "dom_annotate_*"
 * class names; the shared data-nexalloy-filtered marker lets enabled filters cooperate
 * instead of double-handling the same item.
 */

// Answers, feed units and search results: what a filter hides as a whole.
private const val UNITS =
    "[class*=\"dom_annotate_question_answer_item\"],[class*=\"dom_annotate_multifeed_bundle_\"],.puppeteer_test_question_component_base"

private const val FEED_UNIT = "[class*=\"dom_annotate_multifeed_bundle_\"]"
private const val ANSWER_TEXT = ".puppeteer_test_answer_content"
private const val PARAGRAPH = "p.q-text"

// Re-runs the filter while the page loads new content, throttled to one pass every 300 ms.
private const val OBSERVE_JS =
    "function observe(fn){fn();var p=false;" +
            "new MutationObserver(function(){if(p)return;p=true;" +
            "setTimeout(function(){p=false;fn();},300);})" +
            ".observe(document.documentElement,{childList:true,subtree:true});}"

private const val HIDDEN = "u.setAttribute('data-nexalloy-filtered','');u.style.setProperty('display','none','important');"

/**
 * Hides answers whose author is "Anonymous": the first bold name of an item, plain text
 * without a profile link. Names in "Upvoted by" lines and comments come later, so an
 * anonymous commenter does not hide the answer. Feed items fill in as they load, so an
 * item without its author line yet is checked again later.
 */
private val ANON_SCRIPT = """(function(){
if(window.__nexalloyAnon)return;window.__nexalloyAnon=1;
function anon(u){var b=u.querySelector('span.q-text.qu-bold');if(!b)return false;
if(b.querySelector('a[href*="/profile/"]'))return false;
return (b.textContent||'').trim()==='Anonymous';}
function run(){document.querySelectorAll('@UNITS@').forEach(function(u){
if(u.hasAttribute('data-nexalloy-filtered')||u.hasAttribute('data-nexalloy-anon-checked'))return;
if(!u.querySelector('span.q-text.qu-bold'))return;
u.setAttribute('data-nexalloy-anon-checked','');
if(anon(u)){@HIDDEN@}
});}
@OBSERVE@observe(run);
})();""".trimIndent()
    .replace("@UNITS@", UNITS)
    .replace("@HIDDEN@", HIDDEN)
    .replace("@OBSERVE@", OBSERVE_JS)

/**
 * Hides reshares in the feed: someone sharing an answer or post with a few words of
 * their own. Such an item carries two dates, the share's (a post timestamp) and the
 * shared item's.
 */
private val RESHARES_SCRIPT = """(function(){
if(window.__nexalloyReshares)return;window.__nexalloyReshares=1;
function run(){document.querySelectorAll('@FEED_UNIT@').forEach(function(u){
if(u.hasAttribute('data-nexalloy-filtered'))return;
var post=u.querySelectorAll('a.post_timestamp').length,answer=u.querySelectorAll('a.answer_timestamp').length;
if(post>=2||(post>=1&&answer>=1)){@HIDDEN@}
});}
@OBSERVE@observe(run);
})();""".trimIndent()
    .replace("@FEED_UNIT@", FEED_UNIT)
    .replace("@HIDDEN@", HIDDEN)
    .replace("@OBSERVE@", OBSERVE_JS)

/**
 * Hides answers and posts in the feed that are only a picture or a video, with hardly
 * any text of their own (under 30 characters besides the title). Pictures in the feed
 * are drawn as backgrounds; answers use main-qimg. An item is checked once it is drawn:
 * its Upvote button comes last.
 */
private val MEDIA_ONLY_SCRIPT = """(function(){
if(window.__nexalloyMediaOnly)return;window.__nexalloyMediaOnly=1;
function media(u){var n=u.querySelectorAll('video,iframe,img.main-qimg,img[class*="qimg"]').length;
u.querySelectorAll('[style*="background-image"]').forEach(function(e){
if(/url\(/.test(e.style.backgroundImage||'')&&!e.closest('a[href*="/profile/"]'))n++;});return n;}
function body(u){var c=u.querySelector('@ANSWER_TEXT@');if(c)return (c.innerText||'').trim();
var t=[];u.querySelectorAll('@PARAGRAPH@,[class*="qu-truncateLines--"]').forEach(function(e){
if(!e.closest('.puppeteer_test_question_title'))t.push((e.innerText||'').trim());});
return t.join(' ').trim();}
function run(){document.querySelectorAll('@FEED_UNIT@').forEach(function(u){
if(u.hasAttribute('data-nexalloy-filtered')||u.hasAttribute('data-nexalloy-media-checked'))return;
if(!u.querySelector('.puppeteer_test_votable_upvote_button,button[aria-label^="Upvote"]'))return;
u.setAttribute('data-nexalloy-media-checked','');
if(media(u)>0&&body(u).replace(/\s*(\(more\)|read more|continue reading)\s*$/i,'').length<30){@HIDDEN@}
});}
@OBSERVE@observe(run);
})();""".trimIndent()
    .replace("@ANSWER_TEXT@", ANSWER_TEXT)
    .replace("@PARAGRAPH@", PARAGRAPH)
    .replace("@FEED_UNIT@", FEED_UNIT)
    .replace("@HIDDEN@", HIDDEN)
    .replace("@OBSERVE@", OBSERVE_JS)

/**
 * Hides answers and posts that Quora marks as translated by machine from another
 * language ("Translated from Spanish" and the like).
 */
private val TRANSLATED_SCRIPT = """(function(){
if(window.__nexalloyTranslated)return;window.__nexalloyTranslated=1;
var re=/^(\(?(machine[- ]|auto(matically)?[- ])?translated from\b|this (answer|post) (was|has been) (machine[- ]|automatically )?translated\b)/i;
function run(){document.querySelectorAll('@UNITS@').forEach(function(u){
if(u.hasAttribute('data-nexalloy-filtered'))return;
var l=u.querySelectorAll('span,div,a');for(var i=0;i<l.length;i++){var e=l[i];
if(e.children.length>1)continue;var t=(e.textContent||'').replace(/\s+/g,' ').trim();
if(t.length<120&&re.test(t)){@HIDDEN@ return;}}
});}
@OBSERVE@observe(run);
})();""".trimIndent()
    .replace("@UNITS@", UNITS)
    .replace("@HIDDEN@", HIDDEN)
    .replace("@OBSERVE@", OBSERVE_JS)

private val PEOPLE_CSS =
    "[class*=\"dom_annotate_multifeed_bundle_\"][class*=\"SuggestionsBundle\"]:not([class*=\"Tribe\"]){display:none !important;}"

/**
 * Hides "People you may know" and other people-to-follow suggestions in the feed.
 * The stylesheet covers the marked bundle class; the script also catches units whose
 * only heading matches the known suggestion titles.
 */
private val PEOPLE_SCRIPT = """(function(){
if(window.__nexalloyPeople)return;window.__nexalloyPeople=1;
if(!document.getElementById('nexalloy-hide-people')){
var c=document.createElement('style');c.id='nexalloy-hide-people';
c.textContent='@CSS@';(document.head||document.documentElement).appendChild(c);}
var re=/^(people you may know|suggested (people|profiles|for you)|who to follow|people to follow)$/i;
function run(){document.querySelectorAll('@UNITS@').forEach(function(u){
if(u.hasAttribute('data-nexalloy-filtered'))return;
var h=u.querySelectorAll('div,span,h2,h3');for(var i=0;i<h.length&&i<40;i++){var t=(h[i].children.length?'':(h[i].textContent||'')).trim();
if(re.test(t)){@HIDDEN@ return;}}
});}
@OBSERVE@observe(run);
})();""".trimIndent()
    .replace("@CSS@", PEOPLE_CSS)
    .replace("@UNITS@", UNITS)
    .replace("@HIDDEN@", HIDDEN)
    .replace("@OBSERVE@", OBSERVE_JS)

private val feedFilterErrors = AtomicInteger()

/**
 * One on/off toggle per filter. The hook is only installed when the patch is enabled,
 * which replaces the per-page PatchSettings check of the upstream extension; the
 * injected script itself needs no bridge back into the app.
 */
private fun quoraFeedScriptPatch(name: String, description: String, script: String) = patch(
    name = name,
    description = description,
    // Upstream ships these feed filters off by default.
    use = false,
) {
    QuoraFeedPageFinishedFingerprint.hookMethod {
        before { param ->
            val webView = param.args[0] as? WebView ?: return@before
            runCatching {
                webView.evaluateJavascript(script, null)
            }.onFailure {
                if (feedFilterErrors.incrementAndGet() <= 3) {
                    Logger.printException({ "Quora feed filter '$name': script injection failed" }, it)
                }
            }
        }
    }
}

val QuoraFeedHideAnonymousAnswers = quoraFeedScriptPatch(
    name = "Hide anonymous answers",
    description = "Hides answers written as \"Anonymous\" in the feed and on question pages.",
    script = ANON_SCRIPT,
)

val QuoraFeedHideReshares = quoraFeedScriptPatch(
    name = "Hide reshares",
    description = "Hides answers and posts in the feed that someone only shared again.",
    script = RESHARES_SCRIPT,
)

val QuoraFeedHideMediaOnly = quoraFeedScriptPatch(
    name = "Hide picture and video posts",
    description = "Hides answers and posts in the feed that are only a picture or a video, " +
            "with hardly any text.",
    script = MEDIA_ONLY_SCRIPT,
)

val QuoraFeedHideTranslated = quoraFeedScriptPatch(
    name = "Hide machine-translated answers",
    description = "Hides answers and posts that Quora marks as translated from another language.",
    script = TRANSLATED_SCRIPT,
)

val QuoraFeedHidePeopleSuggestions = quoraFeedScriptPatch(
    name = "Hide people suggestions",
    description = "Hides \"People you may know\" and other people to follow in the feed.",
    script = PEOPLE_SCRIPT,
)
