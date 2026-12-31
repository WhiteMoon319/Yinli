package io.github.whitemoon319.yinli;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import com.hchen.superlyricapi.model.Line;
import com.hchen.superlyricapi.model.Word;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import kotlin.Unit;
import org.json.JSONObject;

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
    // Capture the inputs to QQ's two parsers without loading QQ or touching its playback state.
    public static String captureQrc(String xml, boolean qrc, boolean decrypt, boolean unused, boolean adjust) {
        check(qrc && !decrypt, "plain QRC");
        return xml;
    }
    public static String captureLrc(String lrc, boolean a, boolean b) { return lrc; }

    private static void enhancedTiming(File dir) throws Exception {
        String example = "[01:38.659]<01:38.659>甲<01:39.149>乙<01:40.529>";
        byte[] tag = ("LYRICS=" + example).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        java.nio.ByteBuffer block = java.nio.ByteBuffer.allocate(12 + tag.length)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(0).putInt(1).putInt(tag.length).put(tag);
        File fixture = new File(dir, "enhanced.flac");
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(fixture))) {
            out.writeBytes("fLaC");
            out.writeInt(0x84000000 | block.capacity());
            out.write(block.array());
        }
        NeteaseClient.Result result = EnhancedLrc.parse(EmbeddedLyrics.read(fixture), 120000);
        check("[01:38.659]甲乙\n".equals(result.lrc), "clean fallback");
        check("[98659,1870](98659,490,0)甲(99149,1380,0)乙\n".equals(result.yrc), "embedded boundaries");
        List<Line> shifted = Timing.INSTANCE.lines(LibraryKt.document(result, "本地"), 120000, 200);
        Line line = shifted.get(0);
        check(line.getText().equals("甲乙") && line.getWords().size()==2 && line.getStart()==98859 &&
                line.getWords().get(1).getStart()==99349 && line.getEnd()==100729, "display and user shift");
        NeteaseClient.Result rounded = EnhancedLrc.parse("[01:15.37]<01:15.366>甲<01:15.814>乙<01:16.270>", 90000);
        check(rounded.yrc.equals("[75366,904](75366,448,0)甲(75814,456,0)乙\n"), "rounded header keeps precise first word");
        String mixed = "[offset:+100]\r\n[00:01][00:05]A (B)<00:01.25>C<00:01.9>\r\n"
                + "[00:02]plain <tag>\n[00:07]<00:07>末<00:07.5>字\n[00:08]next";
        NeteaseClient.Result parsed = EnhancedLrc.parse(mixed, 10000);
        List<Line> rows = SuperLyricBridge.linesFromYrc(parsed.yrc);
        check(rows.size()==5 && rows.get(0).getText().equals("A (B)C") && rows.get(1).getText().equals("plain <tag>"), "mixed lines and parentheses");
        check(rows.get(2).getStart()==5100 && rows.get(2).getWords().get(1).getStart()==5350 && rows.get(2).getEnd()==6000, "repeated line offset");
        check(rows.get(3).getEnd()==8100, "implicit end at next line");
        check(EnhancedLrc.parse("[00:01]甲<00:01.2>乙", 1730).yrc.contains("(1200,530,0)乙"), "implicit last word end");
        NeteaseClient.Result bad = EnhancedLrc.parse("[00:02]<00:03>甲<00:02.1>乙", 5000);
        check(bad.yrc==null && bad.lrc.trim().equals("[00:02.000]甲乙"), "backward markers fall back cleanly");
        String plain = "[00:01]A <test> (B)";
        check(EnhancedLrc.parse(plain, 5000).lrc.equals(plain) && EnhancedLrc.parse(plain,5000).yrc==null, "untouched ordinary LRC");
        java.lang.reflect.Field q = LyricInjector.class.getDeclaredField("mHelperG");
        java.lang.reflect.Field l = LyricInjector.class.getDeclaredField("mHelperParse");
        q.setAccessible(true); l.setAccessible(true);
        JSONObject config = Yinli.INSTANCE.getConfig();
        try {
            q.set(null, LyricsSmoke.class.getMethod("captureQrc", String.class, boolean.class, boolean.class, boolean.class, boolean.class));
            l.set(null, LyricsSmoke.class.getMethod("captureLrc", String.class, boolean.class, boolean.class));
            config.put("word",true).put("fake",false);
            String xml = (String)LyricInjector.parseNetease(result, null);
            check(xml.contains("[98659,1870]甲(98659,490)乙(99149,1380)"), "QQ true word timing with estimates off");
            check(LyricInjector.parseYrcAsQrc(parsed.yrc).toString().contains("A (B)(1100,250)"), "QQ parentheses preserved");
            config.put("word",false);
            check(result.lrc.trim().equals(LyricInjector.parseNetease(result, null)), "QQ words off");
            config.put("word",true); q.set(null,null);
            check(result.lrc.trim().equals(LyricInjector.parseNetease(result, null)), "QQ QRC unavailable");
        } finally {
            config.remove("word"); config.remove("fake"); q.set(null,null); l.set(null,null);
        }
        System.out.println("PASS embedded Enhanced LRC, real word timings, QQ injection and clean fallback");
    }

    private static void fakeTiming() {
        String lrc = "[00:01.00]你 好，世界！\n[00:10.00]strength\n[00:10.00]beautiful\n"
                + "[00:20.00]A👩‍💻B\n[00:24.00]一 二\n[00:24.00]同刻高亮";
        List<FakeQrc.Ln> rows = FakeQrc.fromLrc(lrc, 30000);
        check(rows.size()==6,"fake row count");
        FakeQrc.Ln mixed = rows.get(0);
        check(mixed.start==1000 && mixed.end==10000,"fake mixed line bounds");
        StringBuilder joined = new StringBuilder();
        long cursor = mixed.start;
        for (FakeQrc.Wt w : mixed.words) {
            joined.append(w.text);
            check(w.start==cursor && w.dur>0 && w.start+w.dur<=mixed.end,"fake word ordering");
            cursor = w.start + w.dur;
        }
        check(cursor==mixed.end && joined.toString().equals(mixed.text),"fake words fill the line and preserve lyric text");
        long space = mixed.words.get(1).dur, comma = mixed.words.get(3).dur, bang = mixed.words.get(6).dur;
        long syllable = mixed.words.get(0).dur;
        check(space<syllable/4 && comma<syllable/4 && bang<syllable/4,"fake punctuation stays brief");
        FakeQrc.Ln strength = rows.get(1), beautiful = rows.get(2);
        check(strength.start==beautiful.start && strength.end==20000 && beautiful.end==20000,
                "simultaneous starts share the next distinct boundary");
        FakeQrc.Ln english = FakeQrc.fromLrc("[00:00]strength beautiful\n[00:05]next", 0).get(0);
        check(english.words.get(2).dur > english.words.get(0).dur*2,
                "english syllables scale duration within one line");
        check(FakeQrc.tokenize("café").equals(Collections.singletonList("café")),"latin accent token");
        check(FakeQrc.weight("beautiful") > FakeQrc.weight("strength")*2,"syllable weights");
        FakeQrc.Ln emoji = rows.get(3);
        check(emoji.words.size()==3 && "👩‍💻".equals(emoji.words.get(1).text)
                && emoji.words.get(1).dur<emoji.words.get(0).dur/3 && emoji.words.get(2).dur>100,
                "emoji sequence stays one short token");
        check(FakeQrc.tokenize("🇨🇳").equals(Collections.singletonList("🇨🇳")),"flag grapheme token");
        List<FakeQrc.Ln> tight = FakeQrc.fromLrc("[00:00.00]一二三四五六七八\n[00:01.00]下一句",8000);
        FakeQrc.Ln packed = tight.get(0);
        check(packed.end==1000 && packed.words.get(packed.words.size()-1).start+packed.words.get(packed.words.size()-1).dur==1000,
                "fake line compressed to next timestamp");
        List<FakeQrc.Ln> last = FakeQrc.fromLrc("[00:00.00]一二\n[00:10.00]一二三四五六七八九十一二三四五六七八九十一二三四五六七八九十一二三四五六七八九十",60000);
        FakeQrc.Ln capped = last.get(1);
        check(capped.end-capped.start==8000,"last fake line cap");
        List<FakeQrc.Ln> phrase = FakeQrc.fromLrc("[00:00.00]我的世界\n[00:04.00]下一句",20000);
        FakeQrc.Ln held = phrase.get(0);
        long wo = held.words.get(0).dur, de = held.words.get(1).dur;
        long shi = held.words.get(2).dur, jie = held.words.get(3).dur;
        check(de < wo*4/5 && jie > shi*6/5,"particles shorten and phrase-final word holds");
        check(FakeQrc.weight("的") < FakeQrc.weight("我")*4/5,"short particle weight");
        String six = "[00:10]风吹过的山谷\n[00:15]\n[00:30]尾句";
        List<FakeQrc.Ln> timed = FakeQrc.fromLrc(six, 0);
        FakeQrc.Ln fiveSeconds = timed.get(0);
        check(timed.size()==2 && fiveSeconds.words.size()==6 && fiveSeconds.end==15000,
                "empty marker ends the phrase before the break");
        long total = 0;
        for (FakeQrc.Wt word : fiveSeconds.words) total += word.dur;
        check(total==5000 && FakeQrc.toQrcContent(timed).startsWith("[10000,5000]风(10000,"),
                "six characters fill five seconds in QRC");
        System.out.println("PASS fake karaoke timing, punctuation, syllables and grapheme tokens");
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
        var projection=LyricProjection.INSTANCE;
        check(Arrays.equals(projection.clusters("A\u0301👩‍💻字"),new int[]{0,2,7,8}),"grapheme boundaries");
        check(projection.sweep(new float[]{0,9,41},0,2,.75f)==25f,"continuous grapheme progress");
        var clock=new WordTimeline(relative,new float[]{0,32,58});
        check(clock.start(1)==3460 && clock.end(1)==3800 && clock.distance(3230)==16f,"projected time and distance");
        var sub=new Line("Text",200,1800,null," Translation "," Phonetic ");
        var duplicate=new Line("Text",1800,3200,null,"Text","Text");
        check(projection.secondary(sub,true,true).equals("Phonetic\nTranslation"),"subtitle order");
        check(projection.secondary(new Line("A",10,20,null,"B","B"),true,true).equals("B"),"duplicate subtitles");
        for(int i=0;i<4;i++) {
            var config=new JSONObject().put("trans",(i&1)!=0).put("roma",(i&2)!=0).put("stageBackground","https://invalid");
            var doc=new JSONObject(FoliaInput.INSTANCE.encode("classic",List.of(sub,duplicate),4000,"test","","",config));
            var line=doc.getJSONArray("lines").getJSONObject(0);
            var skip=doc.getJSONArray("lines").getJSONObject(1);
            check(line.has("translation")==((i&1)!=0) && line.has("romanization")==((i&2)!=0),"subtitle flags");
            check(!skip.has("translation") && !skip.has("romanization") && !doc.has("coverUrl") && doc.getString("background").equals("auto"),"duplicate or external URL");
        }
        System.out.println("PASS graphemes, seek, measured progress, four subtitle combinations and deduplication");
        Bitmap cover=Bitmap.createBitmap(800,400,Bitmap.Config.ARGB_8888);cover.eraseColor(0xff13478a);
        var settings=new JSONObject().put("stageBackground","monet").put("stageTone","ice");
        var doc=new JSONObject(FoliaInput.INSTANCE.encode("monet",List.of(sub),3000,"k","","",settings,cover,0xff01477a,"Album"));
        check(doc.getString("album").equals("Album") && doc.getString("accent").equals("#01477a") && doc.getString("background").equals("monet") && doc.getString("tone").equals("ice"),"stage appearance");
        String image=doc.getString("coverUrl");check(image.startsWith("data:image/jpeg;base64,") && !image.contains("\n"),"local JPEG");
        byte[] data=android.util.Base64.decode(image.substring(image.indexOf(',')+1),android.util.Base64.NO_WRAP);
        Bitmap small=android.graphics.BitmapFactory.decodeByteArray(data,0,data.length);
        check(small.getWidth()==384 && small.getHeight()==192 && !cover.isRecycled(),"scaled image or recycled cover");
        check(doc.getJSONObject("palette").getString("base").equals("#0c1626"),"ice not locked");
        small.recycle();cover.recycle();
        check(!new JSONObject(FoliaInput.INSTANCE.encode("classic",List.of(sub),3000,"k","","",settings,cover)).has("coverUrl"),"recycled bitmap");
        System.out.println("PASS offline cover dimensions, host ownership, invalid artwork and theme");
        JSONObject follow=new JSONObject();
        var fallbackPalette=FoliaInput.INSTANCE.palette(follow,null,0xff00ff00);
        check(fallbackPalette.equals(FoliaInput.INSTANCE.palette(follow,cover,0xffff0000)),"recycled palette");
        var neutral=Bitmap.createBitmap(24,24,Bitmap.Config.ARGB_8888);
        neutral.eraseColor(0xff888888);
        neutral.setPixel(8,8,0xffff0000);
        int gray=FoliaInput.INSTANCE.palette(follow,neutral,0xff00ff00).getBase();
        check(android.graphics.Color.red(gray)==android.graphics.Color.green(gray) && android.graphics.Color.green(gray)==android.graphics.Color.blue(gray),"gray should stay neutral");
        neutral.eraseColor(0);
        check(FoliaInput.INSTANCE.palette(follow,neutral,0xffff0000).equals(fallbackPalette),"transparent cover");
        neutral.recycle();
        var locked=new JSONObject().put("stageTone","violet");
        var off=new JSONObject().put("dynamic",false);
        var violet=FoliaInput.INSTANCE.palette(locked,null,0);
        var earlier=0;
        for (int warm=0;warm<2;warm++) {
            var art=Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888);
            var canvas=new Canvas(art);
            var brush=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            int[] colors=warm==1 ? new int[]{0xff812b4a,0xffed884a,0xff7a3442} : new int[]{0xff203071,0xff2685bf,0xff103551};
            brush.setShader(new android.graphics.LinearGradient(0,0,155,320,colors,new float[]{0,.6f,1},android.graphics.Shader.TileMode.CLAMP));
            canvas.drawPaint(brush);brush.setShader(null);brush.setColor(0xffffe7b2);canvas.drawCircle(220,130,46,brush);
            var input=new JSONObject(FoliaInput.INSTANCE.encode("classic",List.of(sub),3000,"demo","","",follow,art,0xff37ba97,""));
            var palette=input.getJSONObject("palette");
            var base=android.graphics.Color.parseColor(palette.getString("base"));
            check((android.graphics.Color.red(base)>android.graphics.Color.blue(base))==(warm==1) && base!=earlier,"cover hue");
            earlier=base;
            for(String key:List.of("text","sub","light")) {
                int fg=android.graphics.Color.parseColor(palette.getString(key));
                float contrast=(android.graphics.Color.luminance(fg)+.05f)/(android.graphics.Color.luminance(base)+.05f);
                check(contrast>=4.5f,"low contrast "+key+" "+contrast);
            }
            check(FoliaInput.INSTANCE.palette(locked,art,0).equals(violet) && FoliaInput.INSTANCE.palette(off,art,0).equals(fallbackPalette),"preset or dynamic off");
            check(!art.isRecycled(),"palette recycled owner");
            System.out.println("palette "+(warm==1?"warm ":"cool ")+palette);
            art.recycle();
        }
        System.out.println("PASS cover palette, cold to warm, contrast, gray, transparency, missing art, lock and dynamic off");
    }
    private static void stageArchive(File dir, File pack) throws Exception {
        File root=new File(dir,"stage");
        byte[] data=Files.readAllBytes(pack.toPath());
        try (StageArchive archive=new StageArchive(root)) {
            check(!archive.prepare(),"missing pack");
            archive.install(new ByteArrayInputStream(data));
            for (String bad:Arrays.asList("../index.html","stage.js?x","source.zip","/index.html","chunk-ABCD1234.js/.."))
                check(archive.open(bad)==null,"unsafe path: "+bad);
            int count=0;
            try (ZipFile entries=new ZipFile(pack)) {
                for(ZipEntry entry:Collections.list(entries.entries())) {
                    String name=entry.getName();
                    try(InputStream actual=archive.open(name); InputStream expected=entries.getInputStream(entry)) {
                        check(actual!=null && Arrays.equals(actual.readAllBytes(),expected.readAllBytes()),"pack asset: "+name);
                    }
                    count++;
                }
            }
            check(count==FoliaPackSpec.COUNT,"entry count");
            data[100]^=1;
            for (int delta:new int[]{-1,0,1}) {
                try { archive.install(new ByteArrayInputStream(Arrays.copyOf(data,data.length+delta)));throw new AssertionError("untrusted pack"); }
                catch (IllegalArgumentException expected) { }
                archive.close();check(archive.prepare(),"last verified pack lost");
            }
            archive.delete();check(!archive.prepare(),"delete pack");
            System.out.println("PASS "+count+" isolated assets, reject corruption and wrong sizes, rollback and removal");
        }
    }
    private static void glass() throws Exception {
        check("#AB10EE".equals(RecordsKt.normalizeGlassColor(" ab10Ee ")),"RGB normalization");
        for (String bad:Arrays.asList("#000","#FFFFFFFF","#zzzzzz","#-fffff","aabbgg","", "##112233"))
            check(RecordsKt.normalizeGlassColor(bad)==null,"invalid RGB");
        check(RecordsKt.glassColor(new JSONObject())==null,"theme fallback");
        check(RecordsKt.glassColor(new JSONObject().put("glassColor","#101114"))==0xff101114,"dark preset");
        System.out.println("PASS glass RGB validation and theme fallback");
    }
    private static void coverLayers(Context ctx) {
        android.widget.FrameLayout parent = new android.widget.FrameLayout(ctx);
        View ring = new View(ctx);
        android.widget.ImageView vinyl = new android.widget.ImageView(ctx);
        android.widget.ImageView artwork = new android.widget.ImageView(ctx);
        android.widget.ImageView touch = new android.widget.ImageView(ctx);
        for (android.widget.ImageView v : List.of(vinyl, artwork, touch)) {
            parent.addView(v);
            v.setImageDrawable(new android.graphics.drawable.ColorDrawable(0xff123456));
        }
        parent.addView(ring);
        ring.layout(0,298,108,406);
        vinyl.layout(-5,312,115,432);
        artwork.layout(4,302,104,402);
        touch.layout(4,302,104,402);
        touch.setClickable(true);
        check(HostViewsKt.minibarArtLayer(ring)==artwork,"vinyl or touch overlay treated as cover");
        artwork.setVisibility(View.GONE);
        check(HostViewsKt.minibarArtLayer(ring)==null,"missing cover must allow metadata fallback");
        artwork.setVisibility(View.VISIBLE);
        touch.setClickable(false);
        check(HostViewsKt.minibarArtLayer(ring)==null,"ambiguous cover layers");
        System.out.println("PASS minibar artwork, vinyl, touch overlay and ambiguity");
    }
    private static void minibarInk(Context ctx) {
        android.widget.FrameLayout root = new android.widget.FrameLayout(ctx);
        android.widget.FrameLayout nested = new android.widget.FrameLayout(ctx);
        android.widget.TextView title = new android.widget.TextView(ctx);
        title.setTextColor(0xff222244);
        android.widget.ImageView cover = new android.widget.ImageView(ctx);
        android.widget.ImageView heart = new android.widget.ImageView(ctx);
        android.widget.ImageView play = new android.widget.ImageView(ctx);
        android.widget.ImageView queue = new android.widget.ImageView(ctx);
        android.widget.ImageView pause = new android.widget.ImageView(ctx);
        for (android.widget.ImageView v : List.of(cover,heart,play,queue,pause)) v.setClickable(true);
        // The compact scene clips the top of a taller control group.
        android.widget.FrameLayout row = new android.widget.FrameLayout(ctx);
        root.addView(row);
        row.addView(title); row.addView(cover); row.addView(heart); row.addView(nested); row.addView(queue);
        nested.addView(play); nested.addView(pause);
        root.layout(0,0,748,136); row.layout(0,-298,748,136);
        title.layout(120,308,450,378); cover.layout(4,302,104,402);
        heart.layout(512,330,572,390); nested.layout(588,330,648,390); queue.layout(664,330,724,390);
        play.layout(0,0,60,60); pause.layout(0,0,60,60); pause.setVisibility(View.GONE);
        play.setImageDrawable(new android.graphics.drawable.ColorDrawable(0xff000000));
        play.setColorFilter(0xff113355); queue.setBackgroundColor(0xff000000);
        android.graphics.ColorFilter filter=play.getColorFilter();
        android.graphics.drawable.Drawable background=queue.getBackground();
        io.github.whitemoon319.yinli.glass.MinibarInk ink=new io.github.whitemoon319.yinli.glass.MinibarInk();
        ink.apply(root,0xff101114);
        check(title.getCurrentTextColor()==0xffffffff && play.getLayerType()==View.LAYER_TYPE_HARDWARE
                && queue.getLayerType()==View.LAYER_TYPE_HARDWARE,"night foreground and background");
        check(heart.getLayerType()==View.LAYER_TYPE_NONE && cover.getLayerType()==View.LAYER_TYPE_NONE
                && pause.getLayerType()==View.LAYER_TYPE_NONE,"skip artwork, heart and invisible controls");
        pause.setVisibility(View.VISIBLE);
        ink.apply(root,0xff101114);
        check(play.getLayerType()==View.LAYER_TYPE_NONE && queue.getLayerType()==View.LAYER_TYPE_NONE,"skin transition");
        play.setVisibility(View.GONE); ink.apply(root,0xff101114);
        check(pause.getLayerType()==View.LAYER_TYPE_HARDWARE,"pause replaces play");
        ink.apply(root,0xfffaf6ed);
        check(title.getCurrentTextColor()==0xff101317,"warm white");
        ink.restore();
        check(title.getCurrentTextColor()==0xff222244 && queue.getLayerType()==View.LAYER_TYPE_NONE
                && pause.getLayerType()==View.LAYER_TYPE_NONE && play.getColorFilter()==filter
                && queue.getBackground()==background,"preserve host state");
        ink.apply(root,0xff101114);
        title.setTextColor(0xff577799);
        ink.apply(root,0xff101114);
        ink.restore();
        check(title.getCurrentTextColor()==0xff577799,"restore most recent skin");
        queue.setLayerType(View.LAYER_TYPE_SOFTWARE,null);
        ink.apply(root,0xff101114); ink.restore();
        check(queue.getLayerType()==View.LAYER_TYPE_SOFTWARE,"pre-existing layer");
        System.out.println("PASS minibar dark/light labels, nested icon layers, skin transitions and restore");
    }
    private static void layout(Context ctx) {
        coverLayers(ctx);
        minibarInk(ctx);
        PlayerLayout p=new PlayerLayout(ctx);
        View header=new View(ctx),stage=new View(ctx),words=new View(ctx),details=new View(ctx),controls=new android.widget.LinearLayout(ctx);
        p.setHeader(header);p.setStage(stage);p.setLyrics(words);p.setDetails(details);p.setControls(controls);
        p.addView(header,-1,HostUiKt.dp(p,62));p.addView(stage,new android.widget.LinearLayout.LayoutParams(-1,0,1));
        p.addView(words,new android.widget.LinearLayout.LayoutParams(-1,0,1));
        p.addView(details,-1,HostUiKt.dp(p,103));controls.setMinimumHeight(HostUiKt.dp(p,107));p.addView(controls,-1,-2);
        int inset=HostUiKt.dp(p,19);
        p.setPadding(inset,inset,inset,inset);
        for (int[] size:new int[][]{{390,820},{820,390},{700,300},{400,328},{390,820}}) {
            int w=HostUiKt.dp(p,size[0]),h=HostUiKt.dp(p,size[1]);
            boolean wide=w>h;
            for(int mode:new int[]{0,1,2,0}) {
                p.display(wide,!wide && mode==1,wide && mode==1,wide && mode==2);
                p.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                p.layout(0,0,w,h);
                if(wide && mode!=0) {
                    int border=mode==2 ? 0 : inset;
                    check(words.getLeft()==border && words.getRight()==w-border && words.getTop()==border && words.getBottom()==h-border,"fullscreen insets");
                    check(mode!=2 || !p.getClipToPadding(),"edge to edge stage clipped");
                    for(View v:List.of(header,stage,details,controls)) check(v.getVisibility()==View.GONE,"hidden split view measured");
                    continue;
                }
                check(controls.getVisibility()==View.VISIBLE && controls.getHeight()>0 && controls.getBottom()<=h && header.getVisibility()==View.VISIBLE,"controls clipped");
                if (wide) {
                    check(words.getVisibility()==View.VISIBLE && stage.getRight()<words.getLeft() && controls.getRight()<words.getLeft(),"lyrics on right");
                    check(stage.getHeight()>0 && header.getBottom()<=stage.getTop() && stage.getBottom()<=details.getTop() && details.getBottom()<=controls.getTop(),"left column overlap");
                } else if(mode==1) {
                    check(stage.getVisibility()==View.GONE && details.getVisibility()==View.GONE && words.getVisibility()==View.VISIBLE && words.getHeight()>0 && words.getBottom()<=controls.getTop(),"portrait lyrics");
                } else check(words.getVisibility()==View.GONE && stage.getHeight()>0 && stage.getBottom()<=details.getTop() && details.getBottom()<=controls.getTop(),"portrait art");
            }
        }
        System.out.println("PASS portrait art and lyrics, landscape right lyrics, inset lyrics, edge-to-edge stage and rotation");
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
    static Context testContext() throws Exception {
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
        return ctx;
    }
    public static void main(String[] args) {
        try {
            File dir=new File(args[0]);
            timing();enhancedTiming(dir);fakeTiming();backup(dir);folia();
            Context ctx=testContext();
            glass();layout(ctx);MinibarSmoke.run(ctx);QueueProbeSmoke.run(dir);CatalogSmoke.run(ctx);CloudSmoke.rules();HostUiSmoke.run(ctx);HostScreenSmoke.run(ctx,dir);HomeSmoke.run(ctx,dir);WindowSmoke.run(ctx);
            for(String arg:args) if(arg.startsWith("--art-apk=")) MinibarSmoke.records(arg.substring("--art-apk=".length()));
            if (Arrays.asList(args).contains("--minibar-gpu")) {
                if (android.os.Build.VERSION.SDK_INT < 34) throw new IllegalArgumentException("--minibar-gpu requires API 34+");
                new MinibarRender(ctx).run(dir);
            }
            if (Arrays.asList(args).contains("--transport")) TransportSmoke.run(ctx);
            if (args.length>1 && !args[1].startsWith("--")) stageArchive(dir,new File(args[1]));
            render(ctx,dir);styles(ctx,dir);reducedMotion(ctx);fullList(ctx,dir);
            if (args.length>1 && "--preview".equals(args[1])) preview(ctx,dir);
            if (args.length>1 && !args[1].startsWith("--")) StageDownloadSmoke.run(dir,new File(args[1]));
            System.exit(0);
        } catch (Throwable error) {error.printStackTrace();System.exit(1);}
    }
}
