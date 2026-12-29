package io.github.whitemoon319.yinli

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import android.widget.*
import io.github.huleixin.tingyu.resolver.TingyuProfile as Profile
import io.nayuki.qrcodegen.QrCode
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

internal object CloudLogin {
    private val epoch=AtomicLong()
    private val main=Handler(Looper.getMainLooper())
    fun cancel() { epoch.incrementAndGet() }
    fun qr(key:String):Bitmap=renderQr("https://music.163.com/login?codekey=$key")
    private fun renderQr(url:String):Bitmap {
        val code=QrCode.encodeText(url,QrCode.Ecc.MEDIUM)
        val w=(code.size+8)*8
        val pixels=IntArray(w*w) { if(code.getModule(it%w/8-4,it/w/8-4)) 0xff000000.toInt() else -1 }
        return Bitmap.createBitmap(pixels,w,w,Bitmap.Config.ARGB_8888)
    }
    fun open(host:Activity,ui:HostScreen,done:()->Unit) {
        val ctx=host.applicationContext
        ui.begin("网易云音乐账号",done)
        val visit=ui.epoch
        val id=epoch.incrementAndGet()
        fun valid()=ui.isAttachedToWindow && ui.epoch==visit && !host.isFinishing && !host.isDestroyed
        fun show(s:String)=Toast.makeText(host,s,Toast.LENGTH_LONG).show()
        val loading=ui.note("正在读取本机登录状态…")
        thread(name="YinliAccount") {
            val saved=runCatching { CloudSession.get(ctx) }
            main.post {
                if(!valid()) return@post
                ui.body.removeView(loading)
                val a=saved.getOrNull()
                if(a==null && saved.isSuccess) {
                    ui.section("扫码登录")
                    if(!CloudStream.enabled()) {
                        ui.note("请先在音源与缓存中开启「网易云单曲混排」和「QQ 内播放」，再点账号卡片登录。")
                        ui.button("返回音源与缓存",action=done);return@post
                    }
                    ui.note("用另一台设备打开网易云音乐，扫描下一页的二维码并确认。请勿向他人转发二维码。")
                    ui.section("账号与隐私")
                    ui.note("音璃在 QQ 音乐进程内请求当前账号有权播放的完整音频。登录会话加密保存在 QQ 的私有目录，同一进程可访问，不随音璃设置备份。")
                    ui.button("显示二维码") { scan(host,ui,done) }
                } else {
                    ui.section(if(a==null) "登录异常" else CloudSession.status { a }.label)
                    ui.note(if(a==null) "无法读取本机会话，可清除后重新登录。" else "网易云音乐账号 · 尾号 ${a.uid.toString().takeLast(4)}")
                    if(a!=null && CloudStream.enabled()) {
                        val state=ui.note("验证时会联网检查当前账号，不需要再次扫码。")
                        ui.button("验证登录") {
                            if(epoch.get()!=id) { done();return@button }
                            ui.busy=true;state.text="正在验证…"
                            thread(name="YinliVerify") {
                                val uid=runCatching { CloudApi.verify(ctx,a.token) }.getOrNull()
                                main.post verify@{
                                    if(!valid()) return@verify
                                    ui.busy=false
                                    if(epoch.get()!=id) { done();return@verify }
                                    CloudSession.verified(a,uid)
                                    show(when(uid) { a.uid->"登录有效";null->"暂时无法确认，已保留会话";else->"登录已失效，请退出后重新扫码" })
                                    done()
                                }
                            }
                        }
                        ui.leave={ ui.busy=false }
                    }
                    ui.section("退出账号")
                    ui.note("退出将清除本机登录会话、播放票据和收藏关联。QQ 的收藏列表会保留，部分歌曲需要重新点播。")
                    ui.button("退出并清除",false,true) {
                        ui.begin("确认退出",{ open(host,ui,done) })
                        ui.note("确定退出网易云音乐并清除本机登录资料吗？已有的网易云队列条目可能暂时无法播放。")
                        ui.button("确认退出",true,true) {
                            cancel();CatalogPlayer.stop()
                            ui.begin("退出账号",done);ui.note("正在清除本机会话…")
                            val logoutPage=ui.epoch
                            thread(name="YinliLogout") {
                                val ok=runCatching { CloudSession.clear(ctx) }.isSuccess
                                main.post { if(ui.isAttachedToWindow && ui.epoch==logoutPage && !host.isDestroyed) {
                                    show(if(ok) "已清除本机会话" else "清除失败，请重试");done()
                                } }
                                if(ok && a!=null) runCatching { CloudApi.logout(ctx,a.token) }
                            }
                        }
                        ui.button("保留登录",false,action=done)
                    }
                }
            }
        }
    }
    private fun scan(host:Activity,ui:HostScreen,done:()->Unit) {
        ui.begin("网易云音乐扫码登录",done)
        val visit=ui.epoch
        val id=epoch.incrementAndGet()
        val deadline=SystemClock.elapsedRealtime()+180000
        val ctx=host.applicationContext
        val round=runCatching { CloudApi.Round(CloudEapi.Device.open(ctx)) }.getOrElse {
            ui.note("无法初始化登录，请返回后重试");return
        }
        val secure=WindowManager.LayoutParams.FLAG_SECURE
        val added=host.window.attributes.flags and secure==0
        if(added) host.window.addFlags(secure)
        val (image,label)=ui.qrArea()
        val refresh=ui.button("换一张",false) { scan(host,ui,done) }
        fun visible()=ui.isAttachedToWindow && ui.epoch==visit && !host.isFinishing && !host.isDestroyed
        fun valid()=visible() && id==epoch.get() && CloudStream.enabled() && SystemClock.elapsedRealtime()<deadline
        fun hide() { image.setImageDrawable(null);image.visibility=android.view.View.GONE }
        val expire=Runnable { if(visible()) {
            epoch.compareAndSet(id,id+1);round.close();hide();label.text="本次登录已超时，请重新扫码"
            refresh.visibility=android.view.View.VISIBLE;refresh.text="重新扫码"
            refresh.setOnClickListener { scan(host,ui,done) }
        } }
        ui.leave={
            epoch.compareAndSet(id,id+1);main.removeCallbacks(expire);hide()
            try { round.close() } finally { if(added) host.window.clearFlags(secure) }
        }
        main.postDelayed(expire,180000)
        fun fail(text:String,blocked:Boolean=false) {
            round.close()
            main.post {
                if(visible() && epoch.compareAndSet(id,id+1)) {
                    main.removeCallbacks(expire);hide();label.text=text
                    refresh.visibility=if(blocked) android.view.View.GONE else android.view.View.VISIBLE
                    refresh.text="换一张"
                    refresh.setOnClickListener { scan(host,ui,done) }
                }
            }
        }
        fun rejected(code:Int,detail:CloudApi.Notice?=round.issue) {
            if(code==8821 || code==8810 || code == -462) {
                val info=detail ?: CloudApi.Notice(CloudApi.Reason.UNKNOWN,null)
                GlassLog.i("cloud login action=${info.reason} page=${info.verification!=null}")
                fail(info.prompt(code),true)
            }
            else if(code==429) fail("网易云提示请求过于频繁，请稍后再试（429）",true)
            else fail(if(code>0) "网易云未完成登录（$code）" else "连接失败，请检查网络后重试")
        }
        fun verify() {
            if(!valid()) return
            hide();refresh.visibility=android.view.View.GONE;label.text="网易云已确认，正在验证账号…"
            thread(name="YinliVerify") {
                if(!valid()) return@thread
                val uid=try { round.verifyAccount() } catch(e:CloudApi.Rejected) {
                    GlassLog.i("cloud login stage=verify code=${e.code}");rejected(e.code,e.info);return@thread
                } catch(_:Exception) { null }
                if(!valid()) return@thread
                if(uid==null) {
                    GlassLog.i("cloud login stage=verify unknown")
                    main.post {
                        if(valid()) {
                            label.text="扫码已确认，暂未取得账号资料。可在本窗口重试验证，无需重新扫码。"
                            refresh.text="重试验证";refresh.visibility=android.view.View.VISIBLE
                            refresh.setOnClickListener { verify() }
                        }
                    }
                    return@thread
                }
                val cookie=round.session()
                if(uid<=0 || cookie.isBlank()) {
                    GlassLog.i("cloud login stage=verify inactive")
                    fail("已收到确认，但网易云未返回有效账号，请重新扫码");return@thread
                }
                try { CloudSession.save(ctx,cookie,uid,::valid) }
                catch(e:Exception) {
                    GlassLog.w("cloud login stage=storage ${e.javaClass.simpleName}")
                    fail("账号验证通过，但无法在本机加密保存登录状态");return@thread
                } finally { round.close() }
                main.post { if(valid()) { GlassLog.i("cloud login stage=saved");Toast.makeText(host,"网易云音乐已登录",Toast.LENGTH_SHORT).show();done() } }
            }
        }
        fun runRound(resume:Boolean) {
          thread(name="YinliQr") {
            var stage=if(resume) "recheck" else "key"
            try {
                if(!resume) {
                    val key=round.start();if(!valid()) { round.close();return@thread }
                    val bitmap=qr(key)
                    main.post { if(valid()) { image.setImageBitmap(bitmap);image.visibility=android.view.View.VISIBLE;label.text="请用网易云音乐扫一扫" } }
                    stage="poll"
                }
                val poll=CloudApi.Poll()
                var last=0
                while(valid()) {
                    Thread.sleep(Profile.POLL_MS.toLong());if(!valid()) break
                    val code=try { round.poll() } catch(_:java.io.IOException) { -1 }
                    if(!valid()) break
                    if(code!=last) {
                        val seen=resume || poll.scanned || code==802
                        GlassLog.i("cloud login stage=poll code=$code scanned=$seen recheck=$resume")
                    }
                    last=code
                    val challenge=round.issue?.verification
                    if(challenge!=null && !resume) {
                        val page=renderQr(challenge)
                        GlassLog.i("cloud login stage=await_verification code=$code")
                        main.post {
                            if(!valid()) { round.close();return@post }
                            ui.heading("网易云安全验证")
                            image.setImageBitmap(page);image.visibility=android.view.View.VISIBLE
                            label.text="登录仍未完成（$code）。请本人用网易云音乐扫描这个新码，在 st.music.163.com 完成验证后再检查结果。请勿转发。"
                            refresh.text="已验证，检查结果"
                            refresh.setOnClickListener {
                                if(valid() && round.resumeAfterVerification()) {
                                    refresh.visibility=android.view.View.GONE;hide();label.text="正在向网易云查询验证结果…"
                                    runRound(true)
                                }
                            }
                        }
                        return@thread
                    }
                    if(resume && code!=803) {
                        if(code==801 || code==802 || code==800) fail("网易云尚未确认授权，本轮已结束。请核对安全验证结果后再登录。",true)
                        else rejected(code)
                        return@thread
                    }
                    val message=when(poll.step(code)) {
                        800 -> { fail(if(poll.scanned) "已扫码，但确认前二维码已失效" else "二维码已过期，请换一张");return@thread }
                        801 -> if(poll.scanned) "已扫码，正在等待确认结果…" else "请用网易云音乐扫一扫"
                        802 -> "已扫码，请在网易云音乐确认"
                        803 -> {
                            if(round.session().isBlank()) {
                                GlassLog.i("cloud login stage=confirmed empty")
                                fail("网易云已确认扫码，但未返回登录会话，请稍后重试");return@thread
                            }
                            main.post { if(valid()) verify() else round.close() }
                            return@thread
                        }
                        -1 -> "网络暂时中断，正在重试…"
                        else -> { rejected(code);return@thread }
                    }
                    main.post { if(valid()) label.text=message }
                }
                round.close()
            } catch(e:CloudApi.Rejected) { GlassLog.i("cloud login stage=$stage code=${e.code}");rejected(e.code,e.info) }
            catch(e:Exception) {
                if(valid()) GlassLog.w("cloud login stage=$stage ${e.javaClass.simpleName}")
                fail("登录未完成，请检查网络后重试")
            }
          }
        }
        runRound(false)
    }
}
