package io.github.whitemoon319.yinli

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import org.json.JSONObject
import java.util.concurrent.Executors

class SettingsActivity : ComponentActivity() {
    internal var page by mutableStateOf(SettingsPage.ROOT)
        private set
    private var parentPage=SettingsPage.ROOT
    internal val documents=SettingsDocuments(this)
    private var navigation=0L
    private var editedKey=""
    // Retained Compose scroll positions are safe to reuse. Dialog callbacks are tied to one visit.
    internal fun currentAction():()->Boolean {
        val epoch=navigation
        val route=page
        val key=if (route==SettingsPage.SONG) json(prefs().getString("song",null)).txt("key") else ""
        return { visible && !isFinishing && !isDestroyed && navigation==epoch && route==page &&
            (route!=SettingsPage.SONG || key==json(prefs().getString("song",null)).txt("key")) }
    }
    internal fun open(destination:SettingsPage) {
        navigation++
        overlay=null
        parentPage=when {
            destination==SettingsPage.HOME && page==SettingsPage.NAV -> page
            destination==SettingsPage.EXT && page==SettingsPage.SOURCE -> page
            else -> SettingsPage.ROOT
        }
        page=destination
        if(visible && page==SettingsPage.SOURCE) AccountIndicator.request(this) else AccountIndicator.stop()
        requestSong()
    }
    internal fun back() {
        when {
            overlay!=null -> overlay=null
            page!=SettingsPage.ROOT -> open(parentPage)
            else -> finish()
        }
    }
    internal var settings by mutableStateOf(JSONObject())
    internal var revision by mutableIntStateOf(0)
    internal var busy by mutableStateOf("")
    private val io = Executors.newSingleThreadExecutor()
    // Provider and Activity share the same process. The in-memory preference callback
    // arrives before a cross-process content notification can be batched in the background.
    private val changes = SharedPreferences.OnSharedPreferenceChangeListener { _, name ->
        if (name=="song" && page==SettingsPage.SONG && editedKey!=json(prefs().getString("song",null)).txt("key")) {
            editedKey=json(prefs().getString("song",null)).txt("key")
            navigation++;overlay=null
        }
        if (name == "options") settings=options()
        if (name == "song" || name == "lyricState" || name == "main" || name == "service") revision++
    }
    private val refreshHandler = Handler(Looper.getMainLooper())
    private var visible = false
    private var requestedPage: SettingsPage? = null
    private val checkSong = object : Runnable {
        override fun run() {
            if (!visible || !page.followsSong) return
            contentResolver.notifyChange(currentUri, null, 0)
            refreshHandler.postDelayed(this, 1250L)
        }
    }
    private fun requestSong() {
        if (page==SettingsPage.SONG) editedKey=json(prefs().getString("song",null)).txt("key")
        refreshHandler.removeCallbacks(checkSong)
        if (!visible || !page.followsSong) { requestedPage=null; return }
        if (requestedPage!=page) contentResolver.notifyChange(currentUri.buildUpon().appendPath("open").build(),null,0)
        requestedPage=page
        refreshHandler.postDelayed(checkSong, 1250L)
    }
    private var activeOverlay by mutableStateOf<(@Composable () -> Unit)?>(null)
    internal var overlay:(@Composable () -> Unit)?
        get()=activeOverlay
        set(value) { if (activeOverlay!==value) navigation++;activeOverlay=value }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = options()
        page=SettingsPage.restore(savedInstanceState?.getString("page"))
        if (page==SettingsPage.HOME && savedInstanceState?.getString("parent")==SettingsPage.NAV.name) parentPage=SettingsPage.NAV
        documents.restore(savedInstanceState)
        if (savedInstanceState==null) page=SettingsPage.restore(intent.getStringExtra("section")?.uppercase())
        onBackPressedDispatcher.addCallback(this, object:OnBackPressedCallback(true) {
            override fun handleOnBackPressed()=back()
        })
        prefs().registerOnSharedPreferenceChangeListener(changes)
        setContentView(settingsView())
    }
    internal fun settingsView()=ComposeView(this).apply {
        id=android.R.id.custom
        setContent { SettingsTheme { SettingsScreen() } }
    }
    override fun onNewIntent(intent:Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("section")?.let { open(SettingsPage.restore(it.uppercase())) }
    }
    override fun onSaveInstanceState(outState:Bundle) {
        outState.putString("page",page.name)
        outState.putString("parent",parentPage.name)
        documents.saveState(outState)
        super.onSaveInstanceState(outState)
    }
    override fun onDestroy() { refreshHandler.removeCallbacks(checkSong);prefs().unregisterOnSharedPreferenceChangeListener(changes); io.shutdownNow(); super.onDestroy() }
    override fun onPause() {
        visible = false
        AccountIndicator.stop()
        requestedPage = null
        refreshHandler.removeCallbacks(checkSong)
        super.onPause()
    }
    override fun onResume() {
        super.onResume(); visible = true; revision++; requestSong()
        if(page==SettingsPage.SOURCE) AccountIndicator.request(this)
        // The first launch also makes the provider available after installing an update.
        contentResolver.notifyChange(configUri, null)
    }
    internal fun toast(s: String) = runOnUiThread { if (!isDestroyed) Toast.makeText(this, s, Toast.LENGTH_SHORT).show() }
    internal fun work(label: String, action: () -> Unit) {
        if (busy.isNotEmpty()) return
        busy = label
        io.execute {
            try { action() } catch (t: Throwable) { toast("操作未完成 · ${t.message.orEmpty().take(60)}") }
            finally { runOnUiThread { busy = "" } }
        }
    }
    internal fun change(k: String, v: Any?) {
        val copy = options().put(k, v ?: JSONObject.NULL)
        if (v == null) copy.remove(k)
        if (copy.toString().toByteArray().size > 250000) { toast("配置过大，请清理歌曲覆盖记录"); return }
        settings = copy
        commitOptions(copy)
    }

    internal fun resetOptions() {
        val data=JSONObject()
        val latest=options()
        latest.keys().forEach { if ('.' in it) data.put(it,latest.get(it)) }
        settings=data
        commitOptions(data)
    }
}
