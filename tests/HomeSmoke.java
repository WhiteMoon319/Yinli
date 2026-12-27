package io.github.whitemoon319.yinli;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import org.json.JSONObject;

/** Mirrors the named, structural parts of a QQ recommendation page. No host or account access. */
final class HomeSmoke implements ListeningCard.Actions {
    static final class StackLayout extends FrameLayout { StackLayout(Context c){super(c);} }
    static final class MainDeskViewPager extends FrameLayout { MainDeskViewPager(Context c){super(c);} }
    static final class MainDesckChildViewPager extends FrameLayout { MainDesckChildViewPager(Context c){super(c);} }
    static final class MusicHallCellRecyclerView extends LinearLayout {
        MusicHallCellRecyclerView(Context c){super(c);setOrientation(VERTICAL);}
    }
    static final class RefreshHeaderLayout extends FrameLayout { RefreshHeaderLayout(Context c){super(c);} }
    static final class MusicHallPersonalMultiPlatBar extends View { MusicHallPersonalMultiPlatBar(Context c){super(c);} }
    static final class ClipBottomConstraintLayout extends FrameLayout { ClipBottomConstraintLayout(Context c){super(c);} }
    static final class MinibarRootLayout extends FrameLayout { MinibarRootLayout(Context c){super(c);} }
    private int opens, toggles, refreshes, full, picks, plays, pauses;
    public void open(){ opens++; }
    public void playback(boolean playing){ if(playing) pauses++; else plays++; }
    public void toggle(){ toggles++; }
    public void fullQueue(){ full++; }
    public void refresh(){ refreshes++; }
    public void select(Playback.Item row){ picks+=row.getOffset(); }
    public void detached(){}
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static int dp(View v,int x){return HostUiKt.dp(v,x);}
    private static void layout(View v,int width,int height) {
        v.measure(View.MeasureSpec.makeMeasureSpec(dp(v,width),View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dp(v,height),View.MeasureSpec.EXACTLY));
        v.layout(0,0,dp(v,width),dp(v,height));
    }
    static LinearLayout header(Context c) {
        LinearLayout row=new LinearLayout(c);row.setOrientation(LinearLayout.VERTICAL);
        LinearLayout box=new LinearLayout(c);
        View marker=new MusicHallPersonalMultiPlatBar(c);marker.setVisibility(View.GONE);
        box.addView(marker);row.addView(box,-1,-2);return row;
    }
    private static void slots(Context c) throws Exception {
        var slots=ListeningSlot.INSTANCE;
        check(!RecordsKt.enabled(new JSONObject().put("listeningHome",true),"homeCard"),"old overlay activated card");
        var host=new FrameLayout(c);var page=new StackLayout(c);host.addView(page);
        var frame=new FrameLayout(c);host.addView(frame,-1,dp(host,120));
        var clip=new ClipBottomConstraintLayout(c);frame.addView(clip);
        var nav=new LinearLayout(c);clip.addView(nav);var box=new FrameLayout(c);clip.addView(box);
        var mini=new MinibarRootLayout(c);box.addView(mini,-1,dp(host,64));
        var desktop=new MainDeskViewPager(c);page.addView(desktop);
        var child=new MainDesckChildViewPager(c);desktop.addView(child);
        var tab=new FrameLayout(c);child.addView(tab);var feed=new MusicHallCellRecyclerView(c);tab.addView(feed);
        var refresh=new RefreshHeaderLayout(c);feed.addView(refresh,-1,0);
        var first=header(c);feed.addView(first,-1,-2);
        var daily=new TextView(c);daily.setText("每日推荐");feed.addView(daily,-1,dp(host,100));
        var search=new TextView(c);search.setText("搜索");page.addView(search,-1,dp(host,40));
        layout(host,390,820);
        check(slots.page(nav)==page && slots.minibar(nav)==mini && slots.find(page,null)==first && first.getHeight()==0,"zero-height host header");
        nav.setTranslationX(host.getWidth()*2);check(slots.page(nav)==page,"glass moved native nav");
        box.setVisibility(View.GONE);check(slots.minibar(nav)==null,"hidden minibar");box.setVisibility(View.VISIBLE);
        child.scrollTo(host.getWidth(),0);check(slots.find(page,null)==null,"hidden category");child.scrollTo(0,0);
        tab.setTranslationX(dp(tab,90));check(slots.find(page,null)==null,"pager in transition");tab.setTranslationX(0);
        desktop.scrollTo(host.getWidth(),0);check(slots.find(page,null)==null,"hidden home pager");desktop.scrollTo(0,0);
        var duplicate=new MusicHallCellRecyclerView(c);tab.addView(duplicate);layout(host,390,820);
        check(slots.find(page,null)==null,"ambiguous feed");tab.removeView(duplicate);
        var second=header(c);feed.addView(new RefreshHeaderLayout(c),-1,0);feed.addView(second,-1,-2);layout(host,390,820);
        check(slots.find(page,null)==null,"two headers");feed.removeView(second);feed.removeViewAt(3);
        first.setOrientation(LinearLayout.HORIZONTAL);check(slots.find(page,null)==null,"horizontal container");first.setOrientation(LinearLayout.VERTICAL);
        first.getLayoutParams().height=1;check(slots.find(page,null)==null,"fixed-height header");first.getLayoutParams().height=-2;
        feed.removeView(refresh);check(slots.find(page,null)==null && slots.find(page,first)==first,"recycled refresh row");
        feed.addView(refresh,0);var card=new ListeningCard(c,new HomeSmoke());card.mount(first);card.mount(first);layout(host,390,820);
        check(first.getChildCount()==2 && first.getChildAt(1)==card && slots.find(page,first)==first,"idempotent bind");
        check(feed.getChildCount()==3 && daily.getTop()>=card.getHeight() && page.getChildAt(1)==search,"native siblings changed or overlapped");
        feed.removeView(first);feed.addView(second,1);layout(host,390,820);check(slots.find(page,first)==second,"new holder");
        card.mount(second);check(first.getChildCount()==1 && second.getChildCount()==2,"stale duplicate after rebind");
        card.render(new Track("a","直播","会员中心","",0L,"",null,0,List.of(),"","直播","会员中心"),0xff387a81);
        var nativeViews=HostUiKt.nodes(second,12).iterator();
        while(nativeViews.hasNext()) {
            var node=nativeViews.next();
            check(node!=card && !(node instanceof TextView),"home text exposed to host cleanup");
        }
        card.mount(null);card.mount(null);layout(host,390,820);
        check(second.getChildCount()==1 && daily.getTop()==0 && clip.getChildAt(0)==nav && mini.getParent()==box,"native header or controls not restored");
        System.out.println("PASS home slot, retained pages, ambiguity, zero-height header, refresh recycling, single owner and restoration");
    }
    static List<Playback.Item> rows() {
        return List.of(new Playback.Item(-1,0,"a","水面","青苔"),new Playback.Item(0,1,"b","晴日来信","南岸"),
                new Playback.Item(1,2,"c","沿海慢车","青苔"),new Playback.Item(2,3,"d","风经过街角","山谷计划"),
                new Playback.Item(3,4,"e","夜晚的船","远岛"),new Playback.Item(4,5,"f","山海","远岛"));
    }
    private static void queues(){
        var requests=new HomeRequests();var token=requests.begin();check(token!=null && requests.begin()==null,"concurrent read");
        requests.invalidate();check(!requests.valid(token) && !requests.finish(token) && requests.begin()==null,"stale worker");
        requests.reset();var now=requests.begin();check(!requests.finish(token) && requests.finish(now) && !requests.finish(now),"old result completed new request");
        var rows=rows();check(requests.nearby(rows,"b").equals(rows.subList(2,5)),"following items");
        check(requests.nearby(rows,"other").isEmpty(),"wrong focus");
        check(requests.nearby(rows.subList(0,2),"b").equals(List.of(rows.get(0))),"tail fallback");
        System.out.println("PASS home queue, delayed completion, cancellation, bounds, focus and previous song at tail");
    }
    static Track song(Bitmap art) {
        return new Track("b","晴日来信","南岸","暖风",63000,"",art,0xff29a58d,List.of(),"","晴日来信","南岸");
    }
    static Bitmap artwork() {
        Bitmap art=Bitmap.createBitmap(240,240,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(art);var brush=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        brush.setShader(new android.graphics.LinearGradient(0,0,165,215,0xff65d3cb,0xfff9d49e,android.graphics.Shader.TileMode.CLAMP));
        canvas.drawPaint(brush);brush.setShader(null);brush.setColor(0xfffff3cf);canvas.drawCircle(154,76,39,brush);
        brush.setColor(0xff3e9695);canvas.drawCircle(30,253,145,brush);
        brush.setColor(0xff225b62);canvas.drawCircle(208,290,154,brush);
        brush.setColor(0xff153e4b);canvas.drawCircle(75,299,123,brush);return art;
    }
    static void predraw(View v) {
        v.getViewTreeObserver().dispatchOnPreDraw();
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)predraw(g.getChildAt(i));
    }
    static void checkInk(Bitmap b,View v,int left,int top) {
        if (v instanceof TextView label) {
            if (label.getText().length()==0) return;
            int ink=0;
            for (int x=left;x<left+v.getWidth();x++) for (int y=top;y<top+v.getHeight();y++)
                if (android.graphics.Color.red(b.getPixel(x,y))>110) ink++;
            check(ink>=10,"missing text pixels for "+label.getText()+" scroll="+v.getScrollX()+" line="+label.getLayout().getLineLeft(0));
        }
        if (v instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++) {
            var item=g.getChildAt(i);if(item.getVisibility()==View.VISIBLE)checkInk(b,item,left+item.getLeft(),top+item.getTop());
        }
    }
    private static void capture(View v,File file) throws Exception {
        predraw(v);
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);c.drawColor(0xfff6f8fb);v.draw(c);
        try(var out=new FileOutputStream(file)){b.compress(Bitmap.CompressFormat.PNG,100,out);}checkInk(b,v,0,0);b.recycle();
    }
    private static void card(Context c,File dir) throws Exception {
        var cb=new HomeSmoke();var card=new ListeningCard(c,cb);var slot=header(c);
        var art=artwork();var track=song(art);card.render(track,track.getAccent());card.mount(slot);
        layout(slot,390,800);var row=(ViewGroup)card.getChildAt(0);var song=row.getChildAt(0);var toggle=row.getChildAt(3);
        var play=row.getChildAt(1);
        check(play.getVisibility()==View.GONE,"unconfirmed play action visible");
        card.playbackState(false);layout(slot,390,800);
        check(play.getWidth()>=dp(card,48) && "播放".contentEquals(play.getContentDescription()),"play action size");
        play.callOnClick();card.playbackState(true);play.callOnClick();
        check("暂停".contentEquals(play.getContentDescription()) && cb.plays==1 && cb.pauses==1,"state-specific actions");
        int height=card.getHeight();check(height>=dp(card,78) && height<dp(card,130) && toggle.getWidth()>=dp(card,48),"card or target size");
        check(song.getContentDescription().toString().contains(track.getTitle()),"title accessibility");
        slot.layout(0,0,slot.getWidth(),card.getBottom()+dp(slot,12));capture(slot,new File(dir,"home-card.png"));
        song.callOnClick();toggle.callOnClick();check(cb.opens==1 && cb.toggles==1,"card action targets");
        card.preview(new HomeRequests().nearby(rows(),"b"),"");layout(slot,390,800);
        var details=(ViewGroup)card.getChildAt(1);check(card.getExpanded() && details.getChildCount()==5,"inline queue");
        details.getChildAt(1).callOnClick();var footer=(ViewGroup)details.getChildAt(4);
        footer.getChildAt(0).callOnClick();footer.getChildAt(1).callOnClick();
        check(cb.picks==1 && cb.refreshes==1 && cb.full==1,"selection or footer action");
        slot.layout(0,0,slot.getWidth(),card.getBottom()+dp(slot,12));capture(slot,new File(dir,"home-expanded.png"));
        var oldRow=details.getChildAt(1);int expandedHeight=card.getHeight();
        card.loading();layout(slot,390,800);
        check(card.getHeight()==expandedHeight && details.getChildAt(1)==oldRow && !oldRow.isEnabled(),"refresh layout jump");
        oldRow.callOnClick();footer.getChildAt(0).callOnClick();
        check(cb.picks==1 && cb.refreshes==1 && footer.getChildAt(1).isEnabled(),"stale row or repeated refresh");
        card.preview(List.of(),"请在完整队列选歌");check(details.getChildCount()==3,"rows retained on fallback");
        footer.getChildAt(1).callOnClick();check(cb.full==1,"obsolete footer opened queue");
        card.collapse();card.playbackState(null);card.render(new Track(),0xfff8f8f8);layout(slot,300,650);
        check(!card.getExpanded() && details.getChildCount()==0 && card.getHeight()<=height && song.getWidth()>dp(card,120),"compact restore");
        check(!song.getContentDescription().toString().contains(track.getTitle()),"previous track retained");
        card.render(track,track.getAccent());
        var image=(android.widget.ImageView)((ViewGroup)song).getChildAt(0);
        check(image.getDrawable()!=null,"cover not rebound");
        card.mount(null);check(image.getDrawable()==null && !art.isRecycled(),"retained or recycled shared cover");
        art.recycle();
        System.out.println("PASS home card, state-specific targets, stable refresh, stale controls, fallback and compact size");
    }
    private static int pixel(View v) {
        var image=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(image));int result=image.getPixel(v.getWidth()/2,v.getHeight()/2);
        image.recycle();return result;
    }
    private static void artworkChanges(Context c,File dir) throws Exception {
        var slot=header(c);var card=new ListeningCard(c,new HomeSmoke());card.mount(slot);
        var row=(ViewGroup)card.getChildAt(0);var song=(ViewGroup)row.getChildAt(0);
        var image=(android.widget.ImageView)song.getChildAt(0);
        Bitmap first=artwork();first.eraseColor(0xffac533e);
        card.render(song(first),0xff29a58d);layout(slot,390,800);
        check(pixel(image)==0xffac533e,"first track art");
        var next=new Track("d","风经过街角","山谷计划","",0L,"",null,0,List.of(),"","风经过街角","山谷计划");
        card.render(next,0xff7893ea);layout(slot,390,800);
        check(image.getDrawable()==null && !first.isRecycled() && pixel(image)==0xff19202b,"blank or stale cover");
        slot.layout(0,0,slot.getWidth(),card.getBottom()+dp(slot,12));capture(slot,new File(dir,"home-no-cover.png"));
        Bitmap second=artwork();second.eraseColor(0xff3475b8);
        card.render(song(second),0xff29a58d);layout(slot,390,800);
        check(pixel(image)==0xff3475b8,"replacement cover");
        second.recycle();check(pixel(image)==0xff19202b,"recycled cover drawn");
        card.mount(null);first.recycle();
        System.out.println("PASS home artwork replacement, visible record placeholder, recycled bitmap and original ownership");
    }
    static void run(Context c,File dir) throws Exception {slots(c);queues();card(c,dir);artworkChanges(c,dir);}
}
