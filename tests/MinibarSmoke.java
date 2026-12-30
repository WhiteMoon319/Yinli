package io.github.whitemoon319.yinli;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.MediaMetadata;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import io.github.whitemoon319.yinli.glass.MinibarAlignment;
import java.util.List;

/** Layout coordinates taken from the compact QQ scene at density 3. No host process required. */
final class MinibarSmoke {
    private static final class MinibarRectProgressView extends View { MinibarRectProgressView(Context c) { super(c); } }
    private static final class MinibarViewPager extends View { MinibarViewPager(Context c) { super(c); } }
    private static void check(boolean ok,String reason) { if(!ok) throw new AssertionError(reason); }
    private static void row(Context c) {
        var root=new FrameLayout(c);var scene=new FrameLayout(c);
        var ring=new MinibarRectProgressView(c);var pager=new MinibarViewPager(c);
        var art=new ImageView(c);var touch=new ImageView(c);var vinyl=new ImageView(c);
        root.addView(scene);scene.addView(vinyl);scene.addView(art);scene.addView(ring);scene.addView(touch);scene.addView(pager);
        touch.setClickable(true);
        root.layout(0,0,1122,204);scene.layout(0,-447,1122,204);
        vinyl.layout(-8,468,172,648);art.layout(6,453,156,603);touch.layout(6,453,156,603);
        ring.layout(0,447,162,609);pager.layout(23,471,757,609);
        var alignment=new MinibarAlignment(root);
        for(int i=0;i<30;i++) {
            var y=alignment.centre(i%3==0);
            check(y!=null && y==93f,"lost the real row centre");
            check(ring.getTranslationY()==12 && art.getTranslationY()==12 && touch.getTranslationY()==12,"drift between cover and target");
            check(vinyl.getTranslationY()==0,"moved the host decoration");
        }
        scene.setTranslationY(6f);check(alignment.centre(false)==99f,"missed translated parent");
        scene.setPivotY(540f);scene.setScaleY(.75f);
        check(alignment.centre(false)==99f && ring.getTranslationY()==12f && art.getTranslationY()==12f,"nested scale changed local shift");
        scene.setScaleY(1f);
        touch.setTranslationY(7);alignment.restore();
        check(art.getTranslationY()==0 && ring.getTranslationY()==0 && touch.getTranslationY()==7,"clobbered host change on restore");
        pager.setVisibility(View.GONE);
        check(alignment.centre(true)==87f && art.getTranslationY()==0,"missing row fallback");
        var duplicate=new MinibarRectProgressView(c);scene.addView(duplicate);duplicate.layout(0,447,162,609);
        check(alignment.centre(true)==null,"ambiguous progress");alignment.restore();
        System.out.println("PASS no-tab MiniBar, real row, translated parent, cover/ring/input alignment, restoration and ambiguity");
    }
    private static Track song(String id,Bitmap cover,int color) {
        return song(id,cover,color,ArtworkSource.SONG);
    }
    private static Track song(String id,Bitmap cover,int color,ArtworkSource source) {
        return new Track(id,"A","B","",4000L,"",cover,color,List.of(),"","A","B",source, "");
    }
    static void records(String apk) throws Exception {
        // Read only the two local drawables. No QQ code or account data enters this test.
        int count=0;
        try (var zip=new java.util.zip.ZipFile(apk)) {
            var entries=zip.entries();
            while(entries.hasMoreElements()) {
                var entry=entries.nextElement();var name=entry.getName();
                if(!name.endsWith("/normal_minibar_pic_right_album.webp") && !name.endsWith("/expand_minibar_pic_right_album.webp")) continue;
                try(var input=zip.getInputStream(entry)) {
                    var disk=android.graphics.BitmapFactory.decodeStream(input);
                    check(disk!=null && PlayerArtworkKt.hasArtPixels(disk),"old behavior not reproduced");
                    for(int side:new int[]{disk.getWidth(),100,150,200,300,600}) {
                        var scaled=Bitmap.createScaledBitmap(disk,side,side,true);
                        check(!PlayerArtworkKt.isHostArtwork(scaled),"accepted record "+name+" size="+side);
                        var flat=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888);
                        flat.eraseColor(Color.BLACK);new Canvas(flat).drawBitmap(scaled,0,0,null);
                        check(!PlayerArtworkKt.isHostArtwork(flat),"accepted flattened record "+side);
                        flat.recycle();if(scaled!=disk)scaled.recycle();
                    }
                    var good=Bitmap.createBitmap(300,300,Bitmap.Config.ARGB_8888);good.eraseColor(0xff537bc2);
                    var m=new MediaMetadata.Builder().putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,disk);
                    check(PlayerArtworkKt.artworkCandidate(m.build())==null,"record accepted from session");
                    m.putBitmap(MediaMetadata.METADATA_KEY_ART,good);
                    check(PlayerArtworkKt.artworkCandidate(m.build())==good,"record blocked valid track art");
                    check(!disk.isRecycled() && !good.isRecycled(),"changed ownership");
                    System.out.println("fixture "+name+" "+disk.getWidth()+" old=accepted new=rejected fallback=300");
                    good.recycle();disk.recycle();count++;
                }
            }
        }
        check(count==2,"expected two disc decorations");
        System.out.println("PASS local QQ MiniBar records at native and scaled sizes, opaque, transparent and metadata fallback");
    }
    private static void sources() {
        var image=Bitmap.createBitmap(200,200,Bitmap.Config.ARGB_8888);
        image.eraseColor(Color.BLACK);
        check(PlayerArtworkKt.isHostArtwork(image),"black cover rejected");
        image.eraseColor(Color.TRANSPARENT);var paint=new Paint();paint.setColor(Color.DKGRAY);
        new Canvas(image).drawCircle(100,100,100,paint);
        check(PlayerArtworkKt.isHostArtwork(image),"masked grayscale cover rejected");
        image.eraseColor(0xff6a9cf4);check(PlayerArtworkKt.isHostArtwork(image),"200px cover rejected");
        var view=song("one",image,1,ArtworkSource.VIEW);var session=song("one",image,2,ArtworkSource.SESSION);
        var original=song("one",image,3);var empty=song("one",null,0);
        check(PlayerArtworkKt.acceptsArtwork(view,ArtworkSource.SESSION) && PlayerArtworkKt.acceptsArtwork(session,ArtworkSource.SONG),"late upgrade blocked");
        check(!PlayerArtworkKt.acceptsArtwork(session,ArtworkSource.VIEW) && !PlayerArtworkKt.acceptsArtwork(original,ArtworkSource.SESSION),"late downgrade");
        check(PlayerArtworkKt.keepArtwork(empty,view,false).getArtSource()==ArtworkSource.VIEW,"merge promoted view");
        var r=new ArtworkRetry();check(r.due(view,0) && !r.due(view,200) && r.due(session,480),"temporary candidate stopped retry");
        check(!r.due(original,1600) && !r.due(original,7000),"retried after real image");
        check(PlayerArtworkKt.keepArtwork(song("two",null,0),view,false).getCover()==null,"cross-song leak");
        image.recycle();System.out.println("PASS 200px artwork, black and masked gray covers, late source upgrade, no downgrade or cross-song leak");
    }
    private static void covers(Context c) {
        var raw=Bitmap.createBitmap(120,120,Bitmap.Config.ARGB_8888);
        check(!PlayerArtworkKt.hasArtPixels(raw),"accepted empty image");
        var brush=new Paint();brush.setColor(0xff30538e);new Canvas(raw).drawCircle(60f,60f,56f,brush);
        check(PlayerArtworkKt.hasArtPixels(raw) && Color.alpha(raw.getPixel(13,13))==0,"rejected masked artwork");
        var blank=Bitmap.createBitmap(120,120,Bitmap.Config.ARGB_8888);
        var media=new MediaMetadata.Builder().putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,blank);
        check(PlayerArtworkKt.artworkCandidate(media.build())==null,"blank media image accepted");
        media.putBitmap(MediaMetadata.METADATA_KEY_ART,raw);
        check(PlayerArtworkKt.artworkCandidate(media.build())==raw,"album placeholder blocked valid song image");
        media.putBitmap(MediaMetadata.METADATA_KEY_ART,blank).putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON,raw);
        check(PlayerArtworkKt.artworkCandidate(media.build())==raw && !raw.isRecycled(),"display fallback or ownership");
        blank.recycle();
        System.out.println("PASS empty metadata, transparent album placeholder, track art and display icon fallback");
        var live=song("a",raw,11);var empty=song("a",null,22);var other=song("b",null,33);
        var merged=PlayerArtworkKt.keepArtwork(empty,live,false);
        check(merged.getCover()==raw && merged.getAccent()==11,"same-song update lost a late image");
        check(PlayerArtworkKt.keepArtwork(other,live,false)==other && PlayerArtworkKt.keepArtwork(empty,live,true)==empty,"stale image after change");
        var better=raw.copy(Bitmap.Config.ARGB_8888,false);
        check(PlayerArtworkKt.keepArtwork(song("a",better,77),live,false).getCover()==better,"new image did not win");
        var retry=new ArtworkRetry();
        for(int i=0;i<3;i++) {
            retry.reset();int attempts=0;
            for(long t=0;t<19000;t+=480) if(retry.due(empty,t)) attempts++;
            check(attempts==5,"unbounded misses or reopen skipped");
        }
        check(retry.due(other,20000) && retry.due(empty,20050) && !retry.due(empty,20070),"track retry boundary");
        check(!retry.due(live,20100) && !retry.due(live,23000),"read after success");
        raw.recycle();check(!PlayerArtworkKt.getHasArtwork(live) && retry.due(live,23001),"recycled cover blocked retry");
        check(PlayerArtworkKt.keepArtwork(empty,live,false)==empty && !PlayerArtworkKt.hasArtPixels(raw),"reused recycled bitmap");
        System.out.println("PASS same-song cache merge, manual invalidation, masked, transparent, recycled, late cover and three reopens");
        var art=new ImageView(c);art.setImageBitmap(better);var panel=new PlayerCoverFrame(c,art);
        int exact=View.MeasureSpec.EXACTLY;
        for(int i=0;i<6;i++) {
            boolean wide=i%2==1;panel.setLandscape(wide);
            int w=wide?960:820,h=wide?540:1080;
            panel.measure(View.MeasureSpec.makeMeasureSpec(w,exact),View.MeasureSpec.makeMeasureSpec(h,exact));panel.layout(0,0,w,h);
            check(art.getWidth()==art.getHeight() && art.getHeight()>0 && Math.abs(art.getTop()+art.getBottom()-h)<=1,"artwork not measured on first frame");
            Bitmap img=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);panel.draw(new Canvas(img));
            check(img.getPixel(w/2,h/2)==0xff30538e,"missing first draw");img.recycle();
        }
        check(!better.isRecycled(),"panel recycled caller bitmap");better.recycle();
        System.out.println("PASS first-frame cover pixels and square after six portrait / landscape traversals");
    }
    static void run(Context context) { row(context);covers(context);sources(); }
}
