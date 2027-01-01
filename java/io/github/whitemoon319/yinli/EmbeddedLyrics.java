package io.github.whitemoon319.yinli;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 读取音频文件内嵌的歌词数据。
 *
 * 支持：
 *  - FLAC / Ogg Vorbis / Opus 的 Vorbis Comment（LYRICS / UNSYNCEDLYRICS 等字段）
 *  - MP3 ID3v2 的 USLT（非同步歌词）、TXXX（描述为 LYRICS 的自定义文本）
 *  - MP4 / M4A 的 ©lyr atom
 */
final class EmbeddedLyrics {

    private EmbeddedLyrics() {}

    private static final String[] LYRICS_KEYS = {
            "LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS", "SYNCEDLYRICS", "SYNCED LYRICS",
            "LRC", "LYRIC", "歌词"
    };

    static String read(File file) {
        if (file == null || !file.isFile() || file.length() < 16) return null;
        String ext = extension(file.getName());
        try {
            byte[] magic = new byte[4];
            try (InputStream in = new FileInputStream(file)) {
                if (in.read(magic) < 4) return null;
            }
            if (startsWith(magic, "fLaC") || "flac".equals(ext)) {
                return readFlac(file);
            }
            if ((magic[0] == 'I' && magic[1] == 'D' && magic[2] == '3') || "mp3".equals(ext)) {
                return readId3(file);
            }
            if ("m4a".equals(ext) || "mp4".equals(ext) || "m4b".equals(ext) || "aac".equals(ext)) {
                return readMp4(file);
            }
            if ("ogg".equals(ext) || "oga".equals(ext) || "opus".equals(ext)) {
                return readOgg(file);
            }
        } catch (Throwable t) {
            Utils.log("embedded lyric read failed: " + t);
        }
        return null;
    }

    // ------------------------------------------------------------------ FLAC

    private static String readFlac(File file) throws IOException {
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
                if (type == 4) { // VORBIS_COMMENT
                    if (len <= 0 || len > 16 * 1024 * 1024) return null;
                    byte[] block = readN(in, len);
                    String lyric = parseVorbisComment(block, 0, block.length);
                    if (lyric != null && !lyric.trim().isEmpty()) return lyric;
                } else {
                    skipFully(in, len);
                }
                if (last) break;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ OGG

    private static String readOgg(File file) throws IOException {
        // 只扫描开头几 MB；Vorbis/Opus 的头包一定在开头
        byte[] data;
        try (InputStream in = new BufferedInputStream(new FileInputStream(file), 65536)) {
            data = Utils.readAll(new java.io.FilterInputStream(in) {
                private int total = 0;
                @Override public int read(byte[] b, int off, int len) throws IOException {
                    if (total > 4 * 1024 * 1024) return -1;
                    int n = super.read(b, off, Math.min(len, 65536));
                    if (n > 0) total += n;
                    return n;
                }
                @Override public int read() throws IOException {
                    if (total > 4 * 1024 * 1024) return -1;
                    int c = super.read();
                    if (c >= 0) total++;
                    return c;
                }
            });
        }
        byte[] vorbis = new byte[]{0x03, 'v', 'o', 'r', 'b', 'i', 's'};
        int pos = indexOf(data, vorbis, 0);
        if (pos >= 0) {
            String s = parseVorbisComment(data, pos + vorbis.length, data.length);
            if (s != null && !s.trim().isEmpty()) return s;
        }
        byte[] opus = "OpusTags".getBytes(StandardCharsets.ISO_8859_1);
        pos = indexOf(data, opus, 0);
        if (pos >= 0) {
            String s = parseVorbisComment(data, pos + opus.length, data.length);
            if (s != null && !s.trim().isEmpty()) return s;
        }
        return null;
    }

    /**
     * 解析 Vorbis Comment 结构（FLAC 的 COMMENT block / Ogg 的 vorbis comment 包）。
     * 布局：vendor_len(LE32) vendor count(LE32) [len(LE32) "KEY=value"]*
     */
    private static String parseVorbisComment(byte[] block, int offset, int end) {
        if (block == null || offset < 0 || offset + 8 > end) return null;
        try {
            ByteBuffer bb = ByteBuffer.wrap(block, offset, end - offset).order(ByteOrder.LITTLE_ENDIAN);
            int vlen = bb.getInt();
            if (vlen < 0 || vlen > bb.remaining()) return null;
            bb.position(bb.position() + vlen);
            if (bb.remaining() < 4) return null;
            int count = bb.getInt();
            String best = null;
            for (int i = 0; i < count && bb.remaining() >= 4; i++) {
                int clen = bb.getInt();
                if (clen < 0 || clen > bb.remaining()) break;
                byte[] cb = new byte[clen];
                bb.get(cb);
                String comment = new String(cb, StandardCharsets.UTF_8);
                int eq = comment.indexOf('=');
                if (eq <= 0) continue;
                String key = comment.substring(0, eq).trim().toUpperCase(Locale.ROOT);
                String value = comment.substring(eq + 1);
                if (value.trim().isEmpty()) continue;
                if (isLyricsKey(key)) {
                    if (best == null || "LYRICS".equals(key)) best = value;
                }
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isLyricsKey(String key) {
        if (key == null) return false;
        for (String k : LYRICS_KEYS) if (k.equals(key)) return true;
        // LYRICIST is a credit, not a lyric. Keep accepting nonstandard lyric tags.
        return key.contains("LYRIC") && !key.contains("LYRICIST");
    }

    // ------------------------------------------------------------------ MP3 ID3v2

    private static String readId3(File file) throws IOException {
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
                int esize = (ver == 4) ? synchsafe(eb, 0) : ((eb[0] & 0xFF) << 24 | (eb[1] & 0xFF) << 16 | (eb[2] & 0xFF) << 8 | (eb[3] & 0xFF));
                pos += (ver == 4) ? esize : 4 + esize;
            }

            String found = null;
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
                byte[] data = new byte[size];
                raf.seek(pos + 10);
                raf.readFully(data);
                String text = null;
                if ("USLT".equals(id)) {
                    text = parseUslt(data);
                } else if ("TXXX".equals(id)) {
                    text = parseTxxx(data);
                }
                if (text != null && !text.trim().isEmpty() && found == null) found = text;
                pos += 10 + size;
            }
            return found;
        }
    }

    private static boolean isFrameId(String id) {
        if (id == null || id.length() != 4) return false;
        for (int i = 0; i < 4; i++) {
            char c = id.charAt(i);
            if (!((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9'))) return false;
        }
        return true;
    }

    private static String parseUslt(byte[] data) {
        if (data == null || data.length < 4) return null;
        int enc = data[0] & 0xFF;
        byte[] body = new byte[data.length - 4];
        System.arraycopy(data, 4, body, 0, body.length);
        String s = decodeId3(enc, body);
        int z = s.indexOf('\0');
        if (z >= 0) s = s.substring(z + 1);
        return s;
    }

    private static String parseTxxx(byte[] data) {
        if (data == null || data.length < 2) return null;
        int enc = data[0] & 0xFF;
        byte[] body = new byte[data.length - 1];
        System.arraycopy(data, 1, body, 0, body.length);
        int sep = findTerminator(body, enc);
        byte[] descB = sep >= 0 ? java.util.Arrays.copyOfRange(body, 0, sep) : body;
        byte[] valB = sep >= 0 ? java.util.Arrays.copyOfRange(body, sep + (isWide(enc) ? 2 : 1), body.length) : new byte[0];
        String desc = decodeId3(enc, descB).trim().toUpperCase(Locale.ROOT);
        if (!isLyricsKey(desc)) return null;
        return decodeId3(enc, valB);
    }

    private static boolean isWide(int enc) {
        return enc == 1 || enc == 2;
    }

    private static int findTerminator(byte[] b, int enc) {
        if (isWide(enc)) {
            for (int i = 0; i + 1 < b.length; i += 2) {
                if (b[i] == 0 && b[i + 1] == 0) return i;
            }
        } else {
            for (int i = 0; i < b.length; i++) {
                if (b[i] == 0) return i;
            }
        }
        return -1;
    }

    private static String decodeId3(int enc, byte[] b) {
        if (b == null || b.length == 0) return "";
        if (enc == 1) {
            if (b.length >= 2 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE) {
                return new String(b, 2, b.length - 2, StandardCharsets.UTF_16LE);
            }
            if (b.length >= 2 && (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF) {
                return new String(b, 2, b.length - 2, StandardCharsets.UTF_16BE);
            }
            return new String(b, StandardCharsets.UTF_16);
        }
        if (enc == 2) return new String(b, StandardCharsets.UTF_16BE);
        if (enc == 3) return new String(b, StandardCharsets.UTF_8);
        // enc 0：官方是 ISO-8859-1，但中文 MP3 常直接写 GBK
        return Utils.decodeText(b);
    }

    // ------------------------------------------------------------------ MP4 / M4A

    private static String readMp4(File file) throws IOException {
        byte[] pat = new byte[]{(byte) 0xA9, 'l', 'y', 'r'};
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long len = raf.length();
            long pos = 0;
            byte[] buf = new byte[65536];
            while (pos < len) {
                int n = raf.read(buf, 0, (int) Math.min(buf.length, len - pos));
                if (n <= 0) break;
                for (int i = 0; i + 4 <= n; i++) {
                    if (buf[i] == pat[0] && buf[i + 1] == pat[1] && buf[i + 2] == pat[2] && buf[i + 3] == pat[3]) {
                        String s = parseMp4LyricAt(raf, pos + i);
                        if (s != null && !s.trim().isEmpty()) return s;
                    }
                }
                if (n <= 4) break;
                pos += n - 3;
                raf.seek(pos);
            }
        }
        return null;
    }

    private static String parseMp4LyricAt(RandomAccessFile raf, long hit) {
        try {
            // ©lyr 的 atom 头是 4 字节 size + 4 字节类型，类型就在 hit 处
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
            if (payload <= 0 || payload > 4 * 1024 * 1024) return null;
            byte[] data = new byte[payload];
            raf.readFully(data);
            if (dtype == 1) return new String(data, StandardCharsets.UTF_8);
            if (dtype == 2) return new String(data, StandardCharsets.UTF_16BE);
            return Utils.decodeText(data);
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ helpers

    private static String extension(String name) {
        int i = name.lastIndexOf('.');
        return i >= 0 ? name.substring(i + 1).toLowerCase(Locale.ROOT) : "";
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
        return ((b[off] & 0x7F) << 21) | ((b[off + 1] & 0x7F) << 14) | ((b[off + 2] & 0x7F) << 7) | (b[off + 3] & 0x7F);
    }

    private static int beInt(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16) | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
    }

    private static int indexOf(byte[] data, byte[] pat, int from) {
        if (data == null) return -1;
        for (int i = Math.max(0, from); i + pat.length <= data.length; i++) {
            boolean ok = true;
            for (int j = 0; j < pat.length; j++) {
                if (data[i + j] != pat[j]) { ok = false; break; }
            }
            if (ok) return i;
        }
        return -1;
    }
}
