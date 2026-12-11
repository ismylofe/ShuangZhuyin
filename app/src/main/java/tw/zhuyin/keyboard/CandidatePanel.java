package tw.zhuyin.keyboard;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * All candidates, shown over the keys when the bar is expanded. It is exactly as tall as the
 * keyboard and shows one page at a time, with 上一頁 / 下一頁 buttons (or swipe up / down).
 */
final class CandidatePanel extends LinearLayout {

    interface Listener {
        void onCandidate(int index);

        void onCandidateLongPress(int index);

        /** The panel's own 返回 button. */
        void onExpand(boolean expand);
    }

    private static final int MAX = 400;

    private final float dp;
    private final ViewGroup grid;
    private final TextView prev, next, pageLabel, close;
    private final Paint measure = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Listener listener;
    private Theme theme;
    private float fontScale = 1f;
    private int panelHeight;
    private List<Candidate> cands = new ArrayList<>();
    /** pages.get(p) = {first index, end index (exclusive)}; rows.get(p) = row break indexes. */
    private final ArrayList<int[]> pages = new ArrayList<>();
    private int page;
    private int pagedWidth = -1, pagedHeight = -1;

    CandidatePanel(Context ctx) {
        super(ctx);
        dp = getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        grid = new Grid(ctx);
        int pad = (int) (6 * dp);
        grid.setPadding(pad, pad, pad, 0);
        addView(grid, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout controls = new LinearLayout(ctx);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(pad, pad, pad, pad);
        prev = control("︿ 上一頁");
        pageLabel = control("");
        next = control("下一頁 ﹀");
        close = control("返回");
        prev.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                showPage(page - 1);
            }
        });
        next.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                showPage(page + 1);
            }
        });
        close.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onExpand(false);
            }
        });
        controls.addView(prev, new LayoutParams(0, LayoutParams.MATCH_PARENT, 3f));
        controls.addView(pageLabel, new LayoutParams(0, LayoutParams.MATCH_PARENT, 2f));
        controls.addView(next, new LayoutParams(0, LayoutParams.MATCH_PARENT, 3f));
        controls.addView(close, new LayoutParams(0, LayoutParams.MATCH_PARENT, 2f));
        addView(controls, new LayoutParams(LayoutParams.MATCH_PARENT, (int) (54 * dp)));
    }

    private TextView control(String s) {
        TextView tv = new TextView(getContext());
        tv.setText(s);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tv.setMaxLines(1);
        LayoutParams lp = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
        lp.setMargins((int) (3 * dp), 0, (int) (3 * dp), 0);
        tv.setLayoutParams(lp);
        return tv;
    }

    void setFontScale(float f) {
        fontScale = f;
    }

    void setListener(Listener l) {
        listener = l;
    }

    /** Height of the keyboard this panel covers (it never grows past it). */
    void setPanelHeight(int h) {
        if (h != panelHeight) {
            panelHeight = h;
            requestLayout();
        }
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        if (panelHeight > 0) {
            int h = panelHeight;
            if (MeasureSpec.getMode(hSpec) != MeasureSpec.UNSPECIFIED) h = Math.min(h, MeasureSpec.getSize(hSpec));
            hSpec = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY);
        }
        // Lay out the page before measuring children, so the first page is filled right away.
        int gw = MeasureSpec.getSize(wSpec);
        int gh = MeasureSpec.getSize(hSpec) - (int) (54 * dp);
        if (gw > 0 && gh > 0 && (gw != pagedWidth || gh != pagedHeight)) {
            paginate(gw, gh);
            showPage(page);
        }
        super.onMeasure(wSpec, hSpec);
    }

    void setCandidates(List<Candidate> list, Theme t) {
        theme = t;
        cands = list.size() > MAX ? list.subList(0, MAX) : list;
        styleControls();
        pagedWidth = -1; // re-paginate at the next layout
        page = 0;
        grid.removeAllViews();
        requestLayout();
    }

    int pageCount() {
        return pages.size();
    }

    int currentPage() {
        return page;
    }

    private void styleControls() {
        if (theme == null) return;
        for (TextView tv : new TextView[]{prev, next, close}) {
            GradientDrawable d = new GradientDrawable();
            d.setColor(theme.funcKey);
            d.setCornerRadius(8 * dp);
            tv.setBackground(d);
            tv.setTextColor(theme.text);
        }
        pageLabel.setTextColor(theme.subText);
    }

    private int cellHeight() {
        return (int) (48 * dp * Math.max(1f, fontScale));
    }

    private int gap() {
        return (int) (5 * dp);
    }

    private int itemWidth(String text) {
        measure.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 22 * fontScale,
                getResources().getDisplayMetrics()));
        int w = (int) (measure.measureText(text) + 20 * dp);
        return Math.max(w, (int) (52 * dp));
    }

    /** Splits the candidates into pages of whole rows that fit the grid area. */
    private void paginate(int width, int height) {
        pages.clear();
        int avail = width - grid.getPaddingLeft() - grid.getPaddingRight();
        int rows = Math.max(1, (height - grid.getPaddingTop() + gap()) / (cellHeight() + gap()));
        int i = 0, n = cands.size();
        while (i < n) {
            int start = i, row = 0, x = 0;
            while (i < n) {
                int w = Math.min(itemWidth(cands.get(i).text), avail);
                if (x > 0 && x + w > avail) {
                    row++;
                    x = 0;
                    if (row >= rows) break;
                }
                x += w + gap();
                i++;
            }
            pages.add(new int[]{start, i});
        }
        pagedWidth = width;
        pagedHeight = height;
    }

    private void showPage(int p) {
        if (pages.isEmpty()) {
            grid.removeAllViews();
            pageLabel.setText("");
            return;
        }
        page = Math.max(0, Math.min(p, pages.size() - 1));
        int[] range = pages.get(page);
        grid.removeAllViews();
        for (int i = range[0]; i < range[1]; i++) grid.addView(item(i));
        pageLabel.setText((page + 1) + " / " + pages.size());
        prev.setEnabled(page > 0);
        next.setEnabled(page < pages.size() - 1);
        prev.setAlpha(page > 0 ? 1f : 0.35f);
        next.setAlpha(page < pages.size() - 1 ? 1f : 0.35f);
    }

    private View item(final int index) {
        TextView tv = new TextView(getContext());
        tv.setText(cands.get(index).text);
        tv.setTextColor(theme.text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22 * fontScale);
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(1);
        GradientDrawable d = new GradientDrawable();
        d.setColor(theme.key);
        d.setCornerRadius(6 * dp);
        tv.setBackground(d);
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

    // ---- swipe up / down to change page
    private float downY, downX;
    private boolean swiping;

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                swiping = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dy = e.getY() - downY, dx = e.getX() - downX;
                if (Math.abs(dy) > 28 * dp && Math.abs(dy) > Math.abs(dx)) swiping = true;
                break;
        }
        return swiping;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP && swiping) {
            showPage(e.getY() < downY ? page + 1 : page - 1);
            swiping = false;
        }
        return true;
    }

    /** Fixed rows; each row's items are stretched to fill the width. Paginates on size change. */
    private final class Grid extends ViewGroup {
        Grid(Context c) {
            super(c);
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec), h = MeasureSpec.getSize(hSpec);
            int ch = cellHeight();
            for (int i = 0; i < getChildCount(); i++) {
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                        MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(w, h);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int avail = r - l - getPaddingLeft() - getPaddingRight();
            int gap = gap(), ch = cellHeight();
            int n = getChildCount();
            int i = 0, y = getPaddingTop();
            boolean lastPage = page >= pages.size() - 1;
            while (i < n) {
                // collect one row
                int start = i, x = 0;
                while (i < n) {
                    int w = Math.min(itemWidth(((TextView) getChildAt(i)).getText().toString()), avail);
                    if (x > 0 && x + w > avail) break;
                    x += w + gap;
                    i++;
                }
                int used = x - gap, extra = avail - used, count = i - start;
                boolean stretch = !(lastPage && i >= n) || count >= 5;
                int add = stretch && count > 0 ? extra / count : 0;
                int cx = getPaddingLeft();
                for (int k = start; k < i; k++) {
                    View v = getChildAt(k);
                    int w = Math.min(itemWidth(((TextView) v).getText().toString()), avail) + add;
                    v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY));
                    v.layout(cx, y, cx + w, y + ch);
                    cx += w + gap;
                }
                y += ch + gap;
            }
        }
    }
}
