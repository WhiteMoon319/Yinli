package io.github.whitemoon319.yinli;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import io.github.whitemoon319.yinli.glass.HostNavigation;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import kotlin.Unit;

/** Real AndroidX layout and recycling. The window, QQ controls, queue and pager callbacks are fixtures. */
public final class RecyclerHome {
    static final class MusicHallCellRecyclerView extends RecyclerView {
        MusicHallCellRecyclerView(Context c) { super(c); }
    }
    static final class Holder extends RecyclerView.ViewHolder {
        Holder(View view) { super(view); }
    }
    static final class HostQueue {
        static volatile int reads;
        static volatile CountDownLatch hold;
        public static HostQueue open() { return new HostQueue(); }
        public int index() { return 1; }
        public List<Track> rows() throws InterruptedException {
            var lock=hold;
            reads++;
            if (lock!=null && !lock.await(4,TimeUnit.SECONDS)) throw new AssertionError("worker timed out");
            List<Track> rows=new ArrayList<>();
            for (var row:HomeSmoke.rows()) rows.add(new Track(row.getKey(),row.getTitle(),row.getArtist(),
                    "",0L,"",null,0,List.of(),"",row.getTitle(),row.getArtist()));
            return rows;
        }
    }
    private Context c;
    private File dir;
    private Handler handler;
    private FrameLayout host;
    private HomeSmoke.MainDesckChildViewPager pager;
    private MusicHallCellRecyclerView list;
    private LinearLayout nav;
    private TextView search,queue;
    private HomeSmoke.MinibarRootLayout minibar;
    private ImageView miniPause,miniPlay;
    private int plays,pauses,expandedBottom;
    private View oldRow,oldRefresh;
    private int windowWidth=390,layouts,layoutsBeforeExternal;
    private HomeFeed feed;
    private boolean desktop=true, dirty=true;
    private int opened,full,dailyClicks,searchClicks,recycled,binds;
    private Bitmap art;
    private static void check(boolean ok,String m) { if (!ok) throw new AssertionError(m); }
    private int dp(int n) { return Math.round(n*c.getResources().getDisplayMetrics().density); }
    private GradientDrawable white(int radius) {
        var drawable=new GradientDrawable();
        drawable.setColor(Color.WHITE);drawable.setCornerRadius(dp(radius));return drawable;
    }
    private TextView text(String value,int size,int fg) {
        var t=new TextView(c);t.setText(value);t.setGravity(Gravity.CENTER_VERTICAL);
        t.setTextColor(fg);t.setTextSize(size);t.setSingleLine();return t;
    }
    private void capture(String name) throws Exception {
        Bitmap b=Bitmap.createBitmap(host.getWidth(),host.getHeight(),Bitmap.Config.ARGB_8888);
        HomeSmoke.predraw(host);host.draw(new Canvas(b));
        Rect visible=new Rect();check(card().getGlobalVisibleRect(visible),"not visible");
        HomeSmoke.checkInk(b,card(),visible.left,visible.top);
        try(var out=new FileOutputStream(new File(dir,name+".png"))) {
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"PNG");
        }
        b.recycle();
    }
    private void createRoot(Context system) throws Exception {
        var config=new Configuration();config.densityDpi=320;
        c=new ContextThemeWrapper(system.createConfigurationContext(config),android.R.style.Theme_Material_Light_NoActionBar) {
            @Override public ClassLoader getClassLoader() { return RecyclerHome.class.getClassLoader(); }
            @Override public Object getSystemService(String name) {
                return "autofill".equals(name)?null:super.getSystemService(name);
            }
        };
        // An offscreen root provides clipping and requestLayout only. No WindowManager or input injection.
        host=new FrameLayout(c) { @Override public int getWindowVisibility() { return VISIBLE; } };
        var root=Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{ViewParent.class},(p,m,a)->{
            if (m.getName().equals("requestLayout")) dirty=true;
            if (m.getName().equals("getChildVisibleRect"))
                return ((Rect)a[1]).intersect(0,0,host.getWidth(),host.getHeight());
            if (m.getReturnType()==boolean.class) return false;
            if (m.getReturnType()==int.class) return 0;
            return null;
        });
        var assign=View.class.getDeclaredMethod("assignParent",ViewParent.class);
        assign.setAccessible(true);assign.invoke(host,root);host.setBackgroundColor(0xfff5f7fa);
    }
    private final class Adapter extends RecyclerView.Adapter<Holder> {
        @Override public int getItemCount() { return 60; }
        @Override public int getItemViewType(int pos) { return Math.min(pos,4); }
        @Override public Holder onCreateViewHolder(ViewGroup parent,int type) {
            View v;
            int height=0;
            if (type==0) { v=new View(c);height=dp(3); }
            else if (type==1) v=new HomeSmoke.RefreshHeaderLayout(c);
            else if (type==2) { v=HomeSmoke.header(c);height=-2; }
            else {
                var t=text("",17,0xff192531);t.setPadding(dp(19),0,dp(16),0);
                t.setBackground(white(16));v=t;height=dp(type==3?86:63);
            }
            var lp=new RecyclerView.LayoutParams(-1,height);
            if (type>=3) lp.setMargins(dp(16),dp(4),dp(16),dp(4));
            v.setLayoutParams(lp);return new Holder(v);
        }
        @Override public void onBindViewHolder(Holder holder,int pos) {
            if (pos==2) binds++;
            if (pos<3) return;
            TextView t=(TextView)holder.itemView;
            t.setText(switch(pos) {
                case 3 -> "每日推荐      ›";
                case 4 -> "推荐歌单";
                case 5 -> "新歌速递";
                default -> "示例推荐  "+(pos-2);
            });
            if (pos==3) t.setOnClickListener(v->{dailyClicks++;desktop(false);});
        }
        @Override public void onViewRecycled(Holder h) { if (h.getItemViewType()==2) recycled++; }
    }
    private void createPage() {
        var page=new HomeSmoke.StackLayout(c);host.addView(page,-1,-1);
        var mainPager=new HomeSmoke.MainDeskViewPager(c);
        var lp=new FrameLayout.LayoutParams(-1,-1);lp.bottomMargin=dp(104);lp.topMargin=dp(115);
        page.addView(mainPager,lp);
        pager=new HomeSmoke.MainDesckChildViewPager(c);mainPager.addView(pager);
        var homeTab=new FrameLayout(c);pager.addView(homeTab);
        list=new MusicHallCellRecyclerView(c);homeTab.addView(list);
        list.setLayoutManager(new LinearLayoutManager(c));list.setItemAnimator(null);list.setItemViewCacheSize(0);
        list.setAdapter(new Adapter());
        var title=text("推荐     乐馆     听书",20,0xff152130);
        title.setTypeface(Typeface.DEFAULT_BOLD);title.setPadding(dp(20),0,0,0);page.addView(title,-1,dp(56));
        search=text("搜索歌曲、歌手、专辑",14,0xff677381);
        search.setBackground(white(22));search.setPadding(dp(19),0,0,0);
        search.setOnClickListener(v->{searchClicks++;desktop(false);});
        var sp=new FrameLayout.LayoutParams(-1,dp(43));sp.setMargins(dp(16),dp(58),dp(16),0);page.addView(search,sp);
    }
    private ImageView miniIcon(FrameLayout box,String name,int resource) {
        var icon=new ImageView(c);icon.setImageResource(resource);icon.setColorFilter(0xff243445);
        icon.setContentDescription(name);box.addView(icon,-1,-1);return icon;
    }
    private void showPlaying(boolean playing) {
        miniPause.setVisibility(playing?View.VISIBLE:View.INVISIBLE);
        miniPlay.setVisibility(playing?View.INVISIBLE:View.VISIBLE);
    }
    private void createBottom() {
        var bottom=new FrameLayout(c);bottom.setBackgroundColor(Color.WHITE);
        host.addView(bottom,new FrameLayout.LayoutParams(-1,dp(104),Gravity.BOTTOM));
        var clip=new HomeSmoke.ClipBottomConstraintLayout(c);bottom.addView(clip);
        var box=new FrameLayout(c);clip.addView(box,-1,dp(53));
        minibar=new HomeSmoke.MinibarRootLayout(c);box.addView(minibar);
        var cell=text("晴日来信  ·  南岸",15,0xff192531);
        cell.setPadding(dp(21),0,0,0);cell.setOnClickListener(v->opened++);
        var cellParams=new FrameLayout.LayoutParams(-1,-1);cellParams.rightMargin=dp(105);minibar.addView(cell,cellParams);
        var controls=new FrameLayout(c);
        var iconParams=new FrameLayout.LayoutParams(dp(32),dp(32),Gravity.END|Gravity.CENTER_VERTICAL);
        iconParams.rightMargin=dp(69);minibar.addView(controls,iconParams);
        miniPause=miniIcon(controls,"暂停",android.R.drawable.ic_media_pause);
        miniPlay=miniIcon(controls,"播放",android.R.drawable.ic_media_play);
        miniPause.setOnClickListener(v->pauses++);
        miniPlay.setOnClickListener(v->{plays++;showPlaying(true);});showPlaying(true);
        queue=text("队列",14,0xff243445);queue.setContentDescription("歌曲队列");
        queue.setOnClickListener(v->full++);minibar.addView(queue,new FrameLayout.LayoutParams(dp(52),-1,Gravity.END));
        nav=new LinearLayout(c);clip.addView(nav,new FrameLayout.LayoutParams(-1,dp(50),Gravity.BOTTOM));
        for (var label:List.of(text("首页",16,0xff00875d),text("我的",16,0xff666b73))) {
            var tab=new FrameLayout(c);tab.setTag(19+nav.getChildCount()*12);
            tab.setOnClickListener(v->{
                for (int i=0;i<nav.getChildCount();i++) nav.getChildAt(i).setSelected(nav.getChildAt(i)==v);
                feed.navigationChanged();
            });
            label.setGravity(Gravity.CENTER);tab.addView(label);nav.addView(tab,new LinearLayout.LayoutParams(0,-1,1f));
        }
        nav.getChildAt(0).setSelected(true);
    }
    private void start(Context system,File base) throws Exception {
        dir=base;handler=new Handler(Looper.getMainLooper());
        createRoot(system);createPage();createBottom();
        var targets=new Targets();targets.playEnvClass=targets.playApiClass=HostQueue.class.getName();
        targets.playEnvMethod="open";targets.queueFocusMethod="index";targets.queueListMethod="rows";
        Yinli.discovered=targets;
        for (String n:List.of("Title","Artist")) {
            var f=Songs.class.getDeclaredField("m"+n);f.setAccessible(true);
            f.set(null,Track.class.getMethod("getHost"+n));
        }
        art=HomeSmoke.artwork();Yinli.INSTANCE.current=HomeSmoke.song(art);
        feed=new HomeFeed(host,()->desktop && HostNavigation.INSTANCE.homeSelected(nav)?nav:null,
                v->{ v.performClick();return Unit.INSTANCE; });
        pager.setOnScrollChangeListener((view,x,y,px,py)->feed.onScrollChanged());
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView rv,int x,int y) { feed.onScrollChanged(); }
        });
        frame();
        check(holder(2)!=null && holder(2).getHeight()==0,"missing empty header");
        initialTop=holder(3).getTop();
        feed.start();next();
    }
    private void frame() {
        if (dirty || host.isLayoutRequested()) {
            dirty=false;layouts++;
            host.measure(View.MeasureSpec.makeMeasureSpec(dp(windowWidth),View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(dp(810),View.MeasureSpec.EXACTLY));
            host.layout(0,0,dp(windowWidth),dp(810));host.getViewTreeObserver().dispatchOnGlobalLayout();
        }
        // QQ can swap VISIBLE and INVISIBLE without requesting another layout.
        host.getViewTreeObserver().dispatchOnPreDraw();
        handler.postDelayed(this::frame,20);
    }
    private View holder(int pos) {
        var h=list.findViewHolderForAdapterPosition(pos);return h==null?null:h.itemView;
    }
    private ListeningCard card() {
        var row=(LinearLayout)holder(2);
        if (row==null || row.getChildCount()<2) return null;
        check(row.getChildCount()==2,"duplicate");return (ListeningCard)row.getChildAt(1);
    }
    private void checkCard() {
        check(card()!=null && card().isShown() && card().getHeight()>0,"no visible card");
        check(holder(3).getTop()>=holder(2).getBottom(),"overlap");
    }
    private void desktop(boolean value) { desktop=value;feed.navigationChanged(); }
    private void tab(int pos) { nav.getChildAt(pos).callOnClick(); }
    private ViewGroup details() { return (ViewGroup)card().getChildAt(1); }
    private ViewGroup controls() { return (ViewGroup)card().getChildAt(0); }
    private View playButton() { return controls().getChildAt(1); }
    private View queueButton() { return controls().getChildAt(3); }
    private ImageView cover() { return (ImageView)((ViewGroup)controls().getChildAt(0)).getChildAt(0); }
    private void tapSong() { controls().getChildAt(0).callOnClick(); }
    private void toggle() { queueButton().callOnClick(); }
    private void checkPlayback(String action) {
        checkCard();var b=playButton();
        check(action==null?b.getVisibility()==View.GONE:b.isShown() && action.contentEquals(b.getContentDescription()),"expected playback action "+action);
    }
    private ViewGroup tips() { return (ViewGroup)((ViewGroup)holder(2)).getChildAt(0); }
    // Dispatch to this View tree only. Cancel before release to avoid flinging a detached test list.
    private void dragFromQueue() {
        var button=queueButton();
        Rect area=new Rect();check(button.getGlobalVisibleRect(area),"button bounds");
        int before=holder(3).getTop();
        long start=android.os.SystemClock.uptimeMillis();
        int[] actions={MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_CANCEL};
        for (int i=0;i<actions.length;i++) {
            var e=MotionEvent.obtain(start,start+16L*i,actions[i],area.centerX(),area.centerY()-dp(Math.min(i,2)*24),0);
            try { host.dispatchTouchEvent(e); } finally { e.recycle(); }
        }
        check(holder(3).getTop()<=before-dp(8),"queue target blocked list drag");
    }
    private int step,initialTop,bindings;
    private View marker;
    private void next() {
        handler.postDelayed(()->{
            try {
                System.out.println("step "+step+"  first="+((LinearLayoutManager)list.getLayoutManager()).findFirstVisibleItemPosition()
                        +"  card="+(card()==null?"--":card().getHeight()));
                runStep(step++);
            } catch (Throwable failure) { fail(failure); }
        },300);
    }
    private void runStep(int n) throws Exception {
        switch(n) {
            case 0 -> {
                checkPlayback("暂停");check(HostQueue.reads==0,"eager queue");capture("native");
                tapSong();check(opened==1,"player");toggle();
            }
            case 1 -> {
                checkCard();check(card().getExpanded() && HostQueue.reads==1 && details().getChildCount()==5,"preview");
                capture("expanded");((ViewGroup)details().getChildAt(4)).getChildAt(1).callOnClick();
                check(full==1,"full queue");
            }
            case 2 -> { checkCard();check(!card().getExpanded(),"close preview");tab(1); }
            case 3 -> { check(card()==null,"card in profile");tab(0); }
            case 4 -> { checkCard();search.callOnClick(); }
            case 5 -> { check(searchClicks==1 && card()==null,"search");desktop(true); }
            case 6 -> { checkCard();holder(3).callOnClick(); }
            case 7 -> { check(dailyClicks==1 && card()==null,"daily");desktop(true); }
            case 8 -> {
                checkCard();System.out.println("PASS offscreen RecyclerView mount, player and queue targets, profile, search and daily");
                pager.scrollTo(pager.getWidth(),0);
            }
            case 9 -> { check(card()==null,"offscreen category");pager.scrollTo(0,0); }
            case 10 -> { checkCard();list.scrollBy(0,dp(25)); }
            case 11 -> { checkCard();check(holder(1)==null,"refresh still present");list.scrollBy(0,dp(1300)); }
            case 12 -> { check(holder(2)==null && recycled>0,"header not recycled");list.scrollToPosition(0); }
            case 13 -> { checkCard();bindings=binds;list.getAdapter().notifyDataSetChanged(); }
            case 14 -> {
                checkCard();check(binds>bindings,"no rebind");
                System.out.println("PASS offscreen RecyclerView category, partial scroll, header recycle, return and data rebind");
                HostQueue.hold=new CountDownLatch(1);toggle();
            }
            case 15 -> { check(HostQueue.reads==2,"delayed load");tab(1);HostQueue.hold.countDown(); }
            case 16 -> { check(card()==null,"stale completion");tab(0); }
            case 17 -> {
                checkCard();check(!card().getExpanded(),"queue reopened");
                Yinli.INSTANCE.current=new Track();feed.songChanged();
            }
            case 18 -> { check(card()==null,"empty metadata");Yinli.INSTANCE.current=HomeSmoke.song(art);feed.songChanged(); }
            case 19 -> { checkCard();feed.pause();check(card()==null,"paused");feed.start();feed.start(); }
            case 20 -> {
                checkCard();System.out.println("PASS offscreen RecyclerView delayed read, empty song, pause, resume and unique owner");
                HostQueue.hold=new CountDownLatch(1);toggle();
            }
            case 21 -> {
                check(HostQueue.reads==3,"category load");pager.scrollTo(dp(12),0);
                pager.scrollTo(0,0);HostQueue.hold.countDown();
            }
            case 22 -> {
                checkCard();check(!card().getExpanded(),"late result after cancelled swipe");
                marker=tips().getChildAt(0);marker.getLayoutParams().height=dp(36);marker.setVisibility(View.VISIBLE);
            }
            case 23 -> {
                checkCard();check(card().getTop()>=dp(36),"native tips overlap");
                tips().removeView(marker);
            }
            case 24 -> {
                check(card()==null && tips().getChildCount()==0,"missing marker");
                marker.setVisibility(View.GONE);tips().addView(marker);
            }
            case 25 -> { checkCard();holder(2).getLayoutParams().height=dp(41);holder(2).requestLayout(); }
            case 26 -> {
                check(card()==null && holder(2).getHeight()==dp(41),"host fixed height changed");
                holder(2).getLayoutParams().height=-2;holder(2).requestLayout();
            }
            case 27 -> { checkCard();dragFromQueue(); }
            case 28 -> {
                checkCard();check(!card().getExpanded() && HostQueue.reads==3 && opened==1,"drag triggered click");
                list.scrollToPosition(0);
            }
            case 29 -> {
                checkPlayback("暂停");showPlaying(false);
                check(HostViewsKt.findMinibarPlayback(minibar).getButton()==miniPlay,"missing native play button");
                playButton().callOnClick();
                check(plays==0 && pauses==0,"stale action reversed playback");
            }
            case 30 -> {
                checkPlayback("播放");playButton().callOnClick();check(plays==1,"play not sent");
            }
            case 31 -> {
                checkPlayback("暂停");miniPlay.setVisibility(View.VISIBLE);
                check(HostViewsKt.findMinibarPlayback(minibar)==null,"ambiguous playback");
                playButton().callOnClick();check(plays==1 && pauses==0,"ambiguous action dispatched");
            }
            case 32 -> {
                checkPlayback(null);miniPlay.setEnabled(false);
                check(HostViewsKt.findMinibarPlayback(minibar)==null,"disabled duplicate ignored");
                miniPlay.setEnabled(true);showPlaying(true);miniPause.setContentDescription("暂停播放");
            }
            case 33 -> {
                checkPlayback("暂停");playButton().callOnClick();playButton().callOnClick();
                check(pauses==1 && plays==1,"duplicate pause");
            }
            case 34 -> {
                checkPlayback("暂停");showPlaying(false); // The host confirms the command later.
                var parent=(View)miniPlay.getParent();parent.setAlpha(.4f);
                check(HostViewsKt.findMinibarPlayback(minibar)==null,"faded slot");parent.setAlpha(1f);
                miniPlay.setEnabled(false);check(HostViewsKt.findMinibarPlayback(minibar)==null,"disabled action");miniPlay.setEnabled(true);
                miniPlay.setTranslationX(-dp(150));check(HostViewsKt.findMinibarPlayback(minibar)==null,"left icon");miniPlay.setTranslationX(0);
            }
            case 35 -> {
                checkPlayback("播放");windowWidth=310;host.requestLayout();
            }
            case 36 -> {
                checkPlayback(null);check(queueButton().isShown(),"narrow queue hidden");windowWidth=390;host.requestLayout();
                System.out.println("PASS offscreen RecyclerView guarded playback, duplicate tap, delayed host state, skin transition and narrow window");
            }
            case 37 -> {
                checkPlayback("播放");check(HostViewsKt.findMinibarQueue(minibar)==queue,"queue description");
                queue.setAlpha(.3f);check(HostViewsKt.findMinibarQueue(minibar)==null,"faded queue");queue.setAlpha(1f);
                queue.setContentDescription("播放列表");check(HostViewsKt.findMinibarQueue(minibar)==queue,"old queue alias");
                miniPlay.setContentDescription("歌曲队列");check(HostViewsKt.findMinibarQueue(minibar)==null,"duplicate queue");
                miniPlay.setContentDescription("播放");queue.setContentDescription("歌曲队列");toggle();
            }
            case 38 -> {
                checkCard();check(HostQueue.reads==4 && details().getChildCount()==5,"open for refresh");
                expandedBottom=holder(3).getTop();oldRow=details().getChildAt(1);
                oldRefresh=((ViewGroup)details().getChildAt(4)).getChildAt(0);
                HostQueue.hold=new CountDownLatch(1);oldRefresh.callOnClick();oldRefresh.callOnClick();
            }
            case 39 -> {
                checkCard();check(HostQueue.reads==5 && holder(3).getTop()==expandedBottom,"refresh jump or duplicate read");
                check(details().getChildAt(1)==oldRow && !oldRow.isEnabled() && !oldRefresh.isEnabled(),"old queue active");
                HostQueue.hold.countDown();
            }
            case 40 -> {
                checkCard();check(holder(3).getTop()==expandedBottom && oldRow.getParent()==null && details().getChildAt(1).isEnabled(),"refresh did not replace rows");
                oldRefresh.callOnClick();HostQueue.hold=new CountDownLatch(1);
                ((ViewGroup)details().getChildAt(4)).getChildAt(0).callOnClick();
            }
            case 41 -> {
                check(HostQueue.reads==6,"second refresh");
                Yinli.INSTANCE.current=new Track("d","风经过街角","山谷计划","",0L,"",null,0,List.of(),"","风经过街角","山谷计划");
                playButton().callOnClick();check(plays==1,"playback after track change");
                feed.songChanged();HostQueue.hold.countDown();
            }
            case 42 -> {
                checkCard();check(!card().getExpanded() && cover().getDrawable()==null && !art.isRecycled(),"stale rows or cover");
                check(controls().getChildAt(0).getContentDescription().toString().contains("风经过街角"),"old track title");
                Yinli.INSTANCE.current=HomeSmoke.song(art);feed.songChanged();
            }
            case 43 -> {
                checkCard();check(((android.graphics.drawable.BitmapDrawable)cover().getDrawable()).getBitmap()==art,"art not rebound");
                System.out.println("PASS offscreen RecyclerView queue aliases, disabled rows, stable refresh, song switch and artwork rebind");
                layoutsBeforeExternal=layouts;showPlaying(true);
                check(!host.isLayoutRequested() && !dirty,"fixture forced a layout when changing visibility");
            }
            case 44 -> {
                checkPlayback("暂停");check(plays==1 && pauses==1,"external state triggered a command");
                check(layouts-layoutsBeforeExternal<=2,"layout loop");
                ((View)miniPause.getParent()).setEnabled(false);
            }
            case 45 -> {
                checkPlayback(null);check(HostViewsKt.findMinibarPlayback(minibar)==null,"disabled host slot");
                ((View)miniPause.getParent()).setEnabled(true);
            }
            case 46 -> {
                checkPlayback("暂停");check(HostQueue.reads==6,"playback state polled queue");
                System.out.println("PASS offscreen RecyclerView external state without layout, disabled container and recovery");
                feed.close();showPlaying(false);
            }
            case 47 -> {
                check(card()==null && holder(2).getHeight()==0 && holder(3).getTop()==initialTop,"header not restored");
                check(tips().getChildAt(0)==marker && HostQueue.reads==6 && plays==1 && pauses==1 && full==1,"host state changed");
                System.out.println("PASS offscreen RecyclerView cancelled swipe, native tips, replacement, fixed height, touch drag and teardown");
                System.exit(0);return;
            }
            default -> throw new AssertionError("unexpected step");
        }
        next();
    }
    private static void fail(Throwable e) { e.printStackTrace(System.out);System.exit(1); }
    public static void main(String[] args) {
        try {
            new RecyclerHome().start(LyricsSmoke.testContext(),new File(args[0]));
            Looper.loop();
        } catch (Throwable e) { fail(e); }
    }
}
