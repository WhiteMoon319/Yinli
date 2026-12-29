package io.github.whitemoon319.yinli;

import java.util.List;
import dalvik.system.PathClassLoader;
import android.os.Looper;
import static io.github.whitemoon319.yinli.CatalogSmoke.check;

/** Inspect only the installed catalog models and methods. No connection to the host or its services. */
public final class CatalogHostSmoke {
    public static void main(String[] args){
        try{
            check(android.os.Process.myUid()==2000,"shell only");Looper.prepareMainLooper();
            var loader=new PathClassLoader(args[0],args[1],CatalogHostSmoke.class.getClassLoader());
            String base="com.tencent.qqmusic.",pkg=base+"fragment.search.",gson=base+"business.online.response.gson.";
            Class<?> row=loader.loadClass(gson+"SearchResultItemSongGson");
            var response=loader.loadClass(gson+"SearchResultRespGson");response.getField("body").getType().getField("itemSong");
            Class<?> item=loader.loadClass("com.tencent.qqmusicplayerprocess.songinfo.SongInfo");
            Class<?> ctrl=loader.loadClass(pkg+"h6");ctrl.getMethod("K0");ctrl.getMethod("w0");
            for(boolean modern:new boolean[]{true,false}) {
                String suffix=modern?"New":"";Class<?> fragment=loader.loadClass(pkg+"SearchSongFragment"+suffix);
                Class<?> view=loader.loadClass(pkg+"view.SearchSongView"+suffix);
                fragment.getDeclaredMethod(modern?"a4":"G3",response,int.class);
                fragment.getDeclaredMethod(modern?"q3":"o3");fragment.getDeclaredMethod("onDestroy");
                if(modern){fragment.getMethod("O3");view.getDeclaredMethod("setData",row,int.class);}
                else {loader.loadClass(base+"fragment.SearchBaseListFragment").getDeclaredField("b");view.getDeclaredMethod("setData",row,item,int.class);}
                check(view.getDeclaredField("R").getType()==row,"metadata slot");
                view.getConstructor(android.content.Context.class);
                check(view.getMethod("getResultInfoGson").getReturnType()==row,"late binding model");
                check(view.getMethod("getMSongInfo").getReturnType()==item,"visible song getter");
                var holder=view.getMethod("getViewHolder").getReturnType();holder.getMethod("a0");holder.getMethod("Z");
                System.out.println("PASS search tab and row methods "+fragment.getSimpleName());
            }
            var model=new SearchModel(row,loader.loadClass(base+"business.song.gson.k"),loader.loadClass(base+"business.song.gson.c"));
            var input=new CatalogSong("91827","测试项",List.of("甲","乙"),"示例专辑",211200,List.of());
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
