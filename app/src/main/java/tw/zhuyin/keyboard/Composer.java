package tw.zhuyin.keyboard;

import java.util.ArrayList;

/**
 * Holds the zhuyin being typed, split automatically into syllables.
 * A syllable is [initial][medial][final][tone]; a tone always closes it.
 */
final class Composer {
    static final String INITIALS = "ㄅㄆㄇㄈㄉㄊㄋㄌㄍㄎㄏㄐㄑㄒㄓㄔㄕㄖㄗㄘㄙ";
    static final String MEDIALS = "ㄧㄨㄩ";
    static final String FINALS = "ㄚㄛㄜㄝㄞㄟㄠㄡㄢㄣㄤㄥㄦ";
    /** Tone marks; index + 1 = tone number. Tone 1 (ˉ) is typed with the space key. */
    static final String TONES = "ˉˊˇˋ˙";

    static final int MAX_SYLLABLES = 12;

    static final int KIND_NONE = 0, KIND_INITIAL = 1, KIND_MEDIAL = 2, KIND_FINAL = 3, KIND_TONE = 4;

    static int kindOf(int c) {
        if (c <= 0 || c > 0xFFFF) return KIND_NONE;
        char ch = (char) c;
        if (INITIALS.indexOf(ch) >= 0) return KIND_INITIAL;
        if (MEDIALS.indexOf(ch) >= 0) return KIND_MEDIAL;
        if (FINALS.indexOf(ch) >= 0) return KIND_FINAL;
        if (TONES.indexOf(ch) >= 0) return KIND_TONE;
        return KIND_NONE;
    }

    static boolean isZhuyin(int c) {
        return kindOf(c) != KIND_NONE;
    }

    static final class Syl {
        char ini, med, fin;
        int tone; // 0 = not typed, 1..5

        String body() {
            StringBuilder sb = new StringBuilder(3);
            if (ini != 0) sb.append(ini);
            if (med != 0) sb.append(med);
            if (fin != 0) sb.append(fin);
            return sb.toString();
        }

        String display() {
            String b = body();
            if (tone >= 1) return b + TONES.charAt(tone - 1);
            return b;
        }

        boolean isEmpty() {
            return ini == 0 && med == 0 && fin == 0 && tone == 0;
        }
    }

    private final ArrayList<Syl> syls = new ArrayList<>();

    int size() {
        return syls.size();
    }

    boolean isEmpty() {
        return syls.isEmpty();
    }

    Syl get(int i) {
        return syls.get(i);
    }

    void clear() {
        syls.clear();
    }

    private Syl open() {
        if (syls.isEmpty()) return null;
        Syl s = syls.get(syls.size() - 1);
        return s.tone == 0 ? s : null;
    }

    private Syl newSyl() {
        if (syls.size() >= MAX_SYLLABLES) return null;
        Syl s = new Syl();
        syls.add(s);
        return s;
    }

    /** Returns true if the symbol was accepted. */
    boolean add(char c) {
        int kind = kindOf(c);
        Syl cur = open();
        switch (kind) {
            case KIND_TONE: {
                if (cur == null || cur.body().isEmpty()) return false;
                cur.tone = TONES.indexOf(c) + 1;
                return true;
            }
            case KIND_INITIAL: {
                Syl s = (cur != null && cur.isEmpty()) ? cur : newSyl();
                if (s == null) return false;
                s.ini = c;
                return true;
            }
            case KIND_MEDIAL: {
                Syl s = (cur != null && cur.med == 0 && cur.fin == 0) ? cur : newSyl();
                if (s == null) return false;
                s.med = c;
                return true;
            }
            case KIND_FINAL: {
                Syl s = (cur != null && cur.fin == 0) ? cur : newSyl();
                if (s == null) return false;
                s.fin = c;
                return true;
            }
            default:
                return false;
        }
    }

    boolean backspace() {
        if (syls.isEmpty()) return false;
        Syl s = syls.get(syls.size() - 1);
        if (s.tone != 0) s.tone = 0;
        else if (s.fin != 0) s.fin = 0;
        else if (s.med != 0) s.med = 0;
        else s.ini = 0;
        if (s.isEmpty()) syls.remove(syls.size() - 1);
        return true;
    }

    /** Last syllable has sounds but no tone yet. */
    boolean lastIsOpen() {
        if (syls.isEmpty()) return false;
        Syl s = syls.get(syls.size() - 1);
        return s.tone == 0 && !s.body().isEmpty();
    }

    String lastBody() {
        return syls.isEmpty() ? "" : syls.get(syls.size() - 1).body();
    }

    /** Text to commit when the user gives up on conversion: tone 1 is unmarked. */
    String raw() {
        StringBuilder sb = new StringBuilder();
        for (Syl s : syls) sb.append(s.tone == 1 ? s.body() : s.display());
        return sb.toString();
    }

    boolean lastHasTone() {
        return !syls.isEmpty() && syls.get(syls.size() - 1).tone != 0;
    }

    void removeFirst(int k) {
        for (int i = 0; i < k && !syls.isEmpty(); i++) syls.remove(0);
    }

    String display() {
        StringBuilder sb = new StringBuilder();
        for (Syl s : syls) sb.append(s.display());
        return sb.toString();
    }

    /** Cheap signature to memoize lookups. */
    String signature() {
        StringBuilder sb = new StringBuilder();
        for (Syl s : syls) sb.append(s.body()).append(s.tone).append(' ');
        return sb.toString();
    }
}
