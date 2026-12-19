package tw.zhuyin.keyboard;

import android.app.Activity;
import android.inputmethodservice.InputMethodService;
import android.text.Editable;
import android.text.InputType;
import android.text.Selection;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.FileInputStream;
import java.lang.reflect.Field;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class EditorTest {
    ZhuyinIME ime;
    EditText edit;
    EditorInfo ei;
    InputConnection ic;
    int lastSelS, lastSelE;
    boolean hideComposing;
    String prefLayout, prefScript; // simulate editors that never report the composing span

    void connect(boolean restarting) throws Exception {
        ei = new EditorInfo();
        ic = edit.onCreateInputConnection(ei);
        ei.packageName = "com.test";
        ei.initialSelStart = Selection.getSelectionStart(edit.getText());
        ei.initialSelEnd = Selection.getSelectionEnd(edit.getText());
        set("mStartedInputConnection", ic);
        set("mInputEditorInfo", ei);
        ime.onStartInputView(ei, restarting);
        sync();
    }

    void set(String name, Object v) throws Exception {
        Field f = InputMethodService.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(ime, v);
    }

    /** What InputMethodManager would report after each edit. */
    void sync() {
        Editable e = edit.getText();
        int s = Selection.getSelectionStart(e), en = Selection.getSelectionEnd(e);
        int cs = BaseInputConnection.getComposingSpanStart(e), ce = BaseInputConnection.getComposingSpanEnd(e);
        if (hideComposing) { cs = -1; ce = -1; }
        ime.onUpdateSelection(lastSelS, lastSelE, s, en, cs, ce);
        lastSelS = s;
        lastSelE = en;
    }

    void key(int code) throws Exception {
        Field f = ZhuyinIME.class.getDeclaredField("kv");
        f.setAccessible(true);
        KeyboardView kv = (KeyboardView) f.get(ime);
        Key k = kv.getLayout().find(code);
        ime.onKey(k);
        sync();
    }

    void type(String zhuyin) throws Exception {
        for (char c : zhuyin.toCharArray()) key(c);
    }

    String text() {
        Editable e = edit.getText();
        int cs = BaseInputConnection.getComposingSpanStart(e), ce = BaseInputConnection.getComposingSpanEnd(e);
        String t = e.toString();
        return cs >= 0 ? t.substring(0, cs) + "[" + t.substring(cs, ce) + "]" + t.substring(ce) : t;
    }

    void setup() throws Exception {
        String assets = "/home/user/ZhuyinKeyboard/app/src/main/assets";
        Dictionary d = Dictionary.forTest(new FileInputStream(assets + "/dict.txt"),
                new FileInputStream(assets + "/assoc.txt"));
        Field inst = Dictionary.class.getDeclaredField("sInstance");
        inst.setAccessible(true);
        inst.set(null, d);
        Field ci = ChineseConverter.class.getDeclaredField("sInstance");
        ci.setAccessible(true);
        ci.set(null, ChineseConverter.forTest(new FileInputStream(assets + "/ts.txt")));
        Field st = ChineseConverter.class.getDeclaredField("sToTrad");
        st.setAccessible(true);
        st.set(null, ChineseConverter.forTest(new FileInputStream(assets + "/st.txt")));
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        if (prefLayout != null) Prefs.get(a).edit().putString(Prefs.LAYOUT, prefLayout).commit();
        if (prefScript != null) Prefs.get(a).edit().putString(Prefs.SCRIPT, prefScript).commit();
        edit = new EditText(a);
        edit.setInputType(InputType.TYPE_CLASS_TEXT);
        a.setContentView(edit);
        ime = Robolectric.setupService(ZhuyinIME.class);
        ime.onCreateInputView();
        connect(false);
    }

    @Test
    public void normalTyping() throws Exception {
        setup();
        type("ㄋㄧˇ");
        System.out.println("after ㄋㄧˇ: " + text());
        type("ㄏㄠˇ");
        System.out.println("after ㄏㄠˇ: " + text());
        key(' ');
        System.out.println("after space: " + text());
        assertEquals("你好", edit.getText().toString());
        type("ㄨㄛˇㄇㄣ˙");
        key(' ');
        assertEquals("你好我們", edit.getText().toString());
    }

    @SuppressWarnings("unchecked")
    java.util.List<Candidate> cands() throws Exception {
        Field f = ZhuyinIME.class.getDeclaredField("cands");
        f.setAccessible(true);
        return (java.util.List<Candidate>) f.get(ime);
    }

    void pickText(String t) throws Exception {
        java.util.List<Candidate> cs = cands();
        for (int i = 0; i < cs.size(); i++) {
            if (cs.get(i).text.equals(t)) {
                ime.onCandidate(i);
                sync();
                return;
            }
        }
        throw new AssertionError("no candidate " + t);
    }

    CandidateBar bar() throws Exception {
        Field f = ZhuyinIME.class.getDeclaredField("bar");
        f.setAccessible(true);
        return (CandidateBar) f.get(ime);
    }

    @Test
    public void scriptChooserFirstTimeThenToggle() throws Exception {
        setup();
        org.junit.Assert.assertTrue("chooser shown before any choice", bar().isChooserOpen());
        type("ㄨㄛˇ");
        org.junit.Assert.assertFalse("hidden while typing", bar().isChooserOpen());
        key(' '); // commits 我; bar now shows associated words, not the tools
        ime.onScriptChosen(true);
        org.junit.Assert.assertFalse(bar().isChooserOpen());
        type("ㄇㄣ˙");
        key(' ');
        org.junit.Assert.assertTrue(edit.getText().toString().endsWith("们"));
        ime.onScriptChosen(false);
        type("ㄨㄛˇㄇㄣ˙");
        key(' ');
        System.out.println("text: " + edit.getText());
        org.junit.Assert.assertTrue(edit.getText().toString().endsWith("我們"));
        org.junit.Assert.assertEquals("trad", Prefs.get(ime).getString(Prefs.SCRIPT, null));
    }

    @Test
    public void scriptButtonCanBeHiddenAndGlobeMenu() throws Exception {
        setup();
        ime.onScriptChosen(false);
        org.junit.Assert.assertTrue(bar().getChildAt(0).getVisibility() == android.view.View.VISIBLE);
        Prefs.get(ime).edit().putBoolean(Prefs.SCRIPT_BUTTON, false).commit();
        connect(true);
        org.junit.Assert.assertTrue("繁简 button hidden", bar().getChildAt(0).getVisibility() == android.view.View.GONE);
        Key globe = kv().getLayout().find(Key.GLOBE);
        org.junit.Assert.assertTrue(ime.onLongPress(globe));
        org.junit.Assert.assertTrue(ime.isGlobeMenuShown());
        type("ㄋㄧˇ"); // typing with menu open (via code) still works and the menu can be closed
        connect(true);
        org.junit.Assert.assertFalse(ime.isGlobeMenuShown());
    }

    void voiceRoundTrip(String spoken) throws Exception {
        // a phone with Google's speech recognizer installed
        android.content.pm.ResolveInfo ri = new android.content.pm.ResolveInfo();
        ri.activityInfo = new android.content.pm.ActivityInfo();
        ri.activityInfo.packageName = "com.google.android.googlequicksearchbox";
        ri.activityInfo.name = "VoiceSearchActivity";
        org.robolectric.Shadows.shadowOf(ime.getPackageManager())
                .addResolveInfoForIntent(VoiceActivity.recognizeIntent(null), ri);
        type("ㄋㄧˇ");
        key(Key.MIC);
        if (pendingFlaky != null) flakyConn = flaky(pendingFlaky[0], pendingFlaky[1]);
        android.content.Intent started = org.robolectric.Shadows.shadowOf(
                (android.app.Application) ime.getApplicationContext()).getNextStartedActivity();
        assertEquals(VoiceActivity.class.getName(), started.getComponent().getClassName());
        org.junit.Assert.assertTrue(ZhuyinIME.voicePending());
        // the helper opens the recognizer and gets the text back
        org.robolectric.android.controller.ActivityController<VoiceActivity> vc =
                Robolectric.buildActivity(VoiceActivity.class, started).setup();
        org.robolectric.shadows.ShadowActivity sa = org.robolectric.Shadows.shadowOf(vc.get());
        org.robolectric.shadows.ShadowActivity.IntentForResult rec = sa.getNextStartedActivityForResult();
        assertEquals(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH, rec.intent.getAction());
        java.util.ArrayList<String> res = new java.util.ArrayList<>();
        res.add(spoken);
        android.content.Intent data = new android.content.Intent();
        data.putStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS, res);
        sa.receiveResult(rec.intent, Activity.RESULT_OK, data);
        org.junit.Assert.assertTrue(vc.get().isFinishing());
        if (restartAfterVoice) {
            // back in the app: the field reconnects and the speech is typed, keyboard unchanged
            ime.onStartInput(ei, true);
            connect(true);
        } else {
            // the field just gets focus back without restarting the keyboard
            org.robolectric.shadows.ShadowLooper.idleMainLooper(500, java.util.concurrent.TimeUnit.MILLISECONDS);
            sync();
        }
    }

    boolean restartAfterVoice = true;

    @Test
    public void voiceInputWhenFieldIsNotRestarted() throws Exception {
        restartAfterVoice = false;
        setup();
        voiceRoundTrip("我到了");
        assertEquals("你我到了", edit.getText().toString());
        org.junit.Assert.assertFalse(ZhuyinIME.voicePending());
    }

    @Test
    public void backClosesCandidateListFirst() throws Exception {
        setup();
        ime.onWindowShown(); // registers the Android 13+ back callback
        type("ㄋㄧ");
        ime.onExpand(true);
        bar().setExpanded(true);
        org.junit.Assert.assertTrue(ime.handleBack());
        org.junit.Assert.assertFalse(bar().isExpanded());
        org.junit.Assert.assertFalse("nothing left to close", ime.handleBack());
        key(' ');
        ime.onWindowHidden();
    }

    @Test
    public void voiceInputComesBackWithoutSwitchingKeyboard() throws Exception {
        setup();
        voiceRoundTrip("今天天氣很好");
        System.out.println("after voice: " + edit.getText());
        assertEquals("你今天天氣很好", edit.getText().toString());
        org.junit.Assert.assertFalse(ZhuyinIME.voicePending());
        type("ㄏㄠˇ"); // the keyboard still works right after
        key(' ');
        assertEquals("你今天天氣很好好", edit.getText().toString());
    }

    @Test
    public void voiceInputSimplified() throws Exception {
        prefScript = "simp";
        setup();
        voiceRoundTrip("今天天氣很好");
        assertEquals("你今天天气很好", edit.getText().toString());
    }

    @Test
    public void keyboardHeightSetting() throws Exception {
        setup();
        int h1 = kv().getMeasuredHeight();
        Prefs.get(ime).edit().putInt(Prefs.KB_HEIGHT, 140).putInt(Prefs.FONT_SIZE, 130).commit();
        connect(true);
        int h2 = kv().getMeasuredHeight();
        System.out.println("keyboard height 100% = " + h1 + "px, 140% = " + h2 + "px");
        org.junit.Assert.assertTrue(h2 > h1 * 1.3);
        type("ㄋㄧˇㄏㄠˇ");
        key(' ');
        assertEquals("你好", edit.getText().toString());
    }

    @Test
    public void pairPickedTwiceBecomesWordAndLongPressForgets() throws Exception {
        setup();
        for (int round = 0; round < 2; round++) {
            type("ㄌㄠˇ");
            pickText("老");
            type("ㄑㄧㄢˊ");
            pickText("錢");
        }
        assertEquals("老錢老錢", edit.getText().toString());
        type("ㄌㄠˇㄑㄧㄢˊ");
        System.out.println("after learning: " + cands().get(0).text);
        assertEquals("老錢", cands().get(0).text);
        ime.onCandidateLongPress(0);
        System.out.println("after long-press: " + cands().get(0).text);
        org.junit.Assert.assertNotEquals("老錢", cands().get(0).text);
    }

    @Test
    public void spaceIsFirstTone() throws Exception {
        setup();
        type("ㄒㄧ");
        key(' ');
        System.out.println("after ㄒㄧ space: " + text());
        assertEquals("ㄒㄧˉ", edit.getText().toString());
        type("ㄍㄨㄢˇ");
        System.out.println("after ㄍㄨㄢˇ: " + text());
        key(' ');
        assertEquals("吸管", edit.getText().toString());
    }

    @Test
    public void editorHidesComposingSpan() throws Exception {
        hideComposing = true;
        setup();
        type("ㄋㄧˇㄏㄠˇ");
        System.out.println("hidden span after ㄋㄧˇㄏㄠˇ: " + text());
        key(' ');
        System.out.println("hidden span after space: " + text());
        assertEquals("你好", edit.getText().toString());
    }

    @Test
    public void appRestartsInputAfterEveryKey() throws Exception {
        setup();
        for (char c : "ㄋㄧˇㄏㄠˇ".toCharArray()) {
            key(c);
            // app restarts the connection (like Gemini/Compose); composing span is finished
            ime.onFinishInputView(true);
            ime.onFinishInput();
            connect(false);
        }
        System.out.println("restart each key: " + text());
        key(' ');
        System.out.println("restart each key after space: " + text());
        assertEquals("你好", edit.getText().toString());
    }

    void tap(int code, boolean overlapNext) throws Exception {
        Field f = ZhuyinIME.class.getDeclaredField("kv");
        f.setAccessible(true);
        KeyboardView kv = (KeyboardView) f.get(ime);
        if (kv.getWidth() == 0) {
            kv.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
            kv.layout(0, 0, kv.getMeasuredWidth(), kv.getMeasuredHeight());
        }
        Key k = kv.getLayout().find(code);
        float x = k.x + k.w / 2, y = k.y + k.h / 2;
        long t = android.os.SystemClock.uptimeMillis();
        kv.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x, y, 0));
        org.robolectric.shadows.ShadowLooper.idleMainLooper(30, java.util.concurrent.TimeUnit.MILLISECONDS);
        kv.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 30, android.view.MotionEvent.ACTION_UP, x, y, 0));
        sync();
    }

    @Test
    public void realTouches() throws Exception {
        setup();
        for (char c : "ㄋㄧˇㄏㄠˇ".toCharArray()) tap(c, false);
        System.out.println("touch: " + text());
        tap(' ', false);
        tap(Key.DELETE, false);
        tap(Key.DELETE, false);
        System.out.println("touch after space + 2x delete: '" + text() + "'");
        for (char c : "ㄨㄛˇ".toCharArray()) tap(c, false);
        tap(' ', false);
        assertEquals("我", edit.getText().toString());
    }

    KeyboardView kv() throws Exception {
        Field f = ZhuyinIME.class.getDeclaredField("kv");
        f.setAccessible(true);
        KeyboardView kv = (KeyboardView) f.get(ime);
        if (kv.getWidth() == 0) {
            kv.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
            kv.layout(0, 0, kv.getMeasuredWidth(), kv.getMeasuredHeight());
        }
        return kv;
    }

    /** Reproduces the device log: delete pressed while composing switched page and never stopped. */
    @Test
    public void deleteRepeatStopsAfterRelease() throws Exception {
        setup();
        edit.getText().append("abcdefghij");
        Selection.setSelection(edit.getText(), 10);
        sync();
        tap('ㄎ', false);                       // now on page 2
        KeyboardView kv = kv();
        Key del = kv.getLayout().find(Key.DELETE);
        float x = del.x + del.w / 2, y = del.y + del.h / 2;
        long t = android.os.SystemClock.uptimeMillis();
        kv.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x, y, 0));
        sync();                                  // deletes ㄎ, page switches back to 1
        org.robolectric.shadows.ShadowLooper.idleMainLooper(700, java.util.concurrent.TimeUnit.MILLISECONDS);
        sync();
        String held = edit.getText().toString();
        kv.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 700, android.view.MotionEvent.ACTION_UP, x, y, 0));
        org.robolectric.shadows.ShadowLooper.idleMainLooper(2000, java.util.concurrent.TimeUnit.MILLISECONDS);
        sync();
        String after = edit.getText().toString();
        System.out.println("delete held: '" + held + "' after release+2s: '" + after + "'");
        assertEquals("deleting must stop after release", held, after);
        tap('ㄋ', false); tap('ㄧ', false); tap('ˇ', false);
        tap(' ', false);
        System.out.println("typing after delete: " + text());
        assertEquals(held + "你", edit.getText().toString());
    }

    @Test
    public void simplifiedOutput() throws Exception {
        prefScript = "simp";
        setup();
        type("ㄊㄞˊㄨㄢ");
        key(' ');
        type("ㄨㄛˇㄇㄣ˙");
        key(' ');
        System.out.println("simp: " + text());
        assertEquals("台湾我们", edit.getText().toString());
    }

    @Test
    public void daqianLayout() throws Exception {
        prefLayout = "daqian";
        setup();
        type("ㄋㄧˇㄏㄠˇ");
        key(' ');
        assertEquals("你好", edit.getText().toString());
    }

    @Test
    public void dualPageSwitching() throws Exception {
        setup();
        Field f = ZhuyinIME.class.getDeclaredField("kv");
        f.setAccessible(true);
        KeyboardView kv = (KeyboardView) f.get(ime);
        String p0 = kv.getLayout().name;
        key('ㄆ');
        String p1 = kv.getLayout().name;
        key('ㄧ'); key('ㄣ'); key('ˇ');
        String p2 = kv.getLayout().name;
        key(Key.SHIFT);
        String p3 = kv.getLayout().name;
        System.out.println("pages: " + p0 + " -> " + p1 + " -> " + p2 + " -> shift " + p3);
        assertEquals("zh1,zh2,zh1,zh2", p0 + "," + p1 + "," + p2 + "," + p3);
    }

    @Test
    public void cursorMovedAwayResets() throws Exception {
        setup();
        edit.getText().append("abc");
        Selection.setSelection(edit.getText(), 3);
        sync();
        type("ㄋㄧˇ");
        Selection.setSelection(edit.getText(), 0);
        sync();
        type("ㄏㄠˇ");
        key(' ');
        System.out.println("moved: " + text());
        assertEquals("好abcㄋㄧˇ", edit.getText().toString());
    }

    /** An app that is still coming back to the foreground: says "ok" but throws the text away. */
    class FlakyConnection extends android.view.inputmethod.InputConnectionWrapper {
        int dropCommits, staleReads, commits;
        FlakyConnection(InputConnection target, int dropCommits, int staleReads) {
            super(target, false);
            this.dropCommits = dropCommits;
            this.staleReads = staleReads;
        }
        @Override public boolean commitText(CharSequence t, int pos) {
            commits++;
            if (dropCommits > 0) { dropCommits--; return true; }
            return super.commitText(t, pos);
        }
        @Override public CharSequence getTextBeforeCursor(int n, int flags) {
            if (staleReads > 0) { staleReads--; return ""; }
            return super.getTextBeforeCursor(n, flags);
        }
    }

    int[] pendingFlaky;
    FlakyConnection flakyConn;

    FlakyConnection flaky(int drop, int stale) throws Exception {
        FlakyConnection f = new FlakyConnection(ic, drop, stale);
        set("mStartedInputConnection", f);
        return f;
    }

    void waitVoice(int ms) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS);
        sync();
    }

    @Test
    public void longVoiceIsResentWhenTheAppDropsIt() throws Exception {
        restartAfterVoice = false;
        setup();
        String said = "我現在在路上大概再過二十分鐘就會到請你們先點餐不用等我謝謝";
        pendingFlaky = new int[] {2, 0};
        voiceRoundTrip(said);
        FlakyConnection f = flakyConn;
        waitVoice(3000);
        assertEquals("你" + said, edit.getText().toString());
        org.junit.Assert.assertFalse(ZhuyinIME.voicePending());
        org.junit.Assert.assertEquals(3, f.commits);
    }

    @Test
    public void voiceIsNotTypedTwiceWhenTheFieldIsSlowToShowIt() throws Exception {
        restartAfterVoice = false;
        setup();
        pendingFlaky = new int[] {0, 2}; // text arrives, but the field reports it late
        voiceRoundTrip("今天天氣很好");
        FlakyConnection f = flakyConn;
        waitVoice(3000);
        assertEquals("你今天天氣很好", edit.getText().toString());
        org.junit.Assert.assertEquals(1, f.commits);
    }

    @Test
    public void voiceGoesToClipboardWhenItCannotBeTyped() throws Exception {
        restartAfterVoice = false;
        setup();
        pendingFlaky = new int[] {1000, 0}; // never keeps the text
        voiceRoundTrip("幫我買兩杯咖啡");
        waitVoice(20000);
        org.junit.Assert.assertFalse(ZhuyinIME.voicePending());
        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                ime.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        assertEquals("幫我買兩杯咖啡", cm.getPrimaryClip().getItemAt(0).getText().toString());
        assertEquals("語音文字已複製,長按輸入框即可貼上",
                org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
    }

    String idleTexts() throws Exception {
        StringBuilder b = new StringBuilder();
        for (Candidate c : cands()) b.append(c.text).append(' ');
        return b.toString();
    }

    @Test
    public void punctuationIsHalfWidthByDefault() throws Exception {
        prefScript = "trad";
        setup();
        org.junit.Assert.assertTrue(idleTexts(), idleTexts().startsWith(", . 、 ? ! : ;"));
        key(Key.SYMBOLS);
        assertEquals("zh_sym_half", kv().getLayout().name);
        key(',');
        key('?');
        key('、');
        assertEquals(",?、", edit.getText().toString());

        key(Key.WIDTH); // 半形 -> 全形, remembered
        assertEquals("zh_sym", kv().getLayout().name);
        assertEquals("全形", kv().getLayout().find(Key.WIDTH).label);
        org.junit.Assert.assertTrue(Prefs.get(ime).getBoolean(Prefs.FULL_WIDTH, false));
        org.junit.Assert.assertTrue(idleTexts(), idleTexts().startsWith("， 。 、 ？ ！"));
        key('，');
        assertEquals(",?、，", edit.getText().toString());
        key(Key.SYMBOLS2);
        assertEquals("zh_sym2", kv().getLayout().name);

        key(Key.WIDTH); // back to 半形 on the #+= page too
        assertEquals("zh_sym2_half", kv().getLayout().name);
        assertEquals("半形", kv().getLayout().find(Key.WIDTH).label);
        org.junit.Assert.assertFalse(Prefs.get(ime).getBoolean(Prefs.FULL_WIDTH, true));

        // English symbols never had a width key and stay plain ASCII.
        key(Key.LETTERS);
        key(Key.GLOBE);
        key(Key.SYMBOLS);
        assertEquals("en_sym", kv().getLayout().name);
        org.junit.Assert.assertNull(kv().getLayout().find(Key.WIDTH));
    }

    @Test
    public void fullWidthSettingIsUsed() throws Exception {
        prefScript = "trad";
        setup();
        Prefs.get(ime).edit().putBoolean(Prefs.FULL_WIDTH, true).commit();
        connect(false); // settings are re-read when the keyboard opens
        org.junit.Assert.assertTrue(idleTexts(), idleTexts().startsWith("， 。"));
        key(Key.SYMBOLS);
        assertEquals("zh_sym", kv().getLayout().name);
    }

    // ---------------------------------------------------------------- 🎤 inside the keyboard

    org.robolectric.shadows.ShadowSpeechRecognizer recognizerReady(boolean allowMic) throws Exception {
        android.content.pm.ResolveInfo ri = new android.content.pm.ResolveInfo();
        ri.serviceInfo = new android.content.pm.ServiceInfo();
        ri.serviceInfo.packageName = "com.google.android.tts";
        ri.serviceInfo.name = "GoogleRecognitionService";
        org.robolectric.Shadows.shadowOf(ime.getPackageManager()).addResolveInfoForIntent(
                new android.content.Intent(android.speech.RecognitionService.SERVICE_INTERFACE), ri);
        org.robolectric.shadows.ShadowApplication app = org.robolectric.Shadows.shadowOf(
                (android.app.Application) ime.getApplicationContext());
        if (allowMic) app.grantPermissions(android.Manifest.permission.RECORD_AUDIO);
        else app.denyPermissions(android.Manifest.permission.RECORD_AUDIO);
        org.junit.Assert.assertTrue(android.speech.SpeechRecognizer.isRecognitionAvailable(ime));
        return null;
    }

    org.robolectric.shadows.ShadowSpeechRecognizer recognizer() {
        org.robolectric.shadows.ShadowLooper.idleMainLooper(); // the recognizer connects asynchronously
        return org.robolectric.shadow.api.Shadow.extract(
                org.robolectric.shadows.ShadowSpeechRecognizer.getLatestSpeechRecognizer());
    }

    static android.os.Bundle said(String text) {
        android.os.Bundle b = new android.os.Bundle();
        java.util.ArrayList<String> l = new java.util.ArrayList<>();
        l.add(text);
        b.putStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION, l);
        return b;
    }

    void idle() {
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        sync();
    }

    @Test
    public void micListensInsideTheKeyboard() throws Exception {
        setup();
        recognizerReady(true);
        type("ㄋㄧˇ");
        key(Key.MIC);
        org.junit.Assert.assertTrue(ime.isListening());
        assertEquals("你", edit.getText().toString()); // zhuyin committed before listening
        org.robolectric.shadows.ShadowSpeechRecognizer r = recognizer();
        assertEquals("zh-TW", r.getLastRecognizerIntent().getStringExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE));
        r.triggerOnReadyForSpeech(new android.os.Bundle());
        assertEquals("請說話…", bar().voiceStatus());
        r.triggerOnPartialResults(said("我現在"));
        idle();
        assertEquals("你我現在", edit.getText().toString());
        r.triggerOnPartialResults(said("我現在在路上"));
        idle();
        assertEquals("你我現在在路上", edit.getText().toString());
        r.triggerOnResults(said("我現在在路上大概二十分鐘到"));
        idle();
        assertEquals("你我現在在路上大概二十分鐘到", edit.getText().toString());
        org.junit.Assert.assertFalse(ime.isListening());
        org.junit.Assert.assertNull(bar().voiceStatus());
        type("ㄏㄠˇ"); // keyboard works right after
        key(' ');
        assertEquals("你我現在在路上大概二十分鐘到好", edit.getText().toString());
    }

    @Test
    public void simplifiedSpeechComesOutTraditional() throws Exception {
        prefScript = "trad";
        setup();
        recognizerReady(true);
        key(Key.MIC);
        org.robolectric.shadows.ShadowSpeechRecognizer r = recognizer();
        r.triggerOnReadyForSpeech(new android.os.Bundle());
        r.triggerOnPartialResults(said("我们这里"));
        idle();
        assertEquals("我們這裡", edit.getText().toString());
        r.triggerOnResults(said("我们这里头发很干净"));
        idle();
        assertEquals("我們這裡頭髮很乾淨", edit.getText().toString());
    }

    @Test
    public void speechFollowsSimplifiedSetting() throws Exception {
        prefScript = "simp";
        setup();
        recognizerReady(true);
        key(Key.MIC);
        org.robolectric.shadows.ShadowSpeechRecognizer r = recognizer();
        r.triggerOnReadyForSpeech(new android.os.Bundle());
        r.triggerOnResults(said("我們這裡"));
        idle();
        assertEquals("我们这里", edit.getText().toString());
    }

    @Test
    public void appRestartingTheFieldMidSpeechDoesNotDuplicate() throws Exception {
        setup();
        recognizerReady(true);
        key(Key.MIC);
        org.robolectric.shadows.ShadowSpeechRecognizer r = recognizer();
        r.triggerOnPartialResults(said("今天"));
        idle();
        // the app (e.g. Facebook) drops the composing span and restarts the field
        new BaseInputConnection(edit, true).finishComposingText();
        ime.onStartInput(ei, true);
        connect(true);
        org.junit.Assert.assertTrue("still listening", ime.isListening());
        r.triggerOnPartialResults(said("今天天氣"));
        idle();
        r.triggerOnResults(said("今天天氣很好"));
        idle();
        assertEquals("今天天氣很好", edit.getText().toString());
    }

    @Test
    public void typingWhileListeningKeepsWhatWasSaid() throws Exception {
        setup();
        recognizerReady(true);
        key(Key.MIC);
        recognizer().triggerOnPartialResults(said("好的"));
        idle();
        key(Key.DELETE); // stops listening, then the key works as usual
        org.junit.Assert.assertFalse(ime.isListening());
        assertEquals("好", edit.getText().toString());
    }

    @Test
    public void tapMicAgainOrDoneFinishes() throws Exception {
        setup();
        recognizerReady(true);
        key(Key.MIC);
        recognizer().triggerOnPartialResults(said("謝謝"));
        idle();
        key(Key.MIC); // done talking
        assertEquals("辨識中…", bar().voiceStatus());
        recognizer().triggerOnResults(said("謝謝你"));
        idle();
        assertEquals("謝謝你", edit.getText().toString());
    }

    @Test
    public void silenceShowsAHint() throws Exception {
        setup();
        recognizerReady(true);
        key(Key.MIC);
        recognizer().triggerOnError(android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT);
        idle();
        org.junit.Assert.assertFalse(ime.isListening());
        assertEquals("沒有聽到聲音,請再按一次 🎤", org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        assertEquals("", edit.getText().toString());
    }

    @Test
    public void micAsksForPermissionOnce() throws Exception {
        setup();
        recognizerReady(false);
        key(Key.MIC);
        android.content.Intent i = org.robolectric.Shadows.shadowOf(
                (android.app.Application) ime.getApplicationContext()).getNextStartedActivity();
        assertEquals(MicPermissionActivity.class.getName(), i.getComponent().getClassName());
        org.junit.Assert.assertFalse(ime.isListening());
        // allowed: listening starts when the keyboard is back
        recognizerReady(true);
        ZhuyinIME.onMicPermission(true);
        connect(true);
        org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
        org.junit.Assert.assertTrue(ime.isListening());
    }

    @Test
    public void refusedMicFallsBackToVoiceScreen() throws Exception {
        setup();
        recognizerReady(false);
        ZhuyinIME.onMicPermission(false);
        android.content.pm.ResolveInfo ri = new android.content.pm.ResolveInfo();
        ri.activityInfo = new android.content.pm.ActivityInfo();
        ri.activityInfo.packageName = "com.google.android.googlequicksearchbox";
        ri.activityInfo.name = "VoiceSearchActivity";
        org.robolectric.Shadows.shadowOf(ime.getPackageManager())
                .addResolveInfoForIntent(VoiceActivity.recognizeIntent(null), ri);
        key(Key.MIC);
        android.content.Intent i = org.robolectric.Shadows.shadowOf(
                (android.app.Application) ime.getApplicationContext()).getNextStartedActivity();
        assertEquals(VoiceActivity.class.getName(), i.getComponent().getClassName());
    }
}
