package io.github.whitemoon319.yinli;

import android.os.Looper;
import android.os.Parcel;
import android.os.Parcelable;
import dalvik.system.PathClassLoader;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import static io.github.whitemoon319.yinli.ServiceProbe.Op.*;

/** Real host model and API classes, fake service instance. No access to QQ's running queue. */
public final class QueueHostSmoke {
    static void check(boolean ok,String reason) { if(!ok) throw new AssertionError(reason); }
    static Field field(Class<?> type,String name) throws Exception {
        Field f=type.getDeclaredField(name); f.setAccessible(true);return f;
    }
    static Object copy(Object song,ClassLoader loader) {
        Parcel p=Parcel.obtain();
        try { p.writeParcelable((Parcelable)song,0); p.setDataPosition(0);return p.readParcelable(loader); }
        finally { p.recycle(); }
    }
    public static void main(String[] args) {
        try { exercise(args); } catch(Throwable t) {t.printStackTrace(System.out); System.exit(1);}
    }
    private static void exercise(String[] args) throws Exception {
        check(android.os.Process.myUid()==2000,"shell fixture only");
        Looper.prepareMainLooper();
        var loader=new PathClassLoader(args[0],args[1],QueueHostSmoke.class.getClassLoader());
        Class<?> lab=Class.forName("Probe"); field(lab,"loader").set(null,loader);
        var init=lab.getDeclaredMethod("initModel");init.setAccessible(true);init.invoke(null);
        var model=lab.getDeclaredMethod("model",int.class,String.class);model.setAccessible(true);
        var song=loader.loadClass("com.tencent.qqmusicplayerprocess.songinfo.SongInfo");
        var extra=loader.loadClass("com.tencent.qqmusiccommon.util.music.ExtraInfo");
        var api=loader.loadClass("com.tencent.qqmusic.common.ipc.d");
        var playlist=loader.loadClass("com.tencent.qqmusicplayerprocess.audio.playlist.MusicPlayList");
        var folder=new File(args[2]);
        var clip=new File(folder,"data/"+ServiceProbe.FILE);
        boolean alias=args[3].equals("service-alias");
        if(alias) check(!clip.getAbsoluteFile().equals(clip.getCanonicalFile()),"expected aliased cache");
        String[][] getters={{"mPath","m2"},{"mTitle","s3"},{"mArtist","h4"},{"mDuration","b2"},{"mId","I2"}};
        for(var pair:getters)field(Songs.class,pair[0]).set(null,song.getMethod(pair[1]));
        Targets t=new Targets();t.playModeMethod="getPlayMode";t.playSongMethod="getPlaySong";
        t.queueListMethod="getPlayListInActualPlay";t.queueFocusMethod="getPlayFocusInActualPlay";
        Object first=model.invoke(null,85201,folder+"/silent.mp3");
        Object second=model.invoke(null,85202,folder+"/silent.flac");
        var rows=new ArrayList<>(List.of(first,second));
        var writes=new int[2];
        Object fake=Proxy.newProxyInstance(loader,new Class[]{api},(proxy,m,a)->{
            switch(m.getName()) {
                case "getPlaylistSize":return rows.size();
                case "getPlayMode":return 102;
                case "getPlayFocusInActualPlay":return 0;
                case "getPlaySong":return first;
                case "getPlayListInActualPlay":return new ArrayList<>(rows);
                case "getPlaylist": {
                    var list=playlist.getConstructor(int.class,long.class).newInstance(13,0L);
                    playlist.getMethod("P1",List.class).invoke(list,rows);
                    return copy(list,loader);
                }
                case "getPlaylistType":return 13;
                case "isQPlayWifiDeviceConnected":case "isConnectedQPlayAuto":return false;
                case "addNextPlaySong":
                    check(extra.isInstance(a[1]),"missing ExtraInfo");
                    check(ServiceProbe.isTestSong(a[0]),"wrong title, ID or file");
                    writes[0]++;rows.add(1,copy(a[0],loader));return 0;
                case "eraseMultiSongs":
                    var requested=(List<?>)a[0];
                    check(requested.size()==1 && rows.get(1)==requested.get(0),"not the actual test object");
                    check(!((Boolean)a[1]) && !((Boolean)a[2]),"unexpected autoplay or missing-file flag");
                    writes[1]++;rows.remove(1);return null;
                default:throw new AssertionError("unexpected IPC "+m.getName());
            }
        });
        var host=new ServiceProbe.Host(t,api,song,extra,fake,clip,o->o==first,()->true);
        var manager=ServiceProbe.INSTANCE;
        var preview=manager.run(host,CHECK,"",()->true);
        check(preview.getNext()==INSERT && !clip.exists(),"check should not write");
        var added=manager.run(host,INSERT,preview.getStamp(),()->true);
        check(added.getInserted() && rows.size()==3 && ServiceProbe.isTestSong(rows.get(1)),"round trip");
        System.out.println("PASS real QQ API signatures, ExtraInfo, SongInfo and playlist parcel, read-only preview, mock insert");
        var l3=song.getMethod("L3");System.out.println("local L3 values "+l3.invoke(first)+" / "+l3.invoke(rows.get(1))+" / "+l3.invoke(second));
        check(Songs.duration(rows.get(1))==ServiceProbe.DURATION,"duration");
        System.out.println("checking MP3 header bytes="+clip.length());
        // app_process has no Application context for MediaMetadataRetriever. Check the actual
        // sample using QQ's decoder with no AudioTrack, focus request or session creation.
        field(lab,"libs").set(null,args[1]);
        var configure=lab.getDeclaredMethod("configure");configure.setAccessible(true);configure.invoke(null);
        var decoderClass=loader.loadClass("com.tencent.qqmusic.mediaplayer.codec.NativeDecoder");
        var decoder=decoderClass.getConstructor().newInstance();
        for (Object lib:(List<?>)decoderClass.getMethod("getNativeLibs").invoke(decoder)) {
            check(Boolean.TRUE.equals(lib.getClass().getMethod("load").invoke(lib)),"decoder dependency");
        }
        try {
            check((int)decoderClass.getMethod("init",String.class,boolean.class).invoke(decoder,clip.getPath(),false)==0,"init");
            long ms=(long)decoderClass.getMethod("getDuration").invoke(decoder);
            System.out.println("MP3 duration="+ms);check(Math.abs(ms-ServiceProbe.DURATION)<120,"clip duration");
            byte[] pcm=new byte[32768];long total=0;
            var decode=decoderClass.getMethod("decodeData",int.class,byte[].class);
            for (int step=0;step<2000;step++) {
                int count=(int)decode.invoke(decoder,pcm.length,pcm);
                if (count==0) break;
                check(count>0 && count<=pcm.length,"decode");
                for (int i=0;i<count;i++) check(pcm[i]==0,"non-silent sample");
                total+=count;
            }
            check(total>5100000 && total<5400000,"PCM duration");
            System.out.println("PCM silence bytes="+total);
        } finally {decoderClass.getMethod("release").invoke(decoder);}
        if (alias) {
            check(Songs.path(rows.get(1)).equals(clip.getCanonicalPath()),"insertion path not normalized");
            song.getMethod("h8",String.class).invoke(rows.get(1),clip.getAbsolutePath());
            check(Songs.path(rows.get(1)).equals(clip.getAbsolutePath()),"alias readback not exercised");
            System.out.println("PASS canonical insertion, equivalent QQ app-path readback");
        }
        var pending=manager.run(host,CHECK,"",()->true);
        check(pending.getNext()==REMOVE,"missing remove");
        manager.run(host,REMOVE,pending.getStamp(),()->true);
        check(rows.equals(List.of(first,second)) && Arrays.equals(writes,new int[]{1,1}),"wrong restore");
        System.out.println("PASS exact-item removal with two other local items, no playback commands, no queue replacement");
        // Verify QQ signatures against real host model classes but direct all IPC to our fixture.
        var from=loader.loadClass("com.tencent.qqmusicplayerprocess.servicenew.FromInfo");
        int normal=from.getField("value").getInt(from.getField("FROM_NORMAL").get(null));
        var selected=new int[]{0};
        var counts=new int[]{0,0};
        var state=new int[]{5};
        int focusLoss=from.getField("value").getInt(from.getField("FROM_AUDIOFOCUS").get(null));
        int noisy=from.getField("value").getInt(from.getField("FROM_BECOMING_NOISY").get(null));
        var action=new int[]{normal};
        var remote=new boolean[]{false};
        var reorder=new boolean[]{false};
        var inconsistent=new int[]{0};
        var wrong=new boolean[]{false};
        var additions=new int[]{0};
        Object playback=Proxy.newProxyInstance(loader,new Class[]{api},(proxy,m,a)->{
            switch(m.getName()) {
                case "addNextPlaySong":additions[0]++;rows.add(1,copy(a[0],loader));return 0;
                case "switchPos":selected[0]=(Integer)a[0];counts[0]++;check((Integer)a[1]==normal,"unrecognized source");return 0;
                case "getPlayPosition":return selected[0];
                case "getNormalSongByPos":{
                    int pos=(Integer)a[0];
                    if(pos==1 && wrong[0]) return copy(first,loader);
                    return copy(rows.get(pos),loader);
                }
                case "getPlayListInActualPlay":{
                    var view=new ArrayList<>(rows);
                    if(reorder[0])Collections.swap(view,0,1);
                    if(inconsistent[0]>0){view.remove(view.size()-1);inconsistent[0]--;}
                    return view;
                }
                case "getPlayFocusInActualPlay":return selected[0];
                case "getPlaySong":return copy(rows.get(selected[0]),loader);
                case "isQPlayWifiDeviceConnected":return remote[0];
                case "getPlayState":return state[0];
                case "getActionFrom":return action[0];
                case "getCurrTime":return 0L;
                case "resumeMusic":check((Integer)a[0]==normal && selected[0]==1 && state[0]==5,"wrong resume");
                    counts[1]++;state[0]=4;return 0;
                default:return m.invoke(fake,a);
            }
        });
        var found=new CatalogSong("900218","本地样本",List.of("测试歌手"),"测试专辑",30093L,List.of());
        var port=new CatalogQueue.Host(t,api,song,extra,playback,clip.getPath(),found,normal,key->kotlin.Unit.INSTANCE);
        var favoriteManager=loader.loadClass(CatalogFavorite.MANAGER);
        check(favoriteManager.getMethod("get").getReturnType()==favoriteManager && favoriteManager.getMethod("isILike",song).getReturnType()==boolean.class,"favorite query");
        check(favoriteManager.getMethod("addToILike",song).getReturnType()==int.class && favoriteManager.getMethod("deleteFromILike",song).getReturnType()==boolean.class,"favorite methods");
        var local=CatalogQueue.INSTANCE.localSong(song,found,clip.getCanonicalPath());
        check(Boolean.TRUE.equals(song.getMethod("w6").invoke(local)),"not a QQ local song");
        check(Songs.id(local)==CatalogQueue.INSTANCE.localId(found,clip.getCanonicalPath()) && Songs.id(local)!=900218L,"unsafe ID");
        System.out.println("PASS QQ native ILike signatures, local model and separate provider ID, no live write");
        var result=CatalogQueue.INSTANCE.submit(port,()->true);
        check(selected[0]==1 && rows.size()==3 && Songs.title(rows.get(1)).equals("本地样本"),"local submit "+result);
        check(Songs.id(rows.get(1))!=900218L,"used external ID as QQ ID");
        CatalogQueue.INSTANCE.submit(port,()->true);check(rows.size()==3,"duplicate local entry");
        check(Arrays.equals(counts,new int[]{1,1}) && state[0]==4,"missing or repeated resume");
        System.out.println("PASS actual QQ classes, mock switchPos, native resume signature and playing readback");
        selected[0]=0;state[0]=5;action[0]=focusLoss;
        CatalogQueue.INSTANCE.submit(port,()->true);
        check(Arrays.equals(counts,new int[]{2,1}),"resumed after focus loss");
        check(port.playback().getInterrupted(),"audio focus flag");
        action[0]=noisy;CatalogQueue.INSTANCE.submit(port,()->true);
        check(port.playback().getInterrupted() && counts[1]==1,"unexpected resume on disconnect");
        action[0]=normal;remote[0]=true;
        check(CatalogQueue.INSTANCE.submit(port,()->true).contains("投放"),"remote hint");
        check(Arrays.equals(counts,new int[]{2,1}) && rows.size()==3,"unexpected write");
        System.out.println("PASS QQ focus loss and QPlay routing exclusions with parcelled SongInfo");
        remote[0]=false;selected[0]=0;state[0]=5;reorder[0]=true;inconsistent[0]=1;
        CatalogQueue.INSTANCE.submit(port,()->true);
        check(selected[0]==1 && Arrays.equals(counts,new int[]{3,2}) && additions[0]==1,"service order or transient read");
        System.out.println("PASS restored display order, transient partial list, actual position confirmed before select");
        selected[0]=0;state[0]=5;wrong[0]=true;
        check(CatalogQueue.INSTANCE.submit(port,()->true).contains("正在更新"),"wrong indexed target");
        wrong[0]=false;inconsistent[0]=3;
        check(CatalogQueue.INSTANCE.submit(port,()->true).contains("正在更新"),"partial list");
        rows.add(rows.get(1));
        check(CatalogQueue.INSTANCE.submit(port,()->true).contains("多个相同"),"duplicate target");
        rows.remove(rows.size()-1);
        check(Arrays.equals(counts,new int[]{3,2}) && additions[0]==1,"wrote while ambiguous");
        System.out.println("PASS wrong target, persistent partial list and duplicates refuse writes with specific diagnostics");
        var marker=new File(folder,"data/cache/yinli-library/ne-stream-"+"b".repeat(40)+".mp3");
        check(marker.getParentFile().mkdirs(),"fixture directory");
        java.nio.file.Files.write(marker.toPath(),new byte[24576]);
        var restored=CatalogQueue.INSTANCE.localSong(song,found,marker.getCanonicalPath());
        song.getMethod("f9",String.class).invoke(restored,"重载后的显示名");
        song.getMethod("Y7",long.class).invoke(restored,0L);
        song.getMethod("h8",String.class).invoke(restored,"file://"+marker.getAbsolutePath());
        rows.set(1,copy(restored,loader));
        var stream=new CatalogQueue.Host(t,api,song,extra,playback,marker.getCanonicalPath(),found,normal,key->kotlin.Unit.INSTANCE);
        CatalogQueue.INSTANCE.submit(stream,()->true);
        check(selected[0]==1 && Arrays.equals(counts,new int[]{4,3}) && additions[0]==1,"stream not reused");
        song.getMethod("h8",String.class).invoke(rows.get(1),new File(folder,marker.getName()).getPath());
        check(CatalogQueue.INSTANCE.submit(stream,()->true).contains("路径不匹配"),"foreign marker");
        check(Arrays.equals(counts,new int[]{4,3}) && additions[0]==1,"untrusted marker write");
        System.out.println("PASS exact ticket path after local metadata change, alias and file URI, same filename outside cache denied");
        System.exit(0);
    }
}
