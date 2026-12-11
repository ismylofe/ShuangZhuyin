package tw.zhuyin.keyboard;

final class Key {
    // special codes
    static final int SHIFT = -1;
    static final int DELETE = -2;
    static final int SYMBOLS = -3;   // "123"
    static final int SYMBOLS2 = -4;  // "#+=" / back to "123"
    static final int LETTERS = -5;   // "ABC" / "ㄅㄆㄇ"
    static final int EMOJI = -6;
    static final int ENTER = -7;
    static final int GLOBE = -8;
    static final int MIC = -9;
    static final int WIDTH = -10;   // 全形 / 半形 punctuation switch
    static final int SPACE = ' ';

    // visual kinds
    static final int K_NORMAL = 0;
    static final int K_FUNC = 1;
    static final int K_ENTER = 2;
    static final int K_BARE = 3;   // icon only, no key cap
    static final int K_SPACER = 4;

    // icons
    static final int I_NONE = 0, I_SHIFT = 1, I_DELETE = 2, I_EMOJI = 3, I_GLOBE = 4, I_MIC = 5,
            I_RETURN = 6, I_SEARCH = 7;

    final int code;
    String label;
    final float units;
    final int kind;
    int icon;
    String hint; // small corner label (space bar)

    // computed geometry (px)
    float x, y, w, h;

    Key(int code, String label, float units, int kind, int icon) {
        this.code = code;
        this.label = label;
        this.units = units;
        this.kind = kind;
        this.icon = icon;
    }

    boolean repeats() {
        return code == DELETE;
    }
}
