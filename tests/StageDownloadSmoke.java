package io.github.whitemoon319.yinli;

import java.io.*;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.*;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;

/** Run last in the disposable test VM. Every URL uses an in-memory response. */
final class StageDownloadSmoke extends URLStreamHandler {
    private final File pack;
    private final Method download;
    private String location;
    private int status, opens, closes, reads;
    private long announced;
    private boolean partial;

    private StageDownloadSmoke(File pack) throws Exception {
        this.pack=pack;
        download=StagePack.class.getDeclaredMethod("download", StageArchive.class);
        download.setAccessible(true);
    }

    private static void check(boolean ok,String label) {
        if (!ok) throw new AssertionError(label);
    }

    @Override protected URLConnection openConnection(URL url) {
        opens++;
        check("https".equals(url.getProtocol()) && url.getUserInfo()==null && url.getPort()==-1,
                "unexpected connection");
        boolean origin="github.com".equals(url.getHost());
        check(origin || "release-assets.githubusercontent.com".equals(url.getHost()),"unexpected host");
        if (origin) check(url.getPath().endsWith("/"+FoliaPackSpec.NAME) && url.getQuery()==null,"unexpected URL");
        return new HttpsURLConnection(url) {
            @Override public void connect() { }
            @Override public void disconnect() { closes++; }
            @Override public boolean usingProxy() { return false; }
            @Override public String getCipherSuite() { return "test"; }
            @Override public Certificate[] getLocalCertificates() { return null; }
            @Override public Certificate[] getServerCertificates() { return null; }
            @Override public int getResponseCode() {
                check(!getInstanceFollowRedirects() && !getUseCaches(),"automatic redirects or caching");
                check(getConnectTimeout()>0 && getReadTimeout()>0,"unbounded timeout");
                check("identity".equals(getRequestProperty("Accept-Encoding")),"compressed response");
                return origin ? 302 : status;
            }
            @Override public String getHeaderField(String name) {
                return "Location".equals(name) ? location : null;
            }
            @Override public long getContentLengthLong() { return announced; }
            @Override public InputStream getInputStream() throws IOException {
                reads++;
                return partial ? new ByteArrayInputStream(new byte[43]) : new FileInputStream(pack);
            }
        };
    }

    private void request(StageArchive archive, String target, int code, long size, boolean truncate,
                         int expectedOpens, int expectedReads, boolean success) throws Exception {
        location=target; status=code; announced=size; partial=truncate; opens=closes=reads=0;
        try {
            download.invoke(StagePack.INSTANCE,archive);
            check(success,"unexpected acceptance");
        } catch (InvocationTargetException e) {
            Throwable error=e.getCause();
            if (success || !(error instanceof IOException || error instanceof IllegalArgumentException)) throw e;
        }
        check(opens==expectedOpens && closes==opens && reads==expectedReads,"response accounting");
        try (InputStream in=archive.open("index.html")) {
            check(in!=null && in.read()>=0,"previous valid cache lost");
        }
    }

    private static void local(File dir,File pack) throws Exception {
        File input=new File(dir,"import-input"),cache=new File(dir,"imported");
        check(input.mkdir(),"create import source");
        File source=new File(input,FoliaPackSpec.NAME);
        try (StageArchive archive=new StageArchive(cache)) {
            java.nio.file.Files.copy(pack.toPath(),new File(input,"other.zip").toPath());
            try { archive.importLocal(input);throw new AssertionError("unrelated file imported"); }
            catch (Exception expected) { check(expected instanceof FileNotFoundException,"missing package"); }
            java.nio.file.Files.copy(pack.toPath(),source.toPath());
            archive.importLocal(input);
            check(archive.prepare() && source.length()==pack.length(),"valid local import or original lost");
            try (RandomAccessFile file=new RandomAccessFile(source,"rw")) {
                file.seek(50);int value=file.read();file.seek(50);file.write(value^1);
            }
            try { archive.importLocal(input);throw new AssertionError("tampered import"); }
            catch (IllegalArgumentException expected) { }
            try (InputStream in=archive.open("index.html")) {
                check(in!=null && in.read()>=0,"import failed to preserve cache");
            }
            check(cache.list().length==1,"partial import left behind");
            archive.delete();
            check(!archive.prepare() && source.exists(),"delete touched input");
        }
        System.out.println("PASS offline stage import, fixed filename, retained original and rollback after corruption");
    }

    static void run(File dir,File pack) throws Exception {
        local(dir,pack);
        StageDownloadSmoke test=new StageDownloadSmoke(pack);
        // The handler never delegates to a real connection, even on an invalid redirect.
        URL.setURLStreamHandlerFactory(protocol -> protocol.equals("https") || protocol.equals("http") ? test : null);
        String good="https://release-assets.githubusercontent.com/stage";
        File cache=new File(dir,"transfer");
        try (StageArchive archive=new StageArchive(cache)) {
            test.request(archive,good,200,pack.length(),false,2,1,true);
            for (String blocked:new String[]{"https://other.invalid/file", "http://github.com/file",
                    "https://release-assets.githubusercontent.com:8443/file", "https://user@github.com/file"}) {
                test.request(archive,blocked,200,pack.length(),false,1,0,false);
            }
            test.request(archive,"/"+FoliaPackSpec.NAME,200,pack.length(),false,5,0,false);
            test.request(archive,good,404,pack.length(),false,2,0,false);
            test.request(archive,good,200,pack.length()+1,false,2,0,false);
            test.request(archive,good,200,-1L,true,2,1,false);
            test.request(archive,good,200,-1L,false,2,1,true);
            check(cache.list().length==1,"partial download left behind");
            archive.delete();
        }
        System.out.println("PASS simulated HTTPS redirect, disallowed destinations, 404, size limits, interrupted download and retry");
    }
}
