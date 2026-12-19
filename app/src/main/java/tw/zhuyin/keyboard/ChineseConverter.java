package tw.zhuyin.keyboard;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;

/**
 * Chinese script conversion (OpenCC data, Apache-2.0), longest phrase match first:
 * {@link #get} Taiwan Traditional -> Simplified (ts.txt), {@link #toTraditional} Simplified ->
 * Taiwan Traditional (st.txt, for speech results that come back in Simplified).
 */
final class ChineseConverter {
    private static ChineseConverter sInstance, sToTrad;

    private final HashMap<String, String> map = new HashMap<>(6000);
    /** Single characters in the table that are valid in both scripts (后, 里, 干). */
    private final java.util.HashSet<Character> ambiguous = new java.util.HashSet<>();
    private int maxLen = 1;

    static synchronized ChineseConverter get(Context ctx) {
        if (sInstance == null) sInstance = fromAsset(ctx, "ts.txt");
        return sInstance;
    }

    static synchronized ChineseConverter toTraditional(Context ctx) {
        if (sToTrad == null) sToTrad = fromAsset(ctx, "st.txt");
        return sToTrad;
    }

    private static ChineseConverter fromAsset(Context ctx, String name) {
        ChineseConverter c = new ChineseConverter();
        try {
            c.load(ctx.getAssets().open(name));
        } catch (Exception e) {
            DebugLog.error("load " + name, e);
        }
        return c;
    }

    static ChineseConverter forTest(InputStream in) throws Exception {
        ChineseConverter c = new ChineseConverter();
        c.load(in);
        return c;
    }

    private void load(InputStream in) throws Exception {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab <= 0) continue;
                String k = line.substring(0, tab);
                String v = line.substring(tab + 1);
                int tab2 = v.indexOf('\t');
                if (tab2 >= 0) {
                    if (k.length() == 1) ambiguous.add(k.charAt(0));
                    v = v.substring(0, tab2);
                }
                map.put(k, v);
                if (k.length() > maxLen) maxLen = k.length();
            }
        }
    }

    /**
     * True if {@code s} has a character that exists only in the source script (这, 们 for the
     * Simplified -> Traditional table), so converting it cannot spoil text already in the target.
     */
    boolean hasSourceOnly(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!ambiguous.contains(c) && map.containsKey(String.valueOf(c))) return true;
        }
        return false;
    }

    /** Simplified -> Traditional, but only for text that is visibly Simplified. */
    String toTraditionalIfSimplified(String s) {
        return hasSourceOnly(s) ? convert(s) : s;
    }

    String toSimplified(String s) {
        return convert(s);
    }

    String convert(String s) {
        if (s == null || s.isEmpty()) return s;
        StringBuilder out = new StringBuilder(s.length());
        int i = 0;
        while (i < s.length()) {
            boolean hit = false;
            for (int len = Math.min(maxLen, s.length() - i); len >= 1; len--) {
                String v = map.get(s.substring(i, i + len));
                if (v != null) {
                    // keep surrogate pairs intact
                    if (len == 1 && Character.isHighSurrogate(s.charAt(i))) break;
                    out.append(v);
                    i += len;
                    hit = true;
                    break;
                }
            }
            if (!hit) {
                int cp = s.codePointAt(i);
                out.appendCodePoint(cp);
                i += Character.charCount(cp);
            }
        }
        return out.toString();
    }
}
