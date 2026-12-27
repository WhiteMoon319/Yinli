package io.github.whitemoon319.yinli;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.MotionEvent;
import com.hchen.superlyricapi.model.Line;
import org.json.JSONObject;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import java.util.ArrayList;
import java.util.List;
import kotlin.Unit;

/** View-only fixture. The Activity is never registered or launched and no window is shown. */
final class WindowSmoke {
    private static final class Host extends Activity {
        final FrameLayout content;
        Host(Context context) {
            attachBaseContext(new android.view.ContextThemeWrapper(context,android.R.style.Theme_DeviceDefault_NoActionBar));
            content=new FrameLayout(this);
            content.setId(android.R.id.content);
        }
        @Override public android.content.res.Resources.Theme getTheme() { return getBaseContext().getTheme(); }
        @Override public Context getApplicationContext() { return getBaseContext(); }
        @Override public Object getSystemService(String name) { return getBaseContext().getSystemService(name); }
        @Override public WindowManager getWindowManager() { return (WindowManager)getSystemService(WINDOW_SERVICE); }
        @Override public <T extends View> T findViewById(int id) { return content.findViewById(id); }
    }
    private static void check(boolean value,String label) {
        if (!value) throw new AssertionError(label);
    }
    private static int dp(View view,int value) {
        return Math.round(view.getResources().getDisplayMetrics().density*value);
    }
    private static void layout(View root,int width,int height) {
        int w=dp(root,width), h=dp(root,height);
        root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        root.layout(0,0,w,h);
    }
    private static final class Counter extends View {
        int draws, measures;
        Counter(Context context) { super(context);setWillNotDraw(false); }
        @Override protected void onMeasure(int w,int h) { measures++;super.onMeasure(w,h); }
        @Override protected void onDraw(Canvas c) { draws++; }
    }
    private static void window(Context ctx) {
        Host host=new Host(ctx);
        FrameLayout content=host.content;
        Counter original=new Counter(host),player=new Counter(host);
        original.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        content.addView(original);
        Bitmap b=Bitmap.createBitmap(720,720,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        layout(content,380,760);content.draw(c);
        check(original.measures>0 && original.draws>0,"host fixture not drawing");
        int before=original.draws,measured=original.measures;
        HostShell shell=new HostShell(host,original,player,()->Unit.INSTANCE,()->Unit.INSTANCE);
        shell.show();
        check(original.getVisibility()==View.GONE && original.getImportantForAccessibility()==View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,"host still active");
        for(int[] size:new int[][]{{380,760},{820,390},{380,760}}) {
            layout(content,size[0],size[1]);content.draw(c);
            check(original.draws==before && original.measures==measured,"host rendered behind panel");
        }
        check(player.draws==3,"panel missed draw");
        shell.close();shell.close();layout(content,380,760);content.draw(c);
        check(content.getChildCount()==1 && original.draws==before+1 && original.getVisibility()==View.VISIBLE &&
                original.getImportantForAccessibility()==View.IMPORTANT_FOR_ACCESSIBILITY_YES,"host content not restored");
        b.recycle();
        System.out.println("PASS offscreen player shell, zero host measure/draw across three layouts and accessibility restore");
    }
    private static void floating(Context ctx) {
        var calls=new ArrayList<String>();
        FloatingTransport bar=new FloatingTransport(ctx, s->{calls.add(s);return Unit.INSTANCE;},()->{calls.add("exit");return Unit.INSTANCE;});
        bar.setVisibility(View.VISIBLE);
        FrameLayout root=new FrameLayout(ctx);root.addView(bar,-2,-2);
        layout(root,308,205);bar.fit(root.getWidth(),root.getHeight());
        check(bar.getWidth()<=root.getWidth() && bar.getChildAt(5).getRight()<=bar.getWidth() && bar.getTranslationY()>0,"float clipped");
        for(int i=1;i<6;i++) bar.getChildAt(i).callOnClick();
        check(calls.equals(List.of("上一首","播放","下一首","队列","exit")),"wrong command");
        bar.getPlay().setStatus(true);check("暂停".contentEquals(bar.getPlay().getContentDescription()),"playing state");
        View grip=bar.getChildAt(0);
        for(int action:new int[]{0,2,1}) {
            int px=action==0 ? 5 : -4096;
            MotionEvent e=MotionEvent.obtain(1,1+action*8,action,px,px,0);
            grip.dispatchTouchEvent(e);e.recycle();
        }
        check(bar.getTranslationX()==0 && bar.getTranslationY()==0 && bar.getPlay().getVisibility()==View.VISIBLE && calls.size()==5,"drag escaped or sent command");
        grip.callOnClick();layout(root,480,240);bar.fit(root.getWidth(),root.getHeight());
        check(bar.getWidth()<dp(bar,60) && bar.getPlay().getVisibility()==View.GONE,"fold failed");
        grip.callOnClick();layout(root,350,200);bar.fit(root.getWidth(),root.getHeight());
        check(bar.getWidth()>=dp(bar,260) && calls.size()==5,"expand sent command");
        System.out.println("PASS floating transport, play state, callbacks, safe drag bounds and fold/unfold");
    }
    private static void stage(Context ctx) throws Exception {
        JSONObject cfg=Yinli.INSTANCE.config;
        Object previous=cfg.opt("lyricStyle");cfg.put("lyricStyle","still");
        LyricsCanvas words=new LyricsCanvas(ctx,v->Unit.INSTANCE,s->Unit.INSTANCE);
        FoliaPane pane=new FoliaPane(ctx,words,cfg,false);
        var states=new ArrayList<Boolean>();
        pane.setOnStageChanged(()->{states.add(pane.getStageOnly());return Unit.INSTANCE;});
        Track song=new Track("demo","Test","","",4000L,"",null,0,List.of(new Line("A",0L,1800L),new Line("B",1800L,3900L)),"","Test","");
        try {
            layout(pane,360,290);pane.presentation(true,true);pane.sync(song,100L,0f);layout(pane,820,390);
            View layer=pane.getChildAt(0);
            check(layer instanceof FoliaStill && pane.getStageOnly() && words.getVisibility()==View.GONE &&
                layer.getWidth()==pane.getWidth() && layer.getHeight()==pane.getHeight(),"landscape did not hand off to the stage");
            pane.sync(song,2000L,1f);check(pane.getChildAt(0)==layer && states.equals(List.of(true)),"stage rebuilt during playback");
            pane.presentation(true,false);layout(pane,360,290);pane.sync(song,2100L,1f);
            check(layer.getParent()==null && words.getVisibility()==View.VISIBLE && words.getTop()==0 && !pane.getStageOnly(),"exit left renderer active");
            pane.presentation(true,true);pane.sync(song,2200L,1f);pane.sync(new Track(),0L,0f);layout(pane,360,290);
            check(states.equals(List.of(true,false,true,false)) && words.getHeight()==pane.getHeight() && pane.getChildCount()==2,"missing lyrics left empty stage");
            pane.presentation(false,true);layout(pane,360,580);pane.sync(song,2300L,1f);layout(pane,360,580);
            check(!pane.getStageOnly() && words.getVisibility()==View.VISIBLE && words.getTop()>=pane.getChildAt(0).getBottom() && words.getHeight()>0,"portrait overlap");
            words.switchStyle(LyricStyle.CLASSIC);pane.sync(song,2400L,0f);layout(pane,360,580);
            check(pane.getChildCount()==2 && words.getTop()==0,"native style retained stage");
        } finally { pane.dispose();cfg.put("lyricStyle",previous); }
        System.out.println("PASS Folia Still exclusive landscape renderer, exit, empty timeline, portrait and native fallback");
    }
    static void run(Context ctx) throws Exception { window(ctx);floating(ctx);stage(ctx); }
}
