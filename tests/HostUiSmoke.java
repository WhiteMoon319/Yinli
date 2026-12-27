package io.github.whitemoon319.yinli;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.whitemoon319.yinli.glass.HostNavigation;
import java.util.List;
import org.json.JSONObject;

/** Isolated native view trees. No Activity, QQ classes or overlay session. */
final class HostUiSmoke {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static final class ModelNav extends LinearLayout {
        private final Object home=new Object(),library=new Object();
        int selection=1;
        boolean duplicate;
        ModelNav(Context c){super(c);}
        public Object getItem(int key){return key==1 || duplicate ? home : library;}
        public Object getSelectedItem(){return selection==-2?null:selection<0?new Object():getItem(selection);}
    }

    private static TextView addTab(LinearLayout row, int key, String caption) {
        Context ctx = row.getContext();
        FrameLayout button = new FrameLayout(ctx);
        button.setTag(key);
        button.setClickable(true);
        TextView count = new TextView(ctx);
        count.setText("12");
        TextView text = new TextView(ctx);
        text.setText(caption);
        text.setTextColor(0xcfffffff);
        button.addView(count);
        button.addView(text);
        row.addView(button);
        return text;
    }

    // Neither the field names nor the method name match a QQ sample.
    public static final class Progress extends View {
        private float curve=5;
        private int stroke=4;
        private final android.graphics.Paint foreground=new android.graphics.Paint();
        private final android.graphics.Paint track=new android.graphics.Paint();
        Progress(Context ctx) { super(ctx); }
        public void round(float radius,int width) { curve=radius;stroke=width; }
    }

    private static void ring(Context ctx) {
        var root=new FrameLayout(ctx);
        var v=new Progress(ctx);
        root.addView(v);
        v.layout(0,0,90,90);
        var found=new Targets();
        found.ringClass=Progress.class.getName();
        found.ringCornerMethod="round";
        found.ringRadiusField="curve";
        found.ringWidthField="stroke";
        Yinli.discovered=found;
        try {
            check(ArtworkRing.Companion.bind(root)==null,"partial ring");
            found.ringPaintField="foreground";
            found.scanIncomplete=true;
            check(ArtworkRing.Companion.bind(root)==null,"incomplete scan");
            found.scanIncomplete=false;
            var bound=ArtworkRing.Companion.bind(root);
            check(bound!=null,"renamed ring");
            bound.ensure(22f,Color.GREEN);
            check(v.curve==22 && v.stroke==4 && v.foreground.getColor()==Color.GREEN && v.track.getColor()==Color.BLACK,"isolated progress brush");
            v.round(9f,7);
            v.foreground.setColor(Color.MAGENTA);
            bound.ensure(16f,Color.CYAN);
            bound.restore();
            check(v.curve==9 && v.stroke==7 && v.foreground.getColor()==Color.MAGENTA,"restore latest host values");
            root.addView(new Progress(ctx));
            check(ArtworkRing.Companion.bind(root)==null,"ambiguous ring view");
            System.out.println("PASS renamed progress ring, incomplete targets, second view and host updates");
        } finally { Yinli.discovered=null; }
    }

    static void run(Context ctx) throws Exception {
        ring(ctx);
        var nav = HostNavigation.INSTANCE;
        LinearLayout row = new LinearLayout(ctx);
        TextView active = addTab(row, 71, "首页");
        TextView middle = addTab(row, 9, "发现");
        TextView last = addTab(row, 23, "我的");
        row.getChildAt(0).setSelected(true);
        active.setTextColor(0xff05c47f);
        var entries = nav.read(row);
        check(entries.size()==3 && nav.selected(row)==71 && nav.homeSelected(row), "native tag and selection");
        check(entries.get(0).getButton()==row.getChildAt(0) && entries.get(2).getButton()==row.getChildAt(2),"original QQ targets");
        row.getChildAt(0).setSelected(false);row.getChildAt(2).setSelected(true);
        check(nav.selected(row)==23 && !nav.homeSelected(row),"profile tab");
        row.getChildAt(2).setSelected(false);row.getChildAt(0).setSelected(true);
        check(nav.selected(row)==71 && nav.homeSelected(row),"return to native home");
        row.getChildAt(2).setTag(9);
        check(nav.read(row).isEmpty(), "duplicate tag");
        row.getChildAt(2).setTag(23);
        last.setText("发现");
        check(nav.read(row).isEmpty(), "duplicate label");
        last.setText("我的");
        row.getChildAt(1).setVisibility(View.GONE);
        check(nav.read(row).size()==2, "hidden route");
        row.getChildAt(1).setVisibility(View.VISIBLE);
        row.getChildAt(1).setSelected(true);
        check(nav.selected(row)==null && !nav.homeSelected(row), "competing selections");
        row.getChildAt(1).setSelected(false);
        var qq=new ModelNav(ctx);var h=addTab(qq,1,"首页");var m=addTab(qq,0,"我的");
        qq.getChildAt(0).setSelected(true);qq.getChildAt(1).setSelected(true);
        h.setTextColor(0xff05c47f);m.setTextColor(Color.BLACK);
        for(int i=0;i<4;i++){
            qq.selection=0;check(nav.selected(qq)==0 && !nav.homeSelected(qq),"dual-selected mine");
            qq.selection=1;check(nav.selected(qq)==1 && nav.homeSelected(qq),"dual-selected home");
        }
        check(Boolean.FALSE.equals(nav.dark(nav.read(qq),null)),"unselected label excluded on return");
        qq.getChildAt(0).setSelected(false);check(nav.homeSelected(qq),"stale selected flag overrode native model");
        qq.selection=-2;qq.getChildAt(0).setSelected(true);qq.getChildAt(1).setSelected(false);
        check(nav.selected(qq)==null && !nav.homeSelected(qq),"used stale home flag during null model transition");
        qq.selection=-1;check(nav.selected(qq)==null,"unknown model guessed");
        qq.selection=1;qq.duplicate=true;check(nav.selected(qq)==null,"ambiguous model guessed");
        System.out.println("PASS QQ 21 container model, sticky selected flags, four round trips, skin and ambiguity");
        System.out.println("PASS native QQ tab fixtures, original targets, round trip, selection and ambiguous labels");

        check(Boolean.TRUE.equals(nav.dark(entries,null)), "light labels over dark skin");
        last.setTextColor(Color.BLACK);
        check(nav.dark(entries,null)==null, "skin transition");
        middle.setTextColor(0xff202124);
        check(Boolean.FALSE.equals(nav.dark(entries,null)), "dark labels over light skin");
        check(Boolean.TRUE.equals(nav.dark(entries,new ColorDrawable(0xff101114))), "opaque dark surface");
        check(Boolean.FALSE.equals(nav.dark(entries,new ColorDrawable(0x27101114))), "transparent surface");
        last.setTextColor(0xff009988);
        middle.setTextColor(0x10ffffff);
        check(nav.dark(entries,null)==null, "accent and transparent labels");
        check(nav.surface(null,null)==null && nav.surface(0xfffbf5ef,true)==0xfffbf5ef, "theme and explicit colour precedence");
        check(Color.luminance(nav.surface(null,true))<.18f && Color.luminance(nav.surface(null,false))>.5f,
                "matching surface polarity");
        System.out.println("PASS host dark and light skins, accent exclusion, ambiguous fallback and custom RGB precedence");

        String key = "a".repeat(40);
        var overrides = SongOverrides.INSTANCE;
        JSONObject old = new JSONObject().put("glass",false).put("title."+key,"Initial").put("other",42);
        JSONObject next = overrides.update(old,key,key,"title","Initial","  New name  ");
        check(next!=null && next.getString("title."+key).equals("New name") && old.getString("title."+key).equals("Initial"), "isolated edit");
        check(!next.getBoolean("glass") && next.getInt("other")==42 && overrides.onlyDisplayChanged(old,next), "retain options and window");
        check(overrides.update(next,key,key,"title","Initial","stale")==null, "concurrent edit");
        check(overrides.update(old,"b".repeat(40),key,"title","Initial","wrong")==null, "changed song");
        check(overrides.update(old,key,key,"glass",null,"true")==null && overrides.update(old,key,key,"artist",null,"line\nbreak")==null,
                "limit provider fields");
        check(overrides.update(old,key,key,"shift",null,"30001")==null && overrides.update(old,key,key,"shift",null,"-30000").getInt("shift."+key)==-30000,
                "offset boundaries");
        check(!overrides.update(old,key,key,"title","Initial","  ").has("title."+key), "remove override");
        check(!overrides.onlyDisplayChanged(old,next.put("glass",true)), "non-song options require reconfiguration");
        System.out.println("PASS host song edits, stale dialog and changed track rejection, field limits and reset");
    }
}
