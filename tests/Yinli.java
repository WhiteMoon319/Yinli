package io.github.whitemoon319.yinli;

import android.graphics.Bitmap;
import org.json.JSONObject;

// Stand-ins for the configuration and track identity in the isolated test process.
public final class Yinli {
    public static final Yinli INSTANCE = new Yinli();
    final JSONObject config = new JSONObject();
    public void requestCurrent() { throw new AssertionError("unexpected discovery"); }
    public JSONObject getConfig() { return config; }
    public static boolean enabled(String k) { return RecordsKt.enabled(INSTANCE.config,k); }
    public static NeteaseClient.Result adjusted(NeteaseClient.Result input, Object song, String source) { return input; }
    static Targets discovered;
    public static Targets targets() { return discovered; }
    public String identify(Object item) { return item instanceof Track ? ((Track)item).getKey() : "local:"+Songs.id(item); }
    Track current = new Track();
    public Track getTrack() { return current; }
    public void nativeCover(Bitmap bitmap, ArtworkSource source) { throw new AssertionError("No artwork in the test session"); }
}
