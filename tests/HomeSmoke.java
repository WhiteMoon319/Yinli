package io.github.whitemoon319.yinli;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import org.json.JSONObject;
import kotlin.Unit;

/** Named and measured QQ page fragments. No account, backend, audio or application window. */
final class HomeSmoke {
    static final class StackLayout extends FrameLayout {
        int draws;
        StackLayout(Context c){super(c);}
        @Override protected void dispatchDraw(Canvas c){draws++;super.dispatchDraw(c);}
    }
    static final class MainDeskViewPager extends FrameLayout { MainDeskViewPager(Context c){super(c);} }
    static final class MainDesckChildViewPager extends FrameLayout { MainDesckChildViewPager(Context c){super(c);} }
    static final class MusicHallCellRecyclerView extends LinearLayout {
        MusicHallCellRecyclerView(Context c){super(c);setOrientation(VERTICAL);}
    }
    static final class BlockRoomRecyclerView extends LinearLayout { BlockRoomRecyclerView(Context c){super(c);} }
    static final class BlockGridRecyclerView extends FrameLayout { BlockGridRecyclerView(Context c){super(c);} }
    static final class EntranceScrollView extends FrameLayout { EntranceScrollView(Context c){super(c);} }
    static final class RefreshHeaderLayout extends FrameLayout { RefreshHeaderLayout(Context c){super(c);} }
    static final class MusicHallPersonalMultiPlatBar extends View { MusicHallPersonalMultiPlatBar(Context c){super(c);} }
    static final class ClipBottomConstraintLayout extends FrameLayout { ClipBottomConstraintLayout(Context c){super(c);} }
    static final class MinibarRootLayout extends FrameLayout { MinibarRootLayout(Context c){super(c);} }
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static int dp(View v,int x){return HostUiKt.dp(v,x);}
    static void layout(View v,int width,int height) {
        v.measure(View.MeasureSpec.makeMeasureSpec(dp(v,width),View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dp(v,height),View.MeasureSpec.EXACTLY));
        v.layout(0,0,dp(v,width),dp(v,height));
    }
    static LinearLayout header(Context c) {
        var row=new LinearLayout(c);row.setOrientation(LinearLayout.VERTICAL);
        var box=new LinearLayout(c);
        View marker=new MusicHallPersonalMultiPlatBar(c);marker.setVisibility(View.GONE);
        box.addView(marker);row.addView(box,-1,-2);return row;
    }
    static TextView label(Context c,String value) {
        var t=new TextView(c);t.setText(value);t.setSingleLine();return t;
    }
    static void place(FrameLayout box,View view,int x,int y,int w,int h) {
        var lp=new FrameLayout.LayoutParams(w<0?w:dp(box,w),h<0?h:dp(box,h));
        lp.leftMargin=dp(box,x);lp.topMargin=dp(box,y);box.addView(view,lp);
    }
    // Original colour studies for the cover fixtures. Nothing is loaded from QQ or the network.
    static Bitmap art(int i) {
        int[] sky={0xff23465b,0xffe68b66,0xff1f2857,0xffcca885,0xff335359,0xff986880};
        int[] light={0xffa6ede4,0xffffe3a6,0xffe59fbb,0xfff8edd5,0xffa9c58f,0xffffc1b4};
        int[] ground={0xff0b343d,0xff592637,0xff161733,0xff2a3e50,0xff112e2e,0xff402538};
        i=i%sky.length;
        var bitmap=Bitmap.createBitmap(300,300,Bitmap.Config.ARGB_8888);var c=new Canvas(bitmap);
        var p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0,0,48,225,sky[i],light[i],Shader.TileMode.CLAMP));c.drawPaint(p);p.setShader(null);
        p.setColor(0xebfff7da);c.drawCircle(88+i*29,94+(i%3)*14,34+i%2*24,p);
        var random=new java.util.Random(512+i);
        if (i%2==0) for(int n=0;n<65;n++)c.drawCircle(random.nextInt(300),random.nextInt(120),.5f+random.nextFloat(),p);
        for(int n=0;n<5;n++) {
            var path=new Path();path.moveTo(0,300);
            for(int x=0;x<=300;x+=2) {
                float y=(float)(168+n*25+27*Math.sin(x*.014+n*2.1+i)+12*Math.cos(.039*x+i*.75+n)+random.nextFloat()*4);
                path.lineTo(x,y);
            }
            path.lineTo(300,300);path.close();p.setColor(ground[i]);p.setAlpha(65+n*43);c.drawPath(path,p);
        }
        return bitmap;
    }
    static ImageView image(Context c,int index) {
        var cover=new ImageView(c);cover.setImageBitmap(art(index));return cover;
    }
    static BlockRoomRecyclerView daily(Context c,View.OnClickListener click) {
        var block=new BlockRoomRecyclerView(c);var card=new FrameLayout(c);card.setOnClickListener(click);
        place(card,label(c,"Daily"),12,10,80,23);place(card,label(c,"30"),12,32,60,23);
        place(card,label(c,"一首歌的名字"),12,115,140,20);
        block.addView(card,dp(block,165),dp(block,165));return block;
    }
    static BlockGridRecyclerView songs(Context c,View.OnClickListener click) {
        var grid=new BlockGridRecyclerView(c);
        String[] titles={"沿海慢车","将夏天收进口袋","夜晚的船","风经过街角","水面","晴日来信"};
        String[] artists={"南岸","山谷计划","远岛","青苔","南岸","风铃与树"};
        for(int i=0;i<6;i++) {
            var row=new FrameLayout(c);row.setOnClickListener(click);
            place(row,image(c,i+3),0,0,50,50);place(row,label(c,titles[i]),62,7,155,18);
            place(row,label(c,"标记"),230,8,40,15);place(row,label(c,artists[i]),62,25,120,16);
            place(row,new ImageView(c),297,10,30,30);
            place(grid,row,20+i/3*355,i%3*61,335,50);
        }
        return grid;
    }
    static BlockRoomRecyclerView albums(Context c,View.OnClickListener click,boolean profile) {
        var albums=new BlockRoomRecyclerView(c);var names=List.of("海岸线以北","橘色公路","入夜之后","落日漫游","树影之间");
        for(int i=0;i<5;i++) {
            var card=new FrameLayout(c);card.setOnClickListener(click);
            place(card,image(c,i),0,0,112,112);place(card,label(c,"3万"),75,91,30,14);
            place(card,label(c,names.get(i)),0,120,112,18);
            if(profile)place(card,label(c,"歌单"),0,139,112,15);
            albums.addView(card,dp(card,112),dp(card,154));
        }
        return albums;
    }
    static MusicHallCellRecyclerView profile(Context c,View.OnClickListener click) {
        var mine=new MusicHallCellRecyclerView(c);
        var box=new FrameLayout(c);var strip=new EntranceScrollView(c);var buttons=new LinearLayout(c);
        for(String name:List.of("收藏","本地","有声","已购")) {
            var item=new FrameLayout(c);item.setOnClickListener(click);
            place(item,label(c,name),6,12,50,20);buttons.addView(item,dp(item,70),-1);
        }
        strip.addView(buttons);box.addView(strip);mine.addView(box,-1,dp(box,86));
        var recent=new FrameLayout(c);var heading=label(c,"最近播放");heading.setOnClickListener(click);
        recent.addView(heading);mine.addView(recent,-1,dp(box,50));
        mine.addView(albums(c,click,true),-1,dp(box,154));
        return mine;
    }
    static View action(View v,String title) {
        if(title.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
        if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++) {
            var a=action(group.getChildAt(i),title);if(a!=null)return a;
        }
        return null;
    }
    static void run(Context c,File dir) throws Exception {
        var slots=ListeningSlot.INSTANCE;
        var config=new JSONObject().put("homeCard",true).put("listeningHome",true);
        check(!RecordsKt.enabled(config,"homePanel"),"legacy switch activated new home");
        var host=new FrameLayout(c);var page=new StackLayout(c);host.addView(page);
        var frame=new FrameLayout(c);host.addView(frame,-1,dp(host,120));
        var clip=new ClipBottomConstraintLayout(c);frame.addView(clip);var nav=new LinearLayout(c);clip.addView(nav);
        var desktop=new MainDeskViewPager(c);page.addView(desktop);
        var child=new MainDesckChildViewPager(c);desktop.addView(child);
        var tab=new FrameLayout(c);child.addView(tab);var feed=new MusicHallCellRecyclerView(c);tab.addView(feed);
        var refresh=new RefreshHeaderLayout(c);feed.addView(refresh,-1,0);
        var first=header(c);feed.addView(first,-1,-2);
        var daily=daily(c,v->{});feed.addView(daily,-1,dp(feed,165));
        var grid=songs(c,v->{});feed.addView(grid,-1,dp(feed,175));
        feed.addView(label(c,"推荐歌单"),-1,dp(feed,36));feed.addView(albums(c,v-> {},false),-1,dp(feed,154));
        layout(host,390,820);
        check(slots.page(nav)==page && slots.find(page,null).getHeader()==first && first.getHeight()==0,"zero-height host header");
        nav.setTranslationX(host.getWidth()*2);check(slots.page(nav)==page,"translated native nav");
        child.scrollTo(host.getWidth(),0);check(slots.find(page,null)==null,"hidden category");child.scrollTo(0,0);
        tab.setTranslationX(dp(tab,90));check(slots.find(page,null)==null,"pager in transition");tab.setTranslationX(0);
        desktop.scrollTo(host.getWidth(),0);check(slots.find(page,null)==null,"hidden home pager");desktop.scrollTo(0,0);
        var duplicate=new MusicHallCellRecyclerView(c);tab.addView(duplicate);layout(host,390,820);
        check(slots.find(page,null)==null,"ambiguous feed");tab.removeView(duplicate);
        var second=header(c);feed.addView(new RefreshHeaderLayout(c),-1,0);feed.addView(second,-1,-2);layout(host,390,820);
        check(slots.find(page,null)==null,"two headers");feed.removeView(second);feed.removeViewAt(feed.getChildCount()-1);
        first.setOrientation(LinearLayout.HORIZONTAL);check(slots.find(page,null)==null,"horizontal container");first.setOrientation(LinearLayout.VERTICAL);
        first.getLayoutParams().height=1;check(slots.find(page,null)==null,"fixed-height header");first.getLayoutParams().height=-2;
        feed.setVisibility(View.GONE);check(slots.find(page,null)==null && slots.find(page,feed)!=null,"unowned hidden list");feed.setVisibility(View.VISIBLE);
        tab.setMeasureAllChildren(true);check(slots.find(page,null)==null,"frame measures GONE");tab.setMeasureAllChildren(false);
        tab.setLayoutTransition(new android.animation.LayoutTransition());check(slots.find(page,null)==null,"frame animates removal");tab.setLayoutTransition(null);
        feed.removeView(refresh);check(slots.find(page,null)==null,"recycled refresh");feed.addView(refresh,0);layout(host,390,820);
        System.out.println("PASS home slot, pagers, ambiguity, hidden lists, transitions and unsafe measurement");
        var slot=slots.find(page,null);var source=HomeSource.INSTANCE;
        var data=source.read(slot,config);
        check(data.getQuick().size()==1 && data.getQuick().get(0).getTarget()==daily.getChildAt(0),"Daily 30");
        check(data.getSongs().size()==6 && data.getSongs().get(0).getDetail().equals("南岸"),"song title or artist");
        check(data.getShelf().size()==5 && data.getShelf().get(0).getTitle().equals("海岸线以北"),"count used as playlist title");
        ((TextView)((FrameLayout)daily.getChildAt(0)).getChildAt(1)).setText("You");
        ((TextView)((FrameLayout)daily.getChildAt(0)).getChildAt(2)).setText("每日推荐");
        check(source.read(slot,config).getQuick().isEmpty(),"daily matched song");
        var mine=profile(c,v->{});desktop.addView(mine);mine.setTranslationX(host.getWidth());layout(host,390,820);
        data=source.read(slot,config);
        check(data.getQuick().size()==3 && data.getQuick().get(0).getTitle().equals("收藏"),"like alias or missing shortcuts");
        check(data.getShelfTitle().equals("最近听的歌单"),"profile playlist");
        var strip=(ViewGroup)((ViewGroup)((ViewGroup)mine.getChildAt(0)).getChildAt(0)).getChildAt(0);
        ((TextView)((FrameLayout)strip.getChildAt(0)).getChildAt(0)).setText("我喜欢");
        config.put("homeShortcuts","本地音乐,我喜欢").put("homeSongCount",0).put("homeShelfCount",2);
        var custom=source.read(slot,config);
        check(custom.getSongs().size()==1 && custom.getShelf().size()==2 && custom.getQuick().size()==2 &&
                custom.getQuick().get(1).getTitle().equals("我喜欢") && custom.getQuick().get(0).getTitle().equals("本地音乐"),"limits/order");
        config.put("homeSections","推荐歌曲,未知,推荐歌曲");var only=source.read(slot,config);
        check(only.getOrder().size()==1 && only.getQuick().isEmpty() && only.getShelf().isEmpty(),"hidden section");
        System.out.println("PASS home source, Daily 30, artist, counts, profile, no collection alias, limits and ordering");
        var panel=new HomePanel(c,e->Unit.INSTANCE,()->Unit.INSTANCE);panel.bind(data,false,host.getWidth());layout(panel,390,740);
        var song=action(panel,"沿海慢车，南岸");check(song!=null && action(panel,"播放")==null && action(panel,"队列")==null,"duplicate controls");
        panel.bind(data,false,host.getWidth());check(action(panel,"沿海慢车，南岸")==song,"redundant rebind");
        var nodes=HostUiKt.nodes(panel,12).iterator();check(nodes.next()==panel && !nodes.hasNext(),"host cleanup traversed home");
        var cover=(ImageView)((ViewGroup)grid.getChildAt(0)).getChildAt(0);
        var bitmap=((android.graphics.drawable.BitmapDrawable)cover.getDrawable()).getBitmap();bitmap.recycle();
        var pic=Bitmap.createBitmap(panel.getWidth(),panel.getHeight(),Bitmap.Config.ARGB_8888);panel.draw(new Canvas(pic));
        try(var out=new FileOutputStream(new File(dir,"home-module.png"))) {check(pic.compress(Bitmap.CompressFormat.PNG,100,out),"PNG");}
        pic.recycle();cover.setImageBitmap(art(0));panel.refreshArt();panel.bind(only,true,host.getWidth());layout(panel,390,740);
        check(action(panel,"本地音乐")==null && action(panel,"海岸线以北")==null,"hidden content");panel.clear();
        check(((ViewGroup)panel.getChildAt(0)).getChildCount()==0,"panel retains children");
        System.out.println("PASS home stable binding, controls, host cleanup, recycled cover and teardown");
    }
}
