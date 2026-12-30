package io.github.whitemoon319.yinli;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.io.*;
import kotlin.Pair;
import kotlin.Unit;

/** Offline, generated metadata only. No QQ account, provider calls or player. */
final class CatalogSmoke {
    static final CatalogSearch catalog=CatalogSearch.INSTANCE;
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static CatalogSong song(String id,String name,int ms){return new CatalogSong(id,name,List.of("Ａ","B"),"Paper",ms,List.of(), null);}
    public static final class Credit { public String name; }
    public static final class Model {
        public String title,name,mid; public long id; public int interval; public Credit album; public List<Credit> singerList;
        public boolean isFakeSearchSong(){return false;}
    }
    public static final class Shell extends LinearLayout {
        public Model R;
        public TextView title,sub; public View favorite;
        public Shell(Context c) {
            super(c);setOrientation(VERTICAL);var top=new LinearLayout(c);addView(top,-1,-2);
            title=new TextView(c);top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            sub=new TextView(c);addView(sub,-1,-2);favorite=new View(c);addView(favorite,30,30);
        }
        public Shell getViewHolder(){return this;}
        public TextView a0(){return title;}
        public TextView Z(){return sub;}
    }
    /** Adapter fixture returns rows already bound before the external result arrives. */
    public static final class SearchSongViewNew extends LinearLayout {
        private Model R;
        final LinearLayout content;
        final TextView title,artist;
        public SearchSongViewNew(Context ctx) {
            super(ctx);content=new LinearLayout(ctx);content.setOrientation(VERTICAL);
            var inner=new FrameLayout(ctx);inner.addView(content,-1,-2);addView(new View(ctx),0,0);addView(inner,-1,-2);
            var heading=new LinearLayout(ctx);title=new TextView(ctx);artist=new TextView(ctx);
            heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));content.addView(heading,-1,-2);content.addView(artist,-1,-2);
        }
        public SearchSongViewNew getViewHolder(){return this;}
        public TextView a0(){return title;}
        public TextView Z(){return artist;}
        public Model getResultInfoGson(){return R;}
        void bindItem(Model value){R=value;title.setText(value.name);artist.setText(value.album.name);}
    }
    static void layout(View root) {
        root.measure(View.MeasureSpec.makeMeasureSpec(980,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1440,View.MeasureSpec.EXACTLY));
        root.layout(0,0,980,1440);
    }
    static void late(Context ctx,SearchModel model,List<CatalogSong> qq,Map<String,SearchSlot> plan) {
        var root=new RelativeLayout(ctx);var host=new LinearLayout(ctx);host.setOrientation(LinearLayout.VERTICAL);
        var lp=new RelativeLayout.LayoutParams(-1,-1);lp.topMargin=17;root.addView(host,lp);
        var wrap=new FrameLayout(ctx);var row=new SearchSongViewNew(ctx);wrap.addView(row,-1,-2);host.addView(wrap,-1,-2);
        Model a=(Model)model.local(qq.get(0));a.id=100;
        Model b=(Model)model.local(qq.get(1));b.id=200;
        row.bindItem(a);layout(root);
        var clicks=new ArrayList<String>();var lane=new SearchLane(model,(v,s)->{clicks.add(s.getId());return Unit.INSTANCE;});
        lane.index(qq);
        check(!(row.getChildAt(0) instanceof LinearLayout),"setup accidentally satisfies search1 gate");
        check(lane.render(host,Map.of(),r->null).getMounted()==0,"insert before response");
        for(int i=0;i<10;i++) {
            var seen=lane.render(host,plan,r->null);layout(root);
            check(seen.getMounted()==1 && seen.getFailures()==0 && row.content.getChildCount()==3,"missing or duplicate late result "+seen);
        }
        var injected=row.content.getChildAt(2);check(injected.getHeight()>0,"clipped result");injected.callOnClick();
        check(clicks.equals(List.of("201")),"wrong initial click");
        row.bindItem(b);lane.render(host,plan,r->"qq:100");layout(root);
        injected.callOnClick();row.content.getChildAt(2).callOnClick();
        check(clicks.equals(List.of("201","202")),"recycler used old result");
        row.R=null;lane.clear();check(lane.render(host,plan,r->null).getMounted()==1,"text-only fallback");
        lane.clear();check(row.content.getChildCount()==2,"failed restoration");
        System.out.println("PASS prebound row with no bind hook, nested content, delayed response, scroll reuse, stale click, label recovery");
        // A detached QQ controller has bound data while the list only contains the inner cells.
        wrap.removeView(row);row.removeView((View)row.content.getParent());
        var oldParent=(FrameLayout)row.content.getParent();oldParent.removeView(row.content);
        wrap.addView(row.content,-1,-2);row.bindItem(a);layout(root);
        var detected=lane.reconcile(host,plan,Map.of(row,"qq:100"),v->null);
        check(detected.getMounted()==1 && row.content.getChildCount()==3,"detached controller not recovered: "+detected);
        lane.clear();row.R=null;
        check(lane.render(host,plan,v->null).getMounted()==1,"plain content match");
        lane.clear();check(lp.topMargin==17 && root.getChildCount()==1,"pinned row or margin change");
        System.out.println("PASS detached QQ controller and plain labels, no pinned row or changed margin");
        var fallback=new RefreshableRecyclerViewNew(ctx);fallback.addView(new TextView(ctx));layout(fallback);
        var candidates=new ArrayList<CatalogSong>();for(int i=1;i<=12;i++) candidates.add(song(""+i,"同名曲 "+i,200000));
        check(SearchRows.INSTANCE.fallback(fallback,candidates,(v,x)->Unit.INSTANCE)==null,"unknown header accepted");
        check(Yinli.discovered.putGroup(Targets.Part.HEADER,RefreshableRecyclerViewNew.class.getName(),"headerSlot","addSlot"),"header metadata");
        var hit=new ArrayList<String>();var section=SearchRows.INSTANCE.fallback(fallback,candidates,(v,x)->{hit.add(x.getId());return Unit.INSTANCE;});
        check(section!=null && section.getGroup().getChildCount()==5,"four alternatives and expand control");
        section.getGroup().getChildAt(4).callOnClick();check(section.getGroup().getChildCount()==13,"all 12 visible");
        section.getGroup().getChildAt(10).callOnClick();check(hit.equals(List.of("11")),"wrong version");
        section.getRemove().invoke();check(fallback.headerSlot.getChildCount()==0,"leftover fallback");
        System.out.println("PASS in-list expansion to 12 and selection of result 11");
    }
    public static final class RefreshableRecyclerViewNew extends LinearLayout {
        private final LinearLayout headerSlot;
        public RefreshableRecyclerViewNew(Context ctx){super(ctx);headerSlot=new LinearLayout(ctx);headerSlot.setOrientation(VERTICAL);addView(headerSlot);}
    }
    public static final class Liked {
        boolean on;int calls;
        public boolean isILike(Object song){return on;}
        public int addToILike(Object song){calls++;on=true;return 0;}
        public boolean deleteFromILike(Object song){calls++;on=false;return true;}
    }
    static void playback() {
        var likes=CatalogFavorite.INSTANCE;var db=new Liked();
        var nativeLike=new CatalogFavorite.Native(Liked.class,db,Object.class,new Object());
        check(likes.change(nativeLike,null,true,()->true)==CatalogFavorite.Result.ADDED,"add");
        check(likes.change(nativeLike,null,true,()->true)==CatalogFavorite.Result.PRESENT && db.calls==1,"double tap must not remove");
        check(likes.change(nativeLike,false,false,()->true)==CatalogFavorite.Result.STALE && db.calls==1,"stale heart");
        check(likes.change(nativeLike,true,false,()->false)==CatalogFavorite.Result.STALE && db.calls==1,"track changed");
        check(likes.change(nativeLike,true,false,()->true)==CatalogFavorite.Result.REMOVED && db.calls==2,"remove");
        var reject=new CatalogFavorite.Port(){public boolean liked(){return false;}public boolean write(boolean add){return false;}};
        check(likes.change(reject,false,false,()->true)==CatalogFavorite.Result.REFUSED,"refused");
        System.out.println("PASS ILike mock add, duplicate, stale heart, track change, confirmed removal and refusal");
        var a=new CatalogQueue.Row(101,101,false);var b=new CatalogQueue.Row(102,102,false);var t=new CatalogQueue.Row(301,301,true);
        var initial=new CatalogQueue.State(List.of(a,b),0,102,0);
        var added=new CatalogQueue.State(List.of(a,t,b),0,102,0);
        var q=CatalogQueue.INSTANCE;
        check(q.nextIndex(initial,added)==1 && q.nextIndex(added,added)==1,"unrecognized position");
        for(var invalid:List.of(new CatalogQueue.State(List.of(a,t,t,b),0,102,0),new CatalogQueue.State(List.of(a,b,t),1,102,0),
            new CatalogQueue.State(List.of(b,t,a),0,102,0),new CatalogQueue.State(List.of(a,t,b),0,104,0)))
            check(q.nextIndex(initial,invalid)==-1,"unsafe selection");
        final int[] writes={0,0};
        var port=new CatalogQueue.Port(){
            int snapshots;
            public CatalogQueue.State snapshot(){snapshots++;return writes[0]==0 ? initial:added;}
            public CatalogQueue.Playback playback(){return new CatalogQueue.Playback(4,7,false,-1L);}
            public int normalSource(){return 7;}
            public int resume(){throw new AssertionError("already playing");}
            public int append(){return ++writes[0]-1;}
            public int select(int n){check(n==1,"wrong index");writes[1]++;return 0;}
        };
        q.submit(port,()->false);check(writes[0]==0 && writes[1]==0,"cancelled operation");
        q.submit(port,()->true);check(writes[0]==1 && writes[1]==1,"did not select");
        int readsBefore=port.snapshots;
        q.submit(port,()->true);check(writes[0]==1 && writes[1]==2,"reinserted a queued item");
        check(port.snapshots-readsBefore==3,"two pre-switch reads plus playing readback");
        System.out.println("PASS reuse queued track with two pre-switch snapshots and one readback");
        var focused=new CatalogQueue.State(added.getRows(),1,102,0);
        class Selection implements CatalogQueue.Port {
            int selects,resumes,code,refusal,reads;
            boolean active=true;
            CatalogQueue.State before=added,after=focused;
            CatalogQueue.Playback sample=new CatalogQueue.Playback(5,7,false,0L);
            public CatalogQueue.State snapshot(){return selects==0 ? before:after;}
            public int append(){throw new AssertionError("duplicate append");}
            public int select(int n){check(n==1,"wrong target");selects++;return code;}
            public int normalSource(){return 7;}
            public CatalogQueue.Playback playback(){reads++;return resumes>0 ? new CatalogQueue.Playback(4,7,false,-1L):sample;}
            public int resume(){check(++resumes==1,"repeated resume");return refusal;}
            String run(){return q.submit(this,()->active);}
        }
        var waiting=new Selection(){@Override public CatalogQueue.Playback playback(){
            if(reads==0){reads++;return new CatalogQueue.Playback(2,7,false,-1L);}return super.playback();}};
        waiting.run();check(waiting.selects==1 && waiting.resumes==1 && waiting.reads==4,"delayed pause or post-resume read");
        var pending=new Selection();pending.sample=new CatalogQueue.Playback(501,7,false,0L);
        pending.run();check(pending.resumes==1,"pending pause");
        var refused=new Selection();refused.refusal=21;
        check(refused.run().contains("尚未确认") && refused.resumes==1,"resume refusal");
        System.out.println("PASS delayed preparation, zero-position pause, pending pause, readback and single resume on refusal");
        var playing=new Selection();playing.before=focused;playing.sample=new CatalogQueue.Playback(4,9,false,-1L);
        playing.run();check(playing.selects==0 && playing.resumes==0,"current playback disturbed");
        var same=new Selection();same.before=focused;same.sample=new CatalogQueue.Playback(5,9,false,1060L);
        same.run();check(same.selects==0 && same.resumes==1,"explicit tap on paused item");
        for(var state:List.of(new CatalogQueue.Playback(4,7,false,-1L),new CatalogQueue.Playback(5,8,false,0L),
                new CatalogQueue.Playback(5,7,true,0L),
                new CatalogQueue.Playback(501,7,false,-1L),new CatalogQueue.Playback(6,7,false,0L))) {
            var skip=new Selection();skip.sample=state;skip.run();check(skip.resumes==0,"unexpected playback "+state);
        }
        var restored=new Selection();restored.sample=new CatalogQueue.Playback(5,7,false,82L);
        restored.run();check(restored.resumes==1,"pause at restored position must resume once");
        System.out.println("PASS current tap, playing, changed action, focus loss, restored pause resume, unknown time and stopped state");
        var switched=new Selection();switched.after=new CatalogQueue.State(added.getRows(),2,102,0);
        switched.run();check(switched.resumes==0,"switched away");
        var moved=new Selection();moved.after=new CatalogQueue.State(List.of(b,t,a),1,102,0);
        moved.run();check(moved.resumes==0,"reordered queue");
        var failed=new Selection();failed.code=10;failed.run();check(failed.reads==0 && failed.resumes==0,"failed switch");
        var cancelled=new Selection(){@Override public CatalogQueue.Playback playback(){if(reads==1)active=false;return super.playback();}};
        cancelled.run();check(cancelled.reads==2 && cancelled.resumes==0,"superseded click");
        var raced=new Selection(){@Override public CatalogQueue.Playback playback(){if(reads==1)sample=new CatalogQueue.Playback(4,7,false,-1L);return super.playback();}};
        raced.run();check(raced.resumes==0,"started before resume");
        System.out.println("PASS changed song, reordered queue, failed switch, stale tap and concurrent start");
        check(CatalogPlayer.INSTANCE.agrees(song("5","同曲",210000),"同曲","B/A","Paper",210800),"full recording match");
        check(!CatalogPlayer.INSTANCE.agrees(song("5","同曲",210000),"同曲","B/A","Paper",30000),"preview accepted");
        check(!CatalogPlayer.INSTANCE.agrees(song("5","同曲",210000),"同曲 Live","B/A","Paper",210000),"different edition");
        System.out.println("PASS queue position validation, no extra append, cancellation, preview and edition rejection");
    }
    static void run(Context c) throws Exception {
        var a=song("qq:100","晴窗",201000);var b=song("qq:200","回信",203000);var qq=List.of(a,b);
        var same=new CatalogSong("100"," 晴窗 ",List.of("b","A"),"paper",202000L,List.of(), null);
        var live=song("201","晴窗 (Live)",200000);var inst=song("202","晴窗 (伴奏)",201000);
        var plan=catalog.plan(qq,List.of(same,live,inst,live));
        check(plan.get(a.getId()).getAlternative()==same,"NFKC, album, order and 1000ms");
        check(plan.get(a.getId()).getFollowing().equals(List.of(live)),"dedupe by external key, live");
        check(plan.get(b.getId()).getFollowing().equals(List.of(inst)),"instrumental");
        for(var x:List.of(song("1","晴窗",202001),song("1","晴窗",0),
             new CatalogSong("1","晴窗",List.of("A","b"),"",201000,List.of(), null),
             new CatalogSong("1","晴窗",List.of("A","b"),"Paper",201000,List.of("重制"), null),
             new CatalogSong("1","晴窗",List.of("A"),"Paper",201000,List.of(), null)))
            check(catalog.plan(qq,List.of(x)).get(a.getId()).getAlternative()==null,"wrong recording");
        var multiple=catalog.plan(qq,List.of(same,song("2","晴窗",201000)));
        check(multiple.get(a.getId()).getAlternative()==null,"external ambiguity");
        var reverse=catalog.plan(List.of(a,song("qq:101","晴窗",201000)),List.of(same));
        check(reverse.get(a.getId()).getAlternative()==null,"QQ ambiguity");
        check(catalog.plan(List.of(),List.of(same)).isEmpty(),"no anchor");
        System.out.println("PASS cloud identity, source IDs, duplicate pages, NFKC, artist permutations, versions, ambiguity and duration");
        var parsed=catalog.parse("{\"code\":200,\"result\":{\"songs\":[{\"id\":11,\"name\":\"A\",\"artists\":[{\"name\":\"B\"}],\"duration\":999,\"album\":{\"name\":\"C\"}},{\"id\":12,\"name\":\"D\",\"ar\":[{\"name\":\"E\"}],\"dt\":1010,\"al\":{\"name\":\"F\"}},{\"id\":-1,\"name\":\"broken\"}]}}");
        check(parsed.size()==2 && parsed.get(0).getAlbum().equals("C") && parsed.get(1).getArtists().equals(List.of("E")) && parsed.get(1).getMs()==1010,"provider normalization");
        try {catalog.parse("{\"code\":429}");throw new AssertionError("accepted failure");} catch (IllegalArgumentException expected){}
        System.out.println("PASS public catalog response formats, invalid ID rejection and provider error");
        var box=new LinearLayout(c);box.setOrientation(LinearLayout.VERTICAL);var head=new LinearLayout(c);box.addView(head,-1,-2);
        var title=new TextView(c);title.setText("晴窗");title.setTextColor(Color.BLACK);head.addView(title, new LinearLayout.LayoutParams(0,-2,1));
        var sub=new TextView(c);sub.setText("A / B");box.addView(sub);int before=box.getChildCount();var clicks=new ArrayList<String>();
        for(int i=0;i<15;i++){
            var entry=SearchRows.INSTANCE.mount(box,title,sub,plan.get(a.getId()),s->new Pair<>(s.getTitle(),s.getAlbum()),null,null,s->{clicks.add(s.getId());return Unit.INSTANCE;});
            check(box.getChildCount()==before+1 && head.getChildCount()==2,"missing/excess rows");
            box.measure(View.MeasureSpec.makeMeasureSpec(980,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1400,View.MeasureSpec.AT_MOST));box.layout(0,0,980,box.getMeasuredHeight());
            check(box.getChildAt(before).getHeight()>0 && ((TextView)head.getChildAt(1)).getText().equals("网易云"),"badge or height");
            box.getChildAt(before).callOnClick();head.getChildAt(1).callOnClick();
            check(clicks.equals(List.of("201","100")),"source key or rebind");clicks.clear();entry.remove();entry.remove();
            check(box.getChildCount()==before && head.getChildCount()==1 && title.getText().equals("晴窗"),"recycle failed");
        }
        System.out.println("PASS native labels, same-song badge plus alternate row, 15 rebinds, click routing and restoration");
        var savedTargets=Yinli.discovered;
        Yinli.discovered=new Targets();
        Yinli.discovered.putGroup(Targets.Part.ROW_NEW,SearchSongViewNew.class.getName(),"R");
        Yinli.discovered.putGroup(Targets.Part.ROW_OLD,Shell.class.getName(),"R");
        Yinli.discovered.putGroup(Targets.Part.LABELS,"a0","Z");
        var template=new Shell(c);var model=new SearchModel(Model.class);
        var bound=SearchRows.INSTANCE.mount(box,title,sub,plan.get(a.getId()),s->{throw new AssertionError("unexpected fallback");},template,model,s->{clicks.add(s.getId());return Unit.INSTANCE;});
        var actual=(Shell)box.getChildAt(before);
        check(actual!=template && actual.R.id==0 && actual.R.mid.equals("") && actual.R.name.equals(live.getTitle()),"bad model");
        check(actual.title.getText().equals(live.getTitle()) && actual.sub.getText().toString().contains("Paper"),"native row title or artist");
        check(actual.favorite.getVisibility()==View.GONE && template.R==null && template.favorite.getVisibility()==View.VISIBLE,"host action leakage");
        actual.callOnClick();check(clicks.equals(List.of("201")),"native source mismatch");bound.remove();
        check(box.getChildCount()==before && head.getChildCount()==1,"native restore");
        late(c,model,qq,plan);Yinli.discovered=savedTargets;playback();
        System.out.println("PASS QQ-shaped local display model, native holder, separated action and untouched original");
    }
}
