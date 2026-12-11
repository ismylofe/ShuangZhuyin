package tw.zhuyin.keyboard;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Field;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE, qualifiers = "w375dp-h812dp-night-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RenderTest {

    static int W = 1125;
    private static void save(View v, String name) throws Exception {
        int w = W;
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
        Bitmap b = Bitmap.createBitmap(v.getMeasuredWidth(), v.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dir = new File(System.getProperty("out.dir"));
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, name))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
        System.out.println("saved " + name + " " + b.getWidth() + "x" + b.getHeight());
    }

    private static Key key(ZhuyinIME ime, int code) throws Exception {
        Field f = ZhuyinIME.class.getDeclaredField("kv");
        f.setAccessible(true);
        KeyboardView kv = (KeyboardView) f.get(ime);
        Key k = kv.getLayout().find(code);
        if (k == null) throw new IllegalStateException("no key " + code + " in " + kv.getLayout().name);
        return k;
    }

    /** Like a user: press ⇧ to change zhuyin page when the symbol is on the other page. */
    private static Key keyAny(ZhuyinIME ime, int code) throws Exception {
        Field f = ZhuyinIME.class.getDeclaredField("kv");
        f.setAccessible(true);
        KeyboardView kv = (KeyboardView) f.get(ime);
        if (kv.getLayout().find(code) == null) ime.onKey(kv.getLayout().find(Key.SHIFT));
        return key(ime, code);
    }

    @Test
    public void renderSettingsAndSizes() throws Exception {
        String assets = "/home/user/ZhuyinKeyboard/app/src/main/assets";
        Dictionary d = Dictionary.forTest(new FileInputStream(assets + "/dict.txt"),
                new FileInputStream(assets + "/assoc.txt"));
        Field inst = Dictionary.class.getDeclaredField("sInstance");
        inst.setAccessible(true);
        inst.set(null, d);
        d.addUserWord("阿凱", "ㄚ ㄎㄞˇ");
        d.addUserWord("小蕙", "ㄒㄧㄠ ㄏㄨㄟ");
        d.learn("吸管"); d.learn("吸管"); d.learn("我們");

        android.app.Activity sa = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        View sv = ((android.view.ViewGroup) sa.findViewById(android.R.id.content)).getChildAt(0);
        save(((android.view.ViewGroup) sv).getChildAt(0), "s1_settings.png");
        android.app.Activity ua = Robolectric.buildActivity(UserDictActivity.class).setup().get();
        View uv = ((android.view.ViewGroup) ua.findViewById(android.R.id.content)).getChildAt(0);
        save(((android.view.ViewGroup) uv).getChildAt(0), "s2_my_words.png");

        Prefs.get(sa).edit().putInt(Prefs.KB_HEIGHT, 130).putInt(Prefs.FONT_SIZE, 130).commit();
        ZhuyinIME ime = Robolectric.setupService(ZhuyinIME.class);
        View root = ime.onCreateInputView();
        android.view.inputmethod.EditorInfo ei = new android.view.inputmethod.EditorInfo();
        ei.inputType = android.text.InputType.TYPE_CLASS_TEXT;
        ime.onStartInputView(ei, false);
        root = ime.getWindow().getWindow().getDecorView().findViewById(android.R.id.content) != null
                ? root : root;
        ime.onKey(key(ime, 'ㄒ'));
        ime.onKey(key(ime, 'ㄧ'));
        save(root, "s3_keyboard_130.png");
        Prefs.get(sa).edit().remove(Prefs.KB_HEIGHT).remove(Prefs.FONT_SIZE).commit();
        // idle bar: first-time chooser, then gear + 繁 button
        Prefs.get(sa).edit().remove(Prefs.KB_HEIGHT).remove(Prefs.FONT_SIZE).remove(Prefs.SCRIPT).commit();
        ZhuyinIME ime2 = Robolectric.setupService(ZhuyinIME.class);
        View root2 = ime2.onCreateInputView();
        ime2.onStartInputView(ei, false);
        save(root2, "t1_first_time_chooser.png");
        ime2.onScriptChosen(false);
        save(root2, "t2_idle_tools.png");
        Field kvf = ZhuyinIME.class.getDeclaredField("kv");
        kvf.setAccessible(true);
        ime2.onLongPress(key(ime2, Key.GLOBE));
        save(root2, "t3_globe_menu.png");
        // store screenshots: a whole sentence without tones, and page 2 after an initial
        ZhuyinIME ime3 = Robolectric.setupService(ZhuyinIME.class);
        View root3 = ime3.onCreateInputView();
        ime3.onStartInputView(ei, false);
        for (char ch : "ㄐㄧㄣㄊㄧㄢㄊㄧㄢㄑㄧˋㄏㄣˇㄏㄠˇ".toCharArray()) ime3.onKey(keyAny(ime3, ch));
        save(root3, "p1_sentence.png");
        ZhuyinIME ime4 = Robolectric.setupService(ZhuyinIME.class);
        View root4 = ime4.onCreateInputView();
        ime4.onStartInputView(ei, false);
        for (char ch : "ㄒㄧ".toCharArray()) ime4.onKey(key(ime4, ch));
        ime4.onKey(key(ime4, ' '));
        for (char ch : "ㄍㄨㄢ".toCharArray()) ime4.onKey(keyAny(ime4, ch));
        save(root4, "p2_page2.png");
        // expanded candidates: paged, never taller than the keyboard
        ZhuyinIME ime5 = Robolectric.setupService(ZhuyinIME.class);
        View root5 = ime5.onCreateInputView();
        ime5.onStartInputView(ei, false);
        ime5.onKey(key(ime5, 'ㄋ'));
        ime5.onKey(keyAny(ime5, 'ㄧ'));
        save(root5, "c0_before_expand.png");
        int h0 = root5.getMeasuredHeight();
        ime5.onExpand(true);
        save(root5, "c1_expanded.png");
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        save(root5, "c1_expanded.png");
        org.junit.Assert.assertEquals("panel must not grow the keyboard", h0, root5.getMeasuredHeight());
        Field cpf = ZhuyinIME.class.getDeclaredField("candPanel");
        cpf.setAccessible(true);
        CandidatePanel cp = (CandidatePanel) cpf.get(ime5);
        System.out.println("candidate pages: " + cp.pageCount());
        org.junit.Assert.assertTrue(cp.pageCount() > 1);
        java.lang.reflect.Method sp = CandidatePanel.class.getDeclaredMethod("showPage", int.class);
        sp.setAccessible(true);
        sp.invoke(cp, 1);
        save(root5, "c2_page2.png");

    }

    @Test
    public void renderSymbolWidths() throws Exception {
        String assets = "/home/user/ZhuyinKeyboard/app/src/main/assets";
        Field inst = Dictionary.class.getDeclaredField("sInstance");
        inst.setAccessible(true);
        inst.set(null, Dictionary.forTest(new FileInputStream(assets + "/dict.txt"),
                new FileInputStream(assets + "/assoc.txt")));
        android.app.Application app = (android.app.Application) org.robolectric.RuntimeEnvironment.getApplication();
        Prefs.get(app).edit().putString(Prefs.SCRIPT, "trad").commit();
        ZhuyinIME ime = Robolectric.setupService(ZhuyinIME.class);
        View root = ime.onCreateInputView();
        android.view.inputmethod.EditorInfo ei = new android.view.inputmethod.EditorInfo();
        ei.inputType = android.text.InputType.TYPE_CLASS_TEXT;
        ime.onStartInputView(ei, false);
        Field f = ZhuyinIME.class.getDeclaredField("kv");
        f.setAccessible(true);
        KeyboardView kv = (KeyboardView) f.get(ime);
        ime.onKey(kv.getLayout().find(Key.SYMBOLS));
        save(root, "w1_symbols_half.png");
        ime.onKey(kv.getLayout().find(Key.WIDTH));
        save(root, "w2_symbols_full.png");
        ime.onKey(kv.getLayout().find(Key.WIDTH));
        android.app.Activity sa = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        View sv = ((android.view.ViewGroup) sa.findViewById(android.R.id.content)).getChildAt(0);
        save(((android.view.ViewGroup) sv).getChildAt(0), "w3_settings.png");
    }

    @Test
    public void renderListening() throws Exception {
        String assets = "/home/user/ZhuyinKeyboard/app/src/main/assets";
        Field inst = Dictionary.class.getDeclaredField("sInstance");
        inst.setAccessible(true);
        inst.set(null, Dictionary.forTest(new FileInputStream(assets + "/dict.txt"),
                new FileInputStream(assets + "/assoc.txt")));
        android.app.Application app = (android.app.Application) org.robolectric.RuntimeEnvironment.getApplication();
        Prefs.get(app).edit().putString(Prefs.SCRIPT, "trad").commit();
        ZhuyinIME ime = Robolectric.setupService(ZhuyinIME.class);
        View root = ime.onCreateInputView();
        android.view.inputmethod.EditorInfo ei = new android.view.inputmethod.EditorInfo();
        ei.inputType = android.text.InputType.TYPE_CLASS_TEXT;
        ime.onStartInputView(ei, false);
        Field bf = ZhuyinIME.class.getDeclaredField("bar");
        bf.setAccessible(true);
        ((CandidateBar) bf.get(ime)).showVoice("聆聽中…");
        save(root, "v1_listening.png");
    }

    @Test
    public void render() throws Exception {
        String assets = "/home/user/ZhuyinKeyboard/app/src/main/assets";
        Dictionary d = Dictionary.forTest(new FileInputStream(assets + "/dict.txt"),
                new FileInputStream(assets + "/assoc.txt"));
        Field inst = Dictionary.class.getDeclaredField("sInstance");
        inst.setAccessible(true);
        inst.set(null, d);

        ZhuyinIME ime = Robolectric.setupService(ZhuyinIME.class);
        View root = ime.onCreateInputView();
        android.view.inputmethod.EditorInfo ei = new android.view.inputmethod.EditorInfo();
        ei.inputType = android.text.InputType.TYPE_CLASS_TEXT;
        ei.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH;
        ime.onStartInputView(ei, false);
        save(root, "1_zhuyin_page1.png");

        ime.onKey(key(ime, 'ㄆ'));
        save(root, "2_after_p.png");
        ime.onKey(key(ime, 'ㄧ'));
        ime.onKey(key(ime, 'ㄣ'));
        ime.onKey(key(ime, 'ˇ'));
        save(root, "3_pin3.png");

        ime.onKey(key(ime, Key.GLOBE));
        save(root, "4_english.png");

        ime.onKey(key(ime, Key.SYMBOLS));
        save(root, "5_en_symbols.png");
        ime.onKey(key(ime, Key.LETTERS));
        ime.onKey(key(ime, Key.GLOBE));
        ime.onKey(key(ime, Key.SYMBOLS));
        save(root, "6_zh_symbols.png");
        ime.onKey(key(ime, Key.EMOJI));
        save(root, "7_emoji.png");
        ime.onEmojiBack();
        W = 2160;
        save(root, "8_fold_unfolded.png");
    }
}
