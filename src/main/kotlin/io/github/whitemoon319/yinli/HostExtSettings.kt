package io.github.whitemoon319.yinli

import android.app.Activity
import org.json.JSONObject

/**
 * QQ 音乐内的“扩展音源”设置页。只提供全局开关、首选音质与逐源启停；
 * 导入、排序、删除与测试留在音璃应用，避免在宿主进程内解析或执行导入流程。
 * 所有写入都通过受信任的 settings provider（panelOption / extToggle）完成。
 */
internal object HostExtSettings {
    /** HostSettings.Panel 暴露的最小能力集，避免把面板本身变成公共类型。 */
    class Page(
        val host: Activity,
        val ui: HostScreen,
        val data: JSONObject,
        val toast: (String) -> Unit,
        /** panelOption 写入：成功时调用 update（若提供），否则由面板回到当前页。 */
        val save: (key: String, value: Any, update: ((Boolean) -> Unit)?) -> Unit,
        /** 打开一个说明/选择子页，返回时回到扩展音源页。 */
        val sub: (title: String) -> Unit,
        /** extToggle：写入某个音源的 enabled；失败时面板会提示并重绘。 */
        val toggleSource: (id: String, enabled: Boolean) -> Unit,
        /** 重新绘制扩展音源页（保持滚动位置）。 */
        val refresh: () -> Unit,
        /** 打开音璃应用并关闭 QQ 内面板。 */
        val openApp: (SettingsPage) -> Unit,
        /** 返回上一页（说明子页的“暂不开启”）。 */
        val back: () -> Unit,
    )

    fun render(p: Page) {
        val ui = p.ui
        val data = p.data
        val sources = ExtStore.sources(p.host, data)
        val on = data.enabled(ExtKeys.ON)
        val replace = data.enabled(ExtKeys.REPLACE)
        val quality = ExtQuality.of(data.txt(ExtKeys.QUALITY, ExtKeys.DEFAULT_QUALITY))

        ui.section("扩展音源")
        ui.note("扩展音源是第三方脚本（LX Music / MusicFree），在受限沙箱中运行，但可访问网络。启用后，搜索词与音频请求会发送给所选音源；请只启用你信任的来源。音璃不内置、不推荐任何音源，也不提供会员权益或解除限制，仅播放你有权使用的内容。")

        ui.toggle(
            "启用扩展音源",
            if (on) "已开启 · 仅使用已启用的音源" else "未开启 · 点按阅读说明后开启",
            on,
        ) { value, update ->
            if (value) {
                p.sub("启用扩展音源")
                ui.note("脚本可访问网络，其行为与内容不由音璃控制。启用后，你的搜索词和音频请求会发送给所选音源。请只导入并启用你信任的来源，仅播放你有权使用的内容。")
                ui.button("同意并开启") { p.save(ExtKeys.ON, true, null) }
                ui.button("暂不开启", false, action = p.back)
            } else {
                p.save(ExtKeys.ON, false) { saved -> update(saved); p.refresh() }
            }
        }

        ui.toggle(
            "自动替换无法播放的歌曲",
            when {
                replace && on -> "已开启 · 播放失败时并发搜索已启用音源"
                replace -> "已开启但暂不生效 · 请先开启扩展音源"
                else -> "需开启扩展音源；仅替换 QQ 音乐中无法播放的歌曲"
            },
            replace,
        ) { value, update ->
            if (value && !data.enabled(ExtKeys.ON)) {
                p.save(ExtKeys.REPLACE, true) { saved -> update(saved); p.refresh() }
                p.toast("请同时开启“启用扩展音源”，自动替换才会生效")
            } else {
                p.save(ExtKeys.REPLACE, value) { saved -> update(saved); p.refresh() }
            }
        }

        ui.row("首选音质", "${quality.label} · 不可用时按音源能力自动回退") {
            p.sub("首选音质")
            ui.note("扩展音源播放时优先请求所选音质。实际音质取决于音源是否提供，较高音质不可用时会自动回退；较高音质会消耗更多流量。此设置不影响网易云音乐的音质。")
            ui.section("点按选择")
            for (q in ExtQuality.entries) {
                ui.row(q.label, ExtUi.qualityHint(q), chosen = q == quality) {
                    if (q == quality) p.back() else p.save(ExtKeys.QUALITY, q.id, null)
                }
            }
        }

        ui.section("已添加音源 · ${sources.size}")
        if (sources.isEmpty()) {
            ui.note("尚未添加音源。请在音璃应用中导入 LX Music 或 MusicFree 脚本，再回到这里启用。")
        } else {
            if (sources.none { it.enabled }) ui.note("当前没有启用的音源，扩展音源不会生效。点按开关启用。")
            for (source in sources.take(ExtKeys.MAX_SOURCES)) {
                val hint = buildString {
                    append(source.kind.label)
                    source.version.trim().takeIf { it.isNotEmpty() }?.let { append(" ").append(it.take(20)) }
                    source.author.trim().takeIf { it.isNotEmpty() }?.let { append(" · ").append(it.take(20)) }
                    append(" · ").append(ExtUi.capability(source))
                    if (source.error.isNotBlank()) append(" · 上次失败：").append(source.error.take(40))
                }
                ui.toggle(source.name, hint, source.enabled) { value, _ ->
                    p.toggleSource(source.id, value)
                }
            }
            ui.note("点按开关启用或停用。列表顺序即搜索优先级；排序、删除与测试请在音璃应用中进行。")
        }

        ui.section("音璃应用")
        ui.button("打开音璃应用管理音源") { p.openApp(SettingsPage.EXT) }
        ui.note("导入、排序、删除与测试仅在音璃应用中提供。QQ 内只同步元数据、开关与首选音质。")
    }
}
