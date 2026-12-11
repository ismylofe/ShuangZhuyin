package tw.zhuyin.keyboard;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;

/** Taiwan Traditional -> Simplified conversion (OpenCC data, Apache-2.0): longest phrase match first. */
final class ChineseConverter {
    private static ChineseConverter sInstance;

    private final HashMap<String, String> map = new HashMap<>(6000);
    private int maxLen = 1;

    static synchronized ChineseConverter get(Context ctx) {
        if (sInstance == null) {
            ChineseConverter c = new ChineseConverter();
            try {
                c.load(ctx.getAssets().open("ts.txt"));
            } catch (Exception e) {
                DebugLog.error("load ts.txt", e);
            }
            sInstance = c;
        }
        return sInstance;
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
                map.put(k, line.substring(tab + 1));
                if (k.length() > maxLen) maxLen = k.length();
            }
        }
    }

    String toSimplified(String s) {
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
