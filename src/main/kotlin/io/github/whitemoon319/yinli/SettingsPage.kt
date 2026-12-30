package io.github.whitemoon319.yinli

/** Stable routes. Old bundles stored the Chinese title as the destination. */
internal enum class SettingsPage(val title:String) {
    ROOT("音璃"), SONG("当前歌曲"), HOME("音璃首页"), GLASS("液态玻璃"), NAV("导航与精简"),
    PLAYER("播放页"), LYRICS("歌词与舞台"), GESTURES("手势"), SOURCE("音源与缓存"), EXT("扩展音源"),
    BACKUP("备份与恢复"), DIAGNOSTICS("性能与诊断");

    val followsSong get()=this==ROOT || this==SONG
    companion object {
        fun restore(raw:String?)=when (raw) {
            "播放页与歌词" -> PLAYER
            else -> entries.firstOrNull { it.name==raw || it.title==raw } ?: ROOT
        }
    }
}
