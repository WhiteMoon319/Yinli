package io.github.whitemoon319.yinli;

import java.util.List;
import dalvik.system.PathClassLoader;
import android.os.Looper;
import static io.github.whitemoon319.yinli.CatalogSmoke.check;

/** Inspect only the installed catalog models and methods. No connection to the host or its services. */
public final class CatalogHostSmoke {
    static Targets discover(String[] args) {
        var file=new java.io.File(args[2],"targets.txt");
        var result=file.exists()?Targets.load(file):TargetDiscovery.scanApks(new java.io.File[]{new java.io.File(args[0])},null);
        check(result!=null && !result.scanIncomplete,"invalid host scan");
        Yinli.discovered=Targets.merge(Targets.legacy(),result);
        return Yinli.discovered;
    }
    public static void main(String[] args){
        try{
            check(android.os.Process.myUid()==2000,"shell only");Looper.prepareMainLooper();
            var loader=new PathClassLoader(args[0],args[1],CatalogHostSmoke.class.getClassLoader());
            String base="com.tencent.qqmusic.",pkg=base+"fragment.search.",gson=base+"business.online.response.gson.";
            Class<?> row=loader.loadClass(gson+"SearchResultItemSongGson");
            var response=loader.loadClass(gson+"SearchResultRespGson");response.getField("body").getType().getField("itemSong");
            Class<?> item=loader.loadClass("com.tencent.qqmusicplayerprocess.songinfo.SongInfo");
            var t=discover(args);
            for(boolean modern:new boolean[]{true,false}) {
                String key=modern?"modern":"classic";
                check(t.searchReady(modern),"incomplete "+key);
                Class<?> fragment=loader.loadClass(t.catalog(key+"Fragment"));
                Class<?> view=loader.loadClass(t.catalog(key+"Row"));
                fragment.getDeclaredMethod(t.catalog(key+"Load"),response,int.class);
                fragment.getDeclaredMethod(t.catalog(key+"Clear"));fragment.getDeclaredMethod("onDestroy");
                if(modern) view.getDeclaredMethod("setData",row,int.class);
                else view.getDeclaredMethod("setData",row,item,int.class);
                view.getConstructor(android.content.Context.class);
                check(view.getMethod("getResultInfoGson").getReturnType()==row,"late binding model");
                check(view.getMethod("getMSongInfo").getReturnType()==item,"visible song getter");
                new SearchAccess(t,loader,modern,fragment,view,row);
                System.out.println("PASS discovered search tab, query, row and labels "+fragment.getSimpleName());
            }
            var model=new SearchModel(row);
            var input=new CatalogSong("91827","测试项",List.of("甲","乙"),"示例专辑",211200,List.of(), null);
            Object display=model.local(input);var pair=model.labels(display);
            check(pair.getFirst().equals("测试项") && pair.getSecond().equals("甲 / 乙 - 示例专辑"),"label binding");
            check(model.key(display)==null && row.getField("id").getLong(display)==0L,"foreign ID leaked");
            row.getField("id").setLong(display,91827L);
            var qq=model.read(display);check(qq.getId().equals("qq:91827") && qq.getMs()==211000,"QQ catalog parsing");
            check(CatalogSearch.INSTANCE.plan(List.of(qq),List.of(input)).get(qq.getId()).getAlternative()==input,"same song group");
            System.out.println("PASS real QQ result model: title, artists, album, duration, split platform IDs and grouping");
            System.exit(0);
        }catch(Throwable t){t.printStackTrace(System.out);System.exit(1);}
    }
}
