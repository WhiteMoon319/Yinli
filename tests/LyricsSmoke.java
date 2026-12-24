package io.github.whitemoon319.yinli;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import com.hchen.superlyricapi.model.Line;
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
    public static void main(String[] args) {
        try {
            File dir=new File(args[0]);
            timing();backup(dir);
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
            render(ctx,dir);
            System.exit(0);
        } catch (Throwable error) {error.printStackTrace();System.exit(1);}
    }
}
