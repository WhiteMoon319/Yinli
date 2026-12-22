package io.github.whitemoon319.yinli.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** 标题优先，重排入口、换语言或换运营文案时按宿主 key 回退。 */
internal fun GlassTab.icon(): ImageVector = when (title.trim()) {
    "首页", "音乐馆", "推荐" -> Home
    "视频", "看点", "短视频" -> Video
    "刷歌", "听歌", "电台", "音乐" -> Wave
    "星光", "扑通", "社区", "发现" -> Stars
    "我的", "个人中心" -> Profile
    else -> when (key) {
        1 -> Home
        2 -> Video
        4 -> Wave
        3 -> Stars
        0 -> Profile
        else -> Note
    }
}

private fun outline(name: String, block: PathBuilder.() -> Unit) =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.White), strokeLineWidth = 1.95f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block)
    }.build()

private val Home by lazy {
    outline("Home") {
        moveTo(3f, 10.8f)
        curveTo(3f, 9.7f, 3.4f, 9f, 4.25f, 8.3f)
        lineTo(10.2f, 3.35f)
        curveTo(11.25f, 2.45f, 12.75f, 2.45f, 13.8f, 3.35f)
        lineTo(19.75f, 8.3f)
        curveTo(20.6f, 9f, 21f, 9.7f, 21f, 10.8f)
        verticalLineTo(18f)
        curveTo(21f, 20f, 19.9f, 21f, 18f, 21f)
        horizontalLineTo(6f)
        curveTo(4.1f, 21f, 3f, 20f, 3f, 18f)
        close()
        moveTo(9.5f, 16.5f)
        horizontalLineTo(14.5f)
    }
}

private val Video by lazy {
    outline("Video") {
        moveTo(7f, 4.5f)
        horizontalLineTo(17f)
        curveTo(20f, 4.5f, 21.5f, 6f, 21.5f, 9f)
        verticalLineTo(15f)
        curveTo(21.5f, 18f, 20f, 19.5f, 17f, 19.5f)
        horizontalLineTo(7f)
        curveTo(4f, 19.5f, 2.5f, 18f, 2.5f, 15f)
        verticalLineTo(9f)
        curveTo(2.5f, 6f, 4f, 4.5f, 7f, 4.5f)
        close()
        moveTo(10.1f, 8.7f)
        lineTo(15.5f, 12f)
        lineTo(10.1f, 15.3f)
        close()
    }
}

private val Wave by lazy {
    outline("Waveform") {
        moveTo(3f, 10f); verticalLineTo(14f)
        moveTo(7.5f, 6.5f); verticalLineTo(17.5f)
        moveTo(12f, 3f); verticalLineTo(21f)
        moveTo(16.5f, 8.5f); verticalLineTo(15.5f)
        moveTo(21f, 10f); verticalLineTo(14f)
    }
}

private val Stars by lazy {
    outline("Starlight") {
        moveTo(10f, 4.2f)
        curveTo(11.3f, 10.2f, 12.8f, 11.7f, 18.4f, 13f)
        curveTo(12.8f, 14.3f, 11.3f, 15.8f, 10f, 21.5f)
        curveTo(8.7f, 15.8f, 7.2f, 14.3f, 1.9f, 13f)
        curveTo(7.2f, 11.7f, 8.7f, 10.2f, 10f, 4.2f)
        close()
        moveTo(18.5f, 2.5f); verticalLineTo(8.5f)
        moveTo(15.5f, 5.5f); horizontalLineTo(21.5f)
    }
}

private val Profile by lazy {
    outline("Profile") {
        moveTo(16.2f, 7.2f)
        curveTo(16.2f, 12.8f, 7.8f, 12.8f, 7.8f, 7.2f)
        curveTo(7.8f, 1.6f, 16.2f, 1.6f, 16.2f, 7.2f)
        close()
        moveTo(3.5f, 20.6f)
        curveTo(3.5f, 12.6f, 20.5f, 12.6f, 20.5f, 20.6f)
    }
}

private val Note by lazy {
    outline("Note") {
        moveTo(12f, 17f)
        curveTo(12f, 22f, 4f, 22f, 4f, 17.5f)
        curveTo(4f, 14f, 8.5f, 13f, 12f, 14f)
        moveTo(12f, 17f); verticalLineTo(3f); lineTo(20f, 6f)
    }
}
