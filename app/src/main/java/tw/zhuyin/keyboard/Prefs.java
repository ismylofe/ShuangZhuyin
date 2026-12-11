package tw.zhuyin.keyboard;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    static final String VIBRATE = "vibrate";
    static final String SOUND = "sound";
    static final String ASSOC = "assoc";
    static final String LEARN = "learn";
    static final String LANG = "lang"; // "zh" | "en"
    static final String DEBUG_LOG = "debug_log";
    static final String AUTO_PAGE = "auto_page";
    static final String LAYOUT = "layout";   // "dual" (two-page zhuyin) | "daqian"
    static final String SCRIPT = "script";   // "trad" | "simp"
    static final String SCRIPT_BUTTON = "script_button"; // show 繁/简 button above the keyboard
    static final String KB_HEIGHT = "kb_height"; // percent, 70..150
    static final String FONT_SIZE = "font_size"; // percent, 80..150
    static final String FULL_WIDTH = "full_width"; // Chinese punctuation: true = 全形, false = 半形 (default)
    static final String MIC_DENIED = "mic_denied"; // user refused the microphone: use the old voice screen

    static int heightPct(Context ctx) {
        return clamp(get(ctx).getInt(KB_HEIGHT, 100), 70, 150);
    }

    static int fontPct(Context ctx) {
        return clamp(get(ctx).getInt(FONT_SIZE, 100), 80, 150);
    }

    static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    static SharedPreferences get(Context ctx) {
        return ctx.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    private Prefs() {}
}
