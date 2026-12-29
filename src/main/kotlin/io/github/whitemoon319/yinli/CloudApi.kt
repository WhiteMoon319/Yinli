package io.github.whitemoon319.yinli

import android.content.Context
import io.github.huleixin.tingyu.playback.QualityPreference
import io.github.huleixin.tingyu.resolver.TingyuProfile as Profile
import okhttp3.Call
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Protocol
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** Tingyu v2.0.49 polling, EAPI transport and quality rules. Requests stay in the host process. */
internal object CloudApi {
    val client by lazy {
        OkHttpClient.Builder().protocols(listOf(Protocol.HTTP_1_1)).cookieJar(CookieJar.NO_COOKIES).followRedirects(false).followSslRedirects(false)
            .connectTimeout(Profile.CONNECT_MS.toLong(),TimeUnit.MILLISECONDS)
            .readTimeout(Profile.READ_MS.toLong(),TimeUnit.MILLISECONDS).callTimeout(20,TimeUnit.SECONDS).build()
    }
    class Link(val url:String,val size:Long,val format:String,val lifetime:Long)
    // Only classify known server hints. Never log the response, verification URL or ticket.
    enum class Reason { DEVICE_CHECK, CHANGE_LOGIN, SECURITY_HELP, UNKNOWN }
    class Notice(val reason:Reason,val verification:String?) {
        fun prompt(code:Int):String=when(reason) {
            Reason.DEVICE_CHECK -> "网易云要求额外安全验证（$code），但未提供可用的验证页面。请查看网易云音乐中的安全提示。"
            Reason.CHANGE_LOGIN -> "网易云要求切换登录方式或更新客户端（$code）。当前扫码授权已结束，请勿连续换码。"
            Reason.SECURITY_HELP -> "网易云返回了登录环境风险提示（$code）。请在网易云音乐中检查账号安全。"
            Reason.UNKNOWN -> "网易云未完成本次授权（$code），未提供可确认的原因。请稍后再试。"
        }
    }
    fun notice(j:JSONObject):Notice {
        val data=j.optJSONObject("data") ?: JSONObject()
        fun field(k:String)=j.txt(k).ifBlank { data.txt(k) }
        val message=field("message").ifBlank { field("msg") }
        val redirect=field("redirectUrl")
        val link=listOf(field("verifyUrl"),redirect).firstOrNull { raw ->
            if(raw.length !in 40..1600 || raw.any { it.code !in 33..126 || it=='\\' }) false
            else runCatching {
                val uri=URI(raw)
                uri.scheme=="https" && uri.rawAuthority=="st.music.163.com" && uri.rawPath=="/encrypt-pages" &&
                    !uri.rawQuery.isNullOrBlank() && uri.rawFragment==null && !Regex("(?i)%0[ad]").containsMatchIn(raw)
            }.getOrDefault(false)
        }
        val reason=when {
            "切换其他登录方式" in message || "升级新版本" in message -> Reason.CHANGE_LOGIN
            link!=null || "行为验证码" in message || "完成验证" in message || "安全验证" in message -> Reason.DEVICE_CHECK
            redirect.substringBefore('?')=="https://qa-yyy.igame.163.com/anquanhuanjingfengxian" -> Reason.SECURITY_HELP
            else -> Reason.UNKNOWN
        }
        return Notice(reason,link.takeIf { reason==Reason.DEVICE_CHECK })
    }
    private fun needsAction(code:Int)=code==8821 || code==8810 || code == -462
    class Poll {
        private var errors=0
        var scanned=false
            private set
        var finished=false
            private set
        fun step(code:Int):Int {
            if(finished) return 0
            if(code==802) scanned=true
            if(code==801 || code==802) { errors=0;return code }
            if(code==-1 && ++errors<=Profile.TRANSIENT_LIMIT) return -1
            finished=true
            return when(code) { 800,803,8821 -> code;else -> 0 }
        }
    }

    /** One QR login round over EAPI. Per-round cookies never reach the host cookie store. */
    class Round(private val device:CloudEapi.Device,private val baseClient:OkHttpClient=client):java.io.Closeable {
        private val jar=LinkedHashMap<String,String>()
        private val http=baseClient.newBuilder().cookieJar(CookieJar.NO_COOKIES).retryOnConnectionFailure(false).build()
        private var key=""
        private var confirmed=false
        private var terminal=false
        private var checkedChallenge=false
        @Volatile var issue:Notice?=null
            private set
        @Volatile private var closed=false
        @Volatile private var active:Call?=null
        @Synchronized override fun close() {
            closed=true;active?.cancel();jar.clear();key="";confirmed=false;issue=null
        }
        private fun call(path:String,data:JSONObject):CloudEapi.Reply {
            synchronized(this) { check(!closed) }
            val reply=CloudEapi.call(http,device,LinkedHashMap(jar),path,data) { call ->
                synchronized(this) {
                    if(closed) { call.cancel();throw java.io.IOException("round closed") }
                    active=call
                }
            }
            synchronized(this) { active=null }
            return reply
        }
        private fun absorb(reply:CloudEapi.Reply,credentials:Boolean) {
            for(raw in reply.setCookies) {
                val name=raw.substringBefore('=').trim()
                val value=raw.substringAfter('=',"").substringBefore(';').trim()
                if(name !in CloudEapi.cookieKeys || name=="NMTID") continue
                if(!credentials && name in credentialNames) continue
                if(value.isNotEmpty() && value.length<=8192 && value.none { it=='\r' || it=='\n' }) jar[name]=value
            }
        }
        private val credentialNames=setOf("MUSIC_U","MUSIC_A","MUSIC_A_T")
        fun start():String {
            check(key.isEmpty() && !terminal && !closed)
            val reply=call("login/qrcode/unikey",JSONObject().put("type",3))
            val j=reply.body
            synchronized(this) {
                check(!closed)
                absorb(reply,false)
                if(j.optInt("code")!=200) { close();issue=notice(j);throw Rejected(j.optInt("code"),notice(j)) }
                val data=j.optJSONObject("data") ?: j
                val value=data.txt("unikey",data.txt("uniKey"))
                require(Regex("[A-Za-z0-9_-]{12,180}").matches(value))
                key=value
            }
            return key
        }
        // A second QR represents the provider's own verification page. It is not a login result.
        // Only a user action can resume the suspended round, once, within the original deadline.
        @Synchronized fun resumeAfterVerification():Boolean {
            if(closed || !terminal || checkedChallenge || issue?.verification==null) return false
            checkedChallenge=true;terminal=false;issue=null
            return true
        }
        fun poll():Int {
            check(key.isNotEmpty() && !terminal && !closed)
            val reply=call("login/qrcode/client/login",JSONObject().put("type",3).put("key",key))
            val j=reply.body
            val code=j.optInt("code",0)
            synchronized(this) {
                check(!closed)
                terminal=checkedChallenge || (code!=801 && code!=802)
                absorb(reply,code==803)
                if(code!=803) jar.keys.removeAll(credentialNames)
                if(code==803) {
                    confirmed=true
                    // Tingyu's bridge accepts a cookie string or array as well as Set-Cookie.
                    val raw=j.opt("cookie").takeUnless { it==JSONObject.NULL } ?: j.optJSONObject("data")?.opt("cookie")
                    val parts=when(raw) {
                        is String -> listOf(raw)
                        is org.json.JSONArray -> (0 until minOf(48,raw.length())).map { raw.optString(it) }
                        else -> emptyList()
                    }
                    for(part in parts.flatMap { it.split(';') }) {
                        val name=part.substringBefore('=').trim()
                        val value=part.substringAfter('=',"").trim()
                        if(name in CloudEapi.cookieKeys && name!="NMTID" && value.isNotEmpty() && value.length<=8192 && value.none { it=='\r' || it=='\n' }) jar[name]=value
                    }
                } else if(needsAction(code)) {
                    val info=notice(j)
                    if(checkedChallenge || info.verification==null) {
                        close();issue=Notice(info.reason,null)
                    } else issue=info
                } else if(terminal) close()
            }
            return code
        }
        @Synchronized fun session():String {
            if(!confirmed || closed) return ""
            val musicU=jar["MUSIC_U"].orEmpty()
            if(musicU.isBlank()) return ""
            val out=CloudEapi.cookieKeys.filter { it in jar && (it=="MUSIC_U" || it in sessionRest) }.joinToString("; ") { it+"="+jar[it] }
            return out.takeIf { it.length<=16384 }.orEmpty()
        }
        private val sessionRest=setOf("__csrf","NMTID","MUSIC_A","MUSIC_A_T","_ntes_nuid","_ntes_nnid","WNMCID","WEVNSM","deviceId","MUSIC_R_U","sDeviceId")
        fun verifyAccount():Long? {
            check(session().isNotEmpty())
            return confirm { path ->
                if(closed) return@confirm null
                val j=try {
                    val data=synchronized(this) { JSONObject().put("csrf_token",jar["__csrf"].orEmpty()) }
                    val reply=call(path,data)
                    synchronized(this) { if(closed) return@confirm null;absorb(reply,true);reply.body }
                } catch(_:java.io.IOException) { return@confirm null }
                val code=j.optInt("code")
                if(needsAction(code) || code==429 || code==403) throw Rejected(code,notice(j))
                account(j)
            }
        }
    }
    class Rejected(val code:Int,val info:Notice):Exception()
    fun response(status:Int,raw:JSONObject?):JSONObject {
        if(status in 200..299) return requireNotNull(raw)
        // A business error can accompany HTTP 400. An HTTP failure can never approve login.
        if(status in 400..499 && status!=429 && raw!=null && needsAction(raw.optInt("code"))) return raw
        return JSONObject().put("code",status)
    }
    // Null indicates an inconclusive check. Only an explicit double rejection invalidates a session.
    fun account(j:JSONObject):Long? {
        if(j.optInt("code") in listOf(301,401)) return 0
        if(j.optInt("code")!=200) return null
        val profile=j.optJSONObject("profile")?.optLong("userId")?.takeIf { it>0 }
        val account=j.optJSONObject("account")?.optLong("id")?.takeIf { it>0 }
        if(profile!=null && account!=null && profile!=account) return null
        val id=profile ?: account
        if(id!=null && id>0) return id
        return if(j.has("profile") && j.isNull("profile") && j.has("account") && j.isNull("account")) 0 else null
    }
    fun confirm(read:(String)->Long?):Long? {
        val one=read("w/nuser/account/get")
        if(one!=null && one>0) return one
        Thread.sleep(Profile.RECHECK_MS.toLong())
        val two=read("nuser/account/get")
        return two?.takeIf { it>0 || one==0L }
    }
    private fun accountCall(ctx:Context,session:String,path:String):JSONObject {
        val jar=CloudEapi.cookieMap(session)
        val data=JSONObject().put("csrf_token",jar["__csrf"].orEmpty())
        return CloudEapi.call(client,CloudEapi.Device.open(ctx),jar,path,data) {}.body
    }
    fun verify(ctx:Context,session:String)=confirm { path -> runCatching { account(accountCall(ctx,session,path)) }.getOrNull() }
    fun logout(ctx:Context,session:String) {
        val jar=CloudEapi.cookieMap(session)
        CloudEapi.call(client,CloudEapi.Device.open(ctx),jar,"logout",JSONObject().put("csrf_token",jar["__csrf"].orEmpty())) {}
    }
    fun cdn(raw:String):String?=runCatching {
        val url=URI(raw.replaceFirst(Regex("^http:"),"https:"))
        require(url.scheme=="https" && url.port in listOf(-1,443) && url.rawUserInfo==null && url.fragment==null)
        require(url.host.endsWith(".music.126.net") || url.host.endsWith(".music.163.com"))
        url.toASCIIString()
    }.getOrNull()
    fun parse(root:JSONObject,id:String,ms:Long):Link? {
        if(root.optInt("code")!=200) return null
        val data=root.optJSONArray("data") ?: return null
        if(data.length()!=1) return null
        val item=data.optJSONObject(0) ?: return null
        if(item.txt("id")!=id || item.optInt("code")!=200 || !item.isNull("freeTrialInfo") || item.optBoolean("trial") || item.optInt("trial")>0 || item.optBoolean("isTrial")) return null
        val duration=item.optLong("time")
        if(ms<=0 || duration>0 && abs(duration-ms)>1500) return null
        val url=cdn(item.txt("url")) ?: return null
        val format=item.txt("type").lowercase()
        val size=item.optLong("size")
        if(format !in setOf("mp3","flac","m4a") || size !in 1L..536870912L) return null
        val ttl=item.optLong("expi",300).coerceAtMost(1200)
        if(ttl<=5) return null
        return Link(url,size,format,ttl*1000)
    }
    class LoginRequired:Exception()
    fun resolve(id:String,ms:Long,quality:String,request:(String)->JSONObject):Link? {
        require(id.toLongOrNull()?.let { it>0 }==true)
        for(level in Profile.qualityChain(quality.ifEmpty { QualityPreference.get() })) {
            val j=request(level)
            if(j.optInt("code") in listOf(301,401)) throw LoginRequired()
            parse(j,id,ms)?.let { return it }
            if(j.optInt("code")!=200) break
        }
        return null
    }
    // Per search tap only. Never cancel the currently playing decoder's Range requests.
    class Lookup {
        private var request:Call?=null
        private var cancelled=false
        @Synchronized fun attach(call:Call) {
            if(cancelled) call.cancel() else request=call
        }
        @Synchronized fun cancel() {
            cancelled=true
            request?.cancel()
            request=null
        }
        @Synchronized fun finish() { request=null }
    }
    fun source(ctx:Context,session:String,id:String,ms:Long,quality:String,lookup:Lookup?=null,current:()->Boolean):Link? {
        val device=CloudEapi.Device.open(ctx)
        val jar=CloudEapi.cookieMap(session)
        return resolve(id,ms,quality) { level ->
            check(current())
            val format=if(level=="standard" || level=="exhigh") "mp3" else "flac"
            val data=JSONObject().put("ids","[$id]").put("level",level).put("encodeType",format)
                .put("https","true").put("csrf_token",jar["__csrf"].orEmpty())
            try {
                CloudEapi.call(client,device,jar,"song/enhance/player/url/v1",data) { lookup?.attach(it) }.body
            } finally { lookup?.finish() }
        }
    }
}
