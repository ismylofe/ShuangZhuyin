package tw.zhuyin.keyboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Horizontal candidate strip with an expand (∨) button, like the reference screenshot. */
final class CandidateBar extends LinearLayout {

    interface Listener {
        void onCandidate(int index);
        void onExpand(boolean expand);

        void onCandidateLongPress(int index);

        /** The user confirmed Traditional (false) or Simplified (true) output. */
        void onScriptChosen(boolean simplified);

        /** "完成" tapped while listening to speech. */
        void onVoiceStop();
    }

    /** Idle tool area: hidden while typing; script = 0 not chosen yet, 1 繁, 2 简. */
    static final int SCRIPT_UNSET = 0, SCRIPT_TRAD = 1, SCRIPT_SIMP = 2;

    private static final int MAX_IN_BAR = 80;

    private final HorizontalScrollView scroll;
    private final LinearLayout list;
    private final ExpandButton expand;
    private final float dp;
    private Theme theme;
    private Listener listener;
    private boolean expanded;
    private final LinearLayout tools;
    private boolean toolsShown, chooserOpen, scriptChip = true;
    /** Speech status ("請說話…"), shown instead of everything else while listening. */
    private String voiceStatus;
    private int script = SCRIPT_TRAD;

    CandidateBar(Context ctx) {
        super(ctx);
        dp = getResources().getDisplayMetrics().density;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        tools = new LinearLayout(ctx);
        tools.setOrientation(HORIZONTAL);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.setVisibility(GONE);
        addView(tools, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        scroll = new HorizontalScrollView(ctx);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        list = new LinearLayout(ctx);
        list.setOrientation(HORIZONTAL);
        list.setGravity(Gravity.CENTER_VERTICAL);
        list.setPadding((int) (4 * dp), 0, (int) (4 * dp), 0);
        scroll.addView(list, new HorizontalScrollView.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        addView(scroll, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
        expand = new ExpandButton(ctx);
        expand.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                setExpanded(!expanded);
                if (listener != null) listener.onExpand(expanded);
            }
        });
        addView(expand, new LayoutParams((int) (46 * dp), LayoutParams.MATCH_PARENT));
    }

    int barHeight() {
        return (int) (46 * dp * Math.max(1f, fontScale));
    }

    void setTheme(Theme t) {
        theme = t;
        expand.invalidate();
    }

    private float fontScale = 1f;

    void setFontScale(float f) {
        fontScale = f;
    }

    void setListener(Listener l) {
        listener = l;
    }

    void setExpanded(boolean e) {
        expanded = e;
        expand.invalidate();
    }

    boolean isExpanded() {
        return expanded;
    }

    /**
     * Shows the settings / 繁简 buttons while idle. With no script chosen yet the
     * 繁體 / 简体 chooser is shown until the user picks one.
     */
    void setTools(boolean show, int scriptState) {
        setTools(show, scriptState, true);
    }

    /** @param withScript show the 繁/简 chip */
    void setTools(boolean show, int scriptState, boolean withScript) {
        scriptChip = withScript || scriptState == SCRIPT_UNSET;
        if (!show) chooserOpen = false;
        if (show && scriptState == SCRIPT_UNSET) chooserOpen = true;
        toolsShown = show;
        script = scriptState;
        buildTools();
    }

    void closeChooser() {
        chooserOpen = false;
    }

    boolean isChooserOpen() {
        return toolsShown && chooserOpen;
    }

    /** Listening status, or null when not listening. */
    void showVoice(String status) {
        voiceStatus = status;
        buildTools();
    }

    String voiceStatus() {
        return voiceStatus;
    }

    private void buildTools() {
        tools.removeAllViews();
        boolean voice = voiceStatus != null && theme != null;
        tools.setLayoutParams(voice ? new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
                : new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        if (voice) {
            tools.setVisibility(VISIBLE);
            scroll.setVisibility(GONE);
            int p = (int) (6 * dp);
            tools.setPadding(p, 0, p, 0);
            TextView st = new TextView(getContext());
            st.setText("🎤 " + voiceStatus);
            st.setTextColor(theme.text);
            st.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16 * fontScale);
            st.setGravity(Gravity.CENTER_VERTICAL);
            st.setPadding((int) (8 * dp), 0, (int) (8 * dp), 0);
            tools.addView(st, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
            tools.addView(chip("完成", true, new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (listener != null) listener.onVoiceStop();
                }
            }));
            return;
        }
        if (!toolsShown || theme == null) {
            tools.setVisibility(GONE);
            scroll.setVisibility(VISIBLE);
            return;
        }
        tools.setVisibility(VISIBLE);
        int pad = (int) (6 * dp);
        tools.setPadding(pad, 0, pad, 0);
        if (chooserOpen) {
            scroll.setVisibility(GONE);
            TextView q = new TextView(getContext());
            q.setText(script == SCRIPT_UNSET ? "請選擇輸出文字:" : "輸出文字:");
            q.setTextColor(theme.subText);
            q.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15 * fontScale);
            q.setPadding((int) (6 * dp), 0, (int) (8 * dp), 0);
            tools.addView(q);
            tools.addView(chip("繁體中文", script == SCRIPT_TRAD, new OnClickListener() {
                @Override
                public void onClick(View v) {
                    chooserOpen = false;
                    if (listener != null) listener.onScriptChosen(false);
                }
            }));
            tools.addView(chip("简体中文", script == SCRIPT_SIMP, new OnClickListener() {
                @Override
                public void onClick(View v) {
                    chooserOpen = false;
                    if (listener != null) listener.onScriptChosen(true);
                }
            }));
            return;
        }
        scroll.setVisibility(VISIBLE);
        if (scriptChip) {
            View s = chip(script == SCRIPT_SIMP ? "简" : "繁", false, new OnClickListener() {
                @Override
                public void onClick(View v) {
                    chooserOpen = true;
                    buildTools();
                }
            });
            s.setContentDescription("切換繁體 / 简体");
            tools.addView(s);
        }
        View div = new View(getContext());
        div.setBackgroundColor(theme.divider);
        LayoutParams dl = new LayoutParams((int) Math.max(1, 1.2f * dp), (int) (24 * dp));
        dl.setMargins((int) (6 * dp), 0, 0, 0);
        tools.addView(div, dl);
    }

    private TextView chip(String text, boolean selected, OnClickListener click) {
        TextView tv = new TextView(getContext());
        tv.setText(text);
        tv.setTextColor(selected ? theme.accentText : theme.text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16 * fontScale);
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(1);
        tv.setMinWidth((int) (36 * dp));
        tv.setPadding((int) (10 * dp), 0, (int) (10 * dp), 0);
        GradientDrawable d = new GradientDrawable();
        d.setColor(selected ? theme.accent : theme.key);
        d.setCornerRadius(8 * dp);
        tv.setBackground(d);
        tv.setOnClickListener(click);
        LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, (int) (34 * dp * Math.max(1f, fontScale)));
        lp.setMargins((int) (3 * dp), 0, (int) (3 * dp), 0);
        tv.setLayoutParams(lp);
        return tv;
    }

    void setCandidates(List<Candidate> cands, boolean highlightFirst, boolean canExpand) {
        list.removeAllViews();
        int n = Math.min(cands.size(), MAX_IN_BAR);
        for (int i = 0; i < n; i++) {
            list.addView(makeItem(cands.get(i).text, i, highlightFirst && i == 0));
        }
        scroll.scrollTo(0, 0);
        expand.setVisibility(canExpand && cands.size() > 0 ? VISIBLE : INVISIBLE);
    }

    private TextView makeItem(String text, final int index, boolean highlight) {
        TextView tv = new TextView(getContext());
        tv.setText(text);
        tv.setTextColor(theme.text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, (text.length() > 6 ? 18 : 21) * fontScale);
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(1);
        int padH = (int) (12 * dp);
        tv.setPadding(padH, 0, padH, 0);
        tv.setMinWidth((int) (44 * dp));
        if (highlight) {
            GradientDrawable d = new GradientDrawable();
            d.setColor(theme.candidateHighlight);
            d.setCornerRadius(8 * dp);
            tv.setBackground(d);
        }
        LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT,
                (int) (38 * dp * Math.max(1f, fontScale)));
        lp.setMargins((int) (2 * dp), 0, (int) (2 * dp), 0);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onCandidate(index);
            }
        });
        tv.setOnLongClickListener(new OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (listener != null) listener.onCandidateLongPress(index);
                return true;
            }
        });
        return tv;
    }

    private final class ExpandButton extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        ExpandButton(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas c) {
            if (theme == null) return;
            p.setColor(theme.divider);
            c.drawRect(0, getHeight() * 0.22f, 1.2f * dp, getHeight() * 0.78f, p);
            Icons.chevron(c, getWidth() / 2f, getHeight() / 2f, 18 * dp, expanded, theme.text, p);
        }
    }
}
