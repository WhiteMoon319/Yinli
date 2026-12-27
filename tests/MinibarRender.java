package io.github.whitemoon319.yinli;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.hardware.HardwareBuffer;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import io.github.whitemoon319.yinli.glass.MinibarInk;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Optional API 34+ app_process test. Draw only the fixture's own detached views. */
final class MinibarRender {
    private static final int WIDTH = 244, HEIGHT = 80;
    private static final int RED = 0xffe94354, NIGHT = 0xff101114, WARM = 0xfffaf6ed, ORIGINAL = 0xffdadde1;
    private final MinibarInk ink = new MinibarInk();
    private final FrameLayout root;
    private final ImageView heart, play, queue;
    private final Bitmap sheet = Bitmap.createBitmap(WIDTH, 4 * HEIGHT, Bitmap.Config.ARGB_8888);

    MinibarRender(Context context) {
        root = new FrameLayout(context);
        FrameLayout row = new FrameLayout(context), slot = new FrameLayout(context);
        heart = new ImageView(context);
        play = new ImageView(context);
        queue = new ImageView(context);
        root.addView(row);
        row.addView(heart);
        row.addView(slot);
        slot.addView(play);
        row.addView(queue);
        // The collapsed host clips a taller scene and nests the play/pause controls.
        root.layout(0, 0, 748, 136);
        row.layout(0, -298, 748, 136);
        heart.layout(512, 330, 572, 390);
        slot.layout(588, 330, 648, 390);
        play.layout(0, 0, 60, 60);
        queue.layout(664, 330, 724, 390);
        for (ImageView icon : new ImageView[]{heart, play, queue}) {
            icon.setClickable(true);
            Bitmap image = Bitmap.createBitmap(60, 60, Bitmap.Config.ARGB_8888);
            image.setDensity(context.getResources().getDisplayMetrics().densityDpi);
            Canvas g = new Canvas(image);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(icon == heart ? RED : Color.BLACK);
            Path shape = new Path();
            if (icon == play) {
                shape.moveTo(16, 9);
                shape.lineTo(49, 30);
                shape.lineTo(16, 51);
                shape.close();
                g.drawPath(shape, p);
            } else if (icon == queue) {
                for (int y : new int[]{14, 30, 46}) g.drawRoundRect(9, y - 2, 51, y + 2, 2, 2, p);
            } else {
                shape.moveTo(30, 51);
                shape.cubicTo(-15, 19, 15, 0, 30, 16);
                shape.cubicTo(45, 0, 75, 19, 30, 51);
                g.drawPath(shape, p);
            }
            if (icon == queue) icon.setBackground(new BitmapDrawable(context.getResources(), image));
            else icon.setImageBitmap(image);
        }
    }

    private Bitmap render(int background) throws Exception {
        RenderNode parent = new RenderNode("isolated row");
        parent.setPosition(0, 0, WIDTH, HEIGHT);
        RecordingCanvas scene = parent.beginRecording();
        scene.drawColor(background);
        // Re-record the real layer paint from each test view without creating a window.
        // This platform field is accessed only by this opt-in test in app_process.
        Field field = View.class.getDeclaredField("mRenderNode");
        field.setAccessible(true);
        for (ImageView icon : new ImageView[]{heart, play, queue}) {
            Rect bounds = new Rect(0, 0, 60, 60);
            root.offsetDescendantRectToMyCoords(icon, bounds);
            RenderNode node = (RenderNode) field.get(icon);
            node.setPosition(bounds.left - 496, 10, bounds.right - 496, 70);
            icon.draw(node.beginRecording());
            node.endRecording();
            scene.drawRenderNode(node);
        }
        parent.endRecording();
        return readFrame(parent);
    }

    static Bitmap readFrame(RenderNode parent) throws Exception {
        try (HardwareBuffer buffer = HardwareBuffer.create(parent.getWidth(), parent.getHeight(), HardwareBuffer.RGBA_8888, 1,
                     HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE | HardwareBuffer.USAGE_GPU_COLOR_OUTPUT);
             HardwareBufferRenderer renderer = new HardwareBufferRenderer(buffer)) {
            renderer.setContentRoot(parent);
            var ready = new CompletableFuture<HardwareBufferRenderer.RenderResult>();
            renderer.obtainRenderRequest().draw(Runnable::run, ready::complete);
            var result = ready.get(5, TimeUnit.SECONDS);
            try (var fence = result.getFence()) {
                if (result.getStatus() != 0) throw new AssertionError("render status " + result.getStatus());
                if (fence.isValid() && !fence.await(Duration.ofSeconds(3))) throw new AssertionError("fence timeout");
            }
            Bitmap screen = Bitmap.wrapHardwareBuffer(buffer, ColorSpace.get(ColorSpace.Named.SRGB));
            if (screen == null) throw new AssertionError("cannot read hardware buffer");
            try { return screen.copy(Bitmap.Config.ARGB_8888, false); }
            finally { screen.recycle(); }
        }
    }

    private static void check(int got, int expected, String component) {
        for (int shift = 0; shift <= 24; shift += 8) {
            if (Math.abs(((got >>> shift) & 255) - ((expected >>> shift) & 255)) > 2)
                throw new AssertionError(component + " expected " + Integer.toHexString(expected) + " got " + Integer.toHexString(got));
        }
    }

    private void sample(int row, int background, int expected, String label) throws Exception {
        Bitmap b = render(background);
        new Canvas(sheet).drawBitmap(b, 0, row * HEIGHT, null);
        int playColor = b.getPixel(122, 40), queueColor = b.getPixel(198, 40);
        int heartColor = b.getPixel(46, 40), gap = b.getPixel(180, 28);
        System.out.printf("%s play=%08x queue=%08x favourite=%08x gap=%08x%n", label, playColor, queueColor, heartColor, gap);
        check(playColor, expected, "foreground");
        check(queueColor, expected, "background");
        check(heartColor, RED, "favourite");
        check(gap, background, "transparent space");
        check(b.getPixel(98, 18), background, "play corner");
        b.recycle();
    }

    void run(File dir) throws Exception {
        sample(0, ORIGINAL, Color.BLACK, "original");
        ink.apply(root, NIGHT);
        sample(1, NIGHT, Color.WHITE, "night");
        ink.apply(root, WARM);
        sample(2, WARM, 0xff101317, "warm");
        ink.restore();
        sample(3, ORIGINAL, Color.BLACK, "restored");
        try (var out = new FileOutputStream(new File(dir, "minibar-ink.png"))) {
            if (!sheet.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new AssertionError("write PNG");
        }
        sheet.recycle();
        System.out.println("PASS offscreen hardware layers, foreground and background, transparent space, favourite, restore");
    }
}
