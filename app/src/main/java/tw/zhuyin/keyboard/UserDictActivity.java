package tw.zhuyin.keyboard;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** "My words": add words with their zhuyin, see / delete learnt words, backup via clipboard. */
public class UserDictActivity extends Activity {
    private static final int MAX_ROWS = 300;

    private Dictionary dict;
    private float dp;
    private LinearLayout list;
    private TextView summary;
    private EditText filter;
    private final Handler handler = new Handler();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dp = getResources().getDisplayMetrics().density;
        dict = Dictionary.get(this);

        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * dp);
        col.setPadding(pad, pad, pad, pad);
        scroll.addView(col);

        col.addView(text("我的詞庫", 26));
        col.addView(header("新增自訂詞"));
        col.addView(text("例如人名、店名、常用語。注音的聲調可以省略(省略時任何聲調都會出現這個詞)。", 13));
        final EditText word = new EditText(this);
        word.setHint("詞,例如:阿凱");
        word.setSingleLine(true);
        col.addView(word);
        final EditText zhuyin = new EditText(this);
        zhuyin.setHint("注音,例如:ㄚ ㄎㄞˇ");
        zhuyin.setSingleLine(true);
        col.addView(zhuyin);
        Button add = button("加入");
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String w = word.getText().toString().trim();
                String err = dict.addUserWord(w, zhuyin.getText().toString());
                if (err != null) {
                    toast(err);
                } else {
                    toast("已加入「" + w + "」");
                    word.setText("");
                    zhuyin.setText("");
                    refresh();
                }
            }
        });
        col.addView(add);

        col.addView(header("備份 / 還原"));
        col.addView(text("換手機或重新安裝前,先複製備份貼到記事本或傳給自己;之後再複製那段文字,按「從剪貼簿還原」。", 13));
        LinearLayout backup = new LinearLayout(this);
        Button export = button("複製備份");
        export.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!dict.isReady()) {
                    toast("詞庫載入中,請稍候");
                    return;
                }
                String data = dict.exportUser();
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("zhuyin-user-words", data));
                toast("已複製備份(" + dict.userWords().size() + " 個字詞)");
            }
        });
        Button restore = button("從剪貼簿還原");
        restore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                ClipData clip = cm.getPrimaryClip();
                CharSequence t = clip != null && clip.getItemCount() > 0 ? clip.getItemAt(0).getText() : null;
                int n = !dict.isReady() ? -2 : dict.importUser(t == null ? null : t.toString());
                if (n == -2) toast("詞庫載入中,請稍候");
                else if (n < 0) toast("剪貼簿裡不是雙注音的備份");
                else {
                    toast("已還原 " + n + " 筆");
                    refresh();
                }
            }
        });
        backup.addView(export, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        backup.addView(restore, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        col.addView(backup);

        col.addView(header("學過的字詞"));
        col.addView(text("「新詞」是詞庫原本沒有、你教它的;其他是選過的次數(越多排越前面)。打字時長按候選字也能刪除。", 13));
        filter = new EditText(this);
        filter.setHint("搜尋");
        filter.setSingleLine(true);
        filter.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refresh();
            }
        });
        col.addView(filter);
        summary = text("", 13);
        col.addView(summary);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        col.addView(list);

        scroll.setClipToPadding(false);
        SystemBars.pad(scroll, true, true);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void refresh() {
        list.removeAllViews();
        if (!dict.isReady()) {
            summary.setText("詞庫載入中…");
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    refresh();
                }
            }, 300);
            return;
        }
        String q = filter.getText().toString().trim();
        List<Dictionary.UserWord> all = dict.userWords();
        int custom = 0, shown = 0, matched = 0;
        for (Dictionary.UserWord w : all) {
            if (w.custom) custom++;
            if (!q.isEmpty() && !w.word.contains(q) && !w.zhuyin.contains(q)) continue;
            matched++;
            if (shown >= MAX_ROWS) continue;
            list.addView(row(w));
            shown++;
        }
        summary.setText("新詞 " + custom + " 個,共 " + all.size() + " 個字詞"
                + (matched > shown ? "(只列出前 " + shown + " 個,可用搜尋)" : ""));
    }

    private View row(final Dictionary.UserWord w) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(w.word, 20);
        r.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        String info = w.custom ? "新詞  " + w.zhuyin : "選過 " + w.count + " 次";
        TextView meta = text(info, 13);
        meta.setPadding((int) (8 * dp), 0, (int) (8 * dp), 0);
        r.addView(meta);
        Button del = button("刪除");
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dict.forget(w.word);
                toast("已刪除「" + w.word + "」");
                refresh();
            }
        });
        r.addView(del);
        return r;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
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
}
