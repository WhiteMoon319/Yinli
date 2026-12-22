package io.github.whitemoon319.yinli

/** The one-song limit can temporarily override any underlying queue order. */
internal data class PlaybackMode private constructor(
    val name: String,
    val limit: Int = 0,
    val remaining: Int = -1
) {
    val text: String = when {
        limit == 0 -> name
        remaining == limit -> "循环 $limit 次"
        remaining == 0 -> "循环 $limit 次 · 最后一遍"
        else -> "循环 $limit 次 · 第 ${limit - remaining} 遍"
    }

    companion object {
        fun resolve(description: String, code: Int?, total: Int?, remaining: Int?): PlaybackMode {
            // QQ Music can keep the last selected total after the limit is closed.
            // -1 means inactive. Zero means that the final play is still in progress.
            if (total != null && total in 2..20 && remaining != null && remaining in 0..total) {
                return PlaybackMode("单曲循环", total, remaining)
            }
            val name = when {
                "单曲循环" in description || description.contains("repeat one", true) -> "单曲循环"
                "随机" in description || description.contains("shuffle", true) -> "随机播放"
                "顺序" in description || description.contains("sequential", true) -> "顺序播放"
                "列表循环" in description || description.contains("repeat all", true) -> "列表循环"
                else -> when (code) {
                    101 -> "单曲循环"
                    102 -> "列表循环"
                    103 -> "顺序播放"
                    104, 105 -> "随机播放"
                    else -> "播放模式"
                }
            }
            return PlaybackMode(name)
        }
    }
}
