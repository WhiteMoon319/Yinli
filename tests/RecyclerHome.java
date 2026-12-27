package io.github.whitemoon319.yinli;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import io.github.whitemoon319.yinli.glass.HostNavigation;
import io.github.whitemoon319.yinli.glass.PageSampler;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Proxy;
import java.util.List;
import static io.github.whitemoon319.yinli.HomeSmoke.check;

/** AndroidX layout, recycling, scrolling and invalidation. QQ views and the desktop are isolated fixtures. */
public final class RecyclerHome {
    static final class MusicHallCellRecyclerView extends RecyclerView {
        int measures,layouts,draws;
        MusicHallCellRecyclerView(Context c) { super(c); }
        @Override protected void onMeasure(int w,int h) { measures++;super.onMeasure(w,h); }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b) { layouts++;super.onLayout(changed,l,t,r,b); }
        @Override protected void dispatchDraw(Canvas c) { draws++;super.dispatchDraw(c); }
        void resetCounters() { measures=layouts=draws=0; }
    }
    static final class Holder extends RecyclerView.ViewHolder { Holder(View item){super(item);} }
    private Context c;
    private File dir;
    private Handler handler;
    private FrameLayout host,frame,bottom;
    private HomeSmoke.StackLayout page;
    private PageSampler sampler;
    private HomeSmoke.MainDesckChildViewPager pager;
    private HomeSmoke.MainDeskViewPager main;
    private MusicHallCellRecyclerView list;
    private LinearLayout nav;
    private TextView search,title,mini,queue;
    private HomeSmoke.MinibarRootLayout minibar;
    private HomeFeed feed;
    private boolean desktop=true,dirty=true,reportAttached;
    private ImageView lateCover;
    private int step,width=390,height=846,layouts,binds,recycled,previous,baseline,drawn;
    private int searches,daily,profile,albums,songs,opened,full;
    private View prior;
    private Bitmap scratch;
    private RelativeLayout replacement;
    private HomeFeed competitor;
    private boolean gpu;
    private int shelfX,firstY=-1,firstX=-1;
    private boolean observeReturn;
    private final class PanelProbe extends android.graphics.drawable.ColorDrawable {
        int draws;
        @Override public void draw(Canvas canvas){draws++;}
    }
    private final PanelProbe probe=new PanelProbe();
    private int dp(int n) {return Math.round(n*c.getResources().getDisplayMetrics().density);}
    private TextView text(String label,int size,int color) {
        var t=HomeSmoke.label(c,label);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);return t;
    }
    private void createRoot(Context system) throws Exception {
        var config=new Configuration();config.densityDpi=320;config.fontScale=1f;
        c=new ContextThemeWrapper(system.createConfigurationContext(config),android.R.style.Theme_Material_Light_NoActionBar) {
            @Override public ClassLoader getClassLoader() {return RecyclerHome.class.getClassLoader();}
            @Override public Object getSystemService(String name) {return "autofill".equals(name)?null:super.getSystemService(name);}
        };
        host=new FrameLayout(c) {
            @Override public int getWindowVisibility() {return VISIBLE;}
            @Override public boolean hasWindowFocus() {return true;}
            @Override public boolean isAttachedToWindow() {return reportAttached;}
        };
        var root=Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{ViewParent.class},(p,m,a)->{
            if(m.getName().equals("requestLayout"))dirty=true;
            if(m.getName().equals("getChildVisibleRect"))return ((Rect)a[1]).intersect(0,0,host.getWidth(),host.getHeight());
            if(m.getReturnType()==boolean.class)return false;
            if(m.getReturnType()==int.class)return 0;
            return null;
        });
        var assign=View.class.getDeclaredMethod("assignParent",ViewParent.class);
        assign.setAccessible(true);assign.invoke(host,root);
    }
    private final class Adapter extends RecyclerView.Adapter<Holder> {
        @Override public int getItemCount(){return 60;}
        @Override public int getItemViewType(int index){return Math.min(index,8);}
        @Override public Holder onCreateViewHolder(ViewGroup parent,int type){
            View v=switch(type){
                case 0 -> new View(c);
                case 1 -> new HomeSmoke.RefreshHeaderLayout(c);
                case 2 -> HomeSmoke.header(c);
                case 3 -> HomeSmoke.daily(c,x->{daily++;desktop(false);});
                case 4 -> HomeSmoke.label(c,"今日精选");
                case 5 -> HomeSmoke.songs(c,x->songs++);
                case 6 -> HomeSmoke.label(c,"推荐歌单");
                case 7 -> HomeSmoke.albums(c,x->{albums++;desktop(false);},false);
                default -> HomeSmoke.label(c,"推荐内容");
            };
            int[] sizes={46,0,-2,165,48,175,48,154,70};
            v.setLayoutParams(new RecyclerView.LayoutParams(-1,type==2?-2:dp(sizes[type])));return new Holder(v);
        }
        @Override public void onBindViewHolder(Holder holder,int index){if(index==2)binds++;}
        @Override public void onViewRecycled(Holder holder){if(holder.getItemViewType()==2)recycled++;}
    }
    private void createPage(){
        page=new HomeSmoke.StackLayout(c);host.addView(page,-1,-1);
        main=new HomeSmoke.MainDeskViewPager(c);
        var lp=new FrameLayout.LayoutParams(-1,-1);lp.topMargin=dp(72);page.addView(main,lp);
        pager=new HomeSmoke.MainDesckChildViewPager(c);main.addView(pager);
        frame=new FrameLayout(c);pager.addView(frame);
        list=new MusicHallCellRecyclerView(c);frame.addView(list,-1,-1);
        list.setLayoutManager(new LinearLayoutManager(c));list.setItemAnimator(null);list.setItemViewCacheSize(0);
        list.setAdapter(new Adapter());
        var mine=HomeSmoke.profile(c,v->{profile++;desktop(false);});mine.setTranslationX(dp(480));main.addView(mine);
        title=text("推荐      乐馆      听书      更多",16,0xff152130);title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(20),0,0,0);var tp=new FrameLayout.LayoutParams(-1,dp(46));tp.topMargin=dp(72);page.addView(title,tp);
        search=text("搜索音乐",14,0xff677381);search.setPadding(dp(19),0,0,0);
        search.setOnClickListener(v->{searches++;desktop(false);});
        var sp=new FrameLayout.LayoutParams(-1,dp(42));sp.setMargins(dp(16),dp(19),dp(16),0);page.addView(search,sp);
    }
    private void createBottom(){
        // Detached views lack AttachInfo and report a zero window location. Use the feed origin
        // for both coordinates while keeping the actual overlap and layout params under test.
        bottom=new FrameLayout(c){
            @Override public boolean isAttachedToWindow(){return true;}
            @Override public int getWindowVisibility(){return VISIBLE;}
            @Override public void getLocationInWindow(int[] xy){xy[0]=0;xy[1]=getTop()-main.getTop();}
        };
        host.addView(bottom,new FrameLayout.LayoutParams(-1,dp(110),Gravity.BOTTOM));
        var clip=new HomeSmoke.ClipBottomConstraintLayout(c);bottom.addView(clip);
        minibar=new HomeSmoke.MinibarRootLayout(c);clip.addView(minibar,-1,dp(56));
        var art=HomeSmoke.image(c,2);art.setOutlineProvider(HostUiKt.rounded(art,dp(10)));art.setClipToOutline(true);
        HomeSmoke.place(minibar,art,18,8,40,40);
        mini=text("晴日来信  ·  南岸",15,0xff192531);mini.setPadding(dp(72),0,dp(68),0);mini.setOnClickListener(v->opened++);
        minibar.addView(mini);
        queue=text("队列",14,0xff243445);queue.setContentDescription("歌曲队列");queue.setOnClickListener(v->full++);
        minibar.addView(queue,new FrameLayout.LayoutParams(dp(52),-1,Gravity.END));
        nav=new LinearLayout(c);clip.addView(nav,new FrameLayout.LayoutParams(-1,dp(54),Gravity.BOTTOM));
        for(String name:List.of("首页","我的")) {
            var tab=new FrameLayout(c);tab.setTag(19+nav.getChildCount()*12);
            tab.setOnClickListener(v->{
                for(int i=0;i<nav.getChildCount();i++)nav.getChildAt(i).setSelected(nav.getChildAt(i)==v);
                feed.navigationChanged();
            });
            var label=text(name,16,name.equals("首页")?0xff00875d:0xff666b73);label.setGravity(Gravity.CENTER);
            label.setHorizontallyScrolling(false);
            tab.addView(label,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
            nav.addView(tab,new LinearLayout.LayoutParams(0,-1,1f));
        }
        nav.getChildAt(0).setSelected(true);skin(false);
    }
    private void skin(boolean night){
        int bg=night?0xff101316:0xfff6f8fa,plate=night?0xff20252a:Color.WHITE;
        host.setBackgroundColor(bg);title.setBackgroundColor(bg);bottom.setBackgroundColor(plate);nav.setBackgroundColor(plate);
        var field=new GradientDrawable();field.setColor(plate);field.setCornerRadius(dp(22));search.setBackground(field);
        for(var t:List.of(title,search,mini,queue,(TextView)((FrameLayout)nav.getChildAt(1)).getChildAt(0)))
            t.setTextColor(t==title||t==mini?(night?0xfff4f6f9:0xff15222b):(night?0xffbac4cf:0xff566271));
        ((TextView)((FrameLayout)nav.getChildAt(0)).getChildAt(0)).setTextColor(night?0xff63e5b5:0xff007c5a);
        host.requestLayout();
    }
    private void frame(){
        if(panel()!=null && panel().getForeground()!=probe)panel().setForeground(probe);
        if(dirty || host.isLayoutRequested()) {
            dirty=false;layouts++;HomeSmoke.layout(host,width,height);host.getViewTreeObserver().dispatchOnGlobalLayout();
        }
        host.getViewTreeObserver().dispatchOnPreDraw();
        if(observeReturn && panel()!=null && panel().isShown() && !panel().isLayoutRequested()){
            firstY=panel().getScrollY();firstX=shelf().getScrollX();observeReturn=false;
        }
        handler.postDelayed(this::frame,18);
    }
    private void start(Context system,File base) throws Exception {
        dir=base;handler=new Handler(Looper.getMainLooper());createRoot(system);createPage();createBottom();
        feed=new HomeFeed(host,()->desktop && HostNavigation.INSTANCE.homeSelected(nav)?nav:null);
        pager.setOnScrollChangeListener((view,x,y,px,py)->feed.onScrollChanged());
        list.addOnScrollListener(new RecyclerView.OnScrollListener(){@Override public void onScrolled(RecyclerView rv,int x,int y){feed.onScrollChanged();}});
        frame();check(holder(2)!=null && holder(2).getHeight()==0 && holder(5)!=null,"initial rows");
        draw();check(list.measures>0 && list.layouts>0 && list.draws>0,"counters not live");
        sampler=new PageSampler(handler,page,bottom);
        sample(true);feed.start();feed.start();next();
    }
    private void sample(boolean expected) {
        int start=page.draws;
        sampler.run();
        check((sampler.getFrame().getValue()!=null)==expected,"stale bottom bitmap");
        check(page.draws-start==(expected?1:0),"unexpected bottom sampling");
        new Frost(title,0f,true).update(page,true);
        check(page.draws-start==(expected?2:0),"unexpected header sampling");
        new Frost(queue,0f,false).update(page,true);
        check(page.draws-start==(expected?3:0),"unexpected queue sampling");
        check(HomeRendering.INSTANCE.active(main)!=expected && !HomeRendering.INSTANCE.active(new FrameLayout(c)),"window scope");
        sampler.request(android.os.SystemClock.uptimeMillis());
        check(handler.hasCallbacks(sampler)==expected,"queue sampler gate");
        sampler.stop(false);
    }
    private View holder(int index){var h=list.findViewHolderForAdapterPosition(index);return h==null?null:h.itemView;}
    private HomePanel panel(){
        HomePanel found=null;
        for(int i=0;i<frame.getChildCount();i++)if(frame.getChildAt(i) instanceof HomePanel p){check(found==null,"duplicate home");found=p;}
        return found;
    }
    private HomePanel home(){
        var p=panel();check(p!=null && p.isShown() && p.getHeight()>0 && list.getVisibility()==View.GONE,"no exclusive panel");
        check(p.getTop()==dp(46) && p.getBottom()+main.getTop()-p.getPaddingBottom()==bottom.getTop(),"category or player overlap");
        check(holder(2)!=null && ((ViewGroup)holder(2)).getChildCount()==1,"header mutation");return p;
    }
    private void nativePage(){check(panel()==null && list.getVisibility()==View.VISIBLE && frame.getChildCount()==1,"not fully restored");}
    private void desktop(boolean value){desktop=value;feed.navigationChanged();}
    private void tab(int i){nav.getChildAt(i).callOnClick();}
    private View button(String title){var b=HomeSmoke.action(home(),title);check(b!=null,"missing "+title);return b;}
    private void tap(String title){button(title).callOnClick();}
    private void draw(){
        if(scratch==null || scratch.getWidth()!=host.getWidth() || scratch.getHeight()!=host.getHeight()){
            if(scratch!=null)scratch.recycle();scratch=Bitmap.createBitmap(host.getWidth(),host.getHeight(),Bitmap.Config.ARGB_8888);
        }
        host.getViewTreeObserver().dispatchOnPreDraw();
        int before=list.draws;host.draw(new Canvas(scratch));
        if(panel()!=null && panel().isShown()) {check(before==list.draws,"dual draw");drawn++;}
    }
    private HorizontalScrollView shelf() {
        var body=(ViewGroup)home().getChildAt(0);
        for(int i=0;i<body.getChildCount();i++)if(body.getChildAt(i) instanceof HorizontalScrollView strip)return strip;
        throw new AssertionError("missing album strip");
    }
    // Draw the same detached hierarchy into a hardware canvas and read back a real GPU buffer.
    private void hardware(String name,boolean night) throws Exception {
        var p=home();int old=list.draws,panels=probe.draws,desktops=page.draws;
        var node=new RenderNode("isolated home");node.setPosition(0,0,host.getWidth(),host.getHeight());
        host.getViewTreeObserver().dispatchOnPreDraw();
        var canvas=node.beginRecording();check(canvas.isHardwareAccelerated(),"software recording");
        try {host.draw(canvas);} finally {node.endRecording();}
        var result=MinibarRender.readFrame(node);node.discardDisplayList();
        try {
            check(probe.draws==panels+1 && page.draws==desktops+1 && list.draws==old,"not one home draw on hardware");
            int top=main.getTop()+p.getTop();int color=result.getPixel(1,top+dp(8));
            check(Color.alpha(color)==255 && (night?Color.luminance(color)<.1:Color.luminance(color)>.8),"wrong surface colour");
            var tile=button("海岸线以北");var b=new Rect();check(tile.getGlobalVisibleRect(b),"album offscreen");
            int pixel=result.getPixel(b.centerX(),b.top+b.width()/2);
            check(Color.alpha(pixel)==255 && pixel!=color && Color.green(pixel)>Color.red(pixel),"missing cover on GPU");
            int ink=0;
            for(int x=dp(53);x<dp(148);x++)for(int y=top+dp(12);y<top+dp(45);y++)
                if(Math.abs(Color.green(color)-Color.green(result.getPixel(x,y)))>48)ink++;
            check(ink>200,"missing greeting on GPU");
            try(var out=new FileOutputStream(new File(dir,name+"-gpu.png"))){check(result.compress(Bitmap.CompressFormat.PNG,100,out),"GPU PNG");}
        } finally {result.recycle();}
    }
    private void capture(String name) throws Exception {
        draw();var p=home();int text=0;int y=main.getTop()+p.getTop();int bg=scratch.getPixel(0,y+2);
        for(int i=dp(52);i<dp(148);i++)for(int j=y+dp(12);j<y+dp(45);j++)if(scratch.getPixel(i,j)!=bg)text++;
        check(text>200,"missing greeting pixels");
        try(var out=new FileOutputStream(new File(dir,name+".png"))){check(scratch.compress(Bitmap.CompressFormat.PNG,100,out),"PNG");}
    }
    private void drag(View target) {
        Rect area=new Rect();check(target.getGlobalVisibleRect(area),"drag start");int before=home().getScrollY();
        long start=android.os.SystemClock.uptimeMillis();
        int[] actions={MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_CANCEL};
        for(int i=0;i<actions.length;i++) {
            var e=MotionEvent.obtain(start,start+16L*i,actions[i],area.centerX(),area.centerY()-dp(Math.min(i,2)*36),0);
            try {host.dispatchTouchEvent(e);} finally {e.recycle();}
        }
        check(home().getScrollY()>before+dp(12),"drag blocked");
    }
    private void next(){
        handler.postDelayed(()->{
            try {System.out.println("step "+step);runStep(step++);}
            catch(Throwable failure){fail(failure);}
        },320);
    }
    private void startWithoutCovers(){
        nativePage();
        var grid=(ViewGroup)holder(5);
        for(int i=0;i<grid.getChildCount();i++) {
            var cover=(ImageView)((ViewGroup)grid.getChildAt(i)).getChildAt(0);
            cover.setImageDrawable(null);
            if(i==0) lateCover=cover;
        }
        reportAttached=true;
        feed=new HomeFeed(host,()->desktop && HostNavigation.INSTANCE.homeSelected(nav)?nav:null);
        feed.start();
    }
    private void runStep(int n) throws Exception {
        var config=Yinli.INSTANCE.config;
        switch(n) {
            case 0 -> {
                sample(false);capture("home-light");if(gpu)hardware("home-light",false);
                check(Yinli.INSTANCE.current.getKey().isEmpty(),"requires a song");
                check(HostViewsKt.findMinibarQueue(minibar)==queue,"missing native queue");
                queue.callOnClick();mini.callOnClick();check(full==1 && opened==1,"native player");
                list.resetCounters();drawn=0;baseline=layouts;prior=button("沿海慢车，南岸");
                for(int i=0;i<20;i++)feed.navigationChanged();
            }
            case 1 -> {
                check(layouts==baseline && prior==button("沿海慢车，南岸"),"layout loop or duplicate binding");
                for(int i=0;i<8;i++){
                    host.forceLayout();frame.forceLayout();main.forceLayout();pager.forceLayout();list.forceLayout();
                    ((View)main.getParent()).forceLayout();HomeSmoke.layout(host,width,height);draw();
                }
                drag(prior);home().scrollTo(0,0);skin(true);
            }
            case 2 -> {
                sample(false);capture("home-dark");check(songs==0,"drag dispatched a song");
                if(gpu){hardware("home-dark",true);System.out.println("PASS GPU light and dark, each desktop=1 panel=1 native=0, surface, greeting and album pixels");}
                check(list.measures==0 && list.layouts==0 && list.draws==0 && drawn==9,"native feed work behind panel");
                System.out.println("PASS home single render, 9 panel frames, native measure=0 layout=0 draw=0, drag and skin");
                skin(false);width=310;host.requestLayout();
            }
            case 3 -> {capture("home-compact");width=390;host.requestLayout();}
            case 4 -> {home();tab(1);}
            case 5 -> {nativePage();tab(0);}
            case 6 -> {home();search.callOnClick();}
            case 7 -> {nativePage();check(searches==1,"search not dispatched");desktop(true);}
            case 8 -> {tap("每日推荐");}
            case 9 -> {nativePage();check(daily==1,"daily");desktop(true);}
            case 10 -> {tap("最近播放");}
            case 11 -> {nativePage();check(profile==1,"history");desktop(true);}
            case 12 -> {tap("本地音乐");}
            case 13 -> {nativePage();check(profile==2,"local");desktop(true);}
            case 14 -> {tap("收藏");}
            case 15 -> {
                nativePage();check(profile==3 && songs==0,"collection dispatched elsewhere");
                main.removeViewAt(1);desktop(true);
            }
            case 16 -> {tap("海岸线以北");}
            case 17 -> {
                nativePage();check(albums==1,"album");desktop(true);
                System.out.println("PASS host entry dispatch, search, tabs, daily, history, local, collection and fallback album");
            }
            case 18 -> {tap("沿海慢车，南岸");tap("沿海慢车，南岸");check(songs==1,"duplicate play");}
            case 19 -> {
                prior=button("沿海慢车，南岸");pager.scrollTo(dp(60),0);prior.callOnClick();
                check(songs==1,"dispatch during swipe");
            }
            case 20 -> {nativePage();pager.scrollTo(0,0);}
            case 21 -> {
                home();prior.callOnClick();check(songs==1,"stale listener");
                previous=binds;list.getAdapter().notifyDataSetChanged();host.requestLayout();
            }
            case 22 -> {
                home();check(binds>previous,"QQ did not rebind");
                var old=button("沿海慢车，南岸");var item=(ViewGroup)((ViewGroup)holder(5)).getChildAt(0);
                ((TextView)item.getChildAt(1)).setText("新的曲目");old.callOnClick();check(songs==1,"stale title");
            }
            case 23 -> {
                button("新的曲目，南岸");var item=(ViewGroup)((ViewGroup)holder(5)).getChildAt(0);
                item.setEnabled(false);tap("新的曲目，南岸");check(songs==1,"disabled row");item.setEnabled(true);
                config.put("homeSections","推荐歌曲,快捷入口").put("homeSongCount",2);feed.navigationChanged();
            }
            case 24 -> {
                button("新的曲目，南岸");button("每日推荐");check(HomeSmoke.action(home(),"海岸线以北")==null &&
                        HomeSmoke.action(home(),"夜晚的船，远岛")==null,"config not applied");
                var body=(ViewGroup)home().getChildAt(0);check(((TextView)body.getChildAt(1)).getText().toString().equals("推荐歌曲"),"wrong section order");
                config.remove("homeSections");config.remove("homeSongCount");feed.navigationChanged();
                System.out.println("PASS category swipe, rebind, stale or disabled actions, one dispatch and settings");
            }
            case 25 -> {
                shelf().scrollTo(dp(74),0);shelfX=shelf().getScrollX();home().scrollTo(0,dp(85));
                check(shelfX>0 && home().getScrollY()>0,"no scroll");previous=home().getScrollY();feed.pause();observeReturn=true;
            }
            case 26 -> {nativePage();feed.start();feed.start();}
            case 27 -> {
                check(firstY==previous && firstX==shelfX && home().getScrollY()==previous && shelf().getScrollX()==shelfX,"first frame scroll restore");
                System.out.println("PASS shelf and vertical offsets restored on first layout");tap("完整推荐");
            }
            case 28 -> {nativePage();sample(true);draw();check(list.draws>0,"no native rendering");list.scrollBy(0,dp(1800));}
            case 29 -> {nativePage();check(recycled>0 && holder(2)==null,"header not recycled");list.scrollToPosition(0);}
            case 30 -> {nativePage();check(holder(2)!=null,"no native refresh");tab(1);}
            case 31 -> {nativePage();tab(0);}
            case 32 -> {home();check(home().getScrollY()==0,"native mode retained old position");list.setVisibility(View.VISIBLE);draw();}
            case 33 -> {home();feed.pause();feed.start();System.out.println("PASS scroll restoration, full recommendations, recycling, tab return, host reveals original");}
            case 34 -> {home();frame.setMeasureAllChildren(true);host.requestLayout();}
            case 35 -> {nativePage();frame.setMeasureAllChildren(false);host.requestLayout();}
            case 36 -> {home();list.setVisibility(View.INVISIBLE);draw();}
            case 37 -> {check(panel()==null && list.getVisibility()==View.INVISIBLE,"changed host visibility");list.setVisibility(View.VISIBLE);tab(1);}
            case 38 -> {nativePage();tab(0);}
            case 39 -> {home();frame.removeView(list);}
            case 40 -> {check(panel()==null && list.getVisibility()==View.VISIBLE,"orphan or hidden recycler");frame.addView(list,-1,-1);}
            case 41 -> {
                home();list.resetCounters();
                // Android still draws a GONE child while a legacy animation is attached.
                var fade=new android.view.animation.AlphaAnimation(1f,.8f);fade.setDuration(3000);
                int before=probe.draws;list.startAnimation(fade);draw();
                check(probe.draws==before && list.draws==1,"animated frame did not belong to QQ");
                check(panel()==null || !panel().isShown(),"native animation and custom panel in the same frame");
                check(list.getAnimation()==fade,"host animation cancelled");
            }
            case 42 -> {nativePage();list.clearAnimation();host.requestLayout();}
            case 43 -> {
                home();prior=button("将夏天收进口袋，山谷计划");
                replacement=new RelativeLayout(c);replacement.setBackgroundColor(0xff7e45bd);
                replacement.setVisibility(View.GONE);frame.addView(replacement,-1,-1);
            }
            case 44 -> {
                home();replacement.setVisibility(View.VISIBLE);HomeSmoke.layout(host,width,height);
                // No global-layout or scheduled reconciliation between visibility change and draw.
                prior.callOnClick();check(songs==1,"click leaked through replacement");
                int before=probe.draws,nativeBefore=list.draws;draw();
                check(probe.draws==before && list.draws==nativeBefore && scratch.getPixel(dp(30),dp(200))==0xff7e45bd,"replacement not exclusive");
                check(panel()==null || !panel().isShown(),"panel painted below replacement");
            }
            case 45 -> {
                check(panel()==null || !panel().isShown(),"panel reclaimed covered frame");
                check(replacement.getVisibility()==View.VISIBLE && replacement.getParent()==frame,"replacement altered");
                replacement.setVisibility(View.INVISIBLE);draw();
            }
            case 46 -> {
                home();frame.removeView(replacement);replacement=null;
                System.out.println("PASS animation on GONE feed, immediate replacement, blocked taps and visibility-only recovery");
                competitor=new HomeFeed(host,()->nav);competitor.start();
            }
            case 47 -> {
                home();check(frame.getChildCount()==2,"multiple controllers attached");
                competitor.close();check(HomeRendering.INSTANCE.active(page),"other owner cleared sampling guard");
                for(int i=0;i<12;i++){feed.pause();nativePage();feed.start();}
            }
            case 48 -> {
                home();sample(false);prior=button("完整推荐");
                var obsolete=panel();frame.removeView(obsolete);draw();prior.callOnClick();
                check(!obsolete.isShown(),"detached panel visible");
            }
            case 49 -> {
                home();sample(false);check(frame.getChildCount()==2,"orphan after panel replacement");
                System.out.println("PASS second owner, repeated pause/resume, external panel removal and reacquisition");
                feed.pause();replacement=new RelativeLayout(c);frame.addView(replacement,-1,-1);feed.start();
            }
            case 50 -> {
                check(panel()==null && list.getVisibility()==View.VISIBLE,"claimed a frame already covered by QQ");
                replacement.setVisibility(View.INVISIBLE);draw();
            }
            case 51 -> {
                home();var lp=replacement.getLayoutParams();lp.width=dp(25);lp.height=dp(25);
                replacement.setLayoutParams(lp);replacement.setVisibility(View.VISIBLE);
            }
            case 52 -> {
                home();frame.removeView(replacement);replacement=null;
                System.out.println("PASS covered initial frame, INVISIBLE recovery and small sibling");
                tab(1);
            }
            case 53 -> {
                nativePage();
                // QQ reports the tap before the selected tab and the pager settle. No new layout.
                feed.navigationChanged();
                handler.postDelayed(()->{
                    nav.getChildAt(1).setSelected(false);nav.getChildAt(0).setSelected(true);
                },110);
            }
            case 54 -> {
                check(panel()!=null && panel().isShown(),"lost home when selection settled after the callback");
                home();main.scrollTo(dp(390),0);feed.navigationChanged();draw();tab(1);
            }
            case 55 -> {
                nativePage();tab(0);main.scrollTo(0,0);
                pager.getChildAt(0).setTranslationX(dp(47));
                handler.postDelayed(()->pager.getChildAt(0).setTranslationX(0),130);
            }
            case 56 -> {
                check(panel()!=null && panel().isShown(),"lost home when pager translation settled without layout");
                home();list.setVisibility(View.VISIBLE);draw();
            }
            case 57 -> {
                check(panel()!=null && panel().isShown(),"host reveal entered permanent native mode");home();
                System.out.println("PASS delayed selection, translation-only settle, host visibility reset and automatic return");
                feed.setGlassTop(()->bottom.getTop()-main.getTop()-dp(19));feed.navigationChanged();
            }
            case 58 -> {
                var p=panel();check(p!=null && p.isShown() && p.getBottom()==frame.getHeight() &&
                    p.getBottom()-p.getPaddingBottom()+main.getTop()==bottom.getTop()-dp(19),"glass plate overlaps list");
                p.scrollTo(0,dp(550));list.resetCounters();draw();
                check(scratch.getPixel(dp(10),bottom.getTop()-dp(9))==0xfff6f8fa && list.draws==0,"content leaked under minibar");
                feed.setGlassTop(null);feed.navigationChanged();
            }
            case 59 -> {
                home();check(!feed.returnToHome(),"ordinary tab click intercepted");tap("完整推荐");
                System.out.println("PASS glass plate inset, solid background at the edge, no content below player, native inset restore");
            }
            case 60 -> {
                nativePage();list.scrollBy(0,dp(1750));
            }
            case 61 -> {
                nativePage();check(list.canScrollVertically(-1) && feed.returnToHome(),"explicit return not handled");
            }
            case 62 -> {
                home();check(!list.canScrollVertically(-1) && !feed.returnToHome(),"return did not restore home");
                System.out.println("PASS reselect Home after scrolling full recommendations");
                // The hidden native list must not be measured. Arrange the new QQ cells while it owns the frame.
                feed.pause();
                var mine=HomeSmoke.profile(c,v->{profile++;desktop(false);});mine.setTranslationX(dp(480));main.addView(mine);
                var dailyRow=(ViewGroup)holder(3);dailyRow.removeAllViews();
                var outer=new FrameLayout(c);var visual=new HomeSmoke.RecommendForYouV21DailyVisualView(c);
                visual.setOnClickListener(v->{daily++;desktop(false);});
                var play=new HomeSmoke.RecommendForYouV21PlayButtonView(c);
                play.setOnClickListener(v->{throw new AssertionError("played instead of opening daily");});
                HomeSmoke.place(visual,play,130,116,31,31);outer.setClickable(true);outer.addView(visual);
                HomeSmoke.place(outer,new HomeSmoke.RecommendForYouV21DailyTextCarouselView(c),13,34,143,19);
                dailyRow.addView(outer,dp(169),dp(165));feed.start();
            }
            case 63 -> {
                button("收藏");button("最近播放");button("本地音乐");button("海岸线以北");tap("每日推荐");
            }
            case 64 -> {
                nativePage();check(daily==2,"v21 daily click missed");desktop(true);
            }
            case 65 -> {
                home();button("每日推荐");button("海岸线以北");
                System.out.println("PASS v21 visual Daily card, four shortcuts and album shelf after library load");
                main.removeViewAt(1);feed.navigationChanged();
            }
            case 66 -> {
                button("收藏");button("每日推荐");button("本地音乐");tap("最近播放");
                check(nav.getChildAt(1).isSelected() && profile==3,"cold shortcut changed song or missed tab");
                feed.cancelShortcut();
                main.addView(HomeSmoke.profile(c,v->{profile++;desktop(false);}));
            }
            case 67 -> {
                nativePage();check(profile==3,"late target after intervening touch");main.removeViewAt(1);tab(0);
            }
            case 68 -> {
                home();tap("收藏");
                handler.postDelayed(()->main.addView(HomeSmoke.profile(c,v->{profile++;desktop(false);})),65);
            }
            case 69 -> {
                nativePage();check(profile==4 && songs==1,"cold shortcut did not open real library target once");
                desktop(true);tab(0);
            }
            case 70 -> {
                home();check(profile==4,"delayed duplicate");
                System.out.println("PASS cold library shortcut, interruption, late profile inflation and single dispatch");
                feed.close();feed.start();
            }
            case 71 -> {
                nativePage();sample(true);draw();check(opened==1 && full==1 && songs==1 && daily==2 && profile==4 && searches==1 && albums==1,"side effects");
                check(holder(2).getHeight()==0 && holder(3).getTop()==dp(46),"native header altered");
                System.out.println("PASS bottom sampler and frost, blocked in home, no retained bitmap, other windows and restoration");
                System.out.println("PASS unsafe frame, host invisibility, removal, reattach and terminal close");
                // Report attachment only for the warm-up branch. There is no system window here.
                startWithoutCovers();
            }
            case 72 -> {
                nativePage();check(!HomeRendering.INSTANCE.active(host),"hidden before first cover");
                var delivered=HomeSmoke.art(0);delivered.eraseColor(0xff268371);lateCover.setImageBitmap(delivered);
            }
            case 73 -> {
                var p=home();draw();
                var body=(ViewGroup)p.getChildAt(0);var first=(ViewGroup)body.getChildAt(body.getChildCount()-6);
                var art=first.getChildAt(0);var box=new Rect();art.getDrawingRect(box);host.offsetDescendantRectToMyCoords(art,box);
                check(scratch.getPixel(box.centerX(),box.centerY())==0xff268371,"late native cover missing");
                feed.close();startWithoutCovers();
            }
            case 74 -> { nativePage();draw(); }
            case 75 -> { nativePage(); }
            case 76 -> {
                home();check(lateCover.getDrawable()==null,"created host artwork");
                feed.close();reportAttached=false;
                System.out.println("PASS initial cover grace period, delivered pixels and timeout without a second list");
            }
            case 77 -> {
                nativePage();check(!HomeRendering.INSTANCE.active(host),"leaked home window");
                System.exit(0);return;
            }
            default -> throw new AssertionError("unexpected step");
        }
        next();
    }
    private static void fail(Throwable e){e.printStackTrace(System.out);System.exit(1);}
    public static void main(String[] args){
        try {
            var test=new RecyclerHome();test.gpu=List.of(args).contains("--home-gpu");
            test.start(LyricsSmoke.testContext(),new File(args[0]));Looper.loop();
        }
        catch(Throwable e){fail(e);}
    }
}
