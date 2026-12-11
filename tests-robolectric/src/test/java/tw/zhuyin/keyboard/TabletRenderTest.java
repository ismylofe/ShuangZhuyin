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

/** Keyboard on a 10-inch tablet (portrait), for the Play tablet screenshots. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE, qualifiers = "w800dp-h1280dp-night-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TabletRenderTest {

    private static void save(View v, String name) throws Exception {
        int w = 1600;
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

    private static KeyboardView kv(ZhuyinIME ime) throws Exception {
        Field f = ZhuyinIME.class.getDeclaredField("kv");
        f.setAccessible(true);
        return (KeyboardView) f.get(ime);
    }

    private static void press(ZhuyinIME ime, int code) throws Exception {
        KeyboardView kv = kv(ime);
        if (kv.getLayout().find(code) == null) ime.onKey(kv.getLayout().find(Key.SHIFT));
        ime.onKey(kv(ime).getLayout().find(code));
    }

    private ZhuyinIME fresh() throws Exception {
        ZhuyinIME ime = Robolectric.setupService(ZhuyinIME.class);
        ime.onCreateInputView();
        android.view.inputmethod.EditorInfo ei = new android.view.inputmethod.EditorInfo();
        ei.inputType = android.text.InputType.TYPE_CLASS_TEXT;
        ime.onStartInputView(ei, false);
        return ime;
    }

    private View root(ZhuyinIME ime) throws Exception {
        Field f = ZhuyinIME.class.getDeclaredField("root");
        f.setAccessible(true);
        return (View) f.get(ime);
    }

    @Test
    public void renderTablet() throws Exception {
        String assets = "/home/user/ZhuyinKeyboard/app/src/main/assets";
        Field inst = Dictionary.class.getDeclaredField("sInstance");
        inst.setAccessible(true);
        inst.set(null, Dictionary.forTest(new FileInputStream(assets + "/dict.txt"),
                new FileInputStream(assets + "/assoc.txt")));
        android.app.Application app = (android.app.Application) org.robolectric.RuntimeEnvironment.getApplication();
        Prefs.get(app).edit().putString(Prefs.SCRIPT, "trad").commit();

        ZhuyinIME a = fresh();
        for (char ch : "ㄐㄧㄣㄊㄧㄢㄊㄧㄢㄑㄧˋㄏㄣˇㄏㄠˇ".toCharArray()) press(a, ch);
        save(root(a), "tab1_sentence.png");

        ZhuyinIME b = fresh();
        for (char ch : "ㄒㄧ".toCharArray()) press(b, ch);
        press(b, ' ');
        for (char ch : "ㄍㄨㄢ".toCharArray()) press(b, ch);
        save(root(b), "tab2_page2.png");

        Prefs.get(app).edit().remove(Prefs.SCRIPT).commit();
        ZhuyinIME c = fresh();
        save(root(c), "tab3_chooser.png");
        Prefs.get(app).edit().putString(Prefs.SCRIPT, "trad").commit();

        ZhuyinIME d = fresh();
        Field bf = ZhuyinIME.class.getDeclaredField("bar");
        bf.setAccessible(true);
        ((CandidateBar) bf.get(d)).showVoice("聆聽中…");
        save(root(d), "tab4_voice.png");
    }
}
