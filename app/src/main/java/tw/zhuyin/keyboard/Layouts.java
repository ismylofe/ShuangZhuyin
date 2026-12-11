package tw.zhuyin.keyboard;

/** Key layouts modelled on the reference screenshots. */
final class Layouts {
    private Layouts() {}

    private static void chars(KeyboardLayout.Row r, String s, float units) {
        int i = 0;
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            String label = new String(Character.toChars(cp));
            r.keys.add(new Key(cp, label, units, Key.K_NORMAL, Key.I_NONE));
            i += Character.charCount(cp);
        }
    }

    private static void spacer(KeyboardLayout.Row r, float units) {
        r.keys.add(new Key(0, null, units, Key.K_SPACER, Key.I_NONE));
    }

    private static Key func(KeyboardLayout.Row r, int code, String label, float units, int icon) {
        Key k = new Key(code, label, units, Key.K_FUNC, icon);
        r.keys.add(k);
        return k;
    }

    private static void bottomRow(KeyboardLayout l, String lettersLabel, String spaceHint,
                                  float side, float space, float enter) {
        KeyboardLayout.Row r = l.row();
        if (lettersLabel == null) func(r, Key.SYMBOLS, "123", side, Key.I_NONE);
        else func(r, Key.LETTERS, lettersLabel, side, Key.I_NONE);
        func(r, Key.EMOJI, null, side, Key.I_EMOJI);
        Key sp = new Key(Key.SPACE, null, space, Key.K_NORMAL, Key.I_NONE);
        sp.hint = spaceHint;
        r.keys.add(sp);
        r.keys.add(new Key(Key.ENTER, null, enter, Key.K_ENTER, Key.I_RETURN));
        stripRow(l);
    }

    /** The globe / microphone strip under the keys. */
    private static void stripRow(KeyboardLayout l) {
        KeyboardLayout.Row r = l.row();
        r.heightFactor = 0.78f;
        r.keys.add(new Key(Key.GLOBE, null, 1.3f, Key.K_BARE, Key.I_GLOBE));
        spacer(r, l.units - 2.6f);
        r.keys.add(new Key(Key.MIC, null, 1.3f, Key.K_BARE, Key.I_MIC));
    }

    /** Two-page zhuyin, page 1: initials + medials. */
    static KeyboardLayout zhuyin1() {
        KeyboardLayout l = new KeyboardLayout("zh1", 9f);
        chars(l.row(), "ㄅㄆㄇㄈㄉㄊㄋㄌ", 1f);
        chars(l.row(), "ㄍㄎㄏㄐㄑㄒㄧㄨㄩ", 1f);
        KeyboardLayout.Row r = l.row();
        func(r, Key.SHIFT, null, 1f, Key.I_SHIFT);
        chars(r, "ㄓㄔㄕㄖㄗㄘㄙ", 1f);
        func(r, Key.DELETE, null, 1f, Key.I_DELETE);
        bottomRow(l, null, "注", 1.05f, 4.6f, 2.3f);
        return l;
    }

    /** Two-page zhuyin, page 2: finals + medials + tones. */
    static KeyboardLayout zhuyin2() {
        KeyboardLayout l = new KeyboardLayout("zh2", 9f);
        chars(l.row(), "ㄚㄛㄜㄝㄞㄟㄠㄡ", 1f);
        KeyboardLayout.Row r2 = l.row();
        spacer(r2, 1f);
        chars(r2, "ㄢㄣㄤㄥㄦㄧㄨㄩ", 1f);
        KeyboardLayout.Row r = l.row();
        func(r, Key.SHIFT, null, 1f, Key.I_SHIFT);
        spacer(r, 0.5f);
        chars(r, "ˊˇˋ˙", 1.5f);
        spacer(r, 0.5f);
        func(r, Key.DELETE, null, 1f, Key.I_DELETE);
        bottomRow(l, null, "注", 1.05f, 4.6f, 2.3f);
        return l;
    }

    /**
     * Standard Daqian (大千) zhuyin layout: all 37 symbols and the tone marks on one plane,
     * the same arrangement as PC zhuyin keyboards.
     */
    static KeyboardLayout daqian() {
        KeyboardLayout l = new KeyboardLayout("zh", 11f);
        chars(l.row(), "ㄅㄉˇˋㄓˊ˙ㄚㄞㄢㄦ", 1f);
        chars(l.row(), "ㄆㄊㄍㄐㄔㄗㄧㄛㄟㄣ", 1f);
        chars(l.row(), "ㄇㄋㄎㄑㄕㄘㄨㄜㄠㄤ", 1f);
        KeyboardLayout.Row r = l.row();
        chars(r, "ㄈㄌㄏㄒㄖㄙㄩㄝㄡㄥ", 1f);
        func(r, Key.DELETE, null, 1f, Key.I_DELETE);
        bottomRow(l, null, "注", 1.35f, 5.6f, 2.7f);
        return l;
    }

    static KeyboardLayout qwerty() {
        KeyboardLayout l = new KeyboardLayout("en", 10f);
        chars(l.row(), "qwertyuiop", 1f);
        chars(l.row(), "asdfghjkl", 1f);
        KeyboardLayout.Row r = l.row();
        func(r, Key.SHIFT, null, 1.15f, Key.I_SHIFT);
        spacer(r, 0.35f);
        chars(r, "zxcvbnm", 1f);
        spacer(r, 0.35f);
        func(r, Key.DELETE, null, 1.15f, Key.I_DELETE);
        bottomRow(l, null, "A", 1.2f, 5.1f, 2.5f);
        return l;
    }

    /**
     * Half-width form of Chinese punctuation: full-width ASCII forms (，？！：（ …) become plain
     * ASCII and 。 becomes "."; marks with no ASCII twin (、「」『』…—《》) stay as they are.
     */
    static String toHalf(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\uFF01' && c <= '\uFF5E') c = (char) (c - 0xFEE0);
            else if (c == '\u3002') c = '.';
            b.append(c);
        }
        return b.toString();
    }

    private static String width(String s, boolean full) {
        return full ? s : toHalf(s);
    }

    /** The 全形 / 半形 switch on the Chinese symbol pages; its label shows the current width. */
    private static void widthKey(KeyboardLayout.Row r, boolean full, float units) {
        func(r, Key.WIDTH, full ? "全形" : "半形", units, Key.I_NONE);
    }

    static KeyboardLayout symbols(boolean zh) {
        return symbols(zh, true);
    }

    /** "123" page. In Chinese mode {@code full} picks full-width or half-width punctuation. */
    static KeyboardLayout symbols(boolean zh, boolean full) {
        KeyboardLayout l = new KeyboardLayout(zh ? (full ? "zh_sym" : "zh_sym_half") : "en_sym", 10f);
        chars(l.row(), "1234567890", 1f);
        chars(l.row(), zh ? width("－／：；（）＄＠「」", full) : "-/:;()$&@\"", 1f);
        KeyboardLayout.Row r = l.row();
        if (zh) {
            func(r, Key.SYMBOLS2, "#+=", 1.2f, Key.I_NONE);
            widthKey(r, full, 1.2f);
            chars(r, width("。，、？！～…", full), 0.9f);
            func(r, Key.DELETE, null, 1.3f, Key.I_DELETE);
        } else {
            func(r, Key.SYMBOLS2, "#+=", 1.5f, Key.I_NONE);
            chars(r, ".,?!'", 1.4f);
            func(r, Key.DELETE, null, 1.5f, Key.I_DELETE);
        }
        bottomRow(l, zh ? "ㄅㄆㄇ" : "ABC", zh ? "注" : "A", 1.2f, 5.1f, 2.5f);
        return l;
    }

    static KeyboardLayout symbols2(boolean zh) {
        return symbols2(zh, true);
    }

    /** "#+=" page. */
    static KeyboardLayout symbols2(boolean zh, boolean full) {
        KeyboardLayout l = new KeyboardLayout(zh ? (full ? "zh_sym2" : "zh_sym2_half") : "en_sym2", 10f);
        chars(l.row(), zh ? width("【】《》〈〉＃％＊＋", full) : "[]{}#%^*+=", 1f);
        chars(l.row(), zh ? width("＝＿＼｜＜＞『』€¥", full) : "_\\|~<>€£¥•", 1f);
        KeyboardLayout.Row r = l.row();
        if (zh) {
            func(r, Key.SYMBOLS2, "123", 1.2f, Key.I_NONE);
            widthKey(r, full, 1.2f);
            chars(r, width("—·＆※“”°", full), 0.9f);
            func(r, Key.DELETE, null, 1.3f, Key.I_DELETE);
        } else {
            func(r, Key.SYMBOLS2, "123", 1.5f, Key.I_NONE);
            chars(r, ".,?!'", 1.4f);
            func(r, Key.DELETE, null, 1.5f, Key.I_DELETE);
        }
        bottomRow(l, zh ? "ㄅㄆㄇ" : "ABC", zh ? "注" : "A", 1.2f, 5.1f, 2.5f);
        return l;
    }
}
