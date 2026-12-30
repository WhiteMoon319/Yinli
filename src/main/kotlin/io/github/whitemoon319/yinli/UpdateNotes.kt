package io.github.whitemoon319.yinli

import android.graphics.Typeface
import android.text.Spanned
import android.text.SpannableStringBuilder
import android.text.style.*
import android.view.View
import org.commonmark.node.*
import org.commonmark.parser.Parser
import org.json.JSONObject
import java.net.URI

internal data class AppRelease(val version: String, val page: String, val apk: String?, val notes: String) {
    companion object {
        private const val RELEASES = "https://github.com/WhiteMoon319/Yinli/releases"

        fun parse(release: JSONObject): AppRelease {
            val tag = release.optString("tag_name")
            val version = tag.removePrefix("v")
            require(version.matches(Regex("[0-9]+(?:\\.[0-9]+){1,3}"))) { "发布信息缺少有效版本号" }
            val name = "Yinli-$version.apk"
            val download = "$RELEASES/download/$tag/$name"
            val assets = release.optJSONArray("assets")
            val available = assets != null && (0 until assets.length()).any { index ->
                val asset = assets.optJSONObject(index) ?: return@any false
                asset.optString("state") == "uploaded" && asset.optString("name") == name &&
                    asset.optString("browser_download_url") == download
            }
            val notes = if (release.isNull("body")) "" else release.optString("body").trim()
            return AppRelease(version, "$RELEASES/tag/$tag", download.takeIf { available }, notes)
        }
    }
}

/** Render GitHub release text without loading HTML, images or embedded content. */
internal class UpdateNotes(private val open: (String) -> Unit) : AbstractVisitor() {
    private val text = SpannableStringBuilder()
    private val numbers = ArrayDeque<Int>()

    fun render(release: AppRelease, offerDownload: Boolean): Spanned {
        Parser.builder().build().parse(release.notes).accept(this)
        if (text.isBlank()) text.append("本次发布未提供更新说明。")
        if (offerDownload) {
            separate()
            styled(link(release.page)) { text.append("在 GitHub 查看发布页") }
        }
        return text
    }

    private fun link(url: String) = object : ClickableSpan() {
        override fun onClick(widget: View) = open(url)
    }

    private fun styled(span: Any, body: () -> Unit) {
        val start = text.length
        body()
        if (start < text.length) text.setSpan(span, start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun separate() {
        if (text.isNotEmpty()) text.append("\n\n")
    }

    override fun visit(node: Heading) {
        separate()
        styled(RelativeSizeSpan(if (node.level <= 2) 1.2f else 1.08f)) {
            styled(StyleSpan(Typeface.BOLD)) { visitChildren(node) }
        }
    }
    override fun visit(node: Paragraph) {
        if (node.parent !is ListItem || node.previous != null) separate()
        visitChildren(node)
    }
    override fun visit(node: OrderedList) {
        numbers.addLast(node.markerStartNumber ?: 1)
        visitChildren(node)
        numbers.removeLast()
    }
    override fun visit(node: ListItem) {
        if (node.previous == null && node.parent.parent !is ListItem) separate() else text.append('\n')
        if (node.parent is OrderedList) {
            val n = numbers.removeLast()
            text.append("$n. ")
            numbers.addLast(n + 1)
        } else text.append("•  ")
        visitChildren(node)
    }
    override fun visit(node: StrongEmphasis) = styled(StyleSpan(Typeface.BOLD)) { visitChildren(node) }
    override fun visit(node: Emphasis) = styled(StyleSpan(Typeface.ITALIC)) { visitChildren(node) }
    override fun visit(node: Text) { text.append(node.literal) }
    override fun visit(node: SoftLineBreak) { text.append('\n') }
    override fun visit(node: HardLineBreak) { text.append('\n') }
    override fun visit(node: Code) = code(node.literal)
    override fun visit(node: FencedCodeBlock) { separate(); code(node.literal.trimEnd()) }
    override fun visit(node: IndentedCodeBlock) { separate(); code(node.literal.trimEnd()) }
    private fun code(value: String) = styled(TypefaceSpan("monospace")) { text.append(value) }
    override fun visit(node: Link) {
        val url = runCatching { URI(node.destination) }.getOrNull()
        if (url?.scheme == "https" && !url.host.isNullOrEmpty() && url.rawUserInfo == null) {
            styled(link(url.toASCIIString())) { visitChildren(node) }
        } else visitChildren(node)
    }
}
