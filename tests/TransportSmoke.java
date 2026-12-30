package io.github.whitemoon319.yinli;

import android.content.Context;
import android.media.MediaMetadata;
import android.media.MediaDescription;
import java.util.List;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import kotlin.Unit;

import static android.media.session.PlaybackState.*;
import static io.github.whitemoon319.yinli.HostTransport.Result.*;

/** Isolated app_process test. No notification query, audio focus, real player or active session. */
final class TransportSmoke {
    private final LinkedBlockingQueue<String> commands = new LinkedBlockingQueue<>();
    private static final long SEEK = ACTION_SEEK_TO | ACTION_PAUSE;
    private final Track song = new Track("fixture", "Display title", "Display artist", "", 90000L,
            "", null, 0, Collections.emptyList(), "", "Test title", "Test artist", ArtworkSource.SONG, "");

    // Deliberately different names and a non-ordinal reason exercise the discovered
    // members. No IPC, host class loader or service is used by the fixture.
    public enum Reason {
        PANEL(137);
        public final int code;
        Reason(int value) { code = value; }
    }
    public interface ProcessApi {
        Track now();
        int order();
        int total();
        int remaining();
        boolean write(int n);
        void clear();
        int invalid(int n);
        List<Track> list();
        int focus();
        long move(long ms, int reason);
    }
    public interface ClockApi {
        long elapsed();
        long length();
        float rate();
    }
    public static class Env {
        static ClockApi clock;
        static ProcessApi active;
        public static ProcessApi open() { return active; }
    }
    private long position;
    private int lengthReads;
    private Track live;
    private boolean failAfterDispatch;
    private List<Track> rows;
    private int order = 102, total = 7, left = -1;
    private boolean reject;

    private Playback player() {
        Targets found = new Targets();
        found.playEnvClass = Env.class.getName();
        found.playEnvMethod = "open";
        found.playApiClass = ProcessApi.class.getName();
        found.playSongMethod = "now";
        found.playModeMethod = "order";
        found.modeActionClass = "fixture";
        found.modeActionMethod = "toggle";
        found.repeatCountMethod = "total";
        found.repeatRemainingMethod = "remaining";
        found.repeatSetMethod = "write";
        found.repeatResetMethod = "clear";
        found.queueListMethod = "list";
        found.queueFocusMethod = "focus";
        found.playSeekMethod = "move";
        found.seekSourceClass = Reason.class.getName();
        found.seekSourceField = "PANEL";
        found.seekValueField = "code";
        found.serviceHolderClass = Env.class.getName();
        found.serviceHolderField = "clock";
        found.serviceApiClass = ClockApi.class.getName();
        found.serviceTimeMethod = "elapsed";
        found.serviceDurationMethod = "length";
        found.serviceSpeedMethod = "rate";
        position = 15000L;
        Env.clock = new ClockApi() {
            public long elapsed() { return position; }
            public long length() { lengthReads++; return 90000L; }
            public float rate() { return 1.25f; }
        };
        Yinli.discovered = found;
        live = song;
        Env.active = new ProcessApi() {
            public Track now() { return live; }
            public int order() { return order; }
            public int total() { return total; }
            public int remaining() { return left; }
            public boolean write(int n) {
                commands.add("limit="+n);
                if (reject) return false;
                total=n; left=n-1;
                if (failAfterDispatch) throw new IllegalStateException("after count");
                return true;
            }
            public int invalid(int n) { throw new AssertionError("wrong descriptor"); }
            public void clear() {
                commands.add("reset"); left=-1;
                if (failAfterDispatch) throw new IllegalStateException("after reset");
            }
            public List<Track> list() { return rows; }
            public int focus() { return 0; }
            public long move(long ms, int reason) {
                position = ms;
                commands.add("ipc="+ms+" reason="+reason);
                if (failAfterDispatch) throw new IllegalStateException("simulated failure after submission");
                return ms;
            }
        };
        return new Playback(TransportSmoke.class.getClassLoader());
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static PlaybackState state(int state, long actions) {
        return new PlaybackState.Builder().setActions(actions)
                .setState(state, 15000L, 1f, SystemClock.elapsedRealtime()).build();
    }

    private static MediaMetadata metadata(String artist, long duration) {
        return new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Test title")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, duration).build();
    }

    private void expect(String expected) throws InterruptedException {
        String actual = commands.poll(2000, TimeUnit.MILLISECONDS);
        check(expected.equals(actual), "Expected "+expected+", got "+actual);
    }

    private static MediaSession.QueueItem sessionItem(String title, long id) {
        return new MediaSession.QueueItem(new MediaDescription.Builder().setTitle(title)
                .setSubtitle("Test artist").build(),id);
    }

    private static Track track(String key, String title) {
        return new Track(key,title,"Test artist","",90000L,"",null,0,
                Collections.emptyList(),"",title,"Test artist",ArtworkSource.SONG, "");
    }

    private void limits(Playback player) throws Exception {
        var off=player.repeatState(song.getKey());
        check(off!=null && off.getTotal()==0 && off.getLeft()==-1,"stale total enables inactive reset");
        check(player.setRepeats(off,0,()->true)==STALE,"reset while off");
        for (int n : new int[]{-1,1,21}) check(player.setRepeats(off,n,()->true)==UNAVAILABLE,"invalid count");
        check(player.setRepeats(off,2,()->false)==STALE,"panel dismissed");
        order=104;
        check(player.setRepeats(off,2,()->true)==STALE,"changed order");
        order=102;
        live=new Track();
        check(player.setRepeats(off,2,()->true)==STALE,"changed current song");
        live=song;
        var t=Yinli.discovered;
        t.scanIncomplete=true;
        check(player.repeatState(song.getKey())==null && player.setRepeats(off,2,()->true)==UNAVAILABLE,"partial scan");
        t.scanIncomplete=false; t.repeatSetMethod="invalid";
        check(player.setRepeats(off,2,()->true)==UNAVAILABLE,"wrong setter return type");
        t.repeatSetMethod="write"; t.repeatResetMethod=null;
        check(player.setRepeats(off,2,()->true)==UNAVAILABLE,"missing reset");
        t.repeatResetMethod="clear";
        check(player.setRepeats(off,2,()->true)==SENT,"minimum");expect("limit=2");
        check(player.playMode("").getLimit()==2 && player.setRepeats(off,3,()->true)==STALE,"stale menu");
        var two=player.repeatState(song.getKey());
        left=0;
        check(player.setRepeats(two,0,()->true)==STALE,"song advanced during choice");
        var last=player.repeatState(song.getKey());
        check(last!=null && last.getLeft()==0 && player.setRepeats(last,0,()->true)==SENT,"last play reset");
        expect("reset");
        reject=true;
        check(player.setRepeats(off,3,()->true)==UNCERTAIN,"negative ack");expect("limit=3");reject=false;
        failAfterDispatch=true;
        check(player.setRepeats(off,20,()->true)==UNCERTAIN,"lost setter reply");expect("limit=20");
        var top=player.repeatState(song.getKey());
        check(top.getTotal()==20 && player.setRepeats(top,0,()->true)==UNCERTAIN,"lost reset reply");expect("reset");
        failAfterDispatch=false;
        order=0;check(player.repeatState(song.getKey())==null,"unknown order");order=102;
        left=21;check(player.repeatState(song.getKey())==null,"invalid remaining");left=-1;
        check(commands.isEmpty(),"duplicate count command");
        System.out.println("PASS finite repeats, last play reset, stale menu, invalid members and no duplicate writes");
    }

    private static PlaybackState custom(String... labels) {
        var state=new PlaybackState.Builder().setState(STATE_PAUSED,15000,1f);
        for (int i=0;i<labels.length;i++) {
            var extras=new android.os.Bundle();extras.putInt("source",84+i);
            state.addCustomAction(new PlaybackState.CustomAction.Builder("fixture."+i,labels[i],1).setExtras(extras).build());
        }
        return state.build();
    }
    private void extras(MediaSession session,HostTransport transport,Method bind) throws Exception {
        // Reproduce the paused restore: the session advertises an old action while QQ's
        // per-song interactor returns the current collection state every two seconds.
        var heart=new FavoriteState();
        session.setPlaybackState(custom("收藏"));
        transport.stop();transport.start();bind.invoke(transport,session.getController());
        var older=transport.sample(song);
        check(older!=null && !older.getPlaying() && Boolean.FALSE.equals(older.getLiked()),"paused fixture");
        for(int i=0;i<36;i++) {
            Boolean direct=i%4==0?Boolean.TRUE:null;
            check(Boolean.TRUE.equals(heart.resolve(song.getKey(),direct,older.getLiked())),"stale paused action cleared heart");
        }
        check(Boolean.TRUE.equals(heart.resolve(song.getKey(),null,null)),"transient read cleared heart");
        check(!FavoriteState.Companion.canToggle(false,true) && !FavoriteState.Companion.canToggle(true,false),"inverted stale heart");
        check(FavoriteState.Companion.canToggle(true,true) && FavoriteState.Companion.canToggle(false,false),"valid toggle rejected");
        System.out.println("PASS paused restore, 36 old notification samples, direct favorite preserved and stale toggle blocked");
        session.setPlaybackState(custom("已收藏","显示桌面歌词"));
        // Rebind synchronously. This fixture has no UI looper dispatching the callback.
        transport.stop();transport.start();bind.invoke(transport,session.getController());
        var newer=transport.sample(song);
        check(newer!=null && Boolean.TRUE.equals(newer.getLiked()),"session changed");
        check(Boolean.FALSE.equals(heart.resolve(song.getKey(),false,newer.getLiked())),"direct removal ignored");
        for(int i=0;i<12;i++) check(Boolean.FALSE.equals(heart.resolve(song.getKey(),null,true)),"stale red heart after removal");
        check(heart.resolve("next",null,null)==null,"previous song leaked");
        check(Boolean.TRUE.equals(heart.resolve("next",null,true)),"session fallback missing");
        check(Boolean.FALSE.equals(heart.resolve("next",null,false)),"fallback stopped updating");
        heart.reset();check(heart.resolve(song.getKey(),null,null)==null,"reopen leaked prior state");
        check(Boolean.TRUE.equals(heart.resolve(song.getKey(),true,false)),"paused reopen");
        check(heart.resolve("",true,true)==null,"empty track accepted a stale value");
        check(commands.poll(120,TimeUnit.MILLISECONDS)==null,"reading a heart sent a command");
        System.out.println("PASS real removal beats stale heart, fallback, song switch, reopen and no write from reads");
        check("显示桌面歌词".equals(transport.desktopLyrics(song)),"desktop action lookup");
        check(transport.send("显示桌面歌词",song,null,null)==SENT,"display lyrics");expect("fixture.1=85");
        check(transport.send("收藏",song,null,true)==SENT,"favorite");expect("fixture.0=84");
        session.setPlaybackState(custom("隐藏桌面歌词"));
        check(transport.send("显示桌面歌词",song,null,null)==STALE,"direction changed");
        check(transport.send("隐藏桌面歌词",song,null,null)==SENT,"hide lyrics");expect("fixture.0=84");
        session.setPlaybackState(custom("显示桌面歌词","关闭桌面歌词","收藏","已收藏"));
        check(transport.send("关闭桌面歌词",song,null,null)==UNAVAILABLE &&
                transport.send("收藏",song,null,false)==UNAVAILABLE,"ambiguous custom actions");
        session.setPlaybackState(custom("未知歌词功能"));
        check(transport.send("显示桌面歌词",song,null,null)==UNAVAILABLE,"unrecognized action");
        check(commands.poll(150,TimeUnit.MILLISECONDS)==null,"extra custom command");
        System.out.println("PASS desktop lyrics and favorite action tokens, extras, changed label and ambiguity");
    }

    private void queue(MediaSession session, HostTransport transport, Playback player) throws Exception {
        // Bind the metadata adapter only to the fake Track class for this test.
        var title = Songs.class.getDeclaredField("mTitle");
        var artist = Songs.class.getDeclaredField("mArtist");
        title.setAccessible(true); artist.setAccessible(true);
        Object beforeTitle=title.get(null), beforeArtist=artist.get(null);
        try {
            title.set(null,Track.class.getMethod("getHostTitle"));
            artist.set(null,Track.class.getMethod("getHostArtist"));
            Track next=track("next","Second"), target=track("far","Third");
            rows=List.of(song,next,target);
            List<Playback.Item> items=player.queue(song.getKey());
            check(items.size()==3 && items.get(2).getOffset()==2, "IPC queue fixture");
            var far=items.get(2);
            check(player.select(transport,song,far)==UNAVAILABLE,"must not chain next commands");
            order=104;
            check(player.select(transport,song,items.get(1))==UNAVAILABLE,"shuffle fallback");
            order=102;
            check(player.select(transport,song,items.get(1))==SENT,"linear step");
            expect("next");
            session.setQueue(List.of(sessionItem("Test title",610),sessionItem("Second",215),sessionItem("Third",9527)));
            session.setPlaybackState(new PlaybackState.Builder().setActiveQueueItemId(610).setState(STATE_PAUSED,15000,1)
                    .setActions(ACTION_SKIP_TO_QUEUE_ITEM | ACTION_SKIP_TO_NEXT).build());
            check(player.select(transport,song,far)==SENT,"exact queue action");
            expect("target=9527");
            rows=List.of(song,target,next);
            check(player.select(transport,song,far)==STALE,"IPC queue reordered");
            rows=List.of(song,next,target);
            session.setQueue(List.of(sessionItem("Test title",610),sessionItem("Third",215),sessionItem("Third",9527)));
            check(player.select(transport,song,far)==STALE,"duplicate target metadata");
            session.setQueue(List.of(sessionItem("Test title",610),sessionItem("Second",215),sessionItem("Other",9527)));
            check(player.select(transport,song,far)==STALE,"session queue reordered");
            session.setPlaybackState(new PlaybackState.Builder().setActiveQueueItemId(99).setState(STATE_PAUSED,15000,1)
                    .setActions(ACTION_SKIP_TO_QUEUE_ITEM).build());
            check(player.select(transport,song,far)==STALE,"missing active queue item");
            check(commands.poll(180,TimeUnit.MILLISECONDS)==null,"unexpected queue command");
            System.out.println("PASS inactive queue fixture, non-index session ID, linear step, shuffle, duplicate and reordered targets");
        } finally {
            title.set(null,beforeTitle); artist.set(null,beforeArtist);
        }
    }

    static void run(Context context) throws Exception {
        // app_process can start without the media service registration performed by zygote.
        try {
            Class<?> manager = Class.forName("android.media.MediaServiceManager");
            Class.forName("android.media.MediaFrameworkPlatformInitializer")
                    .getMethod("setMediaServiceManager", manager).invoke(null, manager.getConstructor().newInstance());
        } catch (ReflectiveOperationException ignored) { }
        new TransportSmoke().test(context);
    }

    private void test(Context context) throws Exception {
        MediaSession session = new MediaSession(context, "YinliIsolatedTransportTest");
        HandlerThread events = new HandlerThread("YinliTransportTestCallbacks");
        events.start();
        HostTransport transport = new HostTransport(context, changed -> Unit.INSTANCE);
        try {
            session.setCallback(new MediaSession.Callback() {
                @Override public void onCustomAction(String id, android.os.Bundle extras) {
                    commands.add(id+"="+(extras==null ? -1 : extras.getInt("source")));
                }
                @Override public void onSeekTo(long value) { commands.add("seek="+value); }
                @Override public void onPause() { commands.add("pause"); }
                @Override public void onPlay() { commands.add("play"); }
                @Override public void onSkipToQueueItem(long id) { commands.add("target="+id); }
                @Override public void onSkipToNext() { commands.add("next"); }
            }, new Handler(events.getLooper()));
            session.setMetadata(metadata("Test artist",90000L));
            session.setPlaybackState(state(STATE_PAUSED, SEEK));
            Yinli.INSTANCE.current = song;
            transport.start();
            // Bind only our own inactive fixture. Leave the production discovery filter intact.
            Method bind = HostTransport.class.getDeclaredMethod("bind", MediaController.class);
            bind.setAccessible(true);
            bind.invoke(transport, session.getController());
            HostTransport.Reading reading = transport.sample(song);
            check(reading != null && !reading.getPlaying() && reading.getMs()==15000L, "paused clock");
            Playback paused = player();
            check(transport.send("定位",song,25000L,null)==NEED_NATIVE_SEEK, "missing IPC seek");
            check(transport.send("定位",song,25000L,null,paused)==SENT, "paused seek");
            expect("ipc=25000 reason=137");
            // A paused IPC seek can update the service without publishing a new session position.
            check(session.getController().getPlaybackState().getState()==STATE_PAUSED &&
                    transport.sample(song).getMs()==15000L, "unexpected media session change");
            var clock = paused.position(true);
            check(clock!=null && clock.getFirst()==25000L && clock.getSecond()==90000L &&
                    paused.speed()==1.25f, "discovered service clock after paused seek");
            ClockApi saved = Env.clock;
            Env.clock = null;
            check(paused.position(false)==null, "disconnected clock returned stale reading");
            Env.clock = saved;
            check(transport.send("定位",song,15000L,null,paused)==SENT, "restore using paused IPC");
            expect("ipc=15000 reason=137");
            clock = paused.position(false);
            check(clock!=null && clock.getFirst()==15000L && clock.getSecond()==0L &&
                    lengthReads==1, "reconnected service, restore and duration reuse");
            live = new Track();
            check(transport.send("定位",song,20000L,null,paused)==STALE, "host track changed");
            live = song;
            failAfterDispatch = true;
            check(transport.send("定位",song,27000L,null,paused)==UNCERTAIN, "failed IPC must not retry");
            expect("ipc=27000 reason=137");
            check(paused.position(false).getFirst()==27000L, "IPC may arrive before an exception");
            failAfterDispatch = false;
            check(paused.seekWhilePaused(song,27000L,()->false)==STALE, "session detached before IPC");
            check(transport.send("定位",song,91000L,null,paused)==NEED_NATIVE_SEEK,"invalid seek");
            check(transport.send("定位",song,25000L,null,(track,ms,valid)->{
                session.setPlaybackState(state(STATE_PLAYING, SEEK));
                return valid.invoke() ? SENT : STALE;
            })==STALE,"resumed before IPC");
            session.setPlaybackState(state(STATE_PLAYING, SEEK));
            check(transport.send("定位",song,35000L,null,paused)==SENT, "playing seek");
            expect("seek=35000");
            session.setPlaybackState(state(STATE_PAUSED,ACTION_SEEK_TO));
            check(transport.send("定位",song,5000L,null,paused)==SENT, "paused IPC does not need pause action");
            expect("ipc=5000 reason=137");
            session.setPlaybackState(state(STATE_PAUSED,ACTION_PAUSE));
            check(transport.send("定位",song,5000L,null,paused)==NEED_NATIVE_SEEK,"missing seek action");
            session.setPlaybackState(state(STATE_BUFFERING,SEEK));
            check(transport.send("定位",song,5000L,null,paused)==NEED_NATIVE_SEEK, "buffering seek");
            check(transport.send("下一首",song,null,null)==UNAVAILABLE, "missing next action");
            session.setPlaybackState(state(STATE_PAUSED,ACTION_SKIP_TO_NEXT | ACTION_PLAY));
            session.setMetadata(metadata("Different artist",90000L));
            check(transport.send("下一首",song,null,null)==STALE, "same title but another artist");
            session.setMetadata(metadata("Test artist",105000L));
            check(transport.send("下一首",song,null,null)==STALE, "duration mismatch");
            session.setMetadata(metadata("Test artist",90000L));
            Yinli.INSTANCE.current = new Track();
            check(transport.send("下一首",song,null,null)==STALE, "track changed");
            Yinli.INSTANCE.current = song;
            check(transport.send("播放",song,null,null)==SENT, "play");
            expect("play");
            check(transport.send("下一首",song,null,null)==SENT, "next");
            expect("next");
            limits(paused);
            queue(session,transport,paused);
            extras(session,transport,bind);
            transport.stop();
            check(transport.sample(song)==null && transport.send("下一首",song,null,null)==UNAVAILABLE, "detached");
            check(commands.poll(200,TimeUnit.MILLISECONDS)==null, "unexpected extra command");
            check(!session.isActive(), "test session became active");
            System.out.println("PASS silent session, paused IPC and restore with stale session clock, service reconnect, playing seek, local rename, stale track, capabilities and detach");
        } finally {
            transport.stop();
            Env.active = null;
            Env.clock = null;
            Yinli.discovered = null;
            session.release();
            events.quitSafely();
            events.join(2000);
            Yinli.INSTANCE.current = new Track();
        }
    }
}
