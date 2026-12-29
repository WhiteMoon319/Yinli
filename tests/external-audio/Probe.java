import android.os.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.security.MessageDigest;
import dalvik.system.PathClassLoader;
/** Isolated Android experiment, restricted to the installed 21.0.7.8 binary by device.sh.
 * No host Application, user data, real queue or Binder connection is used. */
public final class Probe {
    static ClassLoader loader;
    static File base;
    static String libs;
    static final String MP = "com.tencent.qqmusic.mediaplayer.", PP = "com.tencent.qqmusicplayerprocess.";
    static Class<?> cls(String name) throws Exception {
        return Class.forName(name, true, loader);
    }

    static void require(boolean v, String what) {
        if (!v) throw new AssertionError(what);
    }

    static void log(Object o) {
        System.out.println(o);
        System.out.flush();
    }

    static Object call(Object o, String name, Object... a) throws Exception {
        Class<?> c = o instanceof Class ? (Class<?>)o : o.getClass();
        Class<?>[] types = new Class<?>[a.length / 2];
        Object[] vals = new Object[types.length];
        for (int i = 0; i < types.length; i++) {
            types[i] = (Class<?>)a[i * 2];
            vals[i] = a[2 * i + 1];
        }
        Method m = c.getMethod(name, types);
        m.setAccessible(true);
        return m.invoke(o instanceof Class ? null : o, vals);
    }

    static void configure() throws Exception {
        Class<?> conf = cls(MP + "AudioPlayerConfigure"), type = cls(MP + "ISoLibraryLoader");
        Object orig = call(conf, "getSoLibraryLoader");
        Object local = Proxy.newProxyInstance(loader, new Class<?>[] {type}, (proxy, method, a) -> {
            String lib = (String)a[0];
            if (method.getName().equals("findLibPath")) {
                String f = lib.startsWith("lib") ? lib : "lib" + lib;
                String file = libs + "/" + f + (f.endsWith(".so") ? "" : ".so");
                log("find " + f);
                return file;
            }
            if (method.getName().equals("load")) {
                try {
                    return call(orig, "load", String.class, lib);
                } catch (Throwable t) {
                    t.printStackTrace();
                    return false;
                }
            }
            return null;
        });
        call(conf, "setSoLibraryLoader", type, local);
    }
    // Queue fixture only. Real host process services and plug-ins are unavailable here.
    static Object env(Class<?> type) {
        return Proxy.newProxyInstance(loader, new Class<?>[] {type}, (o, m, a) -> {
            Class<?> r = m.getReturnType();
            String n = m.getName();
            if (n.equals("toString")) return "ProbeContext";
            if (n.equals("hashCode")) return System.identityHashCode(o);
            if (n.equals("equals")) return o == a[0];
            if (r.isArray()) return java.lang.reflect.Array.newInstance(r.getComponentType(), 0);
            if (r == String.class) return "";
            if (r == boolean.class) return false;
            if (r == int.class) return 0;
            if (r == long.class) return 0L;
            if (r.isInterface() && r.getName().startsWith("com.tencent.qqmusic.componentframework.")) return env(r);
            log("unavailable environment method " + type.getSimpleName() + "." + n);
            return null;
        });
    }

    static void initModel() throws Exception {
        Class<?> holder = cls(PP + "songinfo.c"),
                 dep = cls("com.tencent.qqmusic.componentframework.DependenceInterface");
        for (Field f : holder.getDeclaredFields()) {
            if (f.getType() == holder && Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                call(f.get(null), "b", dep, env(dep));
            }
        }
    }

    static Object model(int id, String path) throws Exception {
        Object s = cls(PP + "songinfo.SongInfo").getConstructor(long.class, int.class).newInstance((long)id, 0);
        call(s, "f9", String.class, "Probe " + id);
        call(s, "O9", String.class, "Audio lab");
        // Synthetic album in the isolated fixture. Zero IDs hide y1() on this host version.
        if (id != 85001) call(s, "y7", long.class, 7654321L);
        call(s, "w7", String.class, "Synthetic");
        call(call(s, "H2"), "k", String.class, "Synthetic");
        call(call(s, "H2"), "l", String.class, "Audio lab");
        call(s, "Y7", long.class, 10000L);
        call(s, "h8", String.class, path);
        return s;
    }

    static void verify(Object song, int id, String path) throws Exception {
        String[] methods = {"I2", "m2", "s3", "h4", "y1", "b2"};
        Object[] want = {(long)id, path, "Probe " + id, "Audio lab", "Synthetic", 10000L};
        for (int i = 0; i < methods.length; i++) {
            Object value = call(song, methods[i]);
            if (i == 4 && id == 85001 && !want[i].equals(value)) {
                log("album fallback=" + call(call(song, "H2"), "d") + " getter=" + value);
                value = call(call(song, "H2"), "d");
            }
            require(want[i].equals(value), methods[i] + " expected=" + want[i] + " actual=" + value);
        }
        log("verified local SongInfo " + id + " metadata, path and duration");
    }

    static void queue(String op) throws Exception {
        initModel();
        String[] paths = {base + "/silent.wav", base + "/silent.mp3", base + "/silent.flac"};
        File exchange = new File(base, "data/queue.bin");
        Parcel p = Parcel.obtain();
        if (op.equals("write")) {
            Object q = cls(PP + "audio.playlist.MusicPlayList").getConstructor(int.class, long.class).newInstance(13, 0L);
            List<Object> list = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                Object s = model(85001 + i, paths[i]);
                verify(s, 85001 + i, paths[i]);
                list.add(s);
            }
            call(q, "P1", List.class, list);
            p.writeParcelable((Parcelable)q, 0);
            require(!p.hasFileDescriptors(), "unexpected descriptor");
            byte[] bytes = p.marshall();
            try (FileOutputStream out = new FileOutputStream(exchange)) {
                out.write(bytes);
            }
            log("wrote " + bytes.length);
        } else {
            byte[] bytes = java.nio.file.Files.readAllBytes(exchange.toPath());
            p.unmarshall(bytes, 0, bytes.length);
            p.setDataPosition(0);
            Object q = p.readParcelable(loader);
            List<?> songs = (List<?>) call(q, "H");
            require(songs.size() == 3, "queue count=" + songs.size());
            for (int i = 0; i < 3; i++) verify(songs.get(i), 85001 + i, paths[i]);
            if (op.equals("chain")) {
                for (int i : new int[] {1, 2, 1}) {
                    log("select " + i);
                    play(new File((String) call(songs.get(i), "m2")));
                }
            }
            if (op.equals("fallback")) testFallback(songs.get(1));
        }
        p.recycle();
    }
    // The temporary file must be an independently permitted local copy of this exact recording.
    enum Outcome { TRANSPORT_FAILED, PREVIEW_ONLY, ACCESS_DENIED, LOGIN_REQUIRED, UNKNOWN }

    static boolean eligible(Outcome reason, long expectedId, Object entry, File approved) throws Exception {
        if (reason != Outcome.TRANSPORT_FAILED || (long) call(entry, "I2") != expectedId) return false;
        File local = new File((String) call(entry, "m2"));
        return approved != null && approved.isFile() && approved.length() > 0 &&
               local.getCanonicalFile().equals(approved.getCanonicalFile()) && local.canRead();
    }

    static void testFallback(Object entry) throws Exception {
        File local = new File(base, "silent.mp3");
        for (Outcome o : Outcome.values()) {
            if (o != Outcome.TRANSPORT_FAILED) require(!eligible(o, 85002, entry, local), "unexpected fallback for " + o);
        }
        require(!eligible(Outcome.TRANSPORT_FAILED, 85003, entry, local), "wrong identity");
        require(!eligible(Outcome.TRANSPORT_FAILED, 85002, entry, new File(base, "silent.flac")), "wrong asset");
        require(!eligible(Outcome.TRANSPORT_FAILED, 85002, entry, null), "no local asset");
        // Deterministic network failure from the test's own loopback endpoint, before any audio starts.
        try (ProbeHttp server = new ProbeHttp(local, true)) {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection)new java.net.URL(server.uri()).openConnection(java.net.Proxy.NO_PROXY);
            c.setConnectTimeout(1500);
            c.setReadTimeout(1500);
            try {
                int code = c.getResponseCode();
                require(code == 503, "expected fixture outage");
                log("origin HTTP " + code + " before prepare");
            } finally {
                c.disconnect();
            }
        }
        require(eligible(Outcome.TRANSPORT_FAILED, 85002, entry, local), "missing approved local fallback");
        log("fallback validated queue id=85002");
        play(new File((String) call(entry, "m2")));
    }

    // File-backed range reads for testing the factory interface without remote media.
    static final class Ranges implements InvocationHandler {
        final RandomAccessFile file;
        final Object type;
        long total, furthest;
        int reads;
        volatile boolean closed;
        Ranges(File f) throws Exception {
            file = new RandomAccessFile(f, "r");
            type = call(cls(MP + "upstream.l").getConstructor(String.class).newInstance(f.getPath()), "getAudioType");
            log("inferred=" + type);
        }
        public synchronized Object invoke(Object proxy, Method m, Object[] a) throws Exception {
            switch (m.getName()) {
            case "getAudioType":
                return type;
            case "open":
                return null;
            case "getSize":
                return file.length();
            case "close":
                file.close();
                closed = true;
                return null;
            case "toString":
                return "YinliByteSource";
            case "hashCode":
                return System.identityHashCode(proxy);
            case "equals":
                return proxy == a[0];
            case "createDataSource":
                return make("IDataSource");
            case "createNativeDataSource":
                return null;
            case "readAt":
                long pos = (long)a[0];
                byte[] b = (byte[])a[1];
                int offset = (int)a[2], wanted = (int)a[3];
                file.seek(pos);
                int got = file.read(b, offset, wanted);
                reads++;
                if (got > 0) {
                    total += got;
                    furthest = Math.max(furthest, pos + got);
                }
                return got;
            default:
                throw new UnsupportedOperationException(m.toString());
            }
        }
        Object make(String name) throws Exception {
            return Proxy.newProxyInstance(loader, new Class<?>[] {cls(MP + "upstream." + name)}, this);
        }
        void stats() {
            log("reads=" + reads + " total=" + total + " end=" + furthest + " closed=" + closed);
        }
    }

    static String task;
    static void decode(File file) throws Exception {
        configure();
        Object o = cls(MP + "codec.NativeDecoder").getConstructor().newInstance();
        for (Object lib : (List<?>) call(o, "getNativeLibs")) {
            log("loading " + lib);
            require(Boolean.TRUE.equals(call(lib, "load")), "load failure");
        }
        Ranges r = task.startsWith("bytes.") ? new Ranges(file) : null;
        log("init=" + (r == null ? call(o, "init", String.class, file.getPath(), boolean.class, false) : call(o, "init",
                       cls(MP + "upstream.IDataSource"), r.make("IDataSource"))));
        try {
            long duration = ((Number) call(o, "getDuration")).longValue();
            log("duration=" + duration + " min=" + call(o, "getMinBufferSize"));
            require(Math.abs(duration - 18000) < 160, "duration");
            byte[] b = new byte[65536];
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            int count = 0;
            for (int k = 0; k < 2000; k++) {
                int n = (int) call(o, "decodeData", int.class, b.length, byte[].class, b);
                if (n <= 0) {
                    log("end=" + n);
                    break;
                }
                digest.update(b, 0, n);
                count += n;
            }
            String h = String.format("%064x", new java.math.BigInteger(1, digest.digest()));
            log("decoded=" + count + " hash=" + h);
            require(count > 3000000, "short decode");
            if (file.getName().endsWith("flac")) require(
                    h.equals("bee5c566f686aedb5aa285cb9e4a137b7b5127de8b63481cf3b384822e4042e9"), "FLAC PCM mismatch");
        } finally {
            call(o, "release");
            if (r != null) { r.stats(); require(r.closed, "decode stream still open"); }
        }
    }

    static void play(File file) throws Exception {
        boolean far = file.getName().equals("silent-long.mp3");
        int target = far ? 150000 : 5700;
        require((file.getName().startsWith("silent.") || far) &&
                file.getCanonicalFile().getParentFile().equals(base), "only silence allowed");
        configure();
        Object p = cls(MP + "CommonPlayer").getConstructor().newInstance();
        Class<?> cb = cls(MP + "PlayerListenerCallback");
        java.util.concurrent.atomic.AtomicInteger seekAck = new java.util.concurrent.atomic.AtomicInteger(-1);
        java.util.concurrent.atomic.AtomicBoolean error = new java.util.concurrent.atomic.AtomicBoolean();
        Object listener = Proxy.newProxyInstance(loader, new Class<?>[]{cb}, (proxy, method, args) -> {
            String n = method.getName();
            if (n.equals("hashCode")) return System.identityHashCode(proxy);
            if (n.equals("equals")) return proxy == args[0];
            if (n.equals("toString")) return "probe";
            if (n.equals("onSeekComplete")) seekAck.set((int)args[1]);
            if (n.equals("onError")) error.set(true);
            log("event " + n + " " + Arrays.toString(Arrays.copyOfRange(args, 1, args.length)));
            return null;
        });
        call(p, "setPlayerListenerCallback", cb, listener);
        Ranges r = task.startsWith("feed.") ? new Ranges(file) : null;
        try (ProbeHttp server = task.startsWith("http.") ? new ProbeHttp(file) : null) {
            if (server != null) {
                call(p, "setOnlinePlayCacheDir", String.class, base + "/data");
                call(p, "setDataSource", android.content.Context.class, null, android.net.Uri.class,
                     android.net.Uri.parse(server.uri()));
            } else if (r == null) call(p, "setDataSource", String.class, file.getPath());
            else call(p, "setDataSource", cls(MP + "upstream.IDataSourceFactory"), r.make("IDataSourceFactory"));
            call(p, "prepare");
            for (int i = 0; i < 60; i++) {
                int v = (int) call(p, "getPlayerState");
                if (v == 3 || v == 9) break;
                Thread.sleep(100);
            }
            log("state=" + call(p, "getPlayerState") + " duration=" + call(p, "getDuration"));
            require((int) call(p, "getPlayerState") == 3, "prepare");
            require(Math.abs((int) call(p, "getDuration") - (far ? 180000 : 10000)) < 180, "duration");
            if (server != null) {
                log("prepared bytes=" + server.sent.get());
                require(server.sent.get() > 0, "no reads");
            }
            call(p, "setVolume", float.class, 0f, float.class, 0f);
            call(p, "start");
            Thread.sleep(1200);
            long a = (long) call(p, "getCurrentPosition");
            call(p, task.startsWith("slow.") ? "pause" : "pauseRealTime");
            for (int k = 0; k < 7; k++) {
                Thread.sleep(200);
                log("pause sample=" + call(p, "getCurrentPosition"));
            }
            long b = (long) call(p, "getCurrentPosition");
            Thread.sleep(400);
            long c = (long) call(p, "getCurrentPosition");
            log("clock=" + a + "," + b + "," + c);
            require(a > 100 && Math.abs(c - b) < 70 && (int) call(p, "getPlayerState") == 5, "pause");
            if (far && server != null) log("before seek bytes=" + server.sent.get());
            call(p, "seekTo", int.class, target);
            Thread.sleep(450);
            long d = (long) call(p, "getCurrentPosition");
            require((int) call(p, "getPlayerState") == 5, "seek resumed while paused");
            call(p, "start");
            Thread.sleep(far ? 1440 : 950);
            long e = (long) call(p, "getCurrentPosition");
            log("seek=" + d + " resume=" + e);
            require(e > target + 120 && e < target + 2500, "resume");
            require(seekAck.get() == target && !error.get(), "seek confirmation or player error");
            if (far && server != null) {
                require(server.sent.get() < file.length(), "downloaded entire file");
                require(server.rangeMax.get() > 1500000, "no remote seek");
            }
            if (far && r != null) require(r.total < file.length() && r.furthest > 1500000, "no range jump");
            call(p, "stop");
        } finally {
            call(p, "release");
            if (r != null) {
                for (int k = 0; k < 20 && !r.closed; k++) Thread.sleep(40);
                r.stats();
                require(r.closed, "source not released");
            }
        }
    }

    public static void main(String[] args) throws Exception {
        require(android.os.Process.myUid() == 2000, "shell only");
        base = new File(args[2]);
        libs = args[1];
        task = args[3];
        Looper.prepareMainLooper();
        loader = new PathClassLoader(args[0], libs, Probe.class.getClassLoader());
        log("pid=" + android.os.Process.myPid() + " uid=" + android.os.Process.myUid());
        new Thread(() -> {
            try {
                Thread.currentThread().setContextClassLoader(loader);
                String ext = task.substring(task.lastIndexOf('.') + 1);
                if (task.startsWith("decode.") || task.startsWith("bytes.")) {
                    decode(new File(base, "marker." + ext));
                } else if (task.startsWith("play.") || task.startsWith("feed.") ||
                           task.startsWith("slow.") || task.startsWith("http.")) {
                    play(new File(base, task.contains(".long.") ? "silent-long.mp3" : "silent." + ext));
                } else {
                    queue(task);
                }
                log("PASS " + task);
                System.exit(0);
            } catch (Throwable t) {
                t.printStackTrace(System.out);
                System.exit(1);
            }
        }, "test").start();
        Looper.loop();
    }
}
