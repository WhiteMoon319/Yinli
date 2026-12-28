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
    private HomePanel firstPanel;
    private int step,width=390,height=846,layouts,binds,recycled,previous,baseline,drawn;
    private int searches,daily,profile,albums,songs,opened,full;
    private View prior,steadySong,steadyAlbum,steadyHeader;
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
    private void glassViewport(HomePanel p) throws Exception {
        var layer=p.getGlass();check(layer!=null && !p.getClipToPadding(),"glass not enabled");
        int top=main.getTop()+p.getTop(),cut=p.getHeight()-p.getPaddingBottom();
        int old=list.draws,panels=probe.draws,desktops=page.draws;
        var node=new RenderNode("home and two glass sources");node.setPosition(0,0,host.getWidth()*2,host.getHeight());
        var canvas=node.beginRecording();
        try {
            host.draw(canvas);check(layer.getNode().hasDisplayList(),"empty display list");
            canvas.translate(host.getWidth(),top);var paint=new Paint();paint.setColor(layer.getPaper());
            canvas.drawRect(0,0,p.getWidth(),p.getHeight(),paint);canvas.drawRenderNode(layer.getNode());
        } finally {node.endRecording();}
        var result=MinibarRender.readFrame(node);node.discardDisplayList();
        try {
            check(list.draws==old && panels+1==probe.draws && desktops+1==page.draws,"glass replay drew desktop or panel twice");
            int art=0,matched=0,total=0;
            for (int y=cut-dp(52);y<cut+dp(17);y++) for(int x=dp(20);x<p.getWidth()-dp(20);x+=4) {
                int pixel=result.getPixel(x+host.getWidth(),y+top);
                if(y>=cut && pixel!=layer.getPaper())art++;
                if(pixel==result.getPixel(x,y+top))matched++;
                total++;
            }
            check(art>120 && matched*100>total*98,"glass source not aligned or blank "+art+" "+matched+"/"+total);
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
        },step>=92 ? 1230 : 320);
    }
    private TextView nativeTitle(int section,int cell,int child) {
        var row=(ViewGroup)((ViewGroup)holder(section)).getChildAt(cell);
        return (TextView)row.getChildAt(child);
    }
    private void coldStart(boolean rowsReady) {
        nativePage();
        check(main.getChildCount()==2 && main.getChildAt(1).getX()-main.getScrollX()>=main.getWidth(),"profile covers home");
        var grid=(ViewGroup)holder(5);
        for(int i=0;i<grid.getChildCount();i++) {
            var cover=(ImageView)((ViewGroup)grid.getChildAt(i)).getChildAt(0);
            cover.setImageDrawable(null);
            if(i==0) lateCover=cover;
        }
        grid.setAlpha(rowsReady?1f:0f);
        reportAttached=true;list.resetCounters();
        feed=new HomeFeed(host,()->desktop && HostNavigation.INSTANCE.homeSelected(nav)?nav:null);
        feed.start();
        // Simulate traversal before the Handler has had any chance to run. The host must
        // skip only the traversal where a new child is attached, not frames awaiting data.
        check(host.getViewTreeObserver().dispatchOnPreDraw(),"first native frame submitted");
        HomeSmoke.layout(host,width,height);host.getViewTreeObserver().dispatchOnGlobalLayout();
        check(!host.getViewTreeObserver().dispatchOnPreDraw(),"blocked a second frame");
        firstPanel=panel();
        check(firstPanel!=null && firstPanel.isShown() && firstPanel.getHeight()>0 &&
            HomeRendering.INSTANCE.active(host) && frame.getChildCount()==2,"missing first frame");
        if(rowsReady) home(); else loading();
        draw();check(list.draws==0,"native rows on first frame");
        int y=main.getTop()+firstPanel.getTop()+dp(120);
        for(int x=0;x<dp(16);x++)check(scratch.getPixel(x,y)==0xfff6f8fa,"another page painted into the gutter");
    }
    private void loading(){
        check(panel()==firstPanel && firstPanel.isShown() && list.getVisibility()==View.INVISIBLE &&
            HomeSmoke.action(firstPanel,"完整推荐")!=null && HomeSmoke.action(firstPanel,"每日推荐")==null &&
            HomeSmoke.action(firstPanel,"将夏天收进口袋，山谷计划")==null,"wrong or interactive loading rows");
        draw();check(list.draws==0,"painted native rows while waiting");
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
                firstPanel=home();list.resetCounters();prior=button("沿海慢车，南岸");pager.scrollTo(dp(60),0);prior.callOnClick();
                check(songs==1,"dispatch during swipe");
            }
            case 20 -> {
                draw();check(home()==firstPanel && list.draws==0,"original exposed mid-swipe");
                prior.callOnClick();check(songs==1,"dispatch during drag");pager.scrollTo(0,0);
            }
            case 21 -> {
                check(home()==firstPanel && button("沿海慢车，南岸")==prior && songs==1,"cancelled swipe reset home");
                list.resetCounters();previous=binds;list.getAdapter().notifyDataSetChanged();host.requestLayout();
            }
            case 22 -> {
                home();draw();check(binds>previous && list.draws==0,"QQ did not rebind invisibly");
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
                list.resetCounters();p.scrollTo(0,dp(24));draw();sample(false);
                check(HomeRendering.INSTANCE.panel(page)==p && HomeRendering.INSTANCE.panel(new View(c))==null,"wrong glass window");
                if(gpu) {glassViewport(p);p.scrollBy(0,dp(51));glassViewport(p);}
                int edge=p.getHeight()-p.getPaddingBottom();
                var e=MotionEvent.obtain(10,10,MotionEvent.ACTION_DOWN,dp(80),edge+dp(7),0);
                try {check(!p.dispatchTouchEvent(e),"tap went under glass");}finally{e.recycle();}
                p.scrollTo(0,dp(550));draw();
                check(p.getScrollY()>0 && p.getChildAt(0).getBottom()-p.getScrollY()<=edge+1,"end row not clear of glass");
                check(scratch.getPixel(dp(10),bottom.getTop()-dp(9))==0xfff6f8fa && list.draws==0,"leak at end of list");
                feed.setGlassTop(null);feed.navigationChanged();
            }
            case 59 -> {
                check(home().getGlass()==null && home().getClipToPadding(),"native clipping not restored");
                check(!feed.returnToHome(),"ordinary tab click intercepted");tap("完整推荐");
                System.out.println("PASS aligned glass viewport, scroll, one traversal, no taps below player, end inset and native clipping");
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
                // The previous step kept the simulated library centered for a real visible
                // target. On returning home the pager would move it off-screen again.
                main.getChildAt(1).setTranslationX(dp(480));
                System.out.println("PASS cold library shortcut, interruption, late profile inflation and single dispatch");
                feed.close();feed.start();
            }
            case 71 -> {
                nativePage();sample(true);draw();check(opened==1 && full==1 && songs==1 && daily==2 && profile==4 && searches==1 && albums==1,"side effects");
                check(holder(2).getHeight()==0 && holder(3).getTop()==dp(46),"native header altered");
                System.out.println("PASS bottom sampler and frost, blocked in home, no retained bitmap, other windows and restoration");
                System.out.println("PASS unsafe frame, host invisibility, removal, reattach and terminal close");
                // Report an attached root only for startup. This fixture has no system window.
                coldStart(true);
            }
            case 72 -> {
                check(home()==firstPanel && list.draws==0,"waited for artwork");sample(false);
                capture("home-no-art");prior=button("将夏天收进口袋，山谷计划");
                var delivered=HomeSmoke.art(0);delivered.eraseColor(0xff268371);lateCover.setImageBitmap(delivered);
            }
            case 73 -> {
                var p=home();draw();
                var body=(ViewGroup)p.getChildAt(0);var first=(ViewGroup)body.getChildAt(body.getChildCount()-6);
                var art=first.getChildAt(0);var box=new Rect();art.getDrawingRect(box);host.offsetDescendantRectToMyCoords(art,box);
                check(scratch.getPixel(box.centerX(),box.centerY())==0xff268371,"late native cover missing");
                check(p==firstPanel && button("将夏天收进口袋，山谷计划")==prior && list.draws==0,"rebuilt for artwork");
                System.out.println("PASS first eligible pre-draw, no native frame, late cover swaps in place");
                feed.close();coldStart(true);
            }
            case 74 -> { home();draw();sample(false); }
            case 75 -> { check(home()==firstPanel,"lost home without artwork"); }
            case 76 -> {
                home();check(lateCover.getDrawable()==null && list.draws==0,"created host artwork or exposed original");
                System.out.println("PASS unavailable cover stays local, single home, zero native draws");
                feed.close();coldStart(false);
            }
            case 77 -> {
                loading();sample(false);
                try(var out=new FileOutputStream(new File(dir,"home-loading.png"))){check(scratch.compress(Bitmap.CompressFormat.PNG,100,out),"loading PNG");}
                // Invisible RecyclerView must still perform layout when QQ delivers its rows.
                list.resetCounters();holder(5).setAlpha(1f);list.requestLayout();
            }
            case 78 -> {
                check(home()==firstPanel && list.draws==0 && list.layouts>0,"incorrect transition from loading");
                button("每日推荐");button("将夏天收进口袋，山谷计划");sample(false);draw();
                System.out.println("PASS loading frame, QQ layout without drawing, same panel filled when data arrives");
                feed.close();coldStart(false);HomeSmoke.action(firstPanel,"完整推荐").callOnClick();
            }
            case 79 -> {
                nativePage();sample(true);draw();check(list.draws>0,"loading exit blocked original");
                feed.close();coldStart(false);tab(1);
            }
            case 80 -> {
                nativePage();sample(true);feed.close();
                feed=new HomeFeed(host,()->desktop && HostNavigation.INSTANCE.homeSelected(nav)?nav:null);
                feed.start();check(!host.getViewTreeObserver().dispatchOnPreDraw(),"blocked other startup tab");nativePage();
                feed.close();tab(0);coldStart(false);
                System.out.println("PASS loading exit, tab interruption and non-home launch untouched");
            }
            case 81,82 -> { loading();sample(false); }
            case 83,84 -> { if(panel()!=null)loading(); }
            case 85 -> {
                nativePage();sample(true);draw();check(list.draws>0,"failure to restore after deadline");
                feed.close();coldStart(false);feed.pause();nativePage();
                check(!HomeRendering.INSTANCE.active(host),"loading registry leaked on pause");
                holder(5).setAlpha(1f);feed.close();reportAttached=false;
            }
            case 86 -> {
                nativePage();check(!HomeRendering.INSTANCE.active(host) && songs==1 && profile==4 && daily==2,"startup side effect");
                System.out.println("PASS no-data timeout, pause and close restore native rendering with no dispatch");
                feed=new HomeFeed(host,()->desktop && HostNavigation.INSTANCE.homeSelected(nav)?nav:null);feed.start();
            }
            case 87 -> {
                firstPanel=home();firstPanel.scrollTo(0,dp(60));previous=firstPanel.getScrollY();
                check(previous>0,"no scroll before player");prior=button("将夏天收进口袋，山谷计划");list.resetCounters();
                feed.hold();feed.hold();desktop(false);prior.callOnClick();
                draw();sample(false);list.setVisibility(View.VISIBLE);draw();
                check(list.draws==0 && songs==1 && panel()==firstPanel,"outgoing animation exposed original or dispatched tap");
            }
            case 88 -> {
                draw();check(home()==firstPanel && list.draws==0,"Activity pause exposed QQ");
                desktop(true);feed.start();draw();check(home()==firstPanel && home().getScrollY()==previous,"return frame not retained");
                feed.hold();page.setVisibility(View.GONE);int count=probe.draws;
                for(int i=0;i<4;i++){HomeSmoke.layout(host,i%2==0?height:width,i%2==0?width:height);draw();}
                check(list.draws==0 && list.measures==0 && probe.draws==count,"inline player drew its hidden desktop");
                page.setVisibility(View.VISIBLE);feed.start();HomeSmoke.layout(host,width,height);draw();
                check(home()==firstPanel && list.draws==0 && home().getScrollY()==previous,"inline exit exposed original");
                System.out.println("PASS Activity pause, host reveal and resume, inline player hidden desktop, zero QQ draws and retained scroll");
                feed.hold();list.getAdapter().notifyDataSetChanged();width=374;host.requestLayout();
            }
            case 89 -> {
                check(list.draws==0 && panel()==firstPanel,"original surfaced while player active");
                feed.start();draw();check(list.draws==0,"first frame after resize");
            }
            case 90 -> {
                draw();sample(false);check(home()==firstPanel && list.draws==0 && list.layouts>0 && list.getWidth()==dp(width),"resize or adapter update exposed QQ");
                feed.hold();feed.close();nativePage();sample(true);
                System.out.println("PASS player return with resize and adapter rebind, invisible relayout, zero QQ draws and close while held");
                feed=new HomeFeed(host,()->desktop && HostNavigation.INSTANCE.homeSelected(nav)?nav:null);feed.start();
            }
            case 91 -> {
                firstPanel=home();firstPanel.scrollTo(0,dp(36));previous=firstPanel.getScrollY();
                shelf().scrollTo(dp(48),0);shelfX=shelf().getScrollX();steadyHeader=button("完整推荐");
                steadyAlbum=button("海岸线以北");prior=button("将夏天收进口袋，山谷计划");
                list.resetCounters();nativeTitle(5,1,1).setText("换一批歌曲");
                // No click, nav callback or explicit root traversal. QQ reused the same row.
            }
            case 92 -> {
                steadySong=button("换一批歌曲，山谷计划");prior.callOnClick();draw();sample(false);
                check(songs==1 && button("海岸线以北")==steadyAlbum && shelf().getScrollX()==shelfX &&
                    home()==firstPanel && home().getScrollY()==previous && button("完整推荐")==steadyHeader && list.draws==0,"changed unrelated home section");
                nativeTitle(7,0,2).setText("新的歌单");
            }
            case 93 -> {
                steadyAlbum.callOnClick();draw();sample(false);
                check(albums==1 && button("换一批歌曲，山谷计划")==steadySong && button("完整推荐")==steadyHeader &&
                    home()==firstPanel && list.draws==0,"playlist touched song or stale target");
                steadyAlbum=button("新的歌单");
                System.out.println("PASS in-place song and playlist titles with no tap, preserved opposite section, stale targets rejected");
                var deck=(HomeSmoke.BlockRoomRecyclerView)holder(7);
                deck.adapterWork=()->{check(list.getVisibility()==View.INVISIBLE,"nested adapter became visible");nativeTitle(7,0,2).setText("晚到的歌单");};
            }
            case 94 -> {
                draw();check(button("晚到的歌单")!=steadyAlbum && button("换一批歌曲，山谷计划")==steadySong && list.draws==0 && list.layouts>0,"nested update missing");
                steadyAlbum=button("晚到的歌单");
                System.out.println("PASS nested playlist adapter relaid out invisibly, same home and no original draw");
                config.put("homeShelfCount",2).put("homeSongCount",3);feed.navigationChanged();
            }
            case 95 -> {
                check(home()==firstPanel && button("完整推荐")==steadyHeader && HomeSmoke.action(home(),"入夜之后")==null &&
                    HomeSmoke.action(home(),"水面，南岸")==null,"live count limits");
                config.remove("homeShelfCount");config.remove("homeSongCount");feed.navigationChanged();
            }
            case 96 -> {
                button("水面，南岸");button("入夜之后");steadySong=button("换一批歌曲，山谷计划");steadyAlbum=button("晚到的歌单");
                check(list.draws==0 && home()==firstPanel && button("完整推荐")==steadyHeader,"settings recreated page");
                firstPanel.scrollTo(0,0);shelf().scrollTo(0,0);
                System.out.println("PASS settings counts shrink and expand existing sections without rebuilding banner or desktop");
                for(int section:new int[]{5,7}) {
                    var item=(ViewGroup)((ViewGroup)holder(section)).getChildAt(section==5?1:0);
                    var changed=HomeSmoke.art(0);changed.eraseColor(section==5?0xff237646:0xff256c91);
                    ((ImageView)item.getChildAt(0)).setImageBitmap(changed);
                }
            }
            case 97 -> {
                draw();check(steadySong==button("换一批歌曲，山谷计划") && steadyAlbum==button("晚到的歌单"),"art replaced controls");
                for(View item:List.of(steadySong,steadyAlbum)) {
                    var art=((ViewGroup)item).getChildAt(0);var rect=new Rect();art.getDrawingRect(rect);host.offsetDescendantRectToMyCoords(art,rect);
                    int color=scratch.getPixel(rect.centerX(),rect.top+rect.height()/4);
                    check(color==(item==steadySong?0xff237646:0xff256c91),"late cover not updated "+Integer.toHexString(color));
                }
                System.out.println("PASS song and playlist covers changed beyond initial loading period with identical click targets");
                feed.hold();nativeTitle(5,1,1).setText("播放期间更新");
            }
            case 98 -> {
                check(button("换一批歌曲，山谷计划")==steadySong,"updated while held");feed.start();
            }
            case 99 -> {
                button("播放期间更新，山谷计划");check(home()==firstPanel && list.draws==0,"resume lost update");
                System.out.println("PASS no refresh behind player, resume reads latest data");
                nativeTitle(5,1,1).setText("");nativeTitle(7,0,2).setText("");
            }
            case 100 -> {
                check(HomeSmoke.action(home(),"播放期间更新，山谷计划")==null && HomeSmoke.action(home(),"晚到的歌单")==null,"stale titles after clear");
                // The next fill must be observable even after a read with empty labels.
                nativeTitle(5,1,1).setText("回填歌曲");nativeTitle(7,0,2).setText("回填歌单");
            }
            case 101 -> {
                button("回填歌曲，山谷计划");button("回填歌单");
                check(home()==firstPanel && button("完整推荐")==steadyHeader && list.draws==0,"refill rebuilt home or exposed QQ");
                System.out.println("PASS empty song and playlist labels refilled without a tap or adapter change");
                firstPanel.scrollTo(0,dp(32));previous=firstPanel.getScrollY();shelf().scrollTo(dp(36),0);shelfX=shelf().getScrollX();
                var hall=new FrameLayout(c);hall.setBackgroundColor(0xffb1dbd7);hall.setTranslationX(pager.getWidth());pager.addView(hall,-1,-1);
                list.resetCounters();pager.scrollTo(pager.getWidth()/2,0);
            }
            case 102 -> {
                list.setVisibility(View.VISIBLE);draw();sample(false);
                check(home()==firstPanel && scratch.getPixel(dp(320),dp(240))==0xffb1dbd7 && list.draws==0,"adjacent page hidden or original exposed");
                pager.scrollTo(pager.getWidth(),0);
            }
            case 103 -> {
                draw();sample(true);check(HomeRendering.INSTANCE.panel(page)==null && panel()==firstPanel && list.draws==0,"glass used offscreen home");
                nativeTitle(5,1,1).setText("乐馆返回");pager.scrollTo(pager.getWidth()/3,0);
            }
            case 104 -> {
                draw();sample(false);check(home()==firstPanel && list.draws==0,"original on return");pager.scrollTo(0,0);
            }
            case 105 -> {
                button("乐馆返回，山谷计划");check(firstPanel.getScrollY()==previous && shelf().getScrollX()==shelfX,"lost scroll");
                System.out.println("PASS category drag and return, adjacent page pixels, glass handoff, retained scroll and fresh data");
                frame.setTranslationX(-dp(95));draw();
            }
            case 106 -> {
                draw();check(home()==firstPanel && list.draws==0,"translation exposed QQ");
                button("完整推荐").callOnClick();frame.setTranslationX(0);draw();
            }
            case 107 -> {
                draw();check(home()==firstPanel && list.draws==0,"translation cancelled or stale action");
                pager.scrollTo(pager.getWidth(),0);draw();feed.close();nativePage();sample(true);
                System.out.println("PASS translation-only cancellation, blocked action and offscreen teardown");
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
