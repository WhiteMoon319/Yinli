package io.github.whitemoon319.yinli;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.os.Looper;
import android.text.Spanned;
import android.text.style.ClickableSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.view.ContextThemeWrapper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import kotlin.Unit;
import org.json.*;

/** Run against the unminified debug APK in an isolated Android process. Never launches a URL. */
public final class UpdateSmoke {
    private static void check(boolean pass, String message) {
        if (!pass) throw new AssertionError(message);
    }
    private static void shot(View view, File dir, String label) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        try (var out = new FileOutputStream(new File(dir,label+".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG,100,out);
        } finally { bitmap.recycle(); }
    }
    private static void panel(Context base, AppRelease info, Spanned notes, File dir,
                              int width, int height, float scale, boolean dark, boolean download) throws Exception {
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.densityDpi = 320;
        config.fontScale = scale;
        var context = new ContextThemeWrapper(base.createConfigurationContext(config),android.R.style.Theme_Material_Light_NoActionBar);
        int[] calls = new int[2];
        var view = new UpdatePanel(context,dark,"发现新版本 v"+info.getVersion(),notes,download,
                ()->{calls[0]++;return Unit.INSTANCE;},()->{calls[1]++;return Unit.INSTANCE;});
        view.measure(View.MeasureSpec.makeMeasureSpec(width*2,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height*2,View.MeasureSpec.AT_MOST));
        view.layout(0,0,view.getMeasuredWidth(),view.getMeasuredHeight());
        var scroll = (ScrollView)view.getChildAt(1);
        var row = (ViewGroup)view.getChildAt(2);
        var accept = (TextView)row.getChildAt(1);
        check(accept.getText().toString().equals(download?"下载更新":"发布页"),"primary action");
        check(row.getBottom()<=view.getHeight() && row.getTop()>=scroll.getBottom() &&
                accept.getHeight()>=96 && scroll.getHeight()>0,"action or body clipped");
        int top = row.getTop();
        String label = "update-"+width+"-"+scale;
        shot(view,dir,label);
        if (download) {
            check(scroll.canScrollVertically(1),"long notes not scrollable");
            long now = android.os.SystemClock.uptimeMillis();
            for(int i=0;i<=6;i++) {
                int action=i==0?MotionEvent.ACTION_DOWN:i==6?MotionEvent.ACTION_CANCEL:MotionEvent.ACTION_MOVE;
                var event=MotionEvent.obtain(now,now+i*20L,action,width,scroll.getTop()+scroll.getHeight()*(0.85f-i*0.1f),0);
                view.dispatchTouchEvent(event); event.recycle();
            }
            check(scroll.getScrollY()>0,"drag did not scroll");
            scroll.scrollTo(0,scroll.getChildAt(0).getHeight());
            check(!scroll.canScrollVertically(1) && scroll.canScrollVertically(-1) && row.getTop()==top,"end and sticky actions");
            shot(view,dir,label+"-end");
            check(!scroll.canScrollVertically(1) && row.getTop()==top,"footer at final draw");
        }
        row.getChildAt(0).callOnClick();accept.callOnClick();
        check(calls[0]==1 && calls[1]==1,"action dispatch");
        System.out.println("PASS "+label+" body="+scroll.getHeight()+" scroll="+scroll.getScrollY()+" footer="+top+".."+row.getBottom());
    }
    public static void main(String[] args) {
        try {
            Looper.prepareMainLooper();
            Class<?> at=Class.forName("android.app.ActivityThread");
            Context ctx=(Context)at.getMethod("getSystemContext").invoke(at.getMethod("systemMain").invoke(null));
            try { Typeface.create(Typeface.DEFAULT,700,false); } catch(IllegalStateException ex) {
                var m=Typeface.class.getDeclaredMethod("setSystemFontMap",android.os.SharedMemory.class);
                m.setAccessible(true);m.invoke(null,new Object[]{null});
            }
            File dir=new File(args[0]);
            var json=new JSONObject(Files.readString(new File(dir,"release.json").toPath()));
            var release=AppRelease.Companion.parse(json);
            check(release.getApk()!=null && release.getApk().endsWith("/Yinli-2.6.apk"),"exact release APK");
            var urls=new ArrayList<String>();
            Spanned notes=new UpdateNotes(url->{urls.add(url);return Unit.INSTANCE;}).render(release,true);
            String text=notes.toString();
            check(!text.contains("## ") && !text.contains("**") && !text.contains("](") && !text.contains("`") &&
                    text.contains("APK SHA-256") && text.contains("34fa3704"),"full release text and markup");
            check(notes.getSpans(0,text.length(),StyleSpan.class).length>=8 &&
                    notes.getSpans(0,text.length(),TypefaceSpan.class).length>=2,"heading, emphasis, code");
            var links=notes.getSpans(0,text.length(),ClickableSpan.class);
            for (var link:links) link.onClick(new View(ctx));
            check(urls.size()>=9 && urls.contains(release.getPage()),"links");
            System.out.println("PASS full v2.6 Markdown and "+urls.size()+" links");
            panel(ctx,release,notes,dir,368,640,1f,false,true);
            panel(ctx,release,notes,dir,288,394,1.5f,true,true);
            panel(ctx,release,notes,dir,520,220,1.5f,false,true);
            var other=json.put("assets",new JSONArray().put(new JSONObject().put("name","Yinli-2.6.apk")
                    .put("state","uploaded").put("browser_download_url","https://example.org/unrelated.apk")));
            var empty=AppRelease.Companion.parse(other.put("body",JSONObject.NULL));
            check(empty.getApk()==null,"foreign APK");
            var fallback=new UpdateNotes(url->Unit.INSTANCE).render(empty,false);
            check(fallback.toString().contains("未提供"),"empty notes");
            panel(ctx,empty,fallback,dir,310,360,1f,false,false);
            var unsafe=AppRelease.Companion.parse(other.put("body","[可读文字](javascript:test) ![图片](https://example.org/a.png) &amp; **说明**"));
            var spans=new UpdateNotes(url->Unit.INSTANCE).render(unsafe,false);
            check(spans.getSpans(0,spans.length(),ClickableSpan.class).length==0 && spans.toString().contains("可读文字 图片 & 说明"),"text fallback");
            System.out.println("PASS missing notes, rejected URL, images and entities");
            System.exit(0);
        } catch(Throwable e) {e.printStackTrace();System.exit(1);}
    }
}
