package io.github.huleixin.tingyu.resolver;

/**
 * Adapted from Tingyu v2.0.49, AGPL-3.0, 4927dec207642a6ffc19d7f631f2b8bb176f6d31.
 * Yinli 2026-12-28: retain only public timing defaults and the pure quality ordering.
 * No application identity, login material, protocol secrets or third-party endpoint.
 */
public final class TingyuProfile {
    private TingyuProfile() {}
    public static final int POLL_MS = 2000;
    public static final int TRANSIENT_LIMIT = 2;
    public static final int RECHECK_MS = 600;
    public static final int CONNECT_MS = 10000;
    public static final int READ_MS = 15000;
    private static final String[] QUALITY_ORDER = { "jymaster", "hires", "lossless", "exhigh", "standard" };

    /** 音质偏好 → 从哪一档开始降（与前台 qualityCandidates 同规则；unknown → hires）。纯函数。 */
    static int qualityStart(String quality) {
        String value = quality == null ? "" : quality.trim().toLowerCase(java.util.Locale.US);
        if ("standard".equals(value) || "normal".equals(value) || "std".equals(value)) return 4;
        if ("exhigh".equals(value) || "high".equals(value) || "320k".equals(value) || "hq".equals(value)) return 3;
        if ("lossless".equals(value) || "flac".equals(value) || "sq".equals(value)) return 2;
        if ("hires".equals(value) || "hi-res".equals(value) || "highest".equals(value)) return 1;
        if ("jymaster".equals(value) || "master".equals(value) || "svip".equals(value)) return 0;
        return 1;
    }

    /** 音质降级链；jymaster 是 svip 专属，与前台 svipReady=false 时的过滤一致地跳过。纯函数。 */
    public static String[] qualityChain(String quality) {
        int start = Math.min(qualityStart(quality), QUALITY_ORDER.length - 1);
        if ("jymaster".equals(QUALITY_ORDER[start])) start = 1; // svip-only 档不主动请求
        String[] out = new String[QUALITY_ORDER.length - start];
        for (int i = start; i < QUALITY_ORDER.length; i++) out[i - start] = QUALITY_ORDER[i];
        return out;
    }

}
