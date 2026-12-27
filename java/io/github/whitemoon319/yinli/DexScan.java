package io.github.whitemoon319.yinli;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * 极简 DEX 解析器：只做“运行时自动发现”需要的事。
 *
 * <p>用于在 QQ 音乐升级后（混淆名变化）按锚点字符串 + 签名/访问标志/字段结构
 * 重新定位 hook 目标，不依赖任何第三方库。</p>
 */
final class DexScan {

    final byte[] data;
    final int stringIdsSize, stringIdsOff;
    final int typeIdsSize, typeIdsOff;
    final int protoIdsSize, protoIdsOff;
    final int fieldIdsSize, fieldIdsOff;
    final int methodIdsSize, methodIdsOff;
    final int classDefsSize, classDefsOff;

    private final HashMap<Integer, String> strCache = new HashMap<>();
    private final HashMap<Integer, ProtoId> protoCache = new HashMap<>();
    private ClassInfo[] classes;
    private HashMap<String, ClassInfo> classMap;

    DexScan(byte[] data) {
        this.data = data;
        stringIdsSize = u4(56);
        stringIdsOff = u4(60);
        typeIdsSize = u4(64);
        typeIdsOff = u4(68);
        protoIdsSize = u4(72);
        protoIdsOff = u4(76);
        fieldIdsSize = u4(80);
        fieldIdsOff = u4(84);
        methodIdsSize = u4(88);
        methodIdsOff = u4(92);
        classDefsSize = u4(96);
        classDefsOff = u4(100);
    }

    // ------------------------------------------------------------------ low level

    int u1(int o) {
        return data[o] & 0xff;
    }

    int u2(int o) {
        return (data[o] & 0xff) | ((data[o + 1] & 0xff) << 8);
    }

    int u4(int o) {
        return (data[o] & 0xff) | ((data[o + 1] & 0xff) << 8)
                | ((data[o + 2] & 0xff) << 16) | ((data[o + 3] & 0xff) << 24);
    }

    private int readUleb(int[] p) {
        int r = 0, s = 0, o = p[0];
        while (true) {
            int b = data[o++] & 0xff;
            r |= (b & 0x7f) << s;
            if ((b & 0x80) == 0) break;
            s += 7;
        }
        p[0] = o;
        return r;
    }

    // ------------------------------------------------------------------ strings

    String string(int idx) {
        if (idx < 0 || idx >= stringIdsSize) return null;
        String s = strCache.get(idx);
        if (s != null) return s;
        int off = u4(stringIdsOff + idx * 4);
        int[] p = {off};
        int utf16 = readUleb(p);
        int start = p[0];
        int end = start;
        while (end < data.length && data[end] != 0) end++;
        char[] out = new char[Math.max(utf16, 0)];
        int oi = 0;
        int i = start;
        while (i < end && oi < out.length) {
            int a = data[i] & 0xff;
            if (a < 0x80) {
                out[oi++] = (char) a;
                i++;
            } else if ((a & 0xe0) == 0xc0 && i + 1 < end) {
                int b = data[i + 1] & 0xff;
                out[oi++] = (char) (((a & 0x1f) << 6) | (b & 0x3f));
                i += 2;
            } else if ((a & 0xf0) == 0xe0 && i + 2 < end) {
                int b = data[i + 1] & 0xff, c = data[i + 2] & 0xff;
                out[oi++] = (char) (((a & 0x0f) << 12) | ((b & 0x3f) << 6) | (c & 0x3f));
                i += 3;
            } else {
                i++;
            }
        }
        s = new String(out, 0, oi);
        strCache.put(idx, s);
        return s;
    }

    // DEX string_ids are sorted by UTF-16 code unit. Use this for exact anchors
    // when the remaining dex files no longer need the substring search.
    boolean containsString(String target) { return stringIndex(target) >= 0; }

    int stringIndex(String target) {
        int low = 0, high = stringIdsSize - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            int cmp = string(mid).compareTo(target);
            if (cmp == 0) return mid;
            if (cmp < 0) low = mid + 1;
            else high = mid - 1;
        }
        return -1;
    }

    private boolean asciiEquals(int byteOff, String ascii) {
        int n = ascii.length();
        if (byteOff + n >= data.length) return false;
        for (int i = 0; i < n; i++) {
            if ((data[byteOff + i] & 0xff) != ascii.charAt(i)) return false;
        }
        return data[byteOff + n] == 0;
    }

    /**
     * 在 string pool 里查找若干锚点字符串，返回 锚点→命中的 string_idx 列表。
     * 以 '*' 开头的锚点表示“包含匹配”（常量字符串常把 URL 前缀拼进更长字面量里）。
     */
    Map<String, List<Integer>> findAnchorStrings(String[] anchors) {
        HashMap<Integer, List<String>> exactByLen = new HashMap<>();
        ArrayList<String> subs = new ArrayList<>();
        for (String a : anchors) {
            if (a.startsWith("*")) {
                subs.add(a.substring(1));
            } else {
                exactByLen.computeIfAbsent(a.length(), k -> new ArrayList<>()).add(a);
            }
        }
        HashMap<String, List<Integer>> found = new HashMap<>();
        int want = anchors.length;
        for (int idx = 0; idx < stringIdsSize && found.size() < want; idx++) {
            int off = u4(stringIdsOff + idx * 4);
            int p = off;
            int len = 0, shift = 0;
            while (p < data.length) {
                int b = data[p++] & 0xff;
                len |= (b & 0x7f) << shift;
                if ((b & 0x80) == 0) break;
                shift += 7;
            }
            List<String> cands = exactByLen.get(len);
            if (cands != null) {
                for (String a : cands) {
                    if (found.containsKey(a)) continue;
                    if (asciiEquals(p, a)) {
                        found.computeIfAbsent(a, k -> new ArrayList<>()).add(idx);
                        break;
                    }
                }
            }
            if (!subs.isEmpty()) {
                int end = p;
                while (end < data.length && data[end] != 0) end++;
                for (String sub : subs) {
                    String key = "*" + sub;
                    int sl = sub.length();
                    if (sl == 0 || len < sl) continue;
                    for (int s = p; s + sl <= end; s++) {
                        boolean ok = true;
                        for (int j = 0; j < sl; j++) {
                            if ((data[s + j] & 0xff) != sub.charAt(j)) {
                                ok = false;
                                break;
                            }
                        }
                        if (ok) {
                            found.computeIfAbsent(key, k -> new ArrayList<>()).add(idx);
                            break;
                        }
                    }
                }
            }
        }
        return found;
    }

    // ------------------------------------------------------------------ type / proto / field / method

    String type(int idx) {
        if (idx < 0 || idx >= typeIdsSize) return null;
        return string(u4(typeIdsOff + idx * 4));
    }

    private ProtoId proto(int idx) {
        if (idx < 0 || idx >= protoIdsSize) return null;
        ProtoId p = protoCache.get(idx);
        if (p != null) return p;
        int o = protoIdsOff + idx * 12;
        int retIdx = u4(o + 4);
        int paramsOff = u4(o + 8);
        String ret = type(retIdx);
        String[] params;
        if (paramsOff == 0) {
            params = new String[0];
        } else {
            int n = u4(paramsOff);
            params = new String[n];
            for (int i = 0; i < n; i++) {
                params[i] = type(u2(paramsOff + 4 + i * 2));
            }
        }
        p = new ProtoId(ret, params);
        protoCache.put(idx, p);
        return p;
    }

    FieldRef fieldRef(int idx) {
        if (idx < 0 || idx >= fieldIdsSize) return new FieldRef("?", "?", "?");
        int o = fieldIdsOff + idx * 8;
        String cls = type(u2(o));
        String type = type(u2(o + 2));
        String name = string(u4(o + 4));
        return new FieldRef(cls, type, name);
    }

    MethodRef methodRef(int idx) {
        if (idx < 0 || idx >= methodIdsSize) return new MethodRef("?", "?", new String[0], "?");
        int o = methodIdsOff + idx * 8;
        String cls = type(u2(o));
        int protoIdx = u2(o + 2);
        String name = string(u4(o + 4));
        ProtoId p = proto(protoIdx);
        return new MethodRef(cls, name, p == null ? new String[0] : p.params,
                p == null ? "?" : p.ret);
    }

    // ------------------------------------------------------------------ classes

    ClassInfo[] classes() {
        if (classes != null) return classes;
        ClassInfo[] arr = new ClassInfo[classDefsSize];
        for (int i = 0; i < classDefsSize; i++) {
            int o = classDefsOff + i * 32;
            int classIdx = u4(o);
            int access = u4(o + 4);
            int superIdx = u4(o + 8);
            int ifacesOff = u4(o + 12);
            int classDataOff = u4(o + 24);
            String desc = type(classIdx);
            String superDesc = (superIdx == -1) ? null : type(superIdx);
            String[] ifaces = typeList(ifacesOff);
            arr[i] = new ClassInfo(this, desc, access, superDesc, ifaces, classDataOff);
        }
        classes = arr;
        return arr;
    }

    private String[] typeList(int off) {
        if (off == 0) return new String[0];
        int n = u4(off);
        String[] out = new String[n];
        for (int i = 0; i < n; i++) out[i] = type(u2(off + 4 + i * 2));
        return out;
    }

    ClassInfo findClass(String desc) {
        if (classMap == null) {
            HashMap<String, ClassInfo> m = new HashMap<>();
            for (ClassInfo ci : classes()) {
                if (ci.desc != null) m.put(ci.desc, ci);
            }
            classMap = m;
        }
        return classMap.get(desc);
    }

    // ------------------------------------------------------------------ anchor reference search

    /** 找到代码中 const-string 了这些 string_idx 之一的类。 */
    List<ClassInfo> findClassesReferencing(HashSet<Integer> stringIdxs) {
        ArrayList<ClassInfo> out = new ArrayList<>();
        if (stringIdxs == null || stringIdxs.isEmpty()) return out;
        for (ClassInfo ci : classes()) {
            if (classReferences(ci, stringIdxs)) out.add(ci);
        }
        return out;
    }

    private boolean classReferences(ClassInfo ci, HashSet<Integer> idxs) {
        if (ci.classDataOff == 0) return false;
        int[] p = {ci.classDataOff};
        int sf = readUleb(p);
        int inf = readUleb(p);
        int dm = readUleb(p);
        int vm = readUleb(p);
        for (int i = 0; i < sf + inf; i++) {
            readUleb(p);
            readUleb(p);
        }
        for (int i = 0; i < dm + vm; i++) {
            readUleb(p); // idx diff
            readUleb(p); // access
            int code = readUleb(p);
            if (code != 0 && codeContainsConstString(code, idxs)) return true;
        }
        return false;
    }

    private boolean codeContainsConstString(int codeOff, HashSet<Integer> idxs) {
        if (codeOff <= 0 || codeOff + 16 > data.length) return false;
        int n = u4(codeOff + 12);
        int base = codeOff + 16;
        if (base + n * 2 > data.length) return false;
        for (int i = 0; i < n; i++) {
            int u = u2(base + i * 2);
            int op = u & 0xff;
            if (op == 0x1a) {
                if (i + 1 < n && idxs.contains(u2(base + (i + 1) * 2))) return true;
            } else if (op == 0x1b) {
                if (i + 2 < n) {
                    int idx = u2(base + (i + 1) * 2) | (u2(base + (i + 2) * 2) << 16);
                    if (idxs.contains(idx)) return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ instruction events

    static final int EV_STR = 1;
    static final int EV_FIELD = 2;
    static final int EV_INVOKE = 3;

    static final class Event {
        final int kind;
        final int pos;
        String str;
        int op;
        FieldRef field;
        MethodRef method;

        Event(int kind, int pos) {
            this.kind = kind;
            this.pos = pos;
        }
    }

    private static final int[] WIDTH = new int[256];

    static {
        Arrays.fill(WIDTH, 1);
        int[] w2 = {0x02, 0x05, 0x08, 0x13, 0x15, 0x16, 0x19, 0x1a, 0x1c, 0x1f, 0x20,
                0x22, 0x23, 0x29, 0x2d, 0x2e, 0x2f, 0x30, 0x31, 0x32, 0x33, 0x34, 0x35,
                0x36, 0x37, 0x38, 0x39, 0x3a, 0x3b, 0x3c, 0x3d, 0x52, 0x53, 0x54, 0x55,
                0x56, 0x57, 0x58, 0x59, 0x5a, 0x5b, 0x5c, 0x5d, 0x5e, 0x5f, 0x60, 0x61,
                0x62, 0x63, 0x64, 0x65, 0x66, 0x67, 0x68, 0x69, 0x6a, 0x6b, 0x6c, 0x6d,
                0xd0, 0xd1, 0xd2, 0xd3, 0xd4, 0xd5, 0xd6, 0xd7, 0xd8, 0xd9, 0xda, 0xdb,
                0xdc, 0xdd, 0xde, 0xdf, 0xe0, 0xe1, 0xe2, 0xfe, 0xff};
        for (int op : w2) WIDTH[op] = 2;
        for (int op = 0x44; op <= 0x51; op++) WIDTH[op] = 2; // aget/aput 23x
        for (int op = 0x90; op <= 0xaf; op++) WIDTH[op] = 2; // binop 23x
        int[] w3 = {0x03, 0x06, 0x09, 0x14, 0x17, 0x1b, 0x24, 0x25, 0x26, 0x2a, 0x2b,
                0x2c, 0x6e, 0x6f, 0x70, 0x71, 0x72, 0x74, 0x75, 0x76, 0x77, 0x78, 0xfc, 0xfd};
        for (int op : w3) WIDTH[op] = 3;
        WIDTH[0x18] = 5;
        WIDTH[0xfa] = 4;
        WIDTH[0xfb] = 4;
    }

    List<Event> events(MethodInfo m) {
        ArrayList<Event> out = new ArrayList<>();
        if (m.codeOff == 0 || m.codeOff + 16 > data.length) return out;
        int n = u4(m.codeOff + 12);
        int base = m.codeOff + 16;
        if (base + n * 2 > data.length) return out;
        int i = 0;
        while (i < n) {
            int u = u2(base + i * 2);
            int op = u & 0xff;
            if (u == 0x0100) {
                if (i + 1 >= n) break;
                int sz = u2(base + (i + 1) * 2);
                i += 4 + sz * 2;
                continue;
            }
            if (u == 0x0200) {
                if (i + 1 >= n) break;
                int sz = u2(base + (i + 1) * 2);
                i += 2 + sz * 4;
                continue;
            }
            if (u == 0x0300) {
                if (i + 3 >= n) break;
                int ew = u2(base + (i + 1) * 2);
                int sz = u2(base + (i + 2) * 2) | (u2(base + (i + 3) * 2) << 16);
                i += 4 + ((sz * ew + 1) / 2);
                continue;
            }
            int w = WIDTH[op];
            if (op == 0x1a && i + 1 < n) {
                Event e = new Event(EV_STR, i);
                e.str = string(u2(base + (i + 1) * 2));
                out.add(e);
            } else if (op == 0x1b && i + 2 < n) {
                Event e = new Event(EV_STR, i);
                int si = u2(base + (i + 1) * 2) | (u2(base + (i + 2) * 2) << 16);
                e.str = string(si);
                out.add(e);
            } else if (op >= 0x52 && op <= 0x5f && i + 1 < n) {
                Event e = new Event(EV_FIELD, i);
                e.op = op;
                e.field = fieldRef(u2(base + (i + 1) * 2));
                out.add(e);
            } else if (((op >= 0x6e && op <= 0x72) || (op >= 0x74 && op <= 0x78)) && i + 1 < n) {
                Event e = new Event(EV_INVOKE, i);
                e.op = op;
                e.method = methodRef(u2(base + (i + 1) * 2));
                out.add(e);
            }
            if (w <= 0) w = 1;
            i += w;
        }
        return out;
    }

    // ------------------------------------------------------------------ data holders

    static String dot(String desc) {
        if (desc != null && desc.length() > 2 && desc.charAt(0) == 'L' && desc.endsWith(";")) {
            return desc.substring(1, desc.length() - 1).replace('/', '.');
        }
        return desc;
    }

    static final class ProtoId {
        final String ret;
        final String[] params;

        ProtoId(String ret, String[] params) {
            this.ret = ret;
            this.params = params;
        }
    }

    static final class FieldRef {
        final String cls;
        final String type;
        final String name;

        FieldRef(String cls, String type, String name) {
            this.cls = cls;
            this.type = type;
            this.name = name;
        }
    }

    static final class MethodRef {
        final String cls;
        final String name;
        final String[] params;
        final String ret;

        MethodRef(String cls, String name, String[] params, String ret) {
            this.cls = cls;
            this.name = name;
            this.params = params;
            this.ret = ret;
        }
    }

    static final class FieldInfo {
        final String name;
        final String type;
        final int access;
        final boolean isStatic;

        FieldInfo(String name, String type, int access, boolean isStatic) {
            this.name = name;
            this.type = type;
            this.access = access;
            this.isStatic = isStatic;
        }
    }

    static final class MethodInfo {
        final ClassInfo owner;
        final String name;
        final String[] params;
        final String ret;
        final int access;
        final int codeOff;
        final boolean direct;

        MethodInfo(ClassInfo owner, String name, String[] params, String ret,
                   int access, int codeOff, boolean direct) {
            this.owner = owner;
            this.name = name;
            this.params = params;
            this.ret = ret;
            this.access = access;
            this.codeOff = codeOff;
            this.direct = direct;
        }

        boolean isStatic() {
            return (access & 0x0008) != 0;
        }

        boolean isPublic() {
            return (access & 0x0001) != 0;
        }

        boolean isAbstract() {
            return (access & 0x0400) != 0;
        }
    }

    static final class ClassInfo {
        final DexScan dex;
        final String desc;
        final int access;
        final String superDesc;
        final String[] ifaces;
        final int classDataOff;
        List<FieldInfo> fields;
        List<MethodInfo> methods;
        boolean parsed;

        ClassInfo(DexScan dex, String desc, int access, String superDesc,
                  String[] ifaces, int classDataOff) {
            this.dex = dex;
            this.desc = desc;
            this.access = access;
            this.superDesc = superDesc;
            this.ifaces = ifaces == null ? new String[0] : ifaces;
            this.classDataOff = classDataOff;
        }

        String dotted() {
            return dot(desc);
        }

        boolean isAbstract() {
            return (access & 0x0400) != 0;
        }

        boolean isInterface() {
            return (access & 0x0200) != 0;
        }

        void parse() {
            if (parsed) return;
            parsed = true;
            ArrayList<FieldInfo> fl = new ArrayList<>();
            ArrayList<MethodInfo> ml = new ArrayList<>();
            if (classDataOff != 0) {
                int[] p = {classDataOff};
                int sf = dex.readUleb(p);
                int inf = dex.readUleb(p);
                int dm = dex.readUleb(p);
                int vm = dex.readUleb(p);
                int idx = 0;
                for (int i = 0; i < sf; i++) {
                    idx += dex.readUleb(p);
                    int acc = dex.readUleb(p);
                    FieldRef fr = dex.fieldRef(idx);
                    fl.add(new FieldInfo(fr.name, fr.type, acc, true));
                }
                idx = 0;
                for (int i = 0; i < inf; i++) {
                    idx += dex.readUleb(p);
                    int acc = dex.readUleb(p);
                    FieldRef fr = dex.fieldRef(idx);
                    fl.add(new FieldInfo(fr.name, fr.type, acc, false));
                }
                idx = 0;
                for (int i = 0; i < dm; i++) {
                    idx += dex.readUleb(p);
                    int acc = dex.readUleb(p);
                    int code = dex.readUleb(p);
                    MethodRef mr = dex.methodRef(idx);
                    ml.add(new MethodInfo(this, mr.name, mr.params, mr.ret, acc, code, true));
                }
                idx = 0;
                for (int i = 0; i < vm; i++) {
                    idx += dex.readUleb(p);
                    int acc = dex.readUleb(p);
                    int code = dex.readUleb(p);
                    MethodRef mr = dex.methodRef(idx);
                    ml.add(new MethodInfo(this, mr.name, mr.params, mr.ret, acc, code, false));
                }
            }
            fields = fl;
            methods = ml;
        }

        List<FieldInfo> fields() {
            parse();
            return fields;
        }

        List<MethodInfo> methods() {
            parse();
            return methods;
        }
    }
}
