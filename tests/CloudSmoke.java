package io.github.whitemoon319.yinli;

import java.io.File;
import java.util.*;
import java.nio.file.Files;
import java.lang.reflect.Method;
import org.json.JSONObject;
import kotlin.Pair;
import dalvik.system.PathClassLoader;
import static io.github.whitemoon319.yinli.CatalogSmoke.check;

/** Offline only. Never supply a real token or request music here. */
public final class CloudSmoke {
    static final CloudApi api=CloudApi.INSTANCE;
    static JSONObject sample() throws Exception {
        return new JSONObject("{code:200,data:[{code:200,id:23,size:123456,time:45000,type:'mp3',url:'https://m.example.music.126.net/test.mp3'}]}");
    }
    static final CloudEapi eapi=CloudEapi.INSTANCE;
    static final List<JSONObject> sent=new ArrayList<>();
    static final List<String> sentPaths=new ArrayList<>();
    static String withCookie(String cookies,String body){return cookies+"\n---\n"+body;}
    static CloudApi.Round script(String... steps) {
        var queue=new ArrayDeque<String>(List.of(steps));
        var http=new okhttp3.OkHttpClient.Builder().addInterceptor(chain->{
            var req=chain.request();
            check(req.url().isHttps() && req.url().host().equals("interface.music.163.com") && req.method().equals("POST"),"eapi origin");
            var path=req.url().encodedPath();
            check(path.startsWith("/eapi/"),"eapi path");
            String uri="/api"+path.substring(5);
            check(req.header("User-Agent").startsWith("NeteaseMusic 9.0.90/5038"),"official UA");
            var cookie=req.header("Cookie");check(cookie!=null && cookie.contains("deviceId=") && cookie.contains("_ntes_nuid="),"device cookies");
            var buffer=new okio.Buffer();req.body().writeTo(buffer);
            String form=buffer.readUtf8();check(form.startsWith("params="),"encrypted form");
            String params=java.net.URLDecoder.decode(form.substring(7),"UTF-8");
            var clear=eapi.decrypt(uri,params);
            var header=clear.optJSONObject("header");check(header!=null,"header block");
            check(header.optString("appver").equals("9.0.90") && header.optString("versioncode").equals("140") && header.optString("os").equals("iPhone OS") && header.optString("osver").equals("16.2"),"client envelope");
            check(!header.optString("deviceId").isEmpty() && !header.optString("_ntes_nuid").isEmpty() && header.has("WNMCID") && header.has("requestId"),"device fields");
            sent.add(clear);sentPaths.add(path);
            check(!queue.isEmpty(),"unexpected request "+path);
            String raw=queue.remove();
            String cookies="",body=raw;
            int sep=raw.indexOf("\n---\n");if(sep>=0){cookies=raw.substring(0,sep);body=raw.substring(sep+5);}
            var rb=new okhttp3.Response.Builder().protocol(okhttp3.Protocol.HTTP_1_1).request(req).message("fixture").code(200);
            if(!cookies.isEmpty()) for(String c:cookies.split("\n")) rb.addHeader("Set-Cookie",c);
            return rb.body(okhttp3.ResponseBody.create(body,okhttp3.MediaType.get("application/json"))).build();
        }).build();
        return new CloudApi.Round(CloudEapi.Device.memory(),http);
    }
    static void rounds() throws Exception {
        sent.clear();sentPaths.clear();
        String key=withCookie("NMTID=fixture_nmtid; Path=/; Secure","{code:200,data:{uniKey:'offline_test_key'}}");
        try(var locked=script(key,"{code:801}","{code:802}",withCookie("MUSIC_U=ignored; Path=/","{code:8821}"))) {
            check(locked.start().equals("offline_test_key"),"eapi unikey");
            check(sentPaths.equals(List.of("/eapi/login/qrcode/unikey")),"key endpoint");
            check(sent.get(0).getInt("type")==3,"app qr type");
            check(locked.poll()==801 && locked.poll()==802,"scan progression");
            check(locked.poll()==8821,"confirmed on phone but rejected");
            check(locked.session().isEmpty(),"no session on 8821");
            check(sentPaths.equals(List.of("/eapi/login/qrcode/unikey","/eapi/login/qrcode/client/login","/eapi/login/qrcode/client/login","/eapi/login/qrcode/client/login")),"poll endpoint");
            var poll=sent.get(1);check(poll.getString("key").equals("offline_test_key") && poll.getInt("type")==3,"poll payload");
            var h=poll.getJSONObject("header");check(h.getString("NMTID").equals("fixture_nmtid"),"NMTID carried forward");
            try { locked.poll();throw new AssertionError("extra poll"); } catch(IllegalStateException expected) {}
        }
        System.out.println("PASS EAPI envelope, AES/MD5 params, stable device, NMTID, 801/802/8821 terminal, no extra poll");
        try(var ok=script(withCookie("NMTID=fixture_nmtid; Path=/","{code:200,unikey:'offline_key_2'}"),withCookie("MUSIC_U=fixture; Path=/; HttpOnly","{code:803}"),"{code:200,account:{id:42}}")) {
            ok.start();check(ok.poll()==803,"confirmed");
            check(ok.session().contains("MUSIC_U=fixture") && ok.verifyAccount()==42L,"header verified");
        }
        try(var ok=script("{code:200,unikey:'offline_key_2'}","{code:803,data:{cookie:['MUSIC_U=fixture; Path=/','__csrf=test','extra=ignored']}}","{code:200}","{code:200}","{code:200,profile:{userId:42}}")) {
            ok.start();check(ok.poll()==803 && ok.session().contains("MUSIC_U=fixture") && ok.session().contains("__csrf=test"),"body cookies");
            check(ok.verifyAccount()==null && ok.verifyAccount()==42L,"retry verification only");
            ok.close();check(ok.session().isEmpty(),"dismiss");
        }
        try(var denied=script("{code:200,unikey:'offline_key_2'}","{code:803,cookie:'MUSIC_U=fixture'}","{code:8821}")) {
            denied.start();denied.poll();
            try { denied.verifyAccount();throw new AssertionError("verification accepted"); }
            catch(Exception expected) { check(expected instanceof CloudApi.Rejected && ((CloudApi.Rejected)expected).getCode()==8821,"verification refusal"); }
        }
        try(var empty=script("{code:200,unikey:'offline_key_2'}","{code:803}")) {
            empty.start();check(empty.poll()==803 && empty.session().isEmpty(),"no session");
        }
        var dev=CloudEapi.Device.memory();var a=CloudEapi.INSTANCE.header(dev,Map.of());var b=CloudEapi.INSTANCE.header(dev,Map.of());
        check(a.getString("deviceId").equals(b.getString("deviceId")) && a.getString("deviceId").matches("[a-z0-9]{16}") && a.getString("WNMCID").equals(b.getString("WNMCID")) && a.getString("_ntes_nuid").matches("[0-9a-f]{32}"),"stable identity");
        System.out.println("PASS 803 cookie formats, account check, verify-only retry, refusal and missing session");
    }
    static void challenges() throws Exception {
        String start="{code:200,unikey:'synthetic_only'}";
        String page="https://st.music.163.com/encrypt-pages?qrCode=offline-only";
        JSONObject gate=new JSONObject().put("code",8821).put("data",new JSONObject().put("verifyUrl",page));
        JSONObject help=new JSONObject().put("code",8821).put("redirectUrl","https://qa-yyy.igame.163.com/anquanhuanjingfengxian");
        check(api.notice(help).getReason()==CloudApi.Reason.SECURITY_HELP && api.notice(help).getVerification()==null,"help cannot sign in");
        check(api.notice(new JSONObject()).getReason()==CloudApi.Reason.UNKNOWN,"unknown reason");
        check(api.notice(new JSONObject().put("msg","需要行为验证码验证")).getReason()==CloudApi.Reason.DEVICE_CHECK,"safety prompt");
        check(api.notice(new JSONObject().put("message","请切换其他登录方式或升级新版本再试").put("verifyUrl",page)).getVerification()==null,"terminal login change");
        for(String invalid:List.of(page.replace("https:","http:"),page.replace("163.com","163.com.invalid"),page.replace("st.","user@st."),
            page.replace("/encrypt-","/other/../encrypt-"),page.replace(".com/",".com:444/"),page+"#fragment",page+"%0d%0a",page+"x".repeat(1650))) {
            check(api.notice(new JSONObject().put("code",8821).put("verifyUrl",invalid)).getVerification()==null,"untrusted page");
        }
        check(api.response(400,gate).optInt("code")==8821 && api.response(429,gate).optInt("code")==429,"HTTP rejection");
        check(api.response(403,new JSONObject().put("code",803)).optInt("code")==403,"HTTP error with 803");
        check(api.account(new JSONObject("{code:200,profile:{userId:42},account:{id:43}}"))==null,"account conflict");
        System.out.println("PASS login error categories, challenge URL allowlist, HTTP rejection and mismatched identities");
        try(var r=script(start,"{code:802}",gate.toString(),"{code:803,cookie:'MUSIC_U=fixture'}","{code:200,profile:{userId:42},account:{id:42}}")) {
            r.start();check(r.poll()==802 && r.poll()==8821,"scan then challenge");
            check(page.equals(r.getIssue().getVerification()) && r.session().isEmpty(),"challenge pending");
            try { r.poll();throw new AssertionError("auto-resumed"); } catch(IllegalStateException expected) {}
            check(r.resumeAfterVerification() && !r.resumeAfterVerification(),"single action");
            check(r.session().isEmpty() && r.poll()==803 && r.verifyAccount()==42L,"new 803 and matching account required");
        }
        try(var r=script(start,gate.toString(),gate.toString())) {
            r.start();r.poll();check(r.resumeAfterVerification() && r.poll()==8821 && !r.resumeAfterVerification() && r.session().isEmpty(),"no loop");
        }
        try(var r=script(start,help.toString())) {
            r.start();check(r.poll()==8821 && !r.resumeAfterVerification() && r.session().isEmpty(),"help link terminal");
        }
        try(var r=script(start,gate.toString())) {
            r.start();r.poll();r.close();check(!r.resumeAfterVerification() && r.getIssue()==null,"stale action");
        }
        try(var r=script(start,gate.toString(),"{code:803}")) {
            r.start();r.poll();r.resumeAfterVerification();check(r.poll()==803 && r.session().isEmpty(),"no stale session");
        }
        System.out.println("PASS manual verification, no automatic replay, fresh 803 required, repeated rejection and cancellation");
    }
    static void rules() throws Exception {
        challenges();
        rounds();
        var session=CloudSession.INSTANCE;
        var account=new CloudSession.Account("fixture",123456L,"old");
        check(session.status(()->null)==CloudSession.Status.EMPTY,"empty");
        check(session.status(()->{throw new IllegalStateException();})==CloudSession.Status.ERROR,"unreadable");
        check(session.status(()->account)==CloudSession.Status.SAVED,"saved");
        session.verified(account,null);
        check(session.status(()->account)==CloudSession.Status.SAVED,"transient");
        session.verified(account,0L);
        check(session.status(()->account)==CloudSession.Status.INVALID,"invalid");
        check(session.status(()->new CloudSession.Account("fixture",123456L,"new"))==CloudSession.Status.SAVED,"fresh");
        session.verified(account,123456L);
        check(session.status(()->account).getLabel().equals("已登录"),"label");
        System.out.println("PASS account indicator, sign out, transient failure, expired, fresh and unreadable");
        var options=HostOptions.INSTANCE;
        for(String k:new String[]{"cookie","uid","song","manual.x","token","unrelated"})check(options.value(k,"true")==null,k);
        check(options.value("homeShelfCount","11")==null && options.value("homeSongCount","12").equals(12),"bounds");
        check(options.value("playerOrientation","2").equals(2) && options.value("playerOrientation","4")==null,"orientation");
        check(options.value("homeSections","歌单,歌单")==null && options.value("homeSections","歌单,快捷入口")!=null,"order");
        check(options.value("stageTone","ice")!=null && options.value("stageBackground","monet")!=null && options.value("lyricStyle","invalid")==null,"stage");
        check(options.value("actions","收藏")==null && options.value("actions","播放,队列")!=null,"controls");
        check(options.value("cloudQuality","high")!=null && options.value("cloudQuality","master")==null,"quality");
        System.out.println("PASS panel options, types, limits, sorting and excluded keys");
        var q=new CloudApi.Poll();
        check(q.step(801)==801 && q.step(-1)==-1 && q.step(-1)==-1 && q.step(802)==802 && q.step(803)==803,"poll");
        check(q.step(801)==0,"terminal");
        q=new CloudApi.Poll();check(q.step(802)==802 && q.step(8821)==8821 && q.step(803)==0,"no retry on 8821");
        q=new CloudApi.Poll();check(q.step(-1)==-1 && q.step(-1)==-1 && q.step(-1)==0,"temporary network errors");
        check(new CloudApi.Poll().step(800)==800 && new CloudApi.Poll().step(429)==0,"expiration and rate limit");
        var img=CloudLogin.INSTANCE.qr("fake-non-login-example");
        check(img.getWidth()>200 && img.getPixel(0,0)==-1 && img.getPixel(32,32)==0xff000000,"qr margin");img.recycle();
        check(api.account(new JSONObject("{code:200,account:null,profile:null}"))==0L && api.account(new JSONObject("{code:200}"))==null,"unknown");
        check(api.account(new JSONObject("{code:200,profile:{userId:998877}}"))==998877L,"profile");
        check(api.confirm(p->p.startsWith("w/")?0L:99L)==99L && api.confirm(p->0L)==0L && api.confirm(p->p.startsWith("w/")?0L:null)==null,"account recheck");
        System.out.println("PASS QR bitmap, status 800-803, transient limit, account loss recheck");
        JSONObject good=sample(),trial=sample();trial.getJSONArray("data").getJSONObject(0).put("freeTrialInfo",new JSONObject().put("end",30));
        check(api.parse(good,"23",45000)!=null && api.parse(good,"24",45000)==null && api.parse(good,"23",40000)==null,"recording match");
        var tried=new ArrayList<String>();
        var link=api.resolve("23",45000,"",level->{tried.add(level);return level.equals("standard")?good:trial;});
        check(link!=null && tried.equals(List.of("exhigh","standard")),"quality fallback");
        check(api.resolve("23",45000,"hires",level->trial)==null,"trial fallback");
        JSONObject denied=new JSONObject("{code:401}");
        try {api.resolve("23",45000,"high",level->denied);throw new AssertionError("401 accepted");}catch(Exception e){check(e instanceof CloudApi.LoginRequired,"auth");}
        for(String raw:List.of("https://m.music.126.net.evil.example/test","file:///tmp/a","https://a:b@m.music.126.net/test","https://example.org/","http://localhost/"))check(api.cdn(raw)==null,"cdn");
        System.out.println("PASS authenticated source selection, trial rejection, 401, duration, ID and CDN checks");
        var ticket=new JSONObject().put("tag","fixture").put("id","23").put("ms",45000L).put("size",700000L)
            .put("quality","high").put("until",60000L).put("url","https://fixture.music.126.net/example.mp3");
        check(session.reusableTicket(ticket,"fixture","23",45000L,"high",30000L),"valid ticket");
        check(!session.reusableTicket(ticket,"other","23",45000L,"high",0L) && !session.reusableTicket(ticket,"fixture","24",45000L,"high",0L),"session or song");
        check(!session.reusableTicket(ticket,"fixture","23",45000L,"hires",0L) && !session.reusableTicket(ticket,"fixture","23",45000L,"high",30001L),"quality or expiration");
        check(!session.reusableTicket(ticket,"fixture","23",45001L,"high",0L),"duration");
        System.out.println("PASS ticket reuse isolated by session, recording, duration, quality and TTL");
        var metadata=new JSONObject("{code:200,songs:[{id:99,al:{picUrl:'https://fixture.music.126.net/album.jpg'}}]}");
        check(NeteaseClient.parseCover(metadata,99).endsWith("album.jpg") && NeteaseClient.parseCover(metadata,100)==null,"exact cover ID");
        check(NeteaseClient.parseExact(metadata)==null,"no lyrics on art-only response");
        var lyric=NeteaseClient.parseExact(new JSONObject("{code:200,lrc:{lyric:'[00:01.000]fixture'},tlyric:{lyric:'[00:01.000]example'}}"));
        check(lyric!=null && lyric.lrc.contains("fixture") && lyric.tlyric.contains("example") && lyric.coverUrl==null,"lyrics without image");
        check(NeteaseClient.parseExact(new JSONObject("{code:404,lrc:{lyric:'ignored'}}"))==null,"error response");
        System.out.println("PASS exact lyrics with translation, cover without lyrics, mismatched recording and errors");
        var lookup=new CloudApi.Lookup();
        var dummy=new okhttp3.Request.Builder().url("https://fixture.invalid/unused").build();
        var obsolete=api.getClient().newCall(dummy);
        var other=api.getClient().newCall(dummy);
        lookup.attach(obsolete);lookup.cancel();lookup.cancel();
        check(obsolete.isCanceled() && !other.isCanceled(),"cancel scope");
        var late=api.getClient().newCall(dummy);lookup.attach(late);
        check(late.isCanceled(),"lookup cancelled before registration");
        var completed=new CloudApi.Lookup();completed.attach(other);completed.finish();completed.cancel();
        check(!other.isCanceled(),"finished call retained");
        System.out.println("PASS source lookup cancellation isolated from other calls, late attach and completion");
        var ranges=new ArrayList<String>();
        int[] count={0};var cache=new CloudStream.Blocks(700000L,(offset,n)->{ ranges.add(offset+":"+n);count[0]++;byte[] b=new byte[n];Arrays.fill(b,(byte)(offset/262144));return b; });
        byte[] b=new byte[80];
        check(cache.read(0,b,0,1)==1 && cache.read(65535,b,0,12)==1 && cache.read(65536,b,0,1)==1,"startup boundary");
        check(ranges.equals(List.of("0:65536","65536:196608")),"first window");
        check(cache.read(262140,b,0,50)==4 && cache.read(262144,b,4,46)==46 && b[4]==1,"boundary");
        check(cache.read(500,b,0,1)==1 && count[0]==3,"repeated header should be cached");
        check(cache.read(699999,b,0,3)==1 && b[0]==2 && cache.read(700000,b,0,1)==-1,"seek, EOF");
        check(cache.read(500,b,0,1)==1 && count[0]==4,"recent header lost");
        check(cache.read(65536,b,0,1)==1 && count[0]==5,"expected eviction to enforce 512 KiB");
        System.out.println("PASS startup ranges share the 512 KiB cache, LRU retention and eviction");
        System.out.println("PASS repeated reads, cross-block offsets, bounded final block and EOF");
    }
    // Only serve the generated sample over loopback. No external DNS or network access.
    static final class LocalRanges implements AutoCloseable {
        final java.net.ServerSocket server;
        final okhttp3.OkHttpClient http;
        final Thread worker;
        volatile int requests;
        volatile Throwable failure;
        LocalRanges(byte[] bytes) throws Exception {
            server=new java.net.ServerSocket(0,4,java.net.InetAddress.getByName("127.0.0.1"));
            final String path="/"+UUID.randomUUID();
            http=api.getClient().newBuilder().proxy(java.net.Proxy.NO_PROXY).addInterceptor(chain->{
                var req=chain.request();
                check(req.url().host().equals("fixture.music.126.net") && req.header("Cookie")==null,"CDN request");
                check("identity".equals(req.header("Accept-Encoding")),"raw ranges");
                return chain.proceed(req.newBuilder().url("http://127.0.0.1:"+server.getLocalPort()+path).build());
            }).build();
            worker=new Thread(()->{
                while(!server.isClosed()) try(var socket=server.accept()) {
                    socket.setSoTimeout(2000);
                    var in=new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream(),java.nio.charset.StandardCharsets.US_ASCII));
                    check(("GET "+path+" HTTP/1.1").equals(in.readLine()),"route");
                    int start=-1,end=-1;
                    for(int i=0;i<30;i++) {
                        String line=in.readLine();if(line==null || line.isEmpty()) break;
                        if(line.startsWith("Range: bytes=")) {
                            var parts=line.substring(13).split("-");start=Integer.parseInt(parts[0]);end=Integer.parseInt(parts[1]);
                        }
                    }
                    check(start>=0 && start<=end && end<bytes.length && end-start<262144,"byte range");
                    requests++;
                    var out=socket.getOutputStream();
                    out.write(("HTTP/1.1 206 Partial Content\r\nContent-Length: "+(end-start+1)+"\r\nContent-Range: bytes "+start+"-"+end+"/"+bytes.length+"\r\nConnection: close\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                    out.write(bytes,start,end-start+1);
                } catch(Throwable t) { if(!server.isClosed()) failure=t;break; }
            });worker.setDaemon(true);worker.start();
        }
        public void close() throws Exception {server.close();worker.join(3000);if(failure!=null)throw new AssertionError(failure);}
    }
    // Use QQ's own fileCanPlay before exercising the factory. A temp path outside
    // /com.tencent.qqmusic/ would skip the minimum-length test on this release.
    static File preflight(ClassLoader cl,File cache,String ext) throws Exception {
        var manager=cl.loadClass("com.tencent.qqmusicplayerprocess.audio.d");
        var instance=manager.getMethod("e").invoke(null);
        var accept=manager.getMethod("c",String.class);
        File dir=new File(cache,"yinli-library");check(dir.isDirectory() || dir.mkdirs(),"fixture cache");
        File marker=new File(dir,"ne-stream-"+"a".repeat(40)+"."+ext);
        String path=marker.getPath();
        check(path.contains("/com.tencent.qqmusic/"),"QQ internal path");
        for(int n:new int[]{454,20479,20480}) {
            Files.write(marker.toPath(),new byte[n]);
            check(accept.invoke(instance,path).equals(n>=20480),"QQ fileCanPlay at "+n);
        }
        var s=CloudSession.INSTANCE;
        var generator=javax.crypto.KeyGenerator.getInstance("AES");generator.init(128);
        var key=generator.generateKey();
        var stub=new JSONObject().put("tag","test").put("title","自制样本").put("size",456789);
        var ciphertext=s.seal(marker.getName(),stub,key);
        check(ciphertext.length==24576,"ticket size");
        check(s.unseal(marker.getName(),ciphertext,key).toString().equals(stub.toString()),"padded ticket");
        var account=s.seal("yinli-ne-session",stub,key);
        check(account.length==stub.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length+28,"account changed");
        check(s.unseal("yinli-ne-session",account,key).toString().equals(stub.toString()),"plain JSON envelope");
        byte[] changed=ciphertext.clone();changed[20000]^=1;
        try {s.unseal(marker.getName(),changed,key);throw new AssertionError("unauthenticated padding");}
        catch(Exception expected){check(expected instanceof javax.crypto.BadPaddingException,"tag check");}
        Files.write(marker.toPath(),ciphertext);
        check(Boolean.TRUE.equals(accept.invoke(instance,path)),"QQ rejected new ticket");
        System.out.println("PASS QQ fileCanPlay "+ext+" rejected 454/20479, accepted 20480/24576, authenticated ticket");
        return marker;
    }
    // Run the queue logic against a muted, isolated CommonPlayer, never QQ's live service.
    static void autoplay(Object player,String ext) throws Exception {
        var type=player.getClass();
        type.getMethod("setVolume",float.class,float.class).invoke(player,0f,0f);
        var items=List.of(new CatalogQueue.Row(41,41,false),new CatalogQueue.Row(42,42,true));
        var port=new CatalogQueue.Port(){
            int index,resumes;
            Object call(String name){
                try{return type.getMethod(name).invoke(player);}catch(Exception e){throw new AssertionError(name,e);}
            }
            public CatalogQueue.State snapshot(){return new CatalogQueue.State(items,index,102,0);}
            public int append(){throw new AssertionError("already queued");}
            public int select(int n){index=n;call("pause");return 0;}
            public int normalSource(){return 7;}
            public CatalogQueue.Playback playback(){
                int state=(int)call("getPlayerState");
                long ms=(long)call("getCurrentPosition");
                return new CatalogQueue.Playback(state,7,false,ms);
            }
            public int resume(){resumes++;call("start");return 0;}
        };
        String result=CatalogQueue.INSTANCE.submit(port,()->true);
        var read=port.playback();
        check(port.resumes==1 && read.getState()==4,"resume "+ext+" "+read+" "+result);
        long start=read.getMs();
        for(int i=0;i<40 && read.getMs()<=start+100;i++){Thread.sleep(50);read=port.playback();}
        check(read.getState()==4 && read.getMs()>start+100,"stalled "+read);
        CatalogQueue.INSTANCE.submit(port,()->true);
        check(port.resumes==1 && port.playback().getState()==4,"second tap");
        System.out.println("PASS QQ muted CommonPlayer "+ext+" prepare, pause, queue resume once, position "+start+" -> "+read.getMs()+" ms");
    }
    static void decode(ClassLoader cl,String root,String ext) throws Exception {
        final String p="com.tencent.qqmusic.mediaplayer.";
        File f=new File(root,"marker."+ext);byte[] bytes=Files.readAllBytes(f.toPath());
        File cache=new File(root,"data/com.tencent.qqmusic/cache").getCanonicalFile();
        File marker=preflight(cl,cache,ext);
        var stream=CloudStream.INSTANCE;
        var ctx=new android.content.ContextWrapper(null){@Override public File getCacheDir(){return cache;}};
        var maker=cl.loadClass(Yinli.discovered.catalog(ext.equals("mp3")?"fileFactory":"subFactory")).getConstructor(String.class,int.class);
        var original=maker.newInstance(marker.getPath(),0);
        var replacement=CloudStream.replaceLocal(ctx,cl,original);
        check(replacement!=null,"local factory replaced");
        var realSource=cl.loadClass(p+"upstream.IDataSourceFactory").getMethod("createDataSource").invoke(replacement);
        var audioType=cl.loadClass(p+"upstream.IDataSource").getMethod("getAudioType").invoke(realSource);
        check(((Enum<?>)audioType).name().equalsIgnoreCase(ext),"type from stream metadata");
        check(CloudStream.replaceLocal(ctx,cl,maker.newInstance(f.getPath(),0))==null,"ordinary local preserved");
        check(stream.marker(cache,new File(cache,marker.getName()).getPath())==null && stream.localPath(new Object())==null,"foreign paths ignored");
        var exact=stream.marker(cache,stream.localPath(original));check(marker.equals(exact),"ticket path");
        var link=new CloudApi.Link("https://fixture.music.126.net/sample."+ext,bytes.length,ext,60000L);
        try(var network=new LocalRanges(bytes)) {
        int[] loads={0};
        Object factory=stream.factory(cl,exact.getPath(),()->new Pair<>((long)bytes.length,new CloudStream.Blocks(bytes.length,(start,n)->{
            loads[0]++;return stream.range(link,start,n,network.http);
        })));
        var iface=cl.loadClass(p+"upstream.IDataSourceFactory");
        cl.loadClass(p+"CommonPlayer").getMethod("setDataSource",iface);
        var source=iface.getMethod("createDataSource").invoke(factory);
        var type=cl.loadClass(p+"codec.NativeDecoder");var decoder=type.getConstructor().newInstance();
        for(Object lib:(List<?>)type.getMethod("getNativeLibs").invoke(decoder)) {
            var load=lib.getClass().getMethod("load");load.setAccessible(true);check(Boolean.TRUE.equals(load.invoke(lib)),"load");
        }
        type.getMethod("init",cl.loadClass(p+"upstream.IDataSource")).invoke(decoder,source);
        try {
            var digest=java.security.MessageDigest.getInstance("SHA-256");
            int total=0;var read=type.getMethod("decodeData",int.class,byte[].class);byte[] buffer=new byte[65536];
            for(int k=0;k<2000;k++){int n=(int)read.invoke(decoder,buffer.length,buffer);if(n<=0) break;digest.update(buffer,0,n);total+=n;}
            var sha=String.format("%064x",new java.math.BigInteger(1,digest.digest()));
            check(total>3000000 && loads[0]>=2 && network.requests==loads[0],"HTTP decode");
            check(marker.length()==24576,"ticket overwritten");
            if(ext.equals("flac")) check(sha.equals("bee5c566f686aedb5aa285cb9e4a137b7b5127de8b63481cf3b384822e4042e9"),"PCM");
            System.out.println("PASS QQ native "+ext+" blocks="+loads[0]+" pcm="+total+" sha="+sha);
        } finally {type.getMethod("release").invoke(decoder);}
        System.out.println("PASS QQ local factory and loopback HTTP 206 "+ext+" requests="+network.requests);
        var playerType=cl.loadClass(p+"CommonPlayer");
        Object player=playerType.getConstructor().newInstance();
        var callback=cl.loadClass(p+"PlayerListenerCallback");
        var listener=java.lang.reflect.Proxy.newProxyInstance(cl,new Class[]{callback},(obj,method,args)->{
            switch(method.getName()) {
                case "equals": return obj==args[0];
                case "hashCode": return System.identityHashCode(obj);
                case "toString": return "Fixture";
                case "onError": System.out.println("prepare onError "+Arrays.toString(Arrays.copyOfRange(args,1,args.length)));break;
                case "onPrepared": System.out.println("prepare callback");break;
            }
            return null;
        });
        playerType.getMethod("setPlayerListenerCallback",callback).invoke(player,listener);
        int before=network.requests;
        try {
            playerType.getMethod("setDataSource",iface).invoke(player,factory);
            playerType.getMethod("setPlayLocalPath",String.class).invoke(player,exact.getPath());
            playerType.getMethod("prepare").invoke(player);
            int state=0;
            for(int i=0;i<80;i++) {
                state=(int)playerType.getMethod("getPlayerState").invoke(player);
                if(state==3 || state==9) break;
                Thread.sleep(100);
            }
            int duration=(int)playerType.getMethod("getDuration").invoke(player);
            check(state==3 && Math.abs(duration-18000)<180 && network.requests>before,"CommonPlayer prepare "+state+" duration="+duration);
            check(CloudStream.INSTANCE.localPath(factory)==null,"unexpected recursion");
            System.out.println("PASS QQ CommonPlayer prepared "+ext+" duration="+duration+" ms requests="+(network.requests-before));
            autoplay(player,ext);
        } finally {playerType.getMethod("release").invoke(player);}
        }
    }
    public static void main(String[] args) {
        try {
            check(android.os.Process.myUid()==2000,"shell only");
            var cl=new PathClassLoader(args[0],args[1],CloudSmoke.class.getClassLoader());
            var targets=CatalogHostSmoke.discover(args);
            if(args[3].equals("cloud-model")) {
                var ctx=LyricsSmoke.testContext();
                String path="com.tencent.qqmusic.fragment.morefeatures.settings.";
                var pkg=cl.loadClass(targets.catalog("settingsOwner"));var base=cl.loadClass(targets.catalog("settingsBase"));
                check(pkg.getSuperclass()==base,"settings base");base.getDeclaredMethod("onCreate");base.getDeclaredMethod("rebuildSetting");
                base.getDeclaredField(targets.catalog("settingsList"));base.getDeclaredField(targets.catalog("settingsContext"));
                var model=cl.loadClass(path+"base.Setting");
                var rows=new ArrayList<Object>();
                for(int rebuild=0;rebuild<2;rebuild++) {
                    rows.clear();HostSettings.insert(cl,ctx,rows);HostSettings.insert(cl,ctx,rows);
                    check(rows.size()==1,"single row");Object first=rows.get(0);
                    check(model.getMethod("getType").invoke(first).equals(2) && "音璃设置".equals(model.getMethod("getTitleText").invoke(first)),"settings row");
                    check(model.getMethod("getOnClickListener").invoke(first)!=null,"click");
                }
                System.out.println("PASS QQ Setting.Builder, native type 2 row, no duplicate on rebuild");
                System.exit(0);
            }
            check(args[3].equals("cloud-player"),"unknown mode");
            // ActivityThread.systemMain creates a system context with an attribution
            // that does not match shell. Keep the audio fixture in its own process.
            android.os.Looper.prepareMainLooper();
            var probe=Class.forName("Probe");
            for(String k:List.of("loader","libs")) {var field=probe.getDeclaredField(k);field.setAccessible(true);field.set(null,k.equals("loader")?cl:args[1]);}
            var modelInit=probe.getDeclaredMethod("initModel");modelInit.setAccessible(true);modelInit.invoke(null);
            var init=probe.getDeclaredMethod("configure");init.setAccessible(true);init.invoke(null);
            preflight(cl,new File(args[2],"data/com.tencent.qqmusic/cache").getCanonicalFile(),"m4a");
            new Thread(()->{
                try {
                    Thread.currentThread().setContextClassLoader(cl);
                    decode(cl,args[2],"mp3");decode(cl,args[2],"flac");System.exit(0);
                } catch(Throwable t){t.printStackTrace(System.out);System.exit(1);}
            },"FixturePlayer").start();
            android.os.Looper.loop();
        } catch(Throwable t){t.printStackTrace(System.out);System.exit(1);}
    }
}
