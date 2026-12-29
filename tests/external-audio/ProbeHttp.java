import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.*;
// Loopback-only, immutable silence, no proxy or remote fetch. One unguessable path per run.
final class ProbeHttp implements AutoCloseable {
    final ServerSocket server;
    final String route;
    final File file;
    final AtomicLong sent = new AtomicLong(), rangeMax = new AtomicLong();
    volatile boolean stopped;
    volatile int requests;
    final boolean fail;
    final java.util.concurrent.ExecutorService clients = java.util.concurrent.Executors.newFixedThreadPool(2);
    ProbeHttp(File f) throws IOException {
        this(f, false);
    }
    ProbeHttp(File f, boolean fail) throws IOException {
        file = f;
        this.fail = fail;
        route = "/" + java.util.UUID.randomUUID() + "/" + file.getName();
        server = new ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"));
        Thread loop = new Thread(() -> {
            while (!stopped) {
                try {
                    Socket client = server.accept();
                    clients.submit(() -> serve(client));
                } catch (IOException ex) {
                    if (!stopped) Probe.log(ex);
                }
            }
        });
        loop.setDaemon(true);
        loop.start();
    }

    String uri() {
        return "http://127.0.0.1:" + server.getLocalPort() + route;
    }

    void serve(Socket client) {
        try (Socket s = client; RandomAccessFile in = new RandomAccessFile(file, "r")) {
            s.setSoTimeout(2000);
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
            String request = r.readLine();
            if (request == null || request.length() > 200) return;
            boolean head = request.startsWith("HEAD ");
            if (!request.startsWith((head ? "HEAD " : "GET ") + route + " HTTP/")) return;
            long start = 0, end = file.length() - 1;
            boolean partial = false;
            String line;
            for (int i = 0; i < 50 && (line = r.readLine()) != null && !line.isEmpty(); i++) {
                Matcher m = Pattern.compile("(?i)Range: *bytes=(\\d+)-(\\d*)").matcher(line);
                if (m.matches()) {
                    partial = true;
                    start = Long.parseLong(m.group(1));
                    if (!m.group(2).isEmpty()) end = Math.min(end, Long.parseLong(m.group(2)));
                }
            }
            if (fail) {
                s.getOutputStream().write("HTTP/1.1 503 Service Unavailable\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                return;
            }
            if (start > end) return;
            long count = end - start + 1;
            requests++;
            rangeMax.accumulateAndGet(start, Math::max);
            Probe.log("range " + (head ? "HEAD" : "GET") + " " + start + ".." + end);
            String h = "HTTP/1.1 " + (partial ? "206 Partial Content" : "200 OK") + "\r\nContent-Type: audio/" +
                       (file.getName().endsWith("mp3") ? "mpeg" : "flac") + "\r\nContent-Length: " + count +
                       "\r\nAccept-Ranges: bytes\r\n" + (partial ? "Content-Range: bytes " + start + "-" + end + "/" + file.length() +
                               "\r\n" : "") + "Connection: close\r\n\r\n";
            OutputStream out = s.getOutputStream();
            out.write(h.getBytes(StandardCharsets.US_ASCII));
            if (head) return;
            in.seek(start);
            byte[] b = new byte[4096];
            while (count > 0 && !stopped) {
                int n = in.read(b, 0, (int)Math.min(b.length, count));
                if (n < 0) break;
                out.write(b, 0, n);
                count -= n;
                sent.addAndGet(n);
                Thread.sleep(40);
            }
        } catch (Exception ignored) {}
    }

    public void close() throws IOException {
        stopped = true;
        server.close();
        clients.shutdownNow();
        Probe.log("loopback requests=" + requests + " bytes=" + sent.get() + " size=" + file.length());
    }
}
