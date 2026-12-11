package tw.zhuyin.keyboard;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Zhuyin dictionary (data derived from McBopomofo, MIT license).
 *
 * dict.txt line: toneless-reading \t (word \t tones \t freq)*
 * Supports toneless input, abbreviated / partial syllables (prefix matching),
 * whole-sentence conversion and simple user learning.
 */
final class Dictionary {
    private static final String TAG = "ZhuyinDict";
    private static final int MAX_COMBOS = 4000;
    private static final int MAX_SPAN = 6;
    private static final double LN_TOTAL = Math.log(1e7);
    private static final String USER_FILE = "user_freq.txt";
    private static final String PHRASE_FILE = "user_phrases.txt";
    /** Base frequency of a phrase the user taught by picking its parts one by one. */
    private static final int USER_PHRASE_FREQ = 3000;
    /** Score penalty per syllable completed from a prefix. */
    // Typed part is already a syllable (ㄋㄧ -> ㄋㄧㄢ 年): list all exact matches first.
    private static final double EXTEND_PENALTY_VALID = 20.0;
    private static final double EXTEND_PENALTY_PARTIAL = 0.8; // abbreviation (ㄅ -> ㄅㄚ)

    private static Dictionary sInstance;

    static synchronized Dictionary get(Context ctx) {
        if (sInstance == null) {
            sInstance = new Dictionary(ctx.getApplicationContext());
        }
        return sInstance;
    }

    static final class Entry {
        final String word;
        final String tones;
        final int freq;

        Entry(String word, String tones, int freq) {
            this.word = word;
            this.tones = tones;
            this.freq = freq;
        }
    }

    static final class Match {
        final String word;
        final double score;
        final String key;   // toneless reading actually matched, syllables separated by ' '
        final String tones; // tone digits of the matched entry

        Match(String word, double score, String key, String tones) {
            this.word = word;
            this.score = score;
            this.key = key;
            this.tones = tones;
        }

        String reading() {
            return key + "|" + tones;
        }
    }

    private final Context ctx;
    private final HashMap<String, String> map = new HashMap<>(160000);
    private final HashMap<Character, String[]> assoc = new HashMap<>(4000);
    private final HashSet<String> sylSet = new HashSet<>(512);
    private String[] syllables = new String[0];
    private final HashMap<String, Integer> user = new HashMap<>();
    /** User phrases: toneless key -> entries. */
    private final HashMap<String, ArrayList<Entry>> phrases = new HashMap<>();
    /** Adjacent separate picks seen once; promoted to a phrase the second time. */
    private final HashMap<String, Integer> pairs = new HashMap<>();
    private int userDirty;
    private volatile boolean ready;

    private final LinkedHashMap<String, Entry[]> parseCache =
            new LinkedHashMap<String, Entry[]>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Dictionary.Entry[]> e) {
                    return size() > 600;
                }
            };

    /** For JVM tests: loads synchronously from streams, no Android context. */
    static Dictionary forTest(java.io.InputStream dict, java.io.InputStream assocIn) {
        Dictionary d = new Dictionary(null, false);
        d.loadFrom(dict, assocIn, null, null);
        return d;
    }

    private Dictionary(Context ctx, boolean unused) {
        this.ctx = ctx;
    }

    private Dictionary(Context ctx) {
        this.ctx = ctx;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                load();
            }
        }, "zhuyin-dict-load");
        t.setPriority(Thread.NORM_PRIORITY);
        t.start();
    }

    boolean isReady() {
        return ready;
    }

    private void load() {
        java.io.InputStream d = null, a = null;
        try {
            d = ctx.getAssets().open("dict.txt");
            a = ctx.getAssets().open("assoc.txt");
        } catch (Exception e) {
            log("open assets", e);
        }
        loadFrom(d, a, new File(ctx.getFilesDir(), USER_FILE), new File(ctx.getFilesDir(), PHRASE_FILE));
    }

    private static void log(String msg, Throwable e) {
        try {
            if (e != null) Log.e(TAG, msg, e);
            else Log.i(TAG, msg);
        } catch (Throwable ignored) {
            // JVM tests: android.util.Log is a stub
        }
    }

    private void loadFrom(java.io.InputStream dictIn, java.io.InputStream assocIn, File f, File pf) {
        long t0 = System.currentTimeMillis();
        HashMap<String, String> m = new HashMap<>(160000);
        HashSet<String> syl = new HashSet<>(512);
        if (dictIn != null) try (BufferedReader r = new BufferedReader(
                new InputStreamReader(dictIn, "UTF-8"), 1 << 16)) {
            String line;
            while ((line = r.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab <= 0) continue;
                String key = line.substring(0, tab);
                m.put(key, line.substring(tab + 1));
                if (key.indexOf(' ') < 0) syl.add(key);
            }
        } catch (Exception e) {
            log("load dict", e);
        }
        HashMap<Character, String[]> a = new HashMap<>(4000);
        if (assocIn != null) try (BufferedReader r = new BufferedReader(
                new InputStreamReader(assocIn, "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab != 1) continue;
                a.put(line.charAt(0), line.substring(tab + 1).split(" "));
            }
        } catch (Exception e) {
            log("load assoc", e);
        }
        HashMap<String, Integer> u = new HashMap<>();
        if (f != null && f.exists()) {
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
                String line;
                while ((line = r.readLine()) != null) {
                    int tab = line.indexOf('\t');
                    if (tab <= 0) continue;
                    try {
                        u.put(line.substring(0, tab), Integer.parseInt(line.substring(tab + 1)));
                    } catch (NumberFormatException ignored) {
                    }
                }
            } catch (Exception e) {
                log("load user", e);
            }
        }
        HashMap<String, ArrayList<Entry>> ph = new HashMap<>();
        if (pf != null && pf.exists()) {
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(new FileInputStream(pf), "UTF-8"))) {
                String line;
                while ((line = r.readLine()) != null) {
                    String[] p = line.split("\t");
                    if (p.length < 3) continue;
                    addPhraseEntry(ph, p[0], p[1], p[2]);
                }
            } catch (Exception e) {
                log("load phrases", e);
            }
        }
        String[] sorted = syl.toArray(new String[0]);
        Arrays.sort(sorted);
        synchronized (this) {
            map.putAll(m);
            assoc.putAll(a);
            sylSet.addAll(syl);
            syllables = sorted;
            user.putAll(u);
            phrases.putAll(ph);
        }
        ready = true;
        log("loaded " + m.size() + " readings in " + (System.currentTimeMillis() - t0) + "ms", null);
    }

    // ---------------------------------------------------------------- user learning

    synchronized void learn(String word) {
        if (word == null || word.isEmpty()) return;
        Integer c = user.get(word);
        user.put(word, c == null ? 1 : Math.min(c + 1, 1000));
        userDirty++;
        if (userDirty >= 15) saveUser();
    }

    synchronized void saveUser() {
        if (userDirty == 0 || ctx == null) return;
        userDirty = 0;
        final HashMap<String, Integer> copy = new HashMap<>(user);
        new Thread(new Runnable() {
            @Override
            public void run() {
                File tmp = new File(ctx.getFilesDir(), USER_FILE + ".tmp");
                try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8")) {
                    for (Map.Entry<String, Integer> e : copy.entrySet()) {
                        w.write(e.getKey());
                        w.write('\t');
                        w.write(String.valueOf(e.getValue()));
                        w.write('\n');
                    }
                } catch (Exception e) {
                    log("save user", e);
                    return;
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.renameTo(new File(ctx.getFilesDir(), USER_FILE));
            }
        }).start();
    }

    synchronized void clearUser() {
        user.clear();
        phrases.clear();
        pairs.clear();
        userDirty = 0;
        if (ctx == null) return;
        //noinspection ResultOfMethodCallIgnored
        new File(ctx.getFilesDir(), USER_FILE).delete();
        //noinspection ResultOfMethodCallIgnored
        new File(ctx.getFilesDir(), PHRASE_FILE).delete();
    }

    private static boolean addPhraseEntry(HashMap<String, ArrayList<Entry>> ph,
                                          String key, String word, String tones) {
        ArrayList<Entry> l = ph.get(key);
        if (l == null) {
            l = new ArrayList<>(1);
            ph.put(key, l);
        }
        for (Entry e : l) if (e.word.equals(word)) return false;
        l.add(new Entry(word, tones, USER_PHRASE_FREQ));
        return true;
    }

    /**
     * Learns a new word the user built by picking its parts one by one
     * (e.g. 阿 + 凱 -> 阿凱), so next time it comes up as one candidate.
     *
     * @param readings one "key|tones" per part, as in {@link Candidate#reading}
     */
    synchronized void learnPhrase(String word, List<String> readings) {
        if (word == null || readings == null || readings.isEmpty()) return;
        StringBuilder key = new StringBuilder();
        StringBuilder tones = new StringBuilder();
        for (String r : readings) {
            if (r == null) return;
            int bar = r.indexOf('|');
            if (bar <= 0) return;
            if (key.length() > 0) key.append(' ');
            key.append(r, 0, bar);
            tones.append(r, bar + 1, r.length());
        }
        int syl = key.toString().split(" ").length;
        if (syl < 2) return;
        storeWord(word, key.toString(), tones.toString(), 1);
    }

    /** Adds word under key/tones (or just ranks it up if the dictionary already has it). */
    private boolean storeWord(String word, String key, String tones, int minCount) {
        int syl = key.split(" ").length;
        if (syl > MAX_SPAN || syl != word.codePointCount(0, word.length()) || tones.length() != syl) {
            return false;
        }
        boolean inDict = false;
        Entry[] dictEntries = parse(key);
        if (dictEntries != null) {
            for (Entry e : dictEntries) if (e.word.equals(word)) inDict = true;
        }
        if (!inDict) {
            removeFromPhrases(word, key); // replaces an older entry with other tones
            addPhraseEntry(phrases, key, word, tones);
            savePhrases();
        }
        Integer c = user.get(word);
        int now = c == null ? 0 : c;
        user.put(word, Math.min(1000, Math.max(now + 1, minCount)));
        userDirty++;
        saveUser();
        return true;
    }

    private boolean removeFromPhrases(String word, String onlyKey) {
        boolean removed = false;
        java.util.Iterator<Map.Entry<String, ArrayList<Entry>>> it = phrases.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, ArrayList<Entry>> e = it.next();
            if (onlyKey != null && !onlyKey.equals(e.getKey())) continue;
            java.util.Iterator<Entry> li = e.getValue().iterator();
            while (li.hasNext()) {
                if (li.next().word.equals(word)) {
                    li.remove();
                    removed = true;
                }
            }
            if (e.getValue().isEmpty()) it.remove();
        }
        return removed;
    }

    /**
     * Two words picked one right after the other in separate compositions (阿, then 凱).
     * The second time the same pair shows up it becomes a new word.
     */
    synchronized void learnPair(String w1, String r1, String w2, String r2) {
        if (w1 == null || w2 == null || r1 == null || r2 == null) return;
        String word = w1 + w2;
        int len = word.codePointCount(0, word.length());
        if (len < 2 || len > 4) return;
        String k = word + "\t" + r1 + "\t" + r2;
        Integer c = pairs.get(k);
        if (c == null) {
            if (pairs.size() > 3000) pairs.clear();
            pairs.put(k, 1);
            return;
        }
        pairs.remove(k);
        ArrayList<String> rd = new ArrayList<>(2);
        rd.add(r1);
        rd.add(r2);
        learnPhrase(word, rd);
    }

    /**
     * Word typed by the user in the "my words" screen, with its zhuyin
     * ("ㄚ ㄎㄞˇ", tones optional). Returns null on success, else a message.
     */
    synchronized String addUserWord(String word, String zhuyin) {
        if (!ready) return "詞庫載入中,請稍候";
        word = word == null ? "" : word.trim();
        if (word.isEmpty()) return "請輸入詞";
        Composer c = new Composer();
        for (char ch : zhuyin.toCharArray()) {
            if (Character.isWhitespace(ch) || ch == ',' || ch == '，' || ch == '、') continue;
            if (!c.add(ch)) return "注音只能有注音符號和聲調";
        }
        int n = word.codePointCount(0, word.length());
        if (c.size() != n) return "「" + word + "」有 " + n + " 個字,注音卻有 " + c.size() + " 個音";
        if (n > MAX_SPAN) return "最多 " + MAX_SPAN + " 個字";
        StringBuilder key = new StringBuilder(), tones = new StringBuilder();
        for (int i = 0; i < n; i++) {
            Composer.Syl sy = c.get(i);
            if (!sylSet.contains(sy.body())) return "「" + sy.display() + "」不是完整的注音";
            if (i > 0) key.append(' ');
            key.append(sy.body());
            tones.append(sy.tone);
        }
        return storeWord(word, key.toString(), tones.toString(), 20) ? null : "無法加入";
    }

    /** Forgets everything learnt about a word. Returns false if nothing was learnt. */
    synchronized boolean forget(String word) {
        if (word == null) return false;
        boolean removed = user.remove(word) != null;
        if (removeFromPhrases(word, null)) {
            removed = true;
            savePhrases();
        }
        if (removed) {
            userDirty++;
            saveUser();
            if (user.isEmpty() && ctx != null) {
                //noinspection ResultOfMethodCallIgnored
                new File(ctx.getFilesDir(), USER_FILE).delete();
            }
        }
        return removed;
    }

    static final class UserWord {
        final String word, zhuyin;
        final int count;
        final boolean custom; // not in the built-in dictionary

        UserWord(String word, String zhuyin, int count, boolean custom) {
            this.word = word;
            this.zhuyin = zhuyin;
            this.count = count;
            this.custom = custom;
        }
    }

    private static String zhuyinOf(String key, String tones) {
        String[] sy = key.split(" ");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < sy.length; i++) {
            if (i > 0) sb.append(' ');
            sb.append(sy[i]);
            int t = i < tones.length() ? tones.charAt(i) - '0' : 0;
            if (t >= 2 && t <= 5) sb.append(Composer.TONES.charAt(t - 1));
        }
        return sb.toString();
    }

    /** New words first, then learnt words by how often they were picked. */
    synchronized List<UserWord> userWords() {
        ArrayList<UserWord> out = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();
        for (Map.Entry<String, ArrayList<Entry>> e : phrases.entrySet()) {
            for (Entry en : e.getValue()) {
                if (!seen.add(en.word)) continue;
                Integer c = user.get(en.word);
                out.add(new UserWord(en.word, zhuyinOf(e.getKey(), en.tones), c == null ? 0 : c, true));
            }
        }
        ArrayList<UserWord> learnt = new ArrayList<>();
        for (Map.Entry<String, Integer> e : user.entrySet()) {
            if (!seen.contains(e.getKey())) learnt.add(new UserWord(e.getKey(), "", e.getValue(), false));
        }
        Comparator<UserWord> byCount = new Comparator<UserWord>() {
            @Override
            public int compare(UserWord a, UserWord b) {
                return b.count != a.count ? b.count - a.count : a.word.compareTo(b.word);
            }
        };
        Collections.sort(out, byCount);
        Collections.sort(learnt, byCount);
        out.addAll(learnt);
        return out;
    }

    /** Plain-text backup of everything learnt (to copy to the clipboard). */
    synchronized String exportUser() {
        StringBuilder sb = new StringBuilder("#zhuyin-keyboard-user v1\n");
        for (Map.Entry<String, ArrayList<Entry>> e : phrases.entrySet()) {
            for (Entry en : e.getValue()) {
                sb.append("P\t").append(e.getKey()).append('\t').append(en.word).append('\t')
                        .append(en.tones).append('\n');
            }
        }
        for (Map.Entry<String, Integer> e : user.entrySet()) {
            sb.append("W\t").append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        }
        return sb.toString();
    }

    /** Merges a backup made by {@link #exportUser()}. Returns the number of lines used, or -1. */
    synchronized int importUser(String text) {
        if (text == null || !text.startsWith("#zhuyin-keyboard-user")) return -1;
        int n = 0;
        for (String line : text.split("\n")) {
            String[] p = line.split("\t");
            try {
                if (p.length == 4 && p[0].equals("P")) {
                    int syl = p[1].split(" ").length;
                    if (syl == p[3].length() && syl == p[2].codePointCount(0, p[2].length())
                            && addPhraseEntry(phrases, p[1], p[2], p[3])) n++;
                } else if (p.length == 3 && p[0].equals("W")) {
                    int c = Math.min(1000, Integer.parseInt(p[2]));
                    Integer old = user.get(p[1]);
                    if (old == null || old < c) user.put(p[1], c);
                    n++;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        userDirty++;
        saveUser();
        savePhrases();
        return n;
    }

    private void savePhrases() {
        if (ctx == null) return;
        final StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, ArrayList<Entry>> e : phrases.entrySet()) {
            for (Entry en : e.getValue()) {
                sb.append(e.getKey()).append('\t').append(en.word).append('\t')
                        .append(en.tones).append('\n');
            }
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                File tmp = new File(ctx.getFilesDir(), PHRASE_FILE + ".tmp");
                try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8")) {
                    w.write(sb.toString());
                } catch (Exception e) {
                    log("save phrases", e);
                    return;
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.renameTo(new File(ctx.getFilesDir(), PHRASE_FILE));
            }
        }).start();
    }

    synchronized int userPhraseCount() {
        int n = 0;
        for (ArrayList<Entry> l : phrases.values()) n += l.size();
        return n;
    }

    private double boost(String word) {
        Integer c = user.get(word);
        return c == null ? 0 : 1.5 + 3.0 * Math.log(1 + c);
    }

    // ---------------------------------------------------------------- lookup

    private Entry[] parse(String key) {
        Entry[] cached = parseCache.get(key);
        if (cached != null) return cached;
        String raw = map.get(key);
        if (raw == null) return null;
        String[] p = raw.split("\t");
        Entry[] out = new Entry[p.length / 3];
        for (int i = 0; i + 2 < p.length; i += 3) {
            int fq;
            try {
                fq = Integer.parseInt(p[i + 2]);
            } catch (NumberFormatException e) {
                fq = 0;
            }
            out[i / 3] = new Entry(p[i], p[i + 1], fq);
        }
        parseCache.put(key, out);
        return out;
    }

    /** Toneless syllables that may match the typed syllable. */
    private List<String> expand(Composer.Syl s, boolean last) {
        String body = s.body();
        boolean valid = sylSet.contains(body);
        ArrayList<String> out = new ArrayList<>();
        if (body.isEmpty()) return out;
        if (valid && (s.tone != 0 || !last)) {
            out.add(body);
            return out;
        }
        if (!valid && s.tone != 0) return out;
        if (valid) out.add(body);
        int i = Arrays.binarySearch(syllables, body);
        if (i < 0) i = -i - 1;
        for (; i < syllables.length && syllables[i].startsWith(body); i++) {
            if (!syllables[i].equals(body)) out.add(syllables[i]);
        }
        return out;
    }

    /** All words for syllables [from, to), best first, de-duplicated. */
    private List<Match> lookup(Composer c, int from, int to, List<List<String>> exp) {
        int n = to - from;
        long combos = 1;
        for (int i = from; i < to; i++) {
            int sz = exp.get(i).size();
            if (sz == 0) return Collections.emptyList();
            combos *= sz;
            if (combos > MAX_COMBOS && n > 1) return Collections.emptyList();
        }
        HashMap<String, Match> best = new HashMap<>();
        double[] penalty = new double[n];
        for (int i = 0; i < n; i++) {
            penalty[i] = sylSet.contains(c.get(from + i).body())
                    ? EXTEND_PENALTY_VALID : EXTEND_PENALTY_PARTIAL;
        }
        int[] idx = new int[n];
        StringBuilder sb = new StringBuilder();
        while (true) {
            sb.setLength(0);
            double extended = 0;
            for (int i = 0; i < n; i++) {
                if (i > 0) sb.append(' ');
                String sy = exp.get(from + i).get(idx[i]);
                sb.append(sy);
                if (!sy.equals(c.get(from + i).body())) extended += penalty[i];
            }
            String key = sb.toString();
            Entry[] entries = parse(key);
            if (entries != null) {
                for (Entry e : entries) consider(best, c, from, key, e, extended);
            }
            ArrayList<Entry> mine = phrases.get(key);
            if (mine != null) {
                for (Entry e : mine) consider(best, c, from, key, e, extended);
            }
            // advance odometer
            int k = n - 1;
            while (k >= 0) {
                idx[k]++;
                if (idx[k] < exp.get(from + k).size()) break;
                idx[k] = 0;
                k--;
            }
            if (k < 0) break;
        }
        ArrayList<Match> out = new ArrayList<>(best.values());
        Collections.sort(out, new Comparator<Match>() {
            @Override
            public int compare(Match a, Match b) {
                return Double.compare(b.score, a.score);
            }
        });
        return out;
    }

    private void consider(HashMap<String, Match> best, Composer c, int from, String key,
                          Entry e, double extended) {
        if (!tonesMatch(c, from, e.tones)) return;
        double score = Math.log(e.freq + 1) + boost(e.word) - extended;
        Match prev = best.get(e.word);
        if (prev == null || prev.score < score) best.put(e.word, new Match(e.word, score, key, e.tones));
    }

    private static boolean tonesMatch(Composer c, int from, String tones) {
        for (int i = 0; i < tones.length(); i++) {
            int t = c.get(from + i).tone;
            int want = tones.charAt(i) - '0';
            if (t != 0 && want != 0 && want != t) return false; // '0' = any tone (user words)
        }
        return true;
    }

    // ---------------------------------------------------------------- public API

    synchronized List<Candidate> candidates(Composer c) {
        ArrayList<Candidate> out = new ArrayList<>();
        if (!ready || c.isEmpty()) return out;
        int n = c.size();
        List<List<String>> exp = new ArrayList<>(n);
        for (int i = 0; i < n; i++) exp.add(expand(c.get(i), i == n - 1));

        HashMap<Integer, List<Match>> memo = new HashMap<>();
        HashSet<String> seen = new HashSet<>();

        List<Match> full = cached(memo, c, 0, n, exp);
        if (n >= 2) {
            Candidate sentence = sentence(c, exp, memo);
            if (sentence != null && (full.isEmpty() || !full.get(0).word.equals(sentence.text))) {
                out.add(sentence);
                seen.add(sentence.text + "#" + n);
            }
        }
        for (Match m : full) addWord(out, seen, m, n);
        for (int k = n - 1; k >= 1; k--) {
            List<Match> part = cached(memo, c, 0, k, exp);
            int limit = k == 1 ? 400 : 60;
            for (int i = 0; i < part.size() && i < limit; i++) addWord(out, seen, part.get(i), k);
        }
        if (out.size() > 500) return new ArrayList<>(out.subList(0, 500));
        return out;
    }

    private static void addWord(List<Candidate> out, HashSet<String> seen, Match m, int consume) {
        if (seen.add(m.word + "#" + consume)) {
            out.add(new Candidate(m.word, consume, Candidate.TYPE_WORD,
                    Collections.singletonList(m.word), m.word, m.reading()));
        }
    }

    private List<Match> cached(HashMap<Integer, List<Match>> memo, Composer c, int from, int to,
                               List<List<String>> exp) {
        Integer key = from * 100 + to;
        List<Match> r = memo.get(key);
        if (r == null) {
            r = lookup(c, from, to, exp);
            memo.put(key, r);
        }
        return r;
    }

    /** Best segmentation of the whole input (Viterbi over word log-probabilities). */
    private Candidate sentence(Composer c, List<List<String>> exp, HashMap<Integer, List<Match>> memo) {
        int n = c.size();
        double[] best = new double[n + 1];
        int[] back = new int[n + 1];
        String[] word = new String[n + 1];
        String[] reading = new String[n + 1];
        Arrays.fill(best, Double.NEGATIVE_INFINITY);
        best[0] = 0;
        for (int i = 1; i <= n; i++) {
            for (int j = Math.max(0, i - MAX_SPAN); j < i; j++) {
                if (best[j] == Double.NEGATIVE_INFINITY) continue;
                List<Match> ms = cached(memo, c, j, i, exp);
                String w, rd;
                double s;
                if (!ms.isEmpty()) {
                    w = ms.get(0).word;
                    rd = ms.get(0).reading();
                    s = ms.get(0).score - LN_TOTAL;
                } else if (i - j == 1) {
                    w = c.get(j).display();
                    rd = null;
                    s = -40;
                } else {
                    continue;
                }
                if (best[j] + s > best[i]) {
                    best[i] = best[j] + s;
                    back[i] = j;
                    word[i] = w;
                    reading[i] = rd;
                }
            }
        }
        if (best[n] == Double.NEGATIVE_INFINITY) return null;
        ArrayList<String> words = new ArrayList<>();
        StringBuilder keys = new StringBuilder(), tones = new StringBuilder();
        boolean known = true;
        for (int i = n; i > 0; i = back[i]) {
            words.add(0, word[i]);
            if (reading[i] == null) {
                known = false;
                continue;
            }
            int bar = reading[i].indexOf('|');
            if (keys.length() > 0) keys.insert(0, ' ');
            keys.insert(0, reading[i].substring(0, bar));
            tones.insert(0, reading[i].substring(bar + 1));
        }
        StringBuilder sb = new StringBuilder();
        for (String w : words) sb.append(w);
        return new Candidate(sb.toString(), n, Candidate.TYPE_WORD, words, sb.toString(),
                known ? keys + "|" + tones : null);
    }

    /** True if the toneless reading is a complete syllable (e.g. ㄒㄧ, not ㄅ). */
    synchronized boolean isSyllable(String body) {
        return sylSet.contains(body);
    }

    synchronized String[] associations(String committed) {
        if (!ready || committed == null || committed.isEmpty()) return null;
        return assoc.get(committed.charAt(committed.length() - 1));
    }
}
