package tw.zhuyin.keyboard;

import java.io.FileInputStream;
import java.util.List;

/** Plain-JVM check of syllable splitting and candidate ranking. Run via test.sh. */
public class LogicTest {
    static Dictionary d;
    static int fails;

    static List<Candidate> type(String keys) {
        Composer c = new Composer();
        for (char ch : keys.toCharArray()) c.add(ch);
        return d.candidates(c);
    }

    static void show(String keys, String expectFirst) {
        Composer c = new Composer();
        for (char ch : keys.toCharArray()) c.add(ch);
        long t0 = System.nanoTime();
        List<Candidate> cs = d.candidates(c);
        long ms = (System.nanoTime() - t0) / 1000000;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(10, cs.size()); i++) sb.append(cs.get(i).text).append('/').append(cs.get(i).consume).append(' ');
        String first = cs.isEmpty() ? "" : cs.get(0).text;
        boolean ok = expectFirst == null || first.equals(expectFirst);
        if (!ok) fails++;
        System.out.println((ok ? "OK  " : "FAIL") + " [" + c.display() + "] syl=" + c.size() + " " + ms + "ms  n=" + cs.size() + " : " + sb);
    }

    static void halfWidthRules() {
        check("half: ascii forms", Layouts.toHalf("，？！：；（）～－／＄＠").equals(",?!:;()~-/$@"));
        check("half: 。 becomes .", Layouts.toHalf("。").equals("."));
        check("half: no ascii twin stays", Layouts.toHalf("、「」『』…—《》").equals("、「」『』…—《》"));
        check("half: ascii untouched", Layouts.toHalf("abc,.").equals("abc,."));
        check("default 123 page is half-width", labels(Layouts.symbols(true, false)).contains(",")
                && !labels(Layouts.symbols(true, false)).contains("，"));
        check("full-width page", labels(Layouts.symbols(true, true)).contains("，"));
        check("width key shows current", labels(Layouts.symbols(true, false)).contains("半形")
                && labels(Layouts.symbols2(true, true)).contains("全形"));
        check("english page has no width key", !labels(Layouts.symbols(false, false)).contains("半形"));
        for (KeyboardLayout l : new KeyboardLayout[]{Layouts.symbols(true, false), Layouts.symbols(true, true),
                Layouts.symbols2(true, false), Layouts.symbols2(true, true)}) {
            for (int r = 0; r < 3; r++) {
                float u = 0;
                for (Key k : l.rows.get(r).keys) u += k.units;
                check(l.name + " row " + r + " fills the width", Math.abs(u - l.units) < 0.01f);
            }
        }
    }

    static String labels(KeyboardLayout l) {
        StringBuilder b = new StringBuilder();
        for (KeyboardLayout.Row r : l.rows) for (Key k : r.keys) if (k.label != null) b.append(k.label).append(' ');
        return b.toString();
    }

    static void check(String what, boolean ok) {
        if (!ok) fails++;
        System.out.println((ok ? "OK  " : "FAIL") + " " + what);
    }

    static Candidate find(List<Candidate> cs, String text, int consume) {
        for (Candidate c : cs) if (c.text.equals(text) && c.consume == consume) return c;
        throw new AssertionError("no candidate " + text);
    }

    public static void main(String[] a) throws Exception {
        halfWidthRules();
        d = Dictionary.forTest(new FileInputStream(a[0] + "/dict.txt"), new FileInputStream(a[0] + "/assoc.txt"));
        show("ㄆ", "品");
        show("ㄆㄧㄣˇ", "品");
        show("ㄋㄧˇㄏㄠˇ", "你好");
        show("ㄋㄧㄏㄠ", "你好");
        show("ㄋㄏ", null);
        show("ㄨㄛˇㄇㄣ˙", "我們");
        show("ㄊㄞˊㄨㄢ", "台灣");
        show("ㄐㄧㄣㄊㄧㄢㄊㄧㄢㄑㄧˋㄏㄣˇㄏㄠˇ", null);
        show("ㄨㄛˇㄒㄧㄤˇㄔ", null);
        show("ㄉㄜ˙", "的");
        show("ㄓ", null);
        show("ㄧㄣˊㄏㄤˊ", "銀行");
        show("ㄅˊ", null);
        // space = tone 1; a complete toneless syllable must not jump to a longer one (ㄒㄧ -> 行)
        show("ㄒㄧ", "西");
        show("ㄒㄧˉ", "西");
        show("ㄒㄧˉㄍㄨㄢˇ", "吸管");
        show("ㄒㄧㄍㄨㄢˋ", "習慣");
        // all exact ㄋㄧ characters come before longer syllables like 年 (ㄋㄧㄢ)
        List<Candidate> ni = type("ㄋㄧ");
        int firstLonger = -1, lastExact = -1;
        for (int i = 0; i < ni.size(); i++) {
            String r = ni.get(i).reading;
            boolean exact = r != null && r.startsWith("ㄋㄧ|");
            if (exact) lastExact = i;
            else if (firstLonger < 0) firstLonger = i;
        }
        System.out.println("ㄋㄧ: exact up to #" + lastExact + ", first longer #" + firstLonger + " " + ni.get(firstLonger).text);
        check("exact ㄋㄧ before ㄋㄧㄢ/ㄋㄧㄡ", firstLonger > lastExact);
        // new word learnt from parts picked one by one: 阿 + 凱
        show("ㄚㄎㄞˇ", null);
        Candidate p1 = find(type("ㄚㄎㄞˇ"), "阿", 1);
        Candidate p2 = find(type("ㄎㄞˇ"), "凱", 1);
        java.util.ArrayList<String> rd = new java.util.ArrayList<>();
        rd.add(p1.reading); rd.add(p2.reading);
        System.out.println("readings: " + rd);
        d.learnPhrase("阿凱", rd);
        show("ㄚㄎㄞˇ", "阿凱");
        show("ㄚㄎㄞ", "阿凱");
        // custom word with zhuyin, tones omitted -> any tone matches
        check("add 小蕙", d.addUserWord("小蕙", "ㄒㄧㄠ ㄏㄨㄟ") == null);
        show("ㄒㄧㄠˇㄏㄨㄟˋ", "小蕙");
        show("ㄒㄧㄠㄏㄨㄟ", "小蕙");
        check("bad zhuyin rejected", d.addUserWord("小蕙", "ㄒㄧㄠ") != null);
        // pair picked separately twice -> new word
        Candidate q1 = find(type("ㄌㄠˇ"), "老", 1);
        Candidate q2 = find(type("ㄑㄧㄢˊ"), "錢", 1);
        d.learnPair("老", q1.reading, "錢", q2.reading);
        check("pair not learnt after once", !"老錢".equals(type("ㄌㄠˇㄑㄧㄢˊ").get(0).text));
        d.learnPair("老", q1.reading, "錢", q2.reading);
        show("ㄌㄠˇㄑㄧㄢˊ", "老錢");
        // backup / restore / forget
        String backup = d.exportUser();
        check("forget", d.forget("老錢"));
        check("forgotten", !"老錢".equals(type("ㄌㄠˇㄑㄧㄢˊ").get(0).text));
        check("import", d.importUser(backup) > 0);
        show("ㄌㄠˇㄑㄧㄢˊ", "老錢");
        check("list has 小蕙", d.userWords().get(0).custom);
        // learning
        d.learn("妳好"); d.learn("妳好");
        show("ㄋㄧˇㄏㄠˇ", "妳好");
        String[] as = d.associations("我");
        System.out.println("assoc(我): " + (as == null ? "null" : String.join(" ", as)));
        // composer splitting
        Composer c = new Composer();
        for (char ch : "ㄓㄨㄥㄨㄣˊ".toCharArray()) c.add(ch);
        System.out.println("split: " + c.size() + " " + c.signature());
        c.backspace(); c.backspace();
        System.out.println("after 2 backspace: " + c.display());
        System.out.println(fails == 0 ? "ALL OK" : ("FAILURES: " + fails));
    }
}
