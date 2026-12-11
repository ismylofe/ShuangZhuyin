package tw.zhuyin.keyboard;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.View;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/** Launcher screen: setup steps, a test field and preferences. */
public class SettingsActivity extends Activity {

    private TextView status;
    private TextView logView;
    private float dp;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dp = getResources().getDisplayMetrics().density;
        final SharedPreferences prefs = Prefs.get(this);

        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * dp);
        col.setPadding(pad, pad, pad, pad);
        scroll.addView(col);

        TextView title = text("雙注音", 26);
        col.addView(title);
        col.addView(text("雙頁注音鍵盤(可改大千排列):支援免聲調、簡拼、整句選字、聯想詞、學習常用字,可輸出繁體或簡體。", 15));

        status = text("", 15);
        col.addView(status);

        Button enable = button("① 在系統設定中啟用「雙注音」");
        enable.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
            }
        });
        col.addView(enable);

        Button pick = button("② 切換目前輸入法為「雙注音」");
        pick.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showInputMethodPicker();
            }
        });
        col.addView(pick);

        col.addView(text("③ 在這裡試打:", 15));
        EditText test = new EditText(this);
        test.setHint("點這裡測試輸入");
        test.setMinLines(2);
        col.addView(test);

        col.addView(header("鍵盤排列"));
        col.addView(radio(prefs, Prefs.LAYOUT, new String[]{"dual", "daqian"},
                new String[]{"雙頁注音(聲母頁 / 韻母聲調頁)", "大千排列(單頁,同電腦注音)"}, "dual"));
        col.addView(check(prefs, Prefs.AUTO_PAGE, "雙頁注音:打完聲母自動切到韻母頁", true));

        col.addView(header("鍵盤大小"));
        final KeyboardView preview = new KeyboardView(this);
        preview.setTheme(Theme.current(this));
        preview.setLayout(Layouts.zhuyin1());
        preview.setScale(Prefs.heightPct(this) / 100f, Prefs.fontPct(this) / 100f);
        final SeekBar[] bars = new SeekBar[2];
        bars[0] = slider(col, prefs, Prefs.KB_HEIGHT, "鍵盤高度", 70, 150, Prefs.heightPct(this), preview);
        bars[1] = slider(col, prefs, Prefs.FONT_SIZE, "按鍵與候選字大小", 80, 150, Prefs.fontPct(this), preview);
        col.addView(text("預覽(下次叫出鍵盤時套用):", 13));
        col.addView(preview, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        Button resetSize = button("恢復預設大小");
        resetSize.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bars[0].setProgress(100 - 70);
                bars[1].setProgress(100 - 80);
            }
        });
        col.addView(resetSize);

        col.addView(header("輸出文字"));
        col.addView(radio(prefs, Prefs.SCRIPT, new String[]{"trad", "simp"},
                new String[]{"繁體中文", "简体中文"}, "trad"));
        col.addView(check(prefs, Prefs.SCRIPT_BUTTON, "鍵盤上方顯示「繁/简」切換按鈕", true));
        col.addView(check(prefs, Prefs.FULL_WIDTH,
                "中文標點用全形(，。？！)\n不勾 = 半形(, . ? !);符號頁的「半形/全形」鍵也能切換", false));

        col.addView(header("設定"));
        col.addView(check(prefs, Prefs.VIBRATE, "按鍵震動", true));
        col.addView(check(prefs, Prefs.SOUND, "按鍵音效", false));
        col.addView(check(prefs, Prefs.ASSOC, "選字後顯示聯想詞", true));
        col.addView(check(prefs, Prefs.LEARN, "記住常用字詞(優先排序)", true));

        col.addView(header("主題"));
        RadioGroup rg = new RadioGroup(this);
        final String[] values = {"auto", "dark", "light"};
        String[] labels = {"跟隨系統", "深色", "淺色"};
        String cur = prefs.getString(Theme.PREF_THEME, "auto");
        for (int i = 0; i < values.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setText(labels[i]);
            rb.setId(1000 + i);
            rg.addView(rb);
            if (values[i].equals(cur)) rb.setChecked(true);
        }
        rg.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                prefs.edit().putString(Theme.PREF_THEME, values[checkedId - 1000]).apply();
            }
        });
        col.addView(rg);

        col.addView(header("打字學習"));
        col.addView(text("• 選過的字詞會排到前面\n"
                + "• 同一段注音分次選字(阿 + 凱),會記成新詞「阿凱」\n"
                + "• 一個字接一個字選,同樣的組合出現第二次,也會記成新詞\n"
                + "• 長按候選字:忘記這個字詞的學習紀錄\n"
                + "• 「我的詞庫」可以自己加詞(例如人名、店名)、刪除、備份", 14));
        Button myWords = button("我的詞庫(自訂詞 / 學過的字詞)");
        myWords.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, UserDictActivity.class));
            }
        });
        col.addView(myWords);
        Button clear = button("清除全部學習記錄");
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new android.app.AlertDialog.Builder(SettingsActivity.this)
                        .setMessage("確定要清除所有學過的字詞和自訂詞嗎?")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("清除", new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int which) {
                                Dictionary.get(SettingsActivity.this).clearUser();
                                Toast.makeText(SettingsActivity.this, "已清除", Toast.LENGTH_SHORT).show();
                            }
                        }).show();
            }
        });
        col.addView(clear);

        col.addView(header("除錯紀錄"));
        col.addView(text("打字有問題時:在出問題的 App 試打幾個字,回到這裡按「複製紀錄」,貼給開發者。紀錄不含你送出的文字內容。", 13));
        final CheckBox dbg = check(prefs, Prefs.DEBUG_LOG, "記錄除錯資訊", false);
        col.addView(dbg);
        Button copy = button("複製紀錄");
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                android.content.ClipboardManager cm =
                        (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                String log = DebugLog.readFile(SettingsActivity.this);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("zhuyin-log", log));
                Toast.makeText(SettingsActivity.this, "已複製 " + log.length() + " 字", Toast.LENGTH_SHORT).show();
            }
        });
        col.addView(copy);
        Button clearLog = button("清除紀錄");
        clearLog.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                DebugLog.clear(SettingsActivity.this);
                logView.setText("");
            }
        });
        col.addView(clearLog);
        logView = text("", 11);
        logView.setTypeface(android.graphics.Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        col.addView(logView);

        col.addView(header("使用說明"));
        col.addView(text("• 空白鍵:還沒打聲調時代表一聲(ㄒㄧ + 空白 = ㄒㄧˉ);都有聲調後選第一個候選字\n"
                + "• 確認鍵:直接送出注音符號\n• ⇧:雙頁注音時手動切換聲母/韻母頁\n"
                + "• 🌐:切換中/英\n• 長按 🌐:切換輸入法 / 開啟雙注音設定\n• 候選列左邊「繁/简」:選擇輸出繁體或简体(可在上方關閉)\n• 🎤:在鍵盤裡直接說話,邊說邊出字;再按一次 🎤 或「完成」結束;長按 🎤:改用系統的語音輸入法\n"
                + "• 候選列右側 ∨:展開全部候選字", 15));
        col.addView(header("授權"));
        col.addView(text("詞庫資料來自 McBopomofo 小麥注音(MIT License);簡繁轉換資料來自 OpenCC(Apache License 2.0)。", 13));

        scroll.setClipToPadding(false);
        SystemBars.pad(scroll, true, true);
        setContentView(scroll);
        if (!prefs.contains(Prefs.SCRIPT)) askScript(prefs);
    }

    /** First launch: let the user confirm Traditional or Simplified output. */
    private void askScript(final SharedPreferences prefs) {
        new android.app.AlertDialog.Builder(this)
                .setTitle("請選擇輸出文字")
                .setMessage("打出來的字要用繁體還是简体?之後可以在這裡或鍵盤上方的「繁/简」按鈕更改。")
                .setCancelable(false)
                .setPositiveButton("繁體中文", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        prefs.edit().putString(Prefs.SCRIPT, "trad").apply();
                        recreate();
                    }
                })
                .setNegativeButton("简体中文", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        prefs.edit().putString(Prefs.SCRIPT, "simp").apply();
                        recreate();
                    }
                }).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        boolean enabled = false;
        if (imm != null) {
            for (InputMethodInfo imi : imm.getEnabledInputMethodList()) {
                if (getPackageName().equals(imi.getPackageName())) enabled = true;
            }
        }
        String log = DebugLog.readFile(this);
        String[] ls = log.split("\n");
        StringBuilder tail = new StringBuilder();
        for (int i = Math.max(0, ls.length - 60); i < ls.length; i++) tail.append(ls[i]).append('\n');
        logView.setText(tail.toString());
        String currentId = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.DEFAULT_INPUT_METHOD);
        boolean selected = currentId != null && currentId.startsWith(getPackageName() + "/");
        status.setText(enabled ? (selected ? "✅ 已啟用並使用中" : "✅ 已啟用,請執行步驟 ② 切換")
                : "⚠️ 尚未啟用,請執行步驟 ①");
    }

    private TextView text(String s, int sp) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setPadding(0, (int) (6 * dp), 0, (int) (6 * dp));
        return tv;
    }

    private TextView header(String s) {
        TextView tv = text(s, 18);
        tv.setPadding(0, (int) (18 * dp), 0, (int) (4 * dp));
        return tv;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        return b;
    }

    private RadioGroup radio(final SharedPreferences prefs, final String key, final String[] values,
                             String[] labels, String def) {
        RadioGroup rg = new RadioGroup(this);
        String cur = prefs.getString(key, def);
        for (int i = 0; i < values.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setText(labels[i]);
            rb.setId(View.generateViewId());
            rb.setTag(values[i]);
            rg.addView(rb);
            if (values[i].equals(cur)) rb.setChecked(true);
        }
        rg.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                View v = group.findViewById(checkedId);
                if (v != null) prefs.edit().putString(key, (String) v.getTag()).apply();
            }
        });
        return rg;
    }

    private SeekBar slider(LinearLayout col, final SharedPreferences prefs, final String key,
                           final String label, final int min, int max, int cur, final KeyboardView preview) {
        final TextView tv = text(label + ":" + cur + "%", 15);
        col.addView(tv);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(cur - min);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = min + progress;
                tv.setText(label + ":" + v + "%");
                prefs.edit().putInt(key, v).apply();
                preview.setScale(Prefs.heightPct(SettingsActivity.this) / 100f,
                        Prefs.fontPct(SettingsActivity.this) / 100f);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        col.addView(sb);
        return sb;
    }

    private CheckBox check(final SharedPreferences prefs, final String key, String label, boolean def) {
        CheckBox cb = new CheckBox(this);
        cb.setText(label);
        cb.setChecked(prefs.getBoolean(key, def));
        cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.edit().putBoolean(key, isChecked).apply();
                if (Prefs.DEBUG_LOG.equals(key)) DebugLog.setEnabled(isChecked);
            }
        });
        return cb;
    }
}
