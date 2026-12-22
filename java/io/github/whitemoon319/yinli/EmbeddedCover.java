package io.github.whitemoon319.yinli;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

/**
 * 从本地音频文件读取内嵌封面：
 *  - FLAC: PICTURE 元数据块（type 6）
 *  - MP3: ID3v2 APIC
 *  - MP4/M4A: covr atom
 *  - 同目录同名/cover/folder 等图片文件（兜底）
 */
final class EmbeddedCover {

    static final class Cover {
        final byte[] data;
        final String mime;

        Cover(byte[] data, String mime) {
            this.data = data;
            this.mime = mime;
        }
    }

    private static final int MAX_COVER_BYTES = 24 * 1024 * 1024;

    private EmbeddedCover() {}

    static Cover read(File audio) {
        if (audio == null || !audio.isFile() || audio.length() < 16) return null;
        String ext = extension(audio.getName());
        try {
            byte[] magic = new byte[4];
            try (InputStream in = new FileInputStream(audio)) {
                if (in.read(magic) < 4) return null;
            }
            if (startsWith(magic, "fLaC") || "flac".equals(ext)) {
                Cover c = readFlac(audio);
                if (c != null) return c;
            }
            if ((magic[0] == 'I' && magic[1] == 'D' && magic[2] == '3') || "mp3".equals(ext)) {
                Cover c = readId3(audio);
                if (c != null) return c;
            }
            if ("m4a".equals(ext) || "mp4".equals(ext) || "m4b".equals(ext) || "aac".equals(ext)) {
                Cover c = readMp4(audio);
                if (c != null) return c;
            }
        } catch (Throwable t) {
            Utils.log("embedded cover read failed: " + t);
        }
        try {
            return readSidecar(audio);
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ FLAC

    private static Cover readFlac(File file) throws IOException {
        try (InputStream in = new BufferedInputStream(new FileInputStream(file), 65536)) {
            byte[] magic = readN(in, 4);
            if (!startsWith(magic, "fLaC")) return null;
            while (true) {
                int b = in.read();
                if (b < 0) break;
                boolean last = (b & 0x80) != 0;
                int type = b & 0x7F;
                byte[] lenb = readN(in, 3);
                if (lenb == null) break;
                int len = ((lenb[0] & 0xFF) << 16) | ((lenb[1] & 0xFF) << 8) | (lenb[2] & 0xFF);
                if (type == 6) { // PICTURE
                    if (len <= 0 || len > MAX_COVER_BYTES) return null;
                    byte[] block = readN(in, len);
                    return parseFlacPicture(block);
                }
                skipFully(in, len);
                if (last) break;
            }
        }
        return null;
    }

    private static Cover parseFlacPicture(byte[] b) {
        if (b == null || b.length < 32) return null;
        try {
            int off = 0;
            off += 4; // picture type
            int mimeLen = beInt(b, off);
            off += 4;
            if (mimeLen < 0 || off + mimeLen > b.length) return null;
            String mime = new String(b, off, mimeLen, StandardCharsets.ISO_8859_1);
            off += mimeLen;
            int descLen = beInt(b, off);
            off += 4;
            if (descLen < 0 || off + descLen > b.length) return null;
            off += descLen;
            off += 16; // width/height/depth/colors
            if (off + 4 > b.length) return null;
            int dataLen = beInt(b, off);
            off += 4;
            if (dataLen <= 0 || off + dataLen > b.length) return null;
            byte[] img = new byte[dataLen];
            System.arraycopy(b, off, img, 0, dataLen);
            return new Cover(img, mime);
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ MP3 ID3v2 APIC

    private static Cover readId3(File file) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            byte[] hdr = new byte[10];
            raf.readFully(hdr);
            if (!(hdr[0] == 'I' && hdr[1] == 'D' && hdr[2] == '3')) return null;
            int ver = hdr[3] & 0xFF;
            int flags = hdr[5] & 0xFF;
            int tagSize = synchsafe(hdr, 6);
            long end = Math.min(raf.length(), 10L + tagSize);
            long pos = 10;

            if ((flags & 0x40) != 0) { // extended header
                byte[] eb = new byte[4];
                raf.seek(pos);
                raf.readFully(eb);
                int esize = (ver == 4) ? synchsafe(eb, 0)
                        : ((eb[0] & 0xFF) << 24 | (eb[1] & 0xFF) << 16 | (eb[2] & 0xFF) << 8 | (eb[3] & 0xFF));
                pos += (ver == 4) ? esize : 4 + esize;
            }

            int guard = 0;
            while (pos + 10 <= end && guard++ < 4096) {
                raf.seek(pos);
                byte[] fh = new byte[10];
                raf.readFully(fh);
                String id = new String(fh, 0, 4, StandardCharsets.ISO_8859_1);
                if (!isFrameId(id)) break;
                int size = (ver == 4) ? synchsafe(fh, 4)
                        : ((fh[4] & 0xFF) << 24 | (fh[5] & 0xFF) << 16 | (fh[6] & 0xFF) << 8 | (fh[7] & 0xFF));
                if (size <= 0 || pos + 10 + size > end) break;
                if ("APIC".equals(id)) {
                    byte[] data = new byte[size];
                    raf.seek(pos + 10);
                    raf.readFully(data);
                    Cover c = parseApic(data);
                    if (c != null) return c;
                }
                pos += 10 + size;
            }
        }
        return null;
    }

    private static Cover parseApic(byte[] data) {
        if (data == null || data.length < 4) return null;
        try {
            int enc = data[0] & 0xFF;
            int off = 1;
            int mimeEnd = off;
            while (mimeEnd < data.length && data[mimeEnd] != 0) mimeEnd++;
            String mime = new String(data, off, mimeEnd - off, StandardCharsets.ISO_8859_1);
            off = mimeEnd + 1;
            if (off >= data.length) return null;
            off += 1; // picture type

            // description 终止符：UTF-16 用 0x0000(2字节对齐)，其他 0x00
            boolean wide = enc == 1 || enc == 2;
            if (wide) {
                int i = off;
                while (i + 1 < data.length) {
                    if (data[i] == 0 && data[i + 1] == 0) break;
                    i += 2;
                }
                off = i + 2;
            } else {
                while (off < data.length && data[off] != 0) off++;
                off += 1;
            }
            if (off >= data.length) return null;
            int len = data.length - off;
            if (len <= 0 || len > MAX_COVER_BYTES) return null;
            byte[] img = new byte[len];
            System.arraycopy(data, off, img, 0, len);
            if (mime == null || mime.isEmpty()) mime = guessMime(img);
            return new Cover(img, mime);
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ MP4 covr

    private static Cover readMp4(File file) throws IOException {
        byte[] pat = "covr".getBytes(StandardCharsets.ISO_8859_1);
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long len = raf.length();
            long pos = 0;
            byte[] buf = new byte[65536];
            while (pos < len) {
                int n = raf.read(buf, 0, (int) Math.min(buf.length, len - pos));
                if (n <= 0) break;
                for (int i = 0; i + 4 <= n; i++) {
                    if (buf[i] == pat[0] && buf[i + 1] == pat[1]
                            && buf[i + 2] == pat[2] && buf[i + 3] == pat[3]) {
                        Cover c = parseCovrAt(raf, pos + i);
                        if (c != null) return c;
                    }
                }
                if (n <= 4) break;
                pos += n - 3;
                raf.seek(pos);
            }
        }
        return null;
    }

    private static Cover parseCovrAt(RandomAccessFile raf, long hit) {
        try {
            // hit 指向 'covr' 类型字段；后面是子 atom: [size][data][version/type 4][locale 4][payload]
            raf.seek(hit + 4);
            byte[] hdr = new byte[8];
            if (raf.read(hdr) < 8) return null;
            String type = new String(hdr, 4, 4, StandardCharsets.ISO_8859_1);
            if (!"data".equals(type)) return null;
            byte[] more = new byte[8];
            if (raf.read(more) < 8) return null;
            int dtype = beInt(more, 0) & 0xFFFFFF;
            int dsize = beInt(hdr, 0);
            int payload = dsize - 16;
            if (payload <= 0 || payload > MAX_COVER_BYTES) return null;
            byte[] img = new byte[payload];
            raf.readFully(img);
            String mime = dtype == 14 ? "image/png" : (dtype == 13 ? "image/jpeg" : guessMime(img));
            return new Cover(img, mime);
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ sidecar 同目录图片

    private static Cover readSidecar(File audio) {
        File dir = audio.getParentFile();
        if (dir == null) return null;
        String name = audio.getName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;

        String[] names = {
                base + ".jpg", base + ".jpeg", base + ".png",
                "cover.jpg", "cover.jpeg", "cover.png",
                "folder.jpg", "folder.png", "album.jpg", "album.png",
                "albumart.jpg", "front.jpg", "artwork.jpg"
        };
        for (String n : names) {
            File f = new File(dir, n);
            if (!f.isFile() || f.length() <= 0 || f.length() > MAX_COVER_BYTES) continue;
            byte[] data = Utils.readFileBytes(f);
            if (data == null || data.length == 0) continue;
            return new Cover(data, guessMime(data));
        }
        return null;
    }

    // ------------------------------------------------------------------ helpers

    private static String guessMime(byte[] d) {
        if (d.length >= 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8) return "image/jpeg";
        if (d.length >= 4 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "image/png";
        if (d.length >= 4 && d[0] == 'G' && d[1] == 'I' && d[2] == 'F') return "image/gif";
        if (d.length >= 12 && d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F') return "image/webp";
        return "image/jpeg";
    }

    private static String extension(String name) {
        int i = name.lastIndexOf('.');
        return i >= 0 ? name.substring(i + 1).toLowerCase(java.util.Locale.ROOT) : "";
    }

    private static boolean startsWith(byte[] data, String s) {
        if (data == null || data.length < s.length()) return false;
        for (int i = 0; i < s.length(); i++) {
            if (data[i] != (byte) s.charAt(i)) return false;
        }
        return true;
    }

    private static byte[] readN(InputStream in, int n) throws IOException {
        byte[] b = new byte[n];
        int off = 0;
        while (off < n) {
            int r = in.read(b, off, n - off);
            if (r < 0) return null;
            off += r;
        }
        return b;
    }

    private static void skipFully(InputStream in, long n) throws IOException {
        long left = n;
        while (left > 0) {
            long s = in.skip(left);
            if (s <= 0) {
                if (in.read() < 0) return;
                s = 1;
            }
            left -= s;
        }
    }

    private static int synchsafe(byte[] b, int off) {
        return ((b[off] & 0x7F) << 21) | ((b[off + 1] & 0x7F) << 14)
                | ((b[off + 2] & 0x7F) << 7) | (b[off + 3] & 0x7F);
    }

    private static int beInt(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16)
                | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
    }

    private static boolean isFrameId(String id) {
        if (id == null || id.length() != 4) return false;
        for (int i = 0; i < 4; i++) {
            char c = id.charAt(i);
            if (!((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9'))) return false;
        }
        return true;
    }
}
