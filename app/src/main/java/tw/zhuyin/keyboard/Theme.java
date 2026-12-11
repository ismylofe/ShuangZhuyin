package tw.zhuyin.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/** Color palette for the keyboard (dark looks like the reference screenshots). */
final class Theme {
    final boolean dark;
    final int background;
    final int key;
    final int keyPressed;
    final int funcKey;
    final int funcKeyPressed;
    final int text;
    final int subText;
    final int accent;
    final int accentText;
    final int enterIdle;
    final int candidateHighlight;
    final int divider;

    private Theme(boolean dark) {
        this.dark = dark;
        if (dark) {
            background = 0xFF2B2B2D;
            key = 0xFF4B4B4E;
            keyPressed = 0xFF77777B;
            funcKey = 0xFF3D3D40;
            funcKeyPressed = 0xFF67676B;
            text = 0xFFFFFFFF;
            subText = 0xFF9A9AA0;
            accent = 0xFF3478F6;
            accentText = 0xFFFFFFFF;
            enterIdle = 0xFF858589;
            candidateHighlight = 0xFF46464A;
            divider = 0xFF3F3F42;
        } else {
            background = 0xFFD1D4DA;
            key = 0xFFFFFFFF;
            keyPressed = 0xFFC2C5CC;
            funcKey = 0xFFACB1BA;
            funcKeyPressed = 0xFFFFFFFF;
            text = 0xFF000000;
            subText = 0xFF7A7D84;
            accent = 0xFF3478F6;
            accentText = 0xFFFFFFFF;
            enterIdle = 0xFFACB1BA;
            candidateHighlight = 0xFFFFFFFF;
            divider = 0xFFB9BCC3;
        }
    }

    static final String PREF_THEME = "theme"; // "auto" | "dark" | "light"

    static Theme current(Context ctx) {
        SharedPreferences p = Prefs.get(ctx);
        String mode = p.getString(PREF_THEME, "auto");
        boolean dark;
        if ("dark".equals(mode)) {
            dark = true;
        } else if ("light".equals(mode)) {
            dark = false;
        } else {
            int night = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            dark = night != Configuration.UI_MODE_NIGHT_NO;
        }
        return new Theme(dark);
    }
}
