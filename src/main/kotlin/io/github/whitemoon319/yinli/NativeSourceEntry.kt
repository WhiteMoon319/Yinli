package io.github.whitemoon319.yinli

import android.app.Activity
import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.TextView

/**
 * A small source-switch pill for QQ's own player page.
 *
 * The native page stays untouched; this view is added as an overlay sibling in
 * the content root and anchored beside QQ's song title (falling back beside
 * the top-left back button when the title row has no room). It is only
 * displayed when the original page is actually visible, so the Yinli player
 * panel (which has its own source chip) never shows two entries.
 */
@SuppressLint("ViewConstructor", "RtlHardcoded")
internal class NativeSourceEntry(
    act: Activity,
    private val content: FrameLayout,
    private val click: () -> Unit,
) : TextView(act) {
    private var attached = false
    private var wanted = false
    private var currentTitle = ""
    private var currentHostTitle = ""
    private var anchorPage: View? = null
    private var anchorBack: View? = null
    private var anchorTitle: View? = null
    private var anchorFavorite: View? = null
    private val globalLayout = ViewTreeObserver.OnGlobalLayoutListener { if (attached) position() }
    private val anchorLayout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        if (attached) position()
    }

    init {
        textSize = SourceChipStyle.TEXT_SIZE.toFloat()
        setTextColor(alpha(Color.WHITE, SourceChipStyle.TEXT_ALPHA))
        typeface = Typeface.create(Typeface.DEFAULT, 650, false)
        gravity = Gravity.CENTER
        setSingleLine(true)
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        setPadding(dp(SourceChipStyle.PAD_H_DP), dp(SourceChipStyle.PAD_V_DP),
            dp(SourceChipStyle.PAD_H_DP), dp(SourceChipStyle.PAD_V_DP))
        maxWidth = dp(SourceChipStyle.MAX_WIDTH_DP)
        background = SourceChipStyle.background(resources.displayMetrics.density)
        isClickable = true
        isFocusable = true
        contentDescription = SourceChipStyle.FALLBACK_DESCRIPTION
        setOnClickListener { click() }
    }

    fun show(track: Track) {
        wanted = true
        currentTitle = track.title
        currentHostTitle = track.hostTitle
        if (!attached) attach()
        text = SourceChipStyle.label(track.sourceName)
        contentDescription = SourceChipStyle.description(track.sourceName)
        post { position() }
    }

    fun hide() {
        wanted = false
        visibility = View.GONE
    }

    fun close() {
        if (!attached && parent == null) return
        attached = false
        runCatching { content.viewTreeObserver.removeOnGlobalLayoutListener(globalLayout) }
        anchorPage?.removeOnLayoutChangeListener(anchorLayout)
        anchorBack?.removeOnLayoutChangeListener(anchorLayout)
        anchorTitle?.removeOnLayoutChangeListener(anchorLayout)
        anchorFavorite?.removeOnLayoutChangeListener(anchorLayout)
        anchorPage = null
        anchorBack = null
        anchorTitle = null
        anchorFavorite = null
        (parent as? ViewGroup)?.removeView(this)
    }

    private fun attach() {
        if (attached) return
        attached = true
        visibility = View.INVISIBLE
        content.addView(this, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { gravity = Gravity.TOP or Gravity.LEFT })
        content.viewTreeObserver.addOnGlobalLayoutListener(globalLayout)
        post { position() }
    }

    private fun position() {
        if (!attached || !isAttachedToWindow) return
        if (!wanted) {
            if (visibility != View.GONE) visibility = View.GONE
            return
        }
        // The overlay is a content-root sibling, so collapse discovery (which
        // scans inside the native page root) cannot mistake it for QQ's button.
        val page = content.playerPageRoot()
        if (page == null || !page.isAttachedToWindow) {
            if (visibility != View.INVISIBLE) visibility = View.INVISIBLE
            return
        }
        val title = titleView(page)
        val back = content.playerCollapseButton()
        val favorite = content.playerFavoriteButton()
        if (anchorPage !== page || anchorBack !== back || anchorTitle !== title || anchorFavorite !== favorite) {
            anchorPage?.removeOnLayoutChangeListener(anchorLayout)
            anchorBack?.removeOnLayoutChangeListener(anchorLayout)
            anchorTitle?.removeOnLayoutChangeListener(anchorLayout)
            anchorFavorite?.removeOnLayoutChangeListener(anchorLayout)
            anchorPage = page
            anchorBack = back
            anchorTitle = title
            anchorFavorite = favorite
            page.addOnLayoutChangeListener(anchorLayout)
            back?.addOnLayoutChangeListener(anchorLayout)
            title?.addOnLayoutChangeListener(anchorLayout)
            favorite?.addOnLayoutChangeListener(anchorLayout)
        }
        val contentLoc = IntArray(2)
        content.getLocationInWindow(contentLoc)
        val chipHeight = if (height > 0) height else dp(30)
        var left = 0
        var top = 0
        var maxWidthPx = dp(SourceChipStyle.MAX_WIDTH_DP)
        var placed = false
        val favoriteAnchor = favorite?.takeIf { it.isShown && it.isAttachedToWindow }
        if (title != null && title.isShown && title.isAttachedToWindow) {
            val titleLoc = IntArray(2)
            title.getLocationInWindow(titleLoc)
            // A disabled favorite (e.g. a track that cannot be favorited) is
            // not a usable anchor. Reserve the right-side icon column instead
            // so the chip still sits beside the title rather than jumping home.
            val favoriteLeft = favoriteAnchor?.let {
                val favLoc = IntArray(2)
                it.getLocationInWindow(favLoc)
                favLoc[0] - contentLoc[0]
            } ?: (content.width * 0.72f).toInt()
            val titleLeft = titleLoc[0] - contentLoc[0]
            val candidateLeft = titleLeft + title.width + dp(SourceChipStyle.GAP_DP)
            val available = favoriteLeft - dp(SourceChipStyle.GAP_DP) - candidateLeft
            if (available >= dp(44)) {
                left = candidateLeft
                top = titleLoc[1] - contentLoc[1] + (title.height - chipHeight) / 2
                maxWidthPx = minOf(dp(SourceChipStyle.MAX_WIDTH_DP), available)
                placed = true
            }
        }
        if (!placed) {
            // Long titles or a transient lyric layout can leave no room beside
            // the title; keep the entry reachable beside the native back button.
            val anchor = back?.takeIf { it.isShown && it.isAttachedToWindow } ?: page
            val targetLoc = IntArray(2)
            anchor.getLocationInWindow(targetLoc)
            left = if (anchor !== page) targetLoc[0] - contentLoc[0] + anchor.width + dp(12)
            else targetLoc[0] - contentLoc[0] + dp(16)
            top = if (anchor !== page) targetLoc[1] - contentLoc[1] + (anchor.height - chipHeight) / 2
            else targetLoc[1] - contentLoc[1] + dp(56)
        }
        if (maxWidth != maxWidthPx) {
            maxWidth = maxWidthPx
            requestLayout()
        }
        val lp = layoutParams as? FrameLayout.LayoutParams ?: return
        val maxLeft = (content.width - content.paddingLeft - content.paddingRight - maxWidthPx - dp(12)).coerceAtLeast(0)
        val newLeft = (left - content.paddingLeft).coerceIn(0, maxLeft)
        val newTop = (top - content.paddingTop).coerceAtLeast(0)
        if (lp.leftMargin != newLeft || lp.topMargin != newTop) {
            lp.leftMargin = newLeft
            lp.topMargin = newTop
            layoutParams = lp
        }
        if (visibility != View.VISIBLE) visibility = View.VISIBLE
    }

    /** Locate QQ's song title row, preferring the main title over lyric lines. */
    private fun titleView(page: View): View? {
        val titles = listOf(currentTitle.trim(), currentHostTitle.trim())
            .filter { it.isNotEmpty() }.distinct()
        if (titles.isEmpty()) return null
        var best: View? = null
        var bestScore = -1f
        for (v in page.visibleNodes()) {
            if (v !is TextView || !v.isShown) continue
            val text = v.text?.toString()?.trim().orEmpty()
            val desc = v.contentDescription?.toString()?.trim().orEmpty()
            val textMatch = text in titles
            val descMatch = desc in titles
            if ((!textMatch && !descMatch) || v.width <= dp(40) || v.height <= 0) continue
            val r = Rect()
            if (!v.getGlobalVisibleRect(r) || r.width() <= dp(40) || r.height() <= 0) continue
            // Prefer the main title button (full content description, clickable,
            // long-clickable) over a same-text lyric line in the expanded view.
            var score = 0f
            if (descMatch) score += 1_000_000f
            if (v.isClickable) score += 200_000f
            if (v.isLongClickable) score += 50_000f
            if (textMatch) score += v.textSize * 1000f + v.width * v.height
            if (score > bestScore) {
                bestScore = score
                best = v
            }
        }
        return best
    }
}
