package io.github.whitemoon319.yinli;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import kotlin.Unit;
import org.json.JSONObject;
import static io.github.whitemoon319.yinli.CatalogSmoke.check;

/** Render production Views in app_process. Only synthetic account states are used. */
public final class HostScreenSmoke {
    static View find(View v,String s) {
        if(s.contentEquals(String.valueOf(v.getContentDescription())) || v instanceof TextView t && s.contentEquals(t.getText()))return v;
        if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++) {View match=find(group.getChildAt(i),s);if(match!=null)return match;}
        return null;
    }
    static void click(View v,String text){
        View hit=find(v,text);check(hit!=null,"missing "+text);
        while(!hit.isClickable() && hit.getParent() instanceof View p)hit=p;
        check(hit.callOnClick(),"unclickable "+text);
    }
    static void bounds(View v){
        if(v.getVisibility()!=View.VISIBLE)return;
        if(v instanceof TextView t && t.length()>0)check(t.getWidth()>0 && t.getLayout()!=null && t.getLayout().getHeight()<=t.getHeight()+1,"clipped "+t.getText());
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)bounds(g.getChildAt(i));
    }
    static void render(HostScreen v,int w,int h,File dir,String name)throws Exception{
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);bounds(v);
        check(v.getScroll().getHeight()>100,"no scroll viewport");
        var b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        try(var out=new FileOutputStream(new File(dir,name+".png"))){check(b.compress(Bitmap.CompressFormat.PNG,100,out),"preview");}finally{b.recycle();}
    }
    static void run(Context base,File dir)throws Exception{
        var optionsApi=HostOptions.INSTANCE;
        var empty=new JSONObject();
        var source=new JSONObject().put("cloudQuality","high").put("neteaseInSearch",true);
        check(optionsApi.refresh(empty,source)==HostOptions.Refresh.SOURCE,"source only");
        check(optionsApi.refresh(source,empty)==HostOptions.Refresh.SOURCE,"source removal");
        check(optionsApi.refresh(empty,new JSONObject().put("stageTone","auto").put("glass",true))==HostOptions.Refresh.APPEARANCE,"cosmetic");
        check(optionsApi.refresh(empty,source.put("glass",true))==HostOptions.Refresh.FULL,"mixed change");
        for(String key:List.of("clear","cover.test","manual.test","network","dynamic","unknown"))
            check(optionsApi.refresh(empty,new JSONObject().put(key,1))==HostOptions.Refresh.FULL,"unexpected shortcut "+key);
        System.out.println("PASS isolated source and appearance refresh, mixed imports and track data use complete refresh");
        for(int i=0;i<4;i++){
            var config=new Configuration();config.densityDpi=320;config.fontScale=i==2?1.6f:1f;
            config.uiMode=(i==1?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO)|Configuration.UI_MODE_TYPE_NORMAL;
            Context c=new ContextThemeWrapper(base.createConfigurationContext(config),i==1?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
            var page=new HostScreen(c);int[] calls={0,0,0};
            var back=(kotlin.jvm.functions.Function0<Unit>)()->{calls[0]++;return Unit.INSTANCE;};
            var note=page.home(new JSONObject(),back,target->{if(target==SettingsPage.SOURCE)calls[1]++;return Unit.INSTANCE;},target->Unit.INSTANCE);
            note.setText(i==2?"网易云音乐已登录":"网易云音乐已登录 · 高品质");
            String name=List.of("settings-day","settings-night","settings-large","settings-wide").get(i);
            int width=i==3?1560:i==2?640:780,height=i==3?720:1688;
            render(page,width,height,dir,name);
            click(page,"音源与缓存");click(page,"返回");check(calls[0]==1 && calls[1]==1,"entry or back");
            page.begin("音源与缓存",back,"",()->Unit.INSTANCE);
            page.banner("网易云音乐账号",i==2?"已登录 · 管理账号":"已登录 · 验证登录或退出",back);
            page.section("搜索与播放");
            page.toggle("网易云单曲混排","在单曲搜索结果中显示网易云版本",true,(on,apply)->{apply.invoke(on);calls[2]++;return Unit.INSTANCE;});
            page.toggle("QQ 内播放","点按播放，长按选版本或加入我喜欢",true,(on,apply)->Unit.INSTANCE);
            page.row("首选音质","高品质","",null,back);page.section("歌词与封面");
            page.toggle("联网补全歌词","按音源优先级查询缺失的歌词",true,(on,apply)->Unit.INSTANCE);
            page.toggle("读取本地歌词","",true,(on,apply)->Unit.INSTANCE);page.toggle("封面增强","",true,(on,apply)->Unit.INSTANCE);
            page.toggle("缓存歌词与封面","方便离线查看，不保存在线歌曲音频",false,(on,apply)->Unit.INSTANCE);
            page.section("音璃应用");page.row("更多音源与缓存选项","","out",null,back);
            render(page,width,height,dir,name+"-source");
            View same=find(page,"首选音质");click(page,"网易云单曲混排");check(calls[2]==1 && same==find(page,"首选音质"),"unexpected rebuild");
            page.setBusy(true);click(page,"网易云单曲混排");check(calls[2]==1,"busy write");page.setBusy(false);
            var items=new ArrayList<>(List.of("循环","播放","队列"));var options=List.of("循环","播放","队列","收藏");
            page.begin("播放按钮",back,"保存",back);page.arrange(items,options,"播放");
            click(page,"上移队列");click(page,"隐藏循环");click(page,"收藏");
            check(items.equals(List.of("队列","播放","收藏")) && !find(page,"隐藏播放").isEnabled(),"order or pinned play");
            render(page,width,height,dir,name+"-order");
            page.setLeave(()->{calls[0]++;return Unit.INSTANCE;});page.begin("网易云音乐扫码登录",back,"",back);
            check(calls[0]==2,"leave callback");
            var area=page.qrArea();var image=area.getFirst();image.setImageBitmap(CloudLogin.INSTANCE.qr("preview-only"));image.setVisibility(View.VISIBLE);
            area.getSecond().setText("请用网易云音乐扫一扫");page.button("换一张",false,false,back);
            render(page,width,height,dir,name+"-qr");check(image.getHeight()>0 && image.getWidth()<=width,"qr size");
            System.out.println("PASS full page "+name+", navigation, in-place toggle, busy guard, order, QR layout and cleanup");
        }
    }
    public static void main(String[] args)throws Exception{try{run(LyricsSmoke.testContext(),new File(args[0]));System.exit(0);}catch(Throwable t){t.printStackTrace(System.out);System.exit(1);}}
}
