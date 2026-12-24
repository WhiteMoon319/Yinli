package io.github.whitemoon319.yinli;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import com.hchen.superlyricapi.model.Line;
import com.hchen.superlyricapi.model.Word;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import kotlin.Unit;
import org.json.JSONObject;

// The isolated process has no QQ Music or LSPosed. Supply just the canvas configuration.
final class Yinli {
    public static final Yinli INSTANCE = new Yinli();
    final JSONObject config = new JSONObject();
    public JSONObject getConfig() { return config; }
}

public final class LyricsSmoke {
    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
    private static void reject(Runnable block) {
        try { block.run(); } catch (Exception expected) { return; }
        throw new AssertionError("expected rejection");
    }
    private static void timing() throws Exception {
        JSONObject doc = new JSONObject().put("lrc", "[00:01.00]A\n[00:01.60]B\n[00:05.00]C")
            .put("tlyric", "[00:01.50]near\n[00:01.60]exact\n[00:06.21]outside")
            .put("romalrc", "[00:02.00]roman");
        List<Line> rows = Timing.INSTANCE.lines(doc, 8000, 200);
        check(rows.size()==3 && rows.get(0).getTranslation()==null, "missing translation");
        check(rows.get(1).getStart()==1800 && "exact".equals(rows.get(1).getTranslation()), "exact match after shift");
        check("roman".equals(rows.get(1).getPhonetic()) && rows.get(2).getTranslation()==null, "tolerance");
        JSONObject only = new JSONObject().put("yrc", "[1000,800](1000,800,0)Test");
        check(LibraryKt.result(only).lrc.contains("[00:01.000]Test"), "line fallback");
        check(LibraryKt.readLimited(new ByteArrayInputStream(new byte[10]),10).length==10,"exact limit");
        reject(() -> LibraryKt.readLimited(new ByteArrayInputStream(new byte[11]),10));
        System.out.println("PASS timing, fallback and input limits");
    }
    private static void backup(File root) throws Exception {
        String id = "0123456789012345678901234567890123456789";
        String name = "manual/" + id;
        JSONObject options = new JSONObject().put("manual."+id, 7).put("clear", 5).put("trans", true);
        byte[] data = new JSONObject().put("lrc", "[00:01.00]Test").toString().getBytes();
        File f = new File(root,name);
        f.getParentFile().mkdirs();
        Files.write(f.toPath(),data);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Backup.INSTANCE.export(root,options,() -> out);
        byte[] archive = out.toByteArray();
        Files.write(f.toPath(),new byte[]{42});
        JSONObject old = new JSONObject().put("clear",1).put("glow",true);
        reject(() -> Backup.INSTANCE.restore(root,new ByteArrayInputStream(archive),old, merged -> {throw new IllegalStateException("commit failed");}));
        check(Arrays.equals(Files.readAllBytes(f.toPath()),new byte[]{42}),"rollback");
        out.reset();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(name));zip.write(data);zip.closeEntry();
        }
        for (byte[] bad : new byte[][]{out.toByteArray(),Arrays.copyOf(archive,archive.length-12)}) {
            reject(() -> Backup.INSTANCE.restore(root,new ByteArrayInputStream(bad),old, merged -> Unit.INSTANCE));
            check(Arrays.equals(Files.readAllBytes(f.toPath()),new byte[]{42}),"invalid archive changed original");
        }
        int n = Backup.INSTANCE.restore(root,new ByteArrayInputStream(archive),old, merged -> {
            check(merged.optLong("clear")==1 && merged.optBoolean("trans") && merged.optBoolean("glow"),"merge options");
            check(merged.optLong("manual."+id)!=7,"refresh host copy");
            return Unit.INSTANCE;
        });
        check(n==1 && Arrays.equals(Files.readAllBytes(f.toPath()),data),"restored file");
        System.out.println("PASS incomplete ZIP, missing options, rollback, restore and merge");
    }
    private static void touch(LyricsCanvas v,long t,int action,float y) {
        MotionEvent e=MotionEvent.obtain(t,t+(action==MotionEvent.ACTION_UP?40:action*10),action,v.getWidth()*.5f,y,0);
        try { v.onTouchEvent(e); } finally { e.recycle(); }
    }
    private static void render(Context ctx,File dir) throws Exception {
        List<Line> lines=new ArrayList<>();
        for(int i=0;i<10;i++) lines.add(new Line("Preview line "+i, i*3000L,i*3000L+2900,null,
            i==2?"这是一条用于检查换行位置的长译文，检查第二行的间距。":"排版测试  "+i, i==2?"phonetic sample":null));
        for (int size:new int[]{16,24,38}) {
            Yinli.INSTANCE.config.put("lyricSize",size).put("lyricGap",size==38?10:23);
            long[] seek={-1};
            LyricsCanvas v=new LyricsCanvas(ctx, t -> {seek[0]=t;return Unit.INSTANCE;}, s->Unit.INSTANCE);
            int w=HostUiKt.dp(v,346),h=HostUiKt.dp(v,540);
            v.layout(0,0,w,h);
            v.update(lines,6500,false);
            Bitmap bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(bmp);
            c.drawColor(0xff1c2735);v.draw(c);
            try(FileOutputStream out=new FileOutputStream(new File(dir,"preview-active-"+size+".png"))) { bmp.compress(Bitmap.CompressFormat.PNG,100,out); }
            long t=SystemClock.uptimeMillis();
            touch(v,t,0,h*.38f);touch(v,t,1,h*.38f);
            check(seek[0]==6000,"tap current row");seek[0]=-1;
            touch(v,t+100,0,h*.8f);touch(v,t+100,2,h*.18f);touch(v,t+100,1,h*.18f);
            c.drawColor(0xff1c2735);v.draw(c);
            check(seek[0]==-1,"drag sought without a tap");
            try(FileOutputStream out=new FileOutputStream(new File(dir,"preview-"+size+".png"))) { bmp.compress(Bitmap.CompressFormat.PNG,100,out); }
            float y=h-HostUiKt.dp(v,26);
            touch(v,t+200,0,y);touch(v,t+200,1,y);
            check(seek[0]>6000,"tap cue");
            // Load a fresh track to place the first row at rest with empty space above it.
            v.update(new ArrayList<>(lines),0,false);v.draw(c);seek[0]=-1;
            touch(v,t+300,0,1);touch(v,t+300,1,1);
            check(seek[0]==-1,"blank tap");
            bmp.recycle();v.stop();
            System.out.println("PASS canvas size="+size);
        }
    }
    private static List<Line> sample() {
        String[] text={"薄暮","远处的海岸","城市的窗亮了","风吹过空旷的站台","旅途的下一页","晚安，明天见","下一段旅程"};
        String[] sub={"Dusk","The distant coast","City lights","Wind on the empty platform","The next page","Until tomorrow","A new journey"};
        List<Line> rows=new ArrayList<>();
        for(int i=0;i<text.length;i++) {
            List<Word> words=new ArrayList<>();
            long t=i*2600L;
            for(int j=0;j<text[i].length();j++) words.add(new Word(text[i].substring(j,j+1),
                t+2400*j/text[i].length(),t+2400*(j+1)/text[i].length()));
            rows.add(new Line(text[i],t,t+2500,words,sub[i],null));
        }
        return rows;
    }
    private static void styles(Context ctx,File dir) throws Exception {
        JSONObject config=Yinli.INSTANCE.config;
        config.put("lyricSize",26).put("lyricGap",26).put("lyricStyle","unknown");
        List<Line> lines=sample();
        long[] seek={-1};
        LyricsCanvas v=new LyricsCanvas(ctx,t->{seek[0]=t;return Unit.INSTANCE;},s->Unit.INSTANCE);
        int w=HostUiKt.dp(v,346),h=HostUiKt.dp(v,540);
        v.layout(0,0,w,h);
        v.setAccent(0xff42d5b6);
        check(v.getStyle()==LyricStyle.CLASSIC,"unknown style fallback");
        Bitmap b=Bitmap.createBitmap(346,540,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);c.scale(346f/w,540f/h);
        Set<Integer> hashes=new HashSet<>();
        int[] pixels=new int[b.getWidth()*b.getHeight()];
        long firstTap=SystemClock.uptimeMillis();
        for (LyricStyle style:LyricStyle.values()) {
            if (style.getRenderer()!=null) continue;
            v.switchStyle(style);v.update(lines,8910,false);
            c.drawColor(0xff141c2c);v.draw(c);
            b.getPixels(pixels,0,346,0,0,346,540);
            check(hashes.add(Arrays.hashCode(pixels)),"identical style: "+style);
            try(FileOutputStream out=new FileOutputStream(new File(dir,"style-"+style.getId()+".png"))) {
                b.compress(Bitmap.CompressFormat.PNG,100,out);
            }
            // Do not let two different menu selections form one synthetic double tap.
            long t=firstTap+style.ordinal()*600L;seek[0]=-1;
            float y=h*(style==LyricStyle.SPOT?.44f:style==LyricStyle.POSTER?.43f:.38f);
            touch(v,t,0,y);touch(v,t,1,y);check(seek[0]==7800,"tap after style switch: "+style+" seek="+seek[0]);
            v.update(lines,9310,true);c.drawColor(0xff141c2c);v.draw(c);
            int[] next=new int[pixels.length];b.getPixels(next,0,346,0,0,346,540);
            check(!Arrays.equals(pixels,next),"word progression: "+style);
            v.update(lines,8910,false);c.drawColor(0xff141c2c);v.draw(c);
            b.getPixels(next,0,346,0,0,346,540);
            check(Arrays.equals(pixels,next),"seek must reproduce the frame: "+style);
        }
        v.stop();b.recycle();
        System.out.println("PASS four styles, switching, hit targets, progression and seek reproducibility");
    }
    private static void folia() throws Exception {
        String special="quote \" \n </script> & 表情🌙";
        Line relative=new Line("测试",3000,3800,Arrays.asList(new Word("测",0,460),new Word("试",460,800)),null,null);
        Line plain=new Line(special,1100,2700);
        int count=0;
        for(LyricStyle style:LyricStyle.values()) {
            if(style.getRenderer()==null) continue;
            JSONObject doc=new JSONObject(FoliaInput.INSTANCE.encode(style.getRenderer(),Arrays.asList(relative,plain),4000L,"study",special,"Artist"));
            check(doc.getString("style").equals(style.getRenderer()) && doc.getString("title").equals(special),"stage metadata");
            JSONObject first=doc.getJSONArray("lines").getJSONObject(0);
            check(first.getBoolean("sentenceTimed") && first.getString("fullText").equals(special),"sentence fallback and sorting");
            JSONObject word=doc.getJSONArray("lines").getJSONObject(1).getJSONArray("words").getJSONObject(1);
            check(word.getDouble("startTime")==3.46 && word.getDouble("endTime")==3.8,"relative word clock");
            count++;
        }
        check(count==19,"all Folia renderers");
        Line emptyWord=new Line(special,400,800,Collections.singletonList(new Word("",100,200)),null,null);
        JSONObject fallback=new JSONObject(FoliaInput.INSTANCE.encode("classic",Arrays.asList(new Line(" ",0,10),emptyWord),900L,"k","",""))
                .getJSONArray("lines").getJSONObject(0);
        check(fallback.getString("id").equals("0") && fallback.getBoolean("sentenceTimed") &&
                fallback.getJSONArray("words").getJSONObject(0).getString("text").equals(special),"empty word fallback");
        for(String name:Arrays.asList("nebbia-strokes.bin","media-ABC2Z456.png","media-ABC2Z456.fpx","chunk-11223344.js"))
            check(FoliaPaneKt.stageAsset(name),"stage asset "+name);
        for(String name:Arrays.asList("source.zip","../stage.js","media-12345678.js","nebbia-strokes.json","media-ABCD1234.fpx?url"))
            check(!FoliaPaneKt.stageAsset(name),"unexpected stage asset "+name);
        reject(()->FoliaInput.INSTANCE.encode("sonnet",Collections.nCopies(1201,plain),4000L,"x","",""));
        System.out.println("PASS Folia input, styles, relative timing, fallback and escaping");
    }
    // Optional on-device regression. Run with --stage-apk after installing the candidate.
    private static void stageApk(Context ctx) throws Exception {
        Context host=new android.content.ContextWrapper(ctx) {
            @Override public String getPackageName() { return "com.tencent.qqmusic"; }
            @Override public android.content.ContentResolver getContentResolver() {
                throw new AssertionError("stage attempted to start SettingsProvider");
            }
        };
        StageAssets files=new StageAssets(host);
        for (String bad:Arrays.asList("../index.html","stage.js?x","source.zip","/index.html","chunk-ABCD1234.js/.."))
            check(files.open(bad)==null,"unsafe path: "+bad);
        int count=0;
        String path=ctx.getPackageManager().getApplicationInfo("io.github.whitemoon319.yinli",0).publicSourceDir;
        try(ZipFile apk=new ZipFile(path)) {
            for(ZipEntry entry:Collections.list(apk.entries())) {
                String prefix="assets/folia/";
                if(!entry.getName().startsWith(prefix) || entry.getName().equals(prefix+"source.zip")) continue;
                String name=entry.getName().substring(prefix.length());
                try(InputStream actual=files.open(name);InputStream expected=apk.getInputStream(entry)) {
                    check(actual!=null && Arrays.equals(actual.readAllBytes(),expected.readAllBytes()),"APK asset: "+name);
                }
                count++;
            }
        }
        check(count>0,"empty stage APK");
        System.out.println("PASS "+count+" stage assets byte for byte with provider forbidden");
    }
    private static void fullList(Context ctx, File dir) throws Exception {
        JSONObject config=Yinli.INSTANCE.config;
        config.put("lyricStyle","spot");
        long[] seek={-1};
        LyricsCanvas v=new LyricsCanvas(ctx,t->{seek[0]=t;return Unit.INSTANCE;},s->Unit.INSTANCE);
        int w=HostUiKt.dp(v,346),h=HostUiKt.dp(v,540);
        v.layout(0,0,w,h);
        Bitmap b=Bitmap.createBitmap(346,540,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);c.scale(346f/w,540f/h);
        List<Line> lines=sample();v.update(lines,8910,false);v.draw(c);
        v.toggleReading();c.drawColor(0xff151e2e);v.draw(c);
        try(FileOutputStream out=new FileOutputStream(new File(dir,"style-reading.png"))) {
            b.compress(Bitmap.CompressFormat.PNG,100,out);
        }
        long t=SystemClock.uptimeMillis();
        float back=h-HostUiKt.dp(v,26);
        touch(v,t,0,back);touch(v,t,1,back);
        check(!v.getReading() && seek[0]==-1,"return without seeking");
        List<Line> many=new ArrayList<>();
        for (int i=0;i<3021;i++) many.add(new Line("第 "+i+" 行",i*1000L,i*1000L+980));
        v.update(many,2000,false);v.draw(c);
        for(int i:new int[]{3020,0}) {
            t+=800;v.toggleReading();v.draw(c);
            for(int action:new int[]{0,2,1}) {
                MotionEvent e=MotionEvent.obtain(t,t+action*10,action,w-4,i==0?1:h-1,0);
                v.onTouchEvent(e);e.recycle();
            }
            v.update(many,58000,true);v.draw(c);
            check(v.getReading(),"browse position retained");
            touch(v,t+100,0,h*.44f);touch(v,t+100,1,h*.44f);
            check(seek[0]==i*1000L && !v.getReading(),"rail endpoint "+i+" seek="+seek[0]);
        }
        v.stop();b.recycle();
        System.out.println("PASS 3021 rows, first and last line, reading mode and return");
    }
    private static void reducedMotion(Context ctx) throws Exception {
        JSONObject config=Yinli.INSTANCE.config;
        List<Line> rows=Collections.singletonList(new Line("测试 / Test",0,4000));
        int[] pixels=new int[346*540],next=new int[pixels.length];
        Bitmap target=Bitmap.createBitmap(346,540,Bitmap.Config.ARGB_8888);
        for (boolean eco:new boolean[]{false,true}) {
            config.put("eco",eco).put("lyricMotion",eco?100:0).put("lyricStyle","rain");
            LyricsCanvas v=new LyricsCanvas(ctx,t->Unit.INSTANCE,s->Unit.INSTANCE);
            check(v.getStyle()==LyricStyle.RAIN,"saved style");
            int w=HostUiKt.dp(v,346),h=HostUiKt.dp(v,540);
            v.layout(0,0,w,h);
            Canvas c=new Canvas(target);c.scale(346f/w,540f/h);
            v.update(rows,100,false);c.drawColor(0xff141c2c);v.draw(c);
            target.getPixels(pixels,0,346,0,0,346,540);
            v.update(rows,2900,true);c.drawColor(0xff141c2c);v.draw(c);
            target.getPixels(next,0,346,0,0,346,540);
            check(Arrays.equals(pixels,next),"reduced motion: "+eco);
            v.stop();
        }
        target.recycle();config.remove("eco");config.remove("lyricMotion");
        System.out.println("PASS saved style, eco and zero motion");
    }
    private static void preview(Context ctx, File dir) throws Exception {
        File frames=new File(dir,"frames");check(frames.mkdir(),"preview output");
        List<Line> lines=sample();
        LyricStyle[] styles={LyricStyle.SPOT,LyricStyle.RAIN,LyricStyle.POSTER};
        LyricsCanvas[] views=new LyricsCanvas[styles.length];
        int width=320,height=500,step=width+6;
        Bitmap b=Bitmap.createBitmap(3*step-6,height+44,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        android.graphics.Paint label=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        label.setColor(0xfff2f4fa);label.setTextSize(18);label.setTextAlign(android.graphics.Paint.Align.CENTER);
        for(int i=0;i<3;i++) {
            LyricsCanvas v=views[i]=new LyricsCanvas(ctx,t->Unit.INSTANCE,s->Unit.INSTANCE);
            v.layout(0,0,HostUiKt.dp(v,346),HostUiKt.dp(v,540));
            v.setAccent(0xff42d5b6);v.switchStyle(styles[i]);
        }
        long start=SystemClock.uptimeMillis();
        for(int frame=0;frame<130;frame++) {
            long wait=start+frame*40-SystemClock.uptimeMillis();
            if (wait>0) SystemClock.sleep(wait);
            c.drawColor(0xff0a0f18);
            for(int i=0;i<3;i++) {
                LyricsCanvas v=views[i];v.update(lines,5450+frame*40,true);
                c.drawText(styles[i].getTitle(),step*i+width*.5f,28,label);
                c.save();c.translate(step*i,44);c.clipRect(0,0,width,height);
                c.drawColor(0xff141c2c);c.scale((float)width/v.getWidth(),(float)height/v.getHeight());
                v.draw(c);c.restore();
            }
            try(FileOutputStream out=new FileOutputStream(new File(frames,frame+".webp"))) {
                check(b.compress(Bitmap.CompressFormat.WEBP_LOSSY,82,out),"webp");
            }
            if(frame==86) try(FileOutputStream out=new FileOutputStream(new File(dir,"style-preview.png"))) {
                b.compress(Bitmap.CompressFormat.PNG,100,out);
            }
        }
        b.recycle();for(LyricsCanvas v:views) v.stop();
    }
    public static void main(String[] args) {
        try {
            File dir=new File(args[0]);
            timing();backup(dir);folia();
            Looper.prepareMainLooper();
            Class<?> at=Class.forName("android.app.ActivityThread");
            Object thread=at.getMethod("systemMain").invoke(null);
            Context ctx=(Context)at.getMethod("getSystemContext").invoke(thread);
            // app_process is started without the normal zygote font preload.
            Class<?> typeface=android.graphics.Typeface.class;
            try {
                android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT,700,false);
            } catch (IllegalStateException unloaded) {
                for (java.lang.reflect.Method m:typeface.getDeclaredMethods()) {
                    if (!m.getName().equals("setSystemFontMap") || m.getParameterCount()!=1 ||
                            m.getParameterTypes()[0]!=android.os.SharedMemory.class) continue;
                    m.setAccessible(true);
                    m.invoke(null,new Object[]{null});
                    break;
                }
            }
            if (args.length>1 && "--stage-apk".equals(args[1])) stageApk(ctx);
            render(ctx,dir);styles(ctx,dir);reducedMotion(ctx);fullList(ctx,dir);
            if (args.length>1 && "--preview".equals(args[1])) preview(ctx,dir);
            System.exit(0);
        } catch (Throwable error) {error.printStackTrace();System.exit(1);}
    }
}
