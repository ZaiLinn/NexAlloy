/*
 * Ported from HushPinterest (https://github.com/SysAdminDoc/HushPinterest), GPL-3.0-only:
 * extensions/pinterest/src/main/java/app/hushpinterest/extension/pinterest/ui/PostedDate.java
 * (line rendering shared by "Show posted date" and "Show image size").
 * Runtime hook translation for NexAlloy; Pinterest 14.45.0.
 */
package io.github.nexalloy.revanced.pinterest

import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.util.WeakHashMap

/**
 * The single information line under a closeup Pin's title row. "Show posted date"
 * and "Show image size" each own one part of the line and work independently: a
 * part that has nothing to show is cleared, and the line hides itself only when
 * both parts are empty. The closeup's title module is a LinearLayout whose only
 * child is the title row, so the line is added below it and the module turns
 * into a column; any other layout gets no line.
 *
 * State is held in a WeakHashMap keyed by the line view and is only touched on
 * the main thread (updatePin runs there), mirroring the donor implementation.
 */
internal object ImageInfoTitleLine {
    const val POSTED_DATE = 0
    const val IMAGE_SIZE = 1

    /** Marks the one line this adds, so a recycled module updates it instead of adding a second. */
    private const val LINE_TAG = "nexalloy_pin_info_line"

    /** The id Pinterest gives the title row's chevron, the one that opens the Pin's description. */
    private const val TITLE_CHEVRON = "closeup_metadata_expand_chevron"

    /** The line's two parts, in the order they read. Main thread only. */
    private val parts = WeakHashMap<TextView, Array<String?>>()

    /**
     * Sets one part of the line, adding the line when there is something to show.
     * True when the line is visible. `null` clears the part (e.g. a video Pin or a
     * Pin without a usable date), exactly like the donor's update().
     */
    fun update(layout: LinearLayout, part: Int, text: String?): Boolean {
        val existing = lineOf(layout)
        if (text == null) {
            existing?.let { render(it, part, null) }
            return false
        }
        val line = existing ?: addLine(layout) ?: return false
        render(line, part, text)
        return true
    }

    /** Stores one part and re-renders the line's text from both parts. */
    private fun render(line: TextView, part: Int, text: String?) {
        val pair = parts.getOrPut(line) { arrayOfNulls<String>(2) }
        pair[part] = text
        val date = pair[POSTED_DATE]
        val size = pair[IMAGE_SIZE]
        if (date == null && size == null) {
            line.visibility = View.GONE
            return
        }
        line.text = when {
            date == null -> size
            size == null -> date
            else -> "$date $DOT $size"
        }
        line.visibility = View.VISIBLE
    }

    /** The line inside this module, or null. */
    private fun lineOf(layout: LinearLayout): TextView? {
        for (i in 0 until layout.childCount) {
            val child = layout.getChildAt(i)
            if (child is TextView && LINE_TAG == child.tag) return child
        }
        return null
    }

    /**
     * Adds the line under the title row, in the row's text color and font at a
     * smaller size, lined up with the row's padding. Null when the module holds
     * anything besides the title row, or the row is not the one carrying the
     * metadata chevron.
     */
    private fun addLine(layout: LinearLayout): TextView? {
        if (layout.childCount != 1) return null
        val row = layout.getChildAt(0)
        val chevron = layout.resources.getIdentifier(TITLE_CHEVRON, "id", "com.pinterest")
        if (chevron == 0 || row.findViewById<View>(chevron) == null) return null
        val line = TextView(layout.context).apply {
            tag = LINE_TAG
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            firstText(row)?.let { title ->
                setTextColor(title.textColors)
                setTypeface(Typeface.create(title.typeface, Typeface.NORMAL))
            }
            alpha = 0.7f
            setPaddingRelative(row.paddingStart, 0, row.paddingEnd, (8 * layout.resources.displayMetrics.density).toInt())
        }
        layout.orientation = LinearLayout.VERTICAL
        layout.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return line
    }

    /** The first text view in [view], depth first: the Pin's title in the title row. */
    private fun firstText(view: View): TextView? {
        if (view is TextView) return view
        if (view !is ViewGroup) return null
        for (i in 0 until view.childCount) {
            firstText(view.getChildAt(i))?.let { return it }
        }
        return null
    }

    /** Goes between the line's parts (U+00B7, same separator the donor uses). */
    private const val DOT = "·"
}
