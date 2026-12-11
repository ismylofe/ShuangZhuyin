package tw.zhuyin.keyboard;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

/** Draws a {@link KeyboardLayout} and turns touches into key presses (multi-touch aware). */
final class KeyboardView extends View {

    interface Listener {
        void onPress(Key key);
        void onKey(Key key);
        boolean onLongPress(Key key); // return true if handled (suppresses onKey)
    }

    private static final int LONG_PRESS_MS = 450;
    private static final int REPEAT_START_MS = 400;
    private static final int REPEAT_MS = 55;

    private KeyboardLayout layout;
    private Listener listener;
    private Theme theme;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final float dp;
    private float rowHeight;
    private float gapH, gapV, sidePad, topPad, radius;

    private int shiftState;          // 0 off, 1 on, 2 lock
    private boolean enterActive;
    private String enterLabel;
    private int enterIcon = Key.I_RETURN;
    private boolean upperCaseLabels;

    private static final class Pointer {
        Key key;
        boolean consumed;
        Runnable pending;
    }

    private final SparseArray<Pointer> pointers = new SparseArray<>();

    KeyboardView(Context ctx) {
        super(ctx);
        dp = getResources().getDisplayMetrics().density;
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        setHapticFeedbackEnabled(true);
        computeMetrics();
    }

    private float heightScale = 1f, fontScale = 1f;

    /** User size settings: key height and label size (1 = default). */
    void setScale(float height, float font) {
        heightScale = height;
        fontScale = font;
        computeMetrics();
        requestLayout();
        invalidate();
    }

    private void computeMetrics() {
        boolean land = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        rowHeight = (land ? 40 : 54) * dp * heightScale;
        gapH = 5.5f * dp;
        gapV = (land ? 6 : 10) * dp * heightScale;
        sidePad = 3 * dp;
        topPad = 2 * dp;
        radius = 6 * dp;
    }

    @Override
    protected void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        computeMetrics();
        requestLayout();
    }

    void setTheme(Theme t) {
        theme = t;
        invalidate();
    }

    void setListener(Listener l) {
        listener = l;
    }

    void setLayout(KeyboardLayout l) {
        if (layout != l) {
            for (int i = 0; i < pointers.size(); i++) {
                Pointer p = pointers.valueAt(i);
                if (p.key != null && p.key.repeats()) continue; // keep deleting while held
                cancelTimers(p);
                p.consumed = true; // keys of the old layout must not fire on release
            }
            layout = l;
            requestLayout();
            computeGeometry();
        }
        applyEnter();
        invalidate();
    }

    KeyboardLayout getLayout() {
        return layout;
    }

    void setShiftState(int s, boolean upperLabels) {
        shiftState = s;
        upperCaseLabels = upperLabels;
        invalidate();
    }

    void setEnter(String label, int icon, boolean active) {
        enterLabel = label;
        enterIcon = icon;
        enterActive = active;
        applyEnter();
        invalidate();
    }

    private void applyEnter() {
        if (layout == null) return;
        Key k = layout.find(Key.ENTER);
        if (k != null) {
            k.label = enterLabel;
            k.icon = enterLabel == null ? enterIcon : Key.I_NONE;
        }
    }

    private float totalHeight() {
        if (layout == null) return 0;
        float h = topPad;
        for (KeyboardLayout.Row r : layout.rows) h += rowHeight * r.heightFactor;
        return h;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(w, (int) Math.ceil(totalHeight()));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        computeGeometry();
    }

    private void computeGeometry() {
        if (layout == null || getWidth() == 0) return;
        float unitW = (getWidth() - 2 * sidePad) / layout.units;
        float y = topPad;
        for (KeyboardLayout.Row r : layout.rows) {
            float rh = rowHeight * r.heightFactor;
            float x = sidePad + (layout.units - r.units()) * unitW / 2f;
            for (Key k : r.keys) {
                k.x = x;
                k.y = y;
                k.w = k.units * unitW;
                k.h = rh;
                x += k.w;
            }
            y += rh;
        }
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void onDraw(Canvas canvas) {
        if (layout == null || theme == null) return;
        for (KeyboardLayout.Row r : layout.rows) {
            for (Key k : r.keys) {
                if (k.kind == Key.K_SPACER) continue;
                drawKey(canvas, k, isPressed(k));
            }
        }
    }

    private boolean isPressed(Key k) {
        for (int i = 0; i < pointers.size(); i++) {
            Pointer p = pointers.valueAt(i);
            if (p.key == k && !p.consumed) return true;
            if (p.key == k && k.repeats()) return true;
        }
        return false;
    }

    private void drawKey(Canvas c, Key k, boolean pressed) {
        rect.set(k.x + gapH / 2, k.y + gapV / 2, k.x + k.w - gapH / 2, k.y + k.h - gapV / 2);
        int fg = theme.text;
        int bg;
        switch (k.kind) {
            case Key.K_FUNC:
                bg = pressed ? theme.funcKeyPressed : theme.funcKey;
                break;
            case Key.K_ENTER:
                if (enterActive) {
                    bg = pressed ? theme.funcKeyPressed : theme.accent;
                    fg = theme.accentText;
                } else {
                    bg = pressed ? theme.funcKeyPressed : theme.funcKey;
                }
                break;
            case Key.K_BARE:
                bg = pressed ? theme.funcKey : 0;
                break;
            default:
                bg = pressed ? theme.keyPressed : theme.key;
        }
        if (k.code == Key.SHIFT && shiftState > 0 && !theme.dark) {
            bg = theme.key;
        }
        if (bg != 0) {
            paint.setColor(bg);
            c.drawRoundRect(rect, radius, radius, paint);
        }
        float cx = rect.centerX(), cy = rect.centerY();
        int icon = k.icon;
        if (icon != Key.I_NONE) {
            float s = Math.min(rect.height(), rect.width()) * (k.kind == Key.K_BARE ? 0.62f : 0.5f);
            if (icon == Key.I_EMOJI) s *= 0.95f;
            int iconBg = bg != 0 ? bg : theme.background;
            Icons.draw(c, icon, cx, cy, s, fg, iconBg, k.code == Key.SHIFT ? shiftState : 0, paint);
        } else if (k.label != null) {
            String label = k.label;
            float size;
            float toneShift = 0f;
            if (label.length() == 1) {
                if (upperCaseLabels && Character.isLetter(label.charAt(0))) label = label.toUpperCase();
                size = 23;
                if ("ˊˇˋ˙".indexOf(label.charAt(0)) >= 0) {
                    size = 30;
                    toneShift = 0.22f; // tone marks sit high in the font; nudge them down
                }
            } else {
                size = 16;
            }
            textPaint.setColor(fg);
            textPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size * fontScale,
                    getResources().getDisplayMetrics()));
            float maxW = rect.width() * 0.82f;
            float tw = textPaint.measureText(label);
            if (tw > maxW) textPaint.setTextSize(textPaint.getTextSize() * maxW / tw);
            float maxH = rect.height() * (toneShift > 0 ? 1.1f : 0.75f);
            if (textPaint.getTextSize() > maxH) textPaint.setTextSize(maxH);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            c.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2 + toneShift * textPaint.getTextSize(),
                    textPaint);
        }
        if (k.hint != null) {
            textPaint.setColor(theme.subText);
            textPaint.setTextSize(11 * dp * Math.min(fontScale, 1.3f));
            c.drawText(k.hint, rect.right - 9 * dp, rect.bottom - 6 * dp, textPaint);
        }
    }

    // ------------------------------------------------------------------ touch

    private Key keyAt(float x, float y) {
        if (layout == null) return null;
        KeyboardLayout.Row row = null;
        for (KeyboardLayout.Row r : layout.rows) {
            if (r.keys.isEmpty()) continue;
            Key f = r.keys.get(0);
            if (y < f.y + f.h) {
                row = r;
                break;
            }
            row = r;
        }
        if (row == null) return null;
        Key best = null;
        float bestDist = Float.MAX_VALUE;
        for (Key k : row.keys) {
            if (k.kind == Key.K_SPACER) {
                if (x >= k.x && x < k.x + k.w && (k.w > 2 * rowHeight)) return null; // big gap
                continue;
            }
            float d;
            if (x < k.x) d = k.x - x;
            else if (x > k.x + k.w) d = x - (k.x + k.w);
            else return k;
            if (d < bestDist) {
                bestDist = d;
                best = k;
            }
        }
        return best;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        int idx = ev.getActionIndex();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                // A new finger commits keys still held by other fingers (fast two-thumb typing).
                for (int i = 0; i < pointers.size(); i++) {
                    Pointer o = pointers.valueAt(i);
                    if (!o.consumed && o.key != null && !o.key.repeats()) {
                        fire(o);
                    }
                }
                Key k = keyAt(ev.getX(idx), ev.getY(idx));
                Pointer p = new Pointer();
                p.key = k;
                pointers.put(ev.getPointerId(idx), p);
                if (k != null) {
                    if (listener != null) listener.onPress(k);
                    startTimers(p);
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < ev.getPointerCount(); i++) {
                    Pointer p = pointers.get(ev.getPointerId(i));
                    if (p == null || p.consumed || p.key == null || p.key.repeats()) continue;
                    Key k = keyAt(ev.getX(i), ev.getY(i));
                    if (k != p.key && k != null) {
                        cancelTimers(p);
                        p.key = k;
                        startTimers(p);
                        invalidate();
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int id = ev.getPointerId(idx);
                Pointer p = pointers.get(id);
                if (p != null) {
                    cancelTimers(p);
                    if (!p.consumed && p.key != null) fire(p);
                    pointers.remove(id);
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                cancelAll();
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private void fire(Pointer p) {
        p.consumed = true;
        cancelTimers(p);
        if (listener != null && p.key != null && !p.key.repeats()) listener.onKey(p.key);
    }

    private void startTimers(final Pointer p) {
        final Key k = p.key;
        if (k.repeats()) {
            p.consumed = true; // fires on down, then repeats
            if (listener != null) listener.onKey(k);
            p.pending = new Runnable() {
                @Override
                public void run() {
                    // Stop as soon as this pointer was released or cancelled (e.g. the layout
                    // changed while deleting). Without this check the repeat could run forever.
                    if (p.pending != this) return;
                    if (listener != null) listener.onKey(k);
                    if (p.pending == this && pointers.indexOfValue(p) >= 0) {
                        handler.postDelayed(this, REPEAT_MS);
                    } else {
                        p.pending = null;
                    }
                }
            };
            handler.postDelayed(p.pending, REPEAT_START_MS);
        } else if (k.code == Key.GLOBE || k.code == Key.SPACE) {
            p.pending = new Runnable() {
                @Override
                public void run() {
                    if (listener != null && listener.onLongPress(k)) {
                        p.consumed = true;
                        invalidate();
                    }
                }
            };
            handler.postDelayed(p.pending, LONG_PRESS_MS);
        }
    }

    private void cancelTimers(Pointer p) {
        if (p.pending != null) {
            handler.removeCallbacks(p.pending);
            p.pending = null;
        }
    }

    private void cancelAll() {
        for (int i = 0; i < pointers.size(); i++) cancelTimers(pointers.valueAt(i));
        pointers.clear();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelAll();
    }
}
