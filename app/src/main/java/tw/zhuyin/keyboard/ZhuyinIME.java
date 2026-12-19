package tw.zhuyin.keyboard;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.inputmethodservice.InputMethodService;
import android.media.AudioManager;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.InputMethodSubtype;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** The input method service: wires keyboard, composer, dictionary and candidate UI together. */
public class ZhuyinIME extends InputMethodService implements KeyboardView.Listener,
        CandidateBar.Listener, CandidatePanel.Listener, EmojiPanel.Listener {

    private static final int LANG_ZH = 0, LANG_EN = 1;
    private static final int PANEL_KEYS = 0, PANEL_SYM = 1, PANEL_SYM2 = 2;
    private static final int CAND_IDLE = 0, CAND_WORDS = 1, CAND_ASSOC = 2;
    private static final String[] QUICK_PUNCT =
            {"，", "。", "、", "？", "！", "：", "；", "「", "」", "『", "』", "（", "）", "…", "—", "～"};

    private Dictionary dict;
    private SharedPreferences prefs;
    private final Composer composer = new Composer();

    private Theme theme;
    private LinearLayout root;
    private CandidateBar bar;
    private KeyboardView kv;
    private CandidatePanel candPanel;
    private EmojiPanel emojiPanel;

    private KeyboardLayout zh1, zh2, daqian, en, zhSym, zhSym2, enSym, enSym2;
    /** Chinese punctuation width: false = 半形 (default), true = 全形. */
    private boolean fullWidth;
    private int zhPage = 1;      // two-page layout: 1 initials, 2 finals/tones
    private boolean dualLayout = true, autoPage = true, simplified, scriptButton = true;
    private ChineseConverter converter, toTrad;

    private int prefLang = LANG_ZH;
    private int lang = LANG_ZH;
    private boolean forcedEnglish;
    private int panel = PANEL_KEYS;
    private String lastPackage;
    /** Zhuyin we last put in the editor as composing text. */
    private String shown = "";
    /** The editor may have lost the composing span around {@link #shown}. */
    private boolean regionLost;
    private int shift;             // 0 off, 1 once, 2 caps lock
    private long lastShiftTime;
    private long lastSpaceTime;

    private int candMode = CAND_IDLE;
    private List<Candidate> cands = new ArrayList<>();

    private boolean vibrate, sound, assocOn, learnOn;
    private Vibrator vibrator;
    private AudioManager audio;

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onCreate() {
        super.onCreate();
        DebugLog.init(this);
        DebugLog.log("onCreate sdk=" + Build.VERSION.SDK_INT + " " + Build.MANUFACTURER + " " + Build.MODEL);
        sRunning = new java.lang.ref.WeakReference<>(this);
        dict = Dictionary.get(this);
        prefs = Prefs.get(this);
        prefLang = "en".equals(prefs.getString(Prefs.LANG, "zh")) ? LANG_EN : LANG_ZH;
        lang = prefLang;
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        zh1 = Layouts.zhuyin1();
        zh2 = Layouts.zhuyin2();
        daqian = Layouts.daqian();
        en = Layouts.qwerty();
        fullWidth = prefs.getBoolean(Prefs.FULL_WIDTH, false);
        buildZhSymbols();
        enSym = Layouts.symbols(false);
        enSym2 = Layouts.symbols2(false);
    }

    @Override
    public void onDestroy() {
        if (voice != null) voice.cancel();
        super.onDestroy();
    }

    @Override
    public View onCreateInputView() {
        theme = Theme.current(this);
        viewHeightPct = Prefs.heightPct(this);
        viewFontPct = Prefs.fontPct(this);
        float fontScale = viewFontPct / 100f;
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.background);
        // targetSdk 35+: if the system lets the keyboard reach under the navigation bar,
        // keep our keys above it (no-op when the system already places the window above).
        SystemBars.pad(root, false, false);

        bar = new CandidateBar(this);
        bar.setFontScale(fontScale);
        bar.setTheme(theme);
        bar.setListener(this);
        root.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, bar.barHeight()));

        frame = new FrameLayout(this);
        globeMenu = null;
        kv = new KeyboardView(this);
        kv.setTheme(theme);
        kv.setScale(viewHeightPct / 100f, fontScale);
        kv.setListener(this);
        frame.addView(kv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        candPanel = new CandidatePanel(this);
        candPanel.setFontScale(fontScale);
        candPanel.setListener(this);
        candPanel.setVisibility(View.GONE);
        frame.addView(candPanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        emojiPanel = new EmojiPanel(this);
        emojiPanel.setListener(this);
        emojiPanel.setVisibility(View.GONE);
        frame.addView(emojiPanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.addView(frame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        refreshKeyboard();
        return root;
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;
    }

    @Override
    public void onStartInput(EditorInfo ei, boolean restarting) {
        super.onStartInput(ei, restarting);
        try {
            // The text field may come back without showing the keyboard: type the speech now.
            deliverVoice(ei);
        } catch (Throwable t) {
            DebugLog.error("onStartInput", t);
        }
    }

    @Override
    public void onStartInputView(EditorInfo ei, boolean restarting) {
        super.onStartInputView(ei, restarting);
        try {
            startInputViewInner(ei, restarting);
        } catch (Throwable t) {
            DebugLog.error("onStartInputView", t);
        }
    }

    private void startInputViewInner(EditorInfo ei, boolean restarting) {
        Theme t = Theme.current(this);
        if (theme == null || t.dark != theme.dark || root == null
                || viewHeightPct != Prefs.heightPct(this) || viewFontPct != Prefs.fontPct(this)) {
            setInputView(onCreateInputView());
        }
        loadPrefs();
        hideGlobeMenu();
        deliverVoice(ei);
        if (sStartVoiceOnReturn) {
            sStartVoiceOnReturn = false; // microphone was just allowed: start listening
            handler.postDelayed(startListeningLater, 250);
        }
        if (voice != null && voice.isListening()) {
            if (ei.packageName != null && ei.packageName.equals(voicePkg)) {
                // Some apps restart the field as soon as text appears: keep dictating into it.
                adoptVoiceComposing();
                refreshKeyboard();
                if (bar != null) bar.showVoice(voiceStatus);
                return;
            }
            cancelVoice();
        }

        // Many apps (e.g. Compose / Gemini) restart the input connection as soon as the field
        // goes from empty to non-empty. If our composing zhuyin is still right before the
        // cursor in the same field, keep composing instead of starting over.
        DebugLog.log("startInputView restarting=" + restarting + " pkg=" + ei.packageName
                + " field=" + ei.fieldId + " type=0x" + Integer.toHexString(ei.inputType)
                + " opts=0x" + Integer.toHexString(ei.imeOptions)
                + " sel=" + ei.initialSelStart + "," + ei.initialSelEnd + " comp=" + composer.size() + "syl");
        boolean resume = false;
        if (!composer.isEmpty() && ei.packageName != null && ei.packageName.equals(lastPackage)) {
            resume = canResume(restarting);
        }
        lastPackage = ei.packageName;
        if (resume) {
            DebugLog.log(" resume composing");
            regionLost = true;
            refreshKeyboard();
            updateComposing();
            return;
        }

        resetComposer(false);
        hidePanels();
        panel = PANEL_KEYS;
        shift = 0;
        forcedEnglish = false;
        lang = prefLang;

        int cls = ei.inputType & InputType.TYPE_MASK_CLASS;
        int var = ei.inputType & InputType.TYPE_MASK_VARIATION;
        if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
                || cls == InputType.TYPE_CLASS_DATETIME) {
            panel = PANEL_SYM;
        } else if (cls == InputType.TYPE_CLASS_TEXT && (var == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || var == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || var == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                || var == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || var == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                || var == InputType.TYPE_TEXT_VARIATION_URI)) {
            lang = LANG_EN;
            forcedEnglish = true;
        }
        updateAutoCaps();
        refreshKeyboard();
        showIdle();
    }

    /** After the editor restarted input: is our zhuyin still right before the cursor? */
    private boolean canResume(boolean restarting) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || shown.isEmpty()) return false;
        CharSequence before = ic.getTextBeforeCursor(shown.length(), 0);
        DebugLog.log(" canResume match=" + (before != null && before.toString().equals(shown)) + " len=" + shown.length());
        if (before == null) return restarting; // editor gives no info: trust a restart
        return before.toString().equals(shown);
    }

    private void resetComposer(boolean finishInEditor) {
        if (finishInEditor && !composer.isEmpty()) {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.finishComposingText();
        }
        composer.clear();
        clearPhrase();
        shown = "";
        regionLost = false;
        zhPage = 1;
    }

    /** If the composing span was lost, remove our old zhuyin so it can be re-created cleanly. */
    private void ensureRegion(InputConnection ic) {
        if (!regionLost) return;
        regionLost = false;
        if (shown.isEmpty()) return;
        CharSequence b = ic.getTextBeforeCursor(shown.length(), 0);
        boolean match = b != null && b.toString().equals(shown);
        DebugLog.log(" ensureRegion len=" + shown.length() + " match=" + match);
        if (match) ic.deleteSurroundingText(shown.length(), 0);
    }

    private String conv(String s) {
        return simplified && converter != null ? converter.toSimplified(s) : s;
    }

    /**
     * Speech comes back in Simplified on some phones even when asked for zh-TW: bring Chinese
     * results to Taiwan Traditional first (text already Traditional is left alone).
     */
    private String voiceTrad(String s) {
        if (s == null || lang != LANG_ZH) return s;
        if (toTrad == null) toTrad = ChineseConverter.toTraditional(this);
        return toTrad.toTraditionalIfSimplified(s);
    }

    /** Speech text in the script the user chose (繁 / 简). */
    private String voiceConv(String s) {
        return conv(voiceTrad(s));
    }

    /** Shows candidates in Simplified when chosen; merges ones that become identical. */
    private List<Candidate> convertAll(List<Candidate> in) {
        if (!simplified || converter == null) return in;
        ArrayList<Candidate> out = new ArrayList<>(in.size());
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (Candidate c : in) {
            String t = converter.toSimplified(c.text);
            if (seen.add(t + "#" + c.consume)) out.add(new Candidate(t, c.consume, c.type, c.words, c.source, c.reading));
        }
        return out;
    }

    private void setComposing(InputConnection ic, String text) {
        ensureRegion(ic);
        ic.setComposingText(text, 1);
        shown = text;
        DebugLog.log(" setComposing len=" + text.length());
    }

    /** Commits text in place of the current composition. */
    private void commitComposing(InputConnection ic, String text) {
        ensureRegion(ic);
        ic.commitText(text, 1);
        shown = "";
        DebugLog.log(" commit len=" + text.length());
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        super.onFinishInputView(finishingInput);
        // Never delete the user's text here: this is also called when an app merely restarts
        // the input connection. Leave the zhuyin in place (unmarked); it is resumed if the
        // same field comes back, otherwise the composer is reset on the next start.
        DebugLog.log("finishInputView finishing=" + finishingInput + " comp=" + composer.size() + "syl");
        InputConnection ic = getCurrentInputConnection();
        if (ic != null && !composer.isEmpty()) {
            ic.finishComposingText();
            regionLost = true;
        }
        hidePanels();
        DebugLog.save();
        dict.saveUser();
    }

    private void loadPrefs() {
        vibrate = prefs.getBoolean(Prefs.VIBRATE, true);
        sound = prefs.getBoolean(Prefs.SOUND, false);
        assocOn = prefs.getBoolean(Prefs.ASSOC, true);
        learnOn = prefs.getBoolean(Prefs.LEARN, true);
        autoPage = prefs.getBoolean(Prefs.AUTO_PAGE, true);
        dualLayout = !"daqian".equals(prefs.getString(Prefs.LAYOUT, "dual"));
        simplified = "simp".equals(prefs.getString(Prefs.SCRIPT, "trad"));
        scriptButton = prefs.getBoolean(Prefs.SCRIPT_BUTTON, true);
        boolean fw = prefs.getBoolean(Prefs.FULL_WIDTH, false);
        if (fw != fullWidth || zhSym == null) {
            fullWidth = fw;
            buildZhSymbols();
        }
        if (simplified && converter == null) converter = ChineseConverter.get(this);
    }

    @Override
    public void onUpdateSelection(int oldSelStart, int oldSelEnd, int newSelStart, int newSelEnd,
                                  int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd,
                candidatesStart, candidatesEnd);
        try {
            updateSelectionInner(oldSelStart, oldSelEnd, newSelStart, newSelEnd,
                    candidatesStart, candidatesEnd);
        } catch (Throwable t) {
            DebugLog.error("onUpdateSelection", t);
        }
    }

    private void updateSelectionInner(int oldSelStart, int oldSelEnd, int newSelStart, int newSelEnd,
                                      int candidatesStart, int candidatesEnd) {
        DebugLog.log("sel old=" + oldSelStart + "," + oldSelEnd + " new=" + newSelStart + ","
                + newSelEnd + " cand=" + candidatesStart + "," + candidatesEnd + " comp=" + composer.size() + "syl");
        if (!composer.isEmpty()) {
            boolean consistent = newSelStart == newSelEnd && newSelStart == candidatesEnd
                    && candidatesEnd - candidatesStart == shown.length();
            if (!consistent) {
                InputConnection ic = getCurrentInputConnection();
                CharSequence b = ic == null ? null : ic.getTextBeforeCursor(shown.length(), 0);
                boolean atCursor = b != null && b.toString().equals(shown);
                if (atCursor) {
                    // Stale update, or the editor dropped the span: our text is still there.
                    if (candidatesStart == -1) regionLost = true;
                    DebugLog.log(" keep, regionLost=" + regionLost);
                } else if (b == null) {
                    DebugLog.log(" keep (no text info)");
                } else {
                    DebugLog.log(" reset: cursor moved");
                    resetComposer(true);
                    showIdle();
                }
            }
        }
        if (composer.isEmpty() && lang == LANG_EN && panel == PANEL_KEYS) updateAutoCaps();
        refreshKeyboard();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && event.getRepeatCount() == 0 && isInputViewShown()) {
            if (handleBack()) return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    /** Back closes our own panels first (all candidates, emoji, 🌐 menu). True if one was closed. */
    boolean handleBack() {
        if (globeMenu != null) {
            hideGlobeMenu();
            return true;
        }
        if (bar != null && bar.isExpanded()) {
            onExpand(false);
            bar.setExpanded(false);
            return true;
        }
        if (emojiPanel != null && emojiPanel.getVisibility() == View.VISIBLE) {
            onEmojiBack();
            return true;
        }
        return false;
    }

    // Android 16 (targetSdk 36) no longer sends the back key to keyboards: use a back callback.
    private Object backCallback;

    @Override
    public void onWindowShown() {
        super.onWindowShown();
        if (Build.VERSION.SDK_INT < 33 || backCallback != null || getWindow() == null) return;
        try {
            android.window.OnBackInvokedCallback cb = new android.window.OnBackInvokedCallback() {
                @Override
                public void onBackInvoked() {
                    if (!handleBack()) requestHideSelf(0);
                }
            };
            getWindow().getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, cb);
            backCallback = cb;
        } catch (Throwable t) {
            DebugLog.error("back callback", t);
        }
    }

    @Override
    public void onWindowHidden() {
        super.onWindowHidden();
        if (voice != null && voice.isListening()) cancelVoice();
        if (Build.VERSION.SDK_INT < 33 || backCallback == null || getWindow() == null) return;
        try {
            getWindow().getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (android.window.OnBackInvokedCallback) backCallback);
        } catch (Throwable t) {
            DebugLog.error("back callback", t);
        }
        backCallback = null;
    }

    // ------------------------------------------------------------------ view state

    private void refreshKeyboard() {
        if (kv == null) return;
        KeyboardLayout l;
        boolean zh = lang == LANG_ZH;
        if (panel == PANEL_SYM) l = zh ? zhSym : enSym;
        else if (panel == PANEL_SYM2) l = zh ? zhSym2 : enSym2;
        else if (zh) l = dualLayout ? (zhPage == 1 ? zh1 : zh2) : daqian;
        else l = en;
        kv.setLayout(l);
        if (panel == PANEL_KEYS && zh) kv.setShiftState(dualLayout && zhPage == 2 ? 1 : 0, false);
        else if (panel == PANEL_KEYS) kv.setShiftState(shift, shift > 0);
        else kv.setShiftState(0, false);
        updateEnter();
    }

    private void updateEnter() {
        if (kv == null) return;
        EditorInfo ei = getCurrentInputEditorInfo();
        boolean zh = lang == LANG_ZH;
        String label = null;
        int icon = Key.I_RETURN;
        boolean actionKey = false;
        if (ei != null) {
            int action = ei.imeOptions & EditorInfo.IME_MASK_ACTION;
            boolean noEnter = (ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;
            actionKey = !noEnter && action != EditorInfo.IME_ACTION_NONE
                    && action != EditorInfo.IME_ACTION_UNSPECIFIED;
            if (actionKey) {
                switch (action) {
                    case EditorInfo.IME_ACTION_SEARCH: icon = Key.I_SEARCH; break;
                    case EditorInfo.IME_ACTION_GO: label = zh ? "前往" : "Go"; break;
                    case EditorInfo.IME_ACTION_SEND: label = zh ? "傳送" : "Send"; break;
                    case EditorInfo.IME_ACTION_NEXT: label = zh ? "下一項" : "Next"; break;
                    case EditorInfo.IME_ACTION_DONE: label = zh ? "完成" : "Done"; break;
                    case EditorInfo.IME_ACTION_PREVIOUS: label = zh ? "上一項" : "Prev"; break;
                    default: break;
                }
            }
        }
        boolean active = !composer.isEmpty() || (actionKey && hasText());
        if (!composer.isEmpty() && label == null && icon == Key.I_RETURN) {
            label = "確認";
        }
        kv.setEnter(label, icon, active);
    }

    private boolean hasText() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        CharSequence b = ic.getTextBeforeCursor(1, 0);
        if (b != null && b.length() > 0) return true;
        CharSequence a = ic.getTextAfterCursor(1, 0);
        return a != null && a.length() > 0;
    }

    private void updateAutoCaps() {
        if (shift == 2) return;
        EditorInfo ei = getCurrentInputEditorInfo();
        InputConnection ic = getCurrentInputConnection();
        if (ei == null || ic == null || lang != LANG_EN) {
            shift = 0;
            return;
        }
        shift = ic.getCursorCapsMode(ei.inputType) != 0 ? 1 : 0;
    }

    private FrameLayout frame;

    private void hidePanels() {
        hideGlobeMenu();
        if (bar == null) return;
        bar.setExpanded(false);
        candPanel.setVisibility(View.GONE);
        emojiPanel.setVisibility(View.GONE);
        kv.setVisibility(View.VISIBLE);
    }

    private void setCandidates(List<Candidate> list, int mode) {
        cands = list;
        candMode = mode;
        if (bar == null) return;
        int st = scriptState();
        // The 繁/简 button is optional; the first-time chooser always shows until answered.
        boolean script = scriptButton || st == CandidateBar.SCRIPT_UNSET;
        bar.setTools(mode == CAND_IDLE && script, st);
        bar.setCandidates(list, mode == CAND_WORDS, mode != CAND_IDLE);
        if (bar.isExpanded()) {
            if (list.isEmpty() || mode == CAND_IDLE) {
                bar.setExpanded(false);
                onExpand(false);
            } else {
                candPanel.setCandidates(list, theme);
            }
        }
    }

    private void buildZhSymbols() {
        zhSym = Layouts.symbols(true, fullWidth);
        zhSym2 = Layouts.symbols2(true, fullWidth);
    }

    /** 全形 ↔ 半形 key on the Chinese symbol pages; remembered like the setting. */
    private void toggleWidth() {
        fullWidth = !fullWidth;
        prefs.edit().putBoolean(Prefs.FULL_WIDTH, fullWidth).apply();
        buildZhSymbols();
        if (composer.isEmpty() && candMode == CAND_IDLE) showIdle();
        refreshKeyboard();
    }

    private void showIdle() {
        ArrayList<Candidate> list = new ArrayList<>();
        if (lang == LANG_ZH) {
            for (String p : QUICK_PUNCT) {
                String t = fullWidth ? p : Layouts.toHalf(p);
                list.add(new Candidate(t, 0, Candidate.TYPE_PUNCT, null));
            }
        }
        setCandidates(list, CAND_IDLE);
    }

    private void showAssoc(String committed) {
        if (!assocOn || lang != LANG_ZH) {
            showIdle();
            return;
        }
        String[] a = dict.associations(committed);
        if (a == null || a.length == 0) {
            showIdle();
            return;
        }
        ArrayList<Candidate> list = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (String s : a) {
            String shownText = conv(s);
            if (seen.add(shownText)) list.add(new Candidate(shownText, 0, Candidate.TYPE_ASSOC, null, s));
        }
        setCandidates(list, CAND_ASSOC);
    }

    // ------------------------------------------------------------------ composing

    private void updateComposing() {
        InputConnection ic = getCurrentInputConnection();
        if (composer.isEmpty()) {
            if (ic != null) {
                setComposing(ic, "");
                ic.finishComposingText();
            }
            shown = "";
            showIdle();
        } else {
            if (ic != null) setComposing(ic, composer.display());
            List<Candidate> list = convertAll(filterRenderable(dict.candidates(composer)));
            if (list.isEmpty() && !dict.isReady()) {
                list = new ArrayList<>();
                list.add(new Candidate("字典載入中…", 0, Candidate.TYPE_PUNCT, null));
            }
            setCandidates(list, CAND_WORDS);
        }
        updateEnter();
    }

    private final android.graphics.Paint glyphPaint = new android.graphics.Paint();

    /** Drops rare characters (outside the BMP) that the device font cannot draw. */
    private List<Candidate> filterRenderable(List<Candidate> in) {
        if (Build.VERSION.SDK_INT < 23) return in;
        ArrayList<Candidate> out = new ArrayList<>(in.size());
        for (Candidate c : in) {
            boolean ok = true;
            String t = c.text;
            for (int i = 0; i < t.length(); i++) {
                if (Character.isHighSurrogate(t.charAt(i))) {
                    ok = glyphPaint.hasGlyph(t);
                    break;
                }
            }
            if (ok) out.add(c);
        }
        return out;
    }

    /** Commits candidate #index. Returns false if nothing was committed. */
    private boolean pick(int index) {
        if (index < 0 || index >= cands.size()) return false;
        Candidate c = cands.get(index);
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        if (c.type == Candidate.TYPE_WORD) {
            boolean wholeInput = c.consume >= composer.size();
            ic.beginBatchEdit();
            commitComposing(ic, c.text);
            composer.removeFirst(c.consume);
            if (!composer.isEmpty()) setComposing(ic, composer.display());
            ic.endBatchEdit();
            if (learnOn && c.words != null) {
                for (String w : c.words) dict.learn(w);
            }
            if (learnOn) trackPhrasePart(c, wholeInput);
            if (composer.isEmpty()) {
                zhPage = 1;
                showAssoc(c.source);
            } else {
                updateComposing();
            }
        } else if (c.type == Candidate.TYPE_ASSOC) {
            lastPickShown = null;
            ic.commitText(c.text, 1);
            showAssoc(c.source);
        } else {
            if (!composer.isEmpty() && candMode == CAND_WORDS) return false; // "loading" placeholder
            ic.commitText(c.text, 1);
            showIdle();
        }
        return true;
    }

    /** Converts everything still being composed using the best candidates. */
    private void commitAllComposing() {
        int guard = 0;
        while (!composer.isEmpty() && guard++ < 20) {
            if (candMode != CAND_WORDS || cands.isEmpty() || !pick(0)) {
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) commitComposing(ic, composer.raw());
                resetComposer(false);
            }
        }
        updateEnter();
    }

    // ------------------------------------------------------------------ key handling

    @Override
    public void onPress(Key key) {
        if (vibrate && vibrator != null) {
            try {
                if (Build.VERSION.SDK_INT >= 26) {
                    vibrator.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    vibrator.vibrate(12);
                }
            } catch (Exception ignored) {
            }
        }
        if (sound && audio != null) {
            int fx = AudioManager.FX_KEYPRESS_STANDARD;
            if (key.code == Key.DELETE) fx = AudioManager.FX_KEYPRESS_DELETE;
            else if (key.code == Key.SPACE) fx = AudioManager.FX_KEYPRESS_SPACEBAR;
            else if (key.code == Key.ENTER) fx = AudioManager.FX_KEYPRESS_RETURN;
            audio.playSoundEffect(fx, -1f);
        }
    }

    @Override
    public boolean onLongPress(Key key) {
        if (key.code == Key.GLOBE) {
            showGlobeMenu();
            return true;
        }
        if (key.code == Key.MIC) { // long-press 🎤: the old way, switch to a voice keyboard
            switchToVoice();
            return true;
        }
        return false;
    }

    @Override
    public void onKey(Key key) {
        // Never log which letter / zhuyin was typed (passwords, private text): only its kind.
        DebugLog.log("key " + (key.code < 0 ? String.valueOf(key.code)
                : key.code == ' ' ? "space" : Composer.isZhuyin(key.code) ? "zhuyin" : "char")
                + " comp=" + composer.size() + "syl");
        try {
            onKeyInner(key);
        } catch (Throwable t) {
            DebugLog.error("onKey", t);
        }
    }

    private void onKeyInner(Key key) {
        if (key.code != Key.MIC && voice != null && voice.isListening()) cancelVoice();
        switch (key.code) {
            case Key.SHIFT: handleShift(); break;
            case Key.DELETE: handleDelete(); break;
            case Key.SYMBOLS:
                commitAllComposing();
                panel = PANEL_SYM;
                showIdle();
                refreshKeyboard();
                break;
            case Key.SYMBOLS2:
                panel = panel == PANEL_SYM2 ? PANEL_SYM : PANEL_SYM2;
                refreshKeyboard();
                break;
            case Key.WIDTH: toggleWidth(); break;
            case Key.LETTERS:
                panel = PANEL_KEYS;
                zhPage = 1;
                updateAutoCaps();
                refreshKeyboard();
                break;
            case Key.EMOJI: showEmoji(); break;
            case Key.ENTER: handleEnter(); break;
            case Key.GLOBE: handleGlobe(); break;
            case Key.MIC: startVoice(); break;
            case Key.SPACE: handleSpace(); break;
            default:
                if (key.code > 0) {
                    if (lang == LANG_ZH && panel == PANEL_KEYS && Composer.isZhuyin(key.code)) {
                        handleZhuyin((char) key.code);
                    } else {
                        handleChar(key.code);
                    }
                }
        }
    }

    // Parts picked one by one inside one composition (阿 + 凱); learnt as a new word at the end.
    private final StringBuilder phraseText = new StringBuilder();
    private final ArrayList<String> phraseReadings = new ArrayList<>();

    private int viewHeightPct, viewFontPct;
    private View globeMenu;

    /** Long-press 🌐: small menu with "switch keyboard" and "keyboard settings". */
    private void showGlobeMenu() {
        if (frame == null) return;
        hideGlobeMenu();
        float dp = getResources().getDisplayMetrics().density;
        FrameLayout shade = new FrameLayout(this);
        shade.setClickable(true);
        shade.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideGlobeMenu();
            }
        });
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(theme.funcKey);
        bg.setCornerRadius(14 * dp);
        bg.setStroke((int) Math.max(1, dp), theme.divider);
        card.setBackground(bg);
        card.setPadding((int) (6 * dp), (int) (6 * dp), (int) (6 * dp), (int) (6 * dp));
        card.setClickable(true);
        card.addView(menuItem("⌨  切換輸入法", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideGlobeMenu();
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showInputMethodPicker();
            }
        }, dp));
        card.addView(menuItem("⚙  雙注音設定", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideGlobeMenu();
                onOpenSettings();
            }
        }, dp));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                (int) (230 * dp), ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.BOTTOM | android.view.Gravity.START);
        lp.setMargins((int) (8 * dp), 0, 0, (int) (8 * dp));
        shade.addView(card, lp);
        frame.addView(shade, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        globeMenu = shade;
    }

    private View menuItem(String label, View.OnClickListener click, float dp) {
        android.widget.TextView tv = new android.widget.TextView(this);
        tv.setText(label);
        tv.setTextColor(theme.text);
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18);
        tv.setGravity(android.view.Gravity.CENTER_VERTICAL);
        tv.setPadding((int) (14 * dp), 0, (int) (14 * dp), 0);
        android.graphics.drawable.StateListDrawable sl = new android.graphics.drawable.StateListDrawable();
        android.graphics.drawable.GradientDrawable pressed = new android.graphics.drawable.GradientDrawable();
        pressed.setColor(theme.keyPressed);
        pressed.setCornerRadius(10 * dp);
        sl.addState(new int[]{android.R.attr.state_pressed}, pressed);
        tv.setBackground(sl);
        tv.setOnClickListener(click);
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) (52 * dp)));
        return tv;
    }

    private void hideGlobeMenu() {
        if (globeMenu != null && frame != null) frame.removeView(globeMenu);
        globeMenu = null;
    }

    boolean isGlobeMenuShown() {
        return globeMenu != null;
    }

    // Last word picked as a whole composition, to learn pairs picked one after the other.
    private String lastPickShown, lastPickSource, lastPickReading;

    private void trackPhrasePart(Candidate c, boolean last) {
        if (phraseReadings.isEmpty() && last) {
            trackPair(c);
            return;
        }
        lastPickShown = null;
        phraseText.append(c.source);
        phraseReadings.add(c.reading);
        if (last) {
            if (phraseReadings.size() >= 2) {
                dict.learnPhrase(phraseText.toString(), new ArrayList<>(phraseReadings));
                DebugLog.log("phrase learnt (" + phraseReadings.size() + " parts)");
            }
            clearPhrase();
        }
    }

    /** 阿 then 凱 picked separately, right next to each other: learnt as 阿凱 the 2nd time. */
    private void trackPair(Candidate c) {
        InputConnection ic = getCurrentInputConnection();
        if (lastPickShown != null && ic != null && c.reading != null) {
            CharSequence before = ic.getTextBeforeCursor(lastPickShown.length() + c.text.length(), 0);
            if (before != null && before.toString().equals(lastPickShown + c.text)) {
                dict.learnPair(lastPickSource, lastPickReading, c.source, c.reading);
            }
        }
        lastPickShown = c.reading != null ? c.text : null;
        lastPickSource = c.source;
        lastPickReading = c.reading;
    }

    private int scriptState() {
        if (!prefs.contains(Prefs.SCRIPT)) return CandidateBar.SCRIPT_UNSET;
        return simplified ? CandidateBar.SCRIPT_SIMP : CandidateBar.SCRIPT_TRAD;
    }

    @Override
    public void onScriptChosen(boolean simp) {
        onPressFeedback();
        prefs.edit().putString(Prefs.SCRIPT, simp ? "simp" : "trad").apply();
        simplified = simp;
        if (bar != null) bar.closeChooser();
        if (simp && converter == null) converter = ChineseConverter.get(this);
        android.widget.Toast.makeText(this, simp ? "已設定為简体中文输出" : "已設定為繁體中文輸出",
                android.widget.Toast.LENGTH_SHORT).show();
        if (composer.isEmpty()) showIdle();
        else updateComposing();
    }

    public void onOpenSettings() {
        onPressFeedback();
        if (!composer.isEmpty()) commitAllComposing();
        Intent i = new Intent(this, SettingsActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            startActivity(i);
            requestHideSelf(0);
        } catch (Exception e) {
            DebugLog.error("open settings", e);
        }
    }

    @Override
    public void onCandidateLongPress(int index) {
        if (index < 0 || index >= cands.size()) return;
        Candidate c = cands.get(index);
        if (c.type == Candidate.TYPE_PUNCT) return;
        onPressFeedback();
        // Forget the word and what made it rank high: its parts and their characters.
        boolean done = dict.forget(c.source);
        if (c.words != null) {
            for (String w : c.words) done |= dict.forget(w);
        }
        String src = c.source;
        if (src.codePointCount(0, src.length()) > 1) {
            for (int i = 0; i < src.length(); ) {
                int cp = src.codePointAt(i);
                done |= dict.forget(new String(Character.toChars(cp)));
                i += Character.charCount(cp);
            }
        }
        android.widget.Toast.makeText(this, done ? "已忘記「" + c.text + "」的學習紀錄"
                : "「" + c.text + "」沒有學習紀錄(內建詞)", android.widget.Toast.LENGTH_SHORT).show();
        if (done && candMode == CAND_WORDS) updateComposing();
    }

    private void clearPhrase() {
        phraseText.setLength(0);
        phraseReadings.clear();
    }

    private void handleZhuyin(char c) {
        int kind = Composer.kindOf(c);
        if (!composer.add(c)) return;
        if (dualLayout && autoPage) zhPage = kind == Composer.KIND_TONE ? 1 : 2;
        updateComposing();
        refreshKeyboard();
    }

    private void handleChar(int code) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        String s = new String(Character.toChars(code));
        if (lang == LANG_EN && panel == PANEL_KEYS && Character.isLetter(code) && shift > 0) {
            s = s.toUpperCase();
            if (shift == 1) shift = 0;
        }
        if (!composer.isEmpty()) commitAllComposing();
        ic.commitText(s, 1);
        if (lang == LANG_ZH) showIdle();
        refreshKeyboard();
    }

    private void handleSpace() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (!composer.isEmpty()) {
            // Like iOS: space on an unfinished syllable is tone 1 (ㄒㄧ + space = 吸/西...);
            // once every syllable has a tone, space picks the first candidate.
            if (composer.lastIsOpen() && dict.isSyllable(composer.lastBody())) {
                handleZhuyin(Composer.TONES.charAt(0));
                return;
            }
            if (candMode != CAND_WORDS || !pick(0)) {
                commitComposing(ic, composer.raw());
                resetComposer(false);
                showIdle();
            }
            refreshKeyboard();
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (lang == LANG_EN && now - lastSpaceTime < 450) {
            CharSequence before = ic.getTextBeforeCursor(2, 0);
            if (before != null && before.length() == 2 && before.charAt(1) == ' '
                    && Character.isLetterOrDigit(before.charAt(0))) {
                ic.deleteSurroundingText(1, 0);
                ic.commitText(". ", 1);
                lastSpaceTime = 0;
                return;
            }
        }
        lastSpaceTime = now;
        ic.commitText(" ", 1);
        if (lang == LANG_ZH) showIdle();
    }

    private void handleDelete() {
        if (!composer.isEmpty()) {
            composer.backspace();
            if (dualLayout && autoPage) zhPage = composer.isEmpty() || composer.lastHasTone() ? 1 : 2;
            updateComposing();
            refreshKeyboard();
            return;
        }
        if (candMode == CAND_ASSOC) showIdle();
        InputConnection ic = getCurrentInputConnection();
        EditorInfo ei = getCurrentInputEditorInfo();
        if (ic == null || ei == null || ei.inputType == InputType.TYPE_NULL) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
            return;
        }
        CharSequence sel = ic.getSelectedText(0);
        if (sel != null && sel.length() > 0) {
            ic.commitText("", 1);
            return;
        }
        CharSequence before = ic.getTextBeforeCursor(2, 0);
        if (before == null) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
            return;
        }
        if (before.length() == 0) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL); // let the app handle e.g. deleting a chip
            return;
        }
        int n = before.length() == 2 && Character.isSurrogatePair(before.charAt(0), before.charAt(1)) ? 2 : 1;
        ic.deleteSurroundingText(n, 0);
    }

    private void handleEnter() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (!composer.isEmpty()) {
            commitComposing(ic, composer.raw());
            resetComposer(false);
            showIdle();
            refreshKeyboard();
            return;
        }
        EditorInfo ei = getCurrentInputEditorInfo();
        if (ei != null) {
            int action = ei.imeOptions & EditorInfo.IME_MASK_ACTION;
            boolean noEnter = (ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;
            if (!noEnter && action != EditorInfo.IME_ACTION_NONE
                    && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                ic.performEditorAction(action);
                return;
            }
        }
        sendKeyChar('\n');
        if (lang == LANG_ZH) showIdle();
    }

    private void handleShift() {
        if (panel != PANEL_KEYS) return;
        if (lang == LANG_ZH) {
            if (!dualLayout) return;
            zhPage = zhPage == 1 ? 2 : 1;
        } else {
            long now = SystemClock.uptimeMillis();
            if (shift == 2) shift = 0;
            else if (shift == 1) shift = (now - lastShiftTime < 350) ? 2 : 0;
            else shift = 1;
            lastShiftTime = now;
        }
        refreshKeyboard();
    }

    private void handleGlobe() {
        if (!composer.isEmpty()) commitAllComposing();
        lang = lang == LANG_ZH ? LANG_EN : LANG_ZH;
        if (!forcedEnglish) {
            prefLang = lang;
            prefs.edit().putString(Prefs.LANG, lang == LANG_EN ? "en" : "zh").apply();
        }
        panel = PANEL_KEYS;
        zhPage = 1;
        shift = 0;
        updateAutoCaps();
        hidePanels();
        showIdle();
        refreshKeyboard();
    }

    private void showEmoji() {
        commitAllComposing();
        showIdle();
        bar.setExpanded(false);
        candPanel.setVisibility(View.GONE);
        emojiPanel.setup(theme, lang == LANG_ZH ? "ㄅㄆㄇ" : "ABC");
        emojiPanel.setVisibility(View.VISIBLE);
        kv.setVisibility(View.INVISIBLE);
    }

    // ---- voice input without leaving this keyboard: the recognizer's text comes back here
    private static final long VOICE_TIMEOUT_MS = 120000;
    private static String voiceTargetPkg, voiceText;
    private static long voiceStartedAt;

    // ---- 🎤 inside the keyboard (preferred): the app keeps focus, so the text always lands

    private VoiceInput voice;
    private String voicePkg, voiceStatus, voiceShown;
    private static boolean sStartVoiceOnReturn;

    private final Runnable startListeningLater = new Runnable() {
        @Override
        public void run() {
            if (getCurrentInputEditorInfo() != null && VoiceInput.hasPermission(ZhuyinIME.this)) startListening();
        }
    };

    /** 🎤 tapped. */
    private void startVoice() {
        if (voice != null && voice.isListening()) {
            voice.stop(); // tapped again: done talking
            return;
        }
        if (getCurrentInputEditorInfo() == null) return;
        if (VoiceInput.available(this)) {
            if (VoiceInput.hasPermission(this)) {
                startListening();
                return;
            }
            if (!prefs.getBoolean(Prefs.MIC_DENIED, false)) {
                askMicPermission();
                return;
            }
        }
        startVoiceScreen(); // no microphone access: the recognizer's own screen
    }

    private void askMicPermission() {
        Intent i = new Intent(this, MicPermissionActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION
                | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        try {
            startActivity(i);
        } catch (Exception e) {
            DebugLog.error("mic permission", e);
            startVoiceScreen();
        }
    }

    /** Called by {@link MicPermissionActivity}. */
    static void onMicPermission(boolean granted) {
        ZhuyinIME ime = sRunning != null ? sRunning.get() : null;
        if (ime != null) ime.prefs.edit().putBoolean(Prefs.MIC_DENIED, !granted).apply();
        DebugLog.log("mic permission " + granted);
        if (!granted) return;
        sStartVoiceOnReturn = true;
        if (ime != null) {
            // In case the field comes back without restarting the keyboard.
            ime.handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!sStartVoiceOnReturn) return;
                    sStartVoiceOnReturn = false;
                    ZhuyinIME i = sRunning != null ? sRunning.get() : null;
                    if (i != null && i.isInputViewShown()) i.startListening.run();
                }
            }, 700);
        }
    }

    private final Runnable startListening = new Runnable() {
        @Override
        public void run() {
            startListening();
        }
    };

    private void startListening() {
        EditorInfo ei = getCurrentInputEditorInfo();
        if (ei == null) return;
        if (!composer.isEmpty()) commitAllComposing();
        if (voice == null) voice = new VoiceInput(this, voiceHost);
        voicePkg = ei.packageName;
        voiceShown = null;
        DebugLog.log("voice listen field=" + voicePkg);
        if (lang == LANG_ZH && toTrad == null) toTrad = ChineseConverter.toTraditional(this);
        voice.start(lang == LANG_EN ? "en-US" : "zh-TW");
    }

    private void cancelVoice() {
        if (voice != null) voice.cancel();
        InputConnection ic = getCurrentInputConnection();
        if (ic != null && voiceShown != null) ic.finishComposingText(); // keep what was said so far
        voiceShown = null;
        voiceStatus = null;
        if (bar != null) bar.showVoice(null);
    }

    /** After the app restarted the field, make our words-so-far composing again. */
    private void adoptVoiceComposing() {
        if (voiceShown == null) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence b = ic.getTextBeforeCursor(voiceShown.length(), 0);
        android.view.inputmethod.ExtractedText et = null;
        if (b != null && b.toString().equals(voiceShown)) {
            et = ic.getExtractedText(new android.view.inputmethod.ExtractedTextRequest(), 0);
        }
        if (et != null && et.selectionStart >= voiceShown.length()) {
            int end = et.startOffset + et.selectionStart;
            ic.setComposingRegion(end - voiceShown.length(), end);
        } else {
            voiceShown = null; // can't find it: new words go after whatever is there
        }
    }

    private final VoiceInput.Host voiceHost = new VoiceInput.Host() {
        @Override
        public void onVoiceStatus(String status) {
            voiceStatus = status;
            if (bar != null) bar.showVoice(status);
            if (status == null && composer.isEmpty()) showIdle();
        }

        @Override
        public void onVoicePartial(String text) {
            InputConnection ic = getCurrentInputConnection();
            if (ic == null) return;
            String t = voiceConv(text);
            ic.setComposingText(t, 1);
            voiceShown = t;
        }

        @Override
        public void onVoiceFinal(String text) {
            InputConnection ic = getCurrentInputConnection();
            String t = text == null ? "" : voiceConv(text);
            DebugLog.log("voice final len=" + t.length());
            if (ic != null) {
                if (!t.isEmpty()) ic.commitText(t, 1);
                else ic.finishComposingText();
            }
            voiceShown = null;
            if (!t.isEmpty() && lang == LANG_ZH) showAssoc(voiceTrad(text));
        }

        @Override
        public void onVoiceError(String message, boolean needsPermission) {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null && voiceShown != null) ic.finishComposingText();
            voiceShown = null;
            if (needsPermission) {
                prefs.edit().putBoolean(Prefs.MIC_DENIED, false).apply();
                askMicPermission();
                return;
            }
            if (message != null) Toast.makeText(ZhuyinIME.this, message, Toast.LENGTH_LONG).show();
        }
    };

    @Override
    public void onVoiceStop() {
        if (voice != null && voice.isListening()) voice.stop();
    }

    boolean isListening() {
        return voice != null && voice.isListening();
    }

    // ---- fallback: the recognizer's own screen; the text is typed when the app comes back

    private void startVoiceScreen() {
        EditorInfo ei = getCurrentInputEditorInfo();
        Intent probe = VoiceActivity.recognizeIntent(null);
        if (ei == null || probe.resolveActivity(getPackageManager()) == null) {
            switchToVoice(); // no recognizer screen on this phone: fall back to a voice keyboard
            return;
        }
        if (!composer.isEmpty()) commitAllComposing();
        voiceTargetPkg = ei.packageName;
        voiceText = null;
        voiceStartedAt = SystemClock.uptimeMillis();
        Intent i = new Intent(this, VoiceActivity.class);
        i.putExtra(VoiceActivity.EXTRA_LANG, lang == LANG_EN ? "en-US" : "zh-TW");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION
                | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        DebugLog.log("voice start field=" + voiceTargetPkg);
        try {
            startActivity(i);
        } catch (Exception e) {
            DebugLog.error("start voice", e);
            voiceTargetPkg = null;
            switchToVoice();
        }
    }

    private static java.lang.ref.WeakReference<ZhuyinIME> sRunning;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());

    /** Called by {@link VoiceActivity}; null = cancelled / no result. */
    static void onVoiceResult(String text) {
        DebugLog.log("voice result " + (text == null ? "none" : "len=" + text.length()));
        if (text == null || text.isEmpty()) {
            voiceTargetPkg = null;
            return;
        }
        voiceText = text;
        voiceCommitted = null;
        voiceVerifyMisses = 0;
        ZhuyinIME ime = sRunning != null ? sRunning.get() : null;
        if (ime != null) ime.retryVoice(0);
    }

    /**
     * When the recognizer closes, many phones give focus straight back to the same text field
     * without restarting the keyboard, so there is no onStartInput to wait for: keep trying to
     * type into the current field for a few seconds.
     */
    /** Voice text committed but not yet confirmed visible in the field. */
    private static String voiceCommitted;
    private static int voiceVerifyMisses;
    private static final int VOICE_MAX_ATTEMPTS = 80; // ~12 s

    private void retryVoice(final int attempt) {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (voiceText == null || voiceTargetPkg == null) return;
                deliverVoice(getCurrentInputEditorInfo());
                if (voiceText == null) return;
                if (attempt < VOICE_MAX_ATTEMPTS) {
                    retryVoice(attempt + 1);
                } else {
                    EditorInfo ei = getCurrentInputEditorInfo();
                    DebugLog.log("voice gave up, field=" + (ei == null ? "none" : ei.packageName));
                    voiceToClipboard();
                }
            }
        }, attempt == 0 ? 120 : 150);
    }

    /** Is {@code t} already right before the cursor? null = the editor can't tell us. */
    private static Boolean textBeforeCursorIs(InputConnection ic, String t) {
        CharSequence before;
        try {
            // Look well past the text itself: some editors move the cursor or add a
            // trailing space, and re-sending would type everything twice.
            before = ic.getTextBeforeCursor(t.length() + 500, 0);
        } catch (RuntimeException e) {
            return null;
        }
        if (before == null) return null;
        return before.toString().contains(t);
    }

    private void deliverVoice(EditorInfo ei) {
        if (voiceTargetPkg == null || voiceText == null) return;
        if (SystemClock.uptimeMillis() - voiceStartedAt > VOICE_TIMEOUT_MS) {
            voiceToClipboard();
            return;
        }
        if (ei == null || !voiceTargetPkg.equals(ei.packageName)) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        String t = voiceConv(voiceText);
        if (voiceCommitted != null) {
            // We committed earlier; make sure the app really kept it before retrying,
            // so the text is never inserted twice.
            Boolean there = textBeforeCursorIs(ic, voiceCommitted);
            if (there == null || there) {
                voiceDone(t, "verified");
                return;
            }
            if (++voiceVerifyMisses < 4) return; // the field may still be catching up
            DebugLog.log("voice commit was dropped, retrying");
            voiceCommitted = null;
        }
        if (!ic.commitText(t, 1)) return; // connection not ready yet: try again
        Boolean there = textBeforeCursorIs(ic, t);
        if (there != null && !there) {
            // The app said yes but the text isn't there (it was still coming back to
            // the foreground). Check again on the next round before re-sending.
            voiceCommitted = t;
            voiceVerifyMisses = 0;
            DebugLog.log("voice commit not visible yet len=" + t.length());
            return;
        }
        voiceDone(t, "committed");
    }

    private void voiceDone(String t, String how) {
        if (lang == LANG_ZH) showAssoc(voiceText);
        DebugLog.log("voice " + how + " len=" + t.length());
        voiceTargetPkg = null;
        voiceText = null;
        voiceCommitted = null;
    }

    /** Last resort: never lose what the user said. */
    private void voiceToClipboard() {
        String text = voiceText;
        voiceTargetPkg = null;
        voiceText = null;
        voiceCommitted = null;
        if (text == null) return;
        try {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("voice", voiceConv(text)));
            Toast.makeText(this, "語音文字已複製,長按輸入框即可貼上", Toast.LENGTH_LONG).show();
        } catch (RuntimeException e) {
            DebugLog.log("voice clipboard failed");
        }
    }

    static boolean voicePending() {
        return voiceTargetPkg != null;
    }

    private void switchToVoice() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            for (InputMethodInfo imi : imm.getEnabledInputMethodList()) {
                if (getPackageName().equals(imi.getPackageName())) continue;
                for (InputMethodSubtype st : imm.getEnabledInputMethodSubtypeList(imi, true)) {
                    if ("voice".equals(st.getMode())) {
                        commitAllComposing();
                        if (Build.VERSION.SDK_INT >= 28) {
                            switchInputMethod(imi.getId(), st);
                        } else {
                            IBinder token = getWindow().getWindow().getAttributes().token;
                            //noinspection deprecation
                            imm.setInputMethodAndSubtype(token, imi.getId(), st);
                        }
                        return;
                    }
                }
            }
        }
        Toast.makeText(this, "找不到語音輸入法,請在系統設定啟用「Google 語音輸入」", Toast.LENGTH_LONG).show();
    }

    // ------------------------------------------------------------------ candidate UI callbacks

    @Override
    public void onCandidate(int index) {
        DebugLog.log("pick #" + index + " comp=" + composer.size() + "syl");
        onPressFeedback();
        boolean wasExpanded = bar.isExpanded();
        pick(index);
        if (wasExpanded && (candMode != CAND_WORDS)) {
            bar.setExpanded(false);
            onExpand(false);
        }
        refreshKeyboard();
    }

    private void onPressFeedback() {
        if (vibrate && vibrator != null) {
            try {
                if (Build.VERSION.SDK_INT >= 26) {
                    vibrator.vibrate(VibrationEffect.createOneShot(10, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    vibrator.vibrate(10);
                }
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onExpand(boolean expand) {
        if (expand && !cands.isEmpty()) {
            if (kv.getHeight() > 0) candPanel.setPanelHeight(kv.getHeight());
            candPanel.setCandidates(cands, theme);
            emojiPanel.setVisibility(View.GONE);
            candPanel.setVisibility(View.VISIBLE);
            kv.setVisibility(View.INVISIBLE);
        } else {
            if (bar != null) bar.setExpanded(false);
            candPanel.setVisibility(View.GONE);
            if (emojiPanel.getVisibility() != View.VISIBLE) kv.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void onEmoji(String emoji) {
        onPressFeedback();
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(emoji, 1);
    }

    @Override
    public void onEmojiBack() {
        emojiPanel.setVisibility(View.GONE);
        kv.setVisibility(View.VISIBLE);
        panel = PANEL_KEYS;
        refreshKeyboard();
    }

    @Override
    public void onEmojiDelete() {
        onPressFeedback();
        handleDelete();
    }
}
